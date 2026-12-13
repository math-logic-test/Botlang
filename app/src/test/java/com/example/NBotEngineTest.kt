/*
 * Botlang — NBot Language System
 * Copyright (C) 2026 Tamal Mitra
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.example

import com.example.nbot.ContextTrackType
import com.example.nbot.DeploymentMode
import com.example.nbot.DomainType
import com.example.nbot.MultiAspectContext
import com.example.nbot.NBotEngine
import com.example.nbot.NBotMath
import com.example.nbot.PatternGraph
import com.example.nbot.SampleCorpora
import com.example.nbot.SparseRetrievalStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NBotEngineTest {

  @Test
  fun positionalEncoding_isSinusoidalFourierWithBoundedNorm() {
    val p0 = NBotMath.positionalEncoding(0)
    val p5 = NBotMath.positionalEncoding(5)
    assertEquals(NBotMath.EMBED_DIM, p0.size)
    assertEquals(0f, p0[0], 1e-4f)
    assertEquals(1f, p0[1], 1e-4f)
    assertTrue(NBotMath.cosineSimilarity(p0, p5) < 0.99f)
  }

  @Test
  fun sparseRetrievalStore_evictsLowImportanceNoiseWhileKeepingFrequentKey() {
    val store = SparseRetrievalStore(capacity = 4)
    val targetVec = NBotMath.seededUnitVector("diabetes", 64)
    assertTrue(store.considerStore("diabetes", targetVec, forceNotable = true))
    repeat(5) {
      store.retrieveTop3(targetVec, minSimilarity = 0.1f)
    }

    listOf("noise_a", "noise_b", "noise_c", "noise_d", "noise_e").forEach { word ->
      store.considerStore(word, NBotMath.seededUnitVector(word, 64), forceNotable = false, noveltyThreshold = 0.0f)
    }

    assertEquals(4, store.size())
    val (_, retrieved) = store.retrieveTop3(targetVec, minSimilarity = 0.2f)
    assertTrue("Expected diabetes to survive importance-weighted eviction, got $retrieved", "diabetes" in retrieved)
  }

  @Test
  fun patternGraph_enforcesStrictDagAndHandlesMergesAndPrunes() {
    val graph = PatternGraph()
    val sig = FloatArray(NBotMath.BOT_OUT_DIM) { 0.25f }
    val outs =
      mapOf(
        "A" to FloatArray(NBotMath.BOT_OUT_DIM) { 0.3f },
        "B" to FloatArray(NBotMath.BOT_OUT_DIM) { 0.35f },
        "C" to FloatArray(NBotMath.BOT_OUT_DIM) { 0.4f },
      )

    repeat(3) {
      graph.recordCoActivation(listOf("A", "B", "C"), outs, sig)
    }
    assertTrue(graph.isDag())
    assertTrue(graph.snapshot().any { it.fromId == "A" && it.toId == "B" })
    assertTrue(graph.snapshot().any { it.fromId == "B" && it.toId == "C" })

    // Reverse co-activation C -> A must NOT introduce a cycle
    repeat(4) {
      graph.recordCoActivation(listOf("C", "A"), outs, sig)
    }
    assertTrue("PatternGraph must remain acyclic", graph.isDag())

    // Merge B into A and verify DAG + no self-loops
    graph.handleBotMerged(removedId = "B", survivingId = "A")
    assertTrue(graph.isDag())
    assertFalse(graph.snapshot().any { it.fromId == it.toId })

    // Prune C and verify dangling edges removed
    graph.handleBotPruned("C")
    assertFalse(graph.snapshot().any { it.fromId == "C" || it.toId == "C" })
  }

  @Test
  fun multiAspectContext_guardsAgainstL2SaturationAndCompressesAt50Tokens() {
    val ctx = MultiAspectContext()
    val hugeSignal = FloatArray(NBotMath.TRACK_DIM) { 100f }
    repeat(30) {
      ctx.updateTrack(ContextTrackType.SYNTACTIC, hugeSignal)
    }
    val norm = NBotMath.l2Norm(ctx.getTrack(ContextTrackType.SYNTACTIC))
    assertTrue("L2 saturation guard should cap norm <= 4.0f, was $norm", norm <= 4.01f)

    var compressed = false
    repeat(50) {
      if (ctx.stepCompressionIfNeeded()) compressed = true
    }
    assertTrue("Context compression should trigger at 50 tokens", compressed)
  }

  @Test
  fun engine_ingestClassifyExtractAndGenerate_produceTraceableOutputs() {
    val engine = NBotEngine()
    engine.setMode(DeploymentMode.LEARNING)
    SampleCorpora.logSamples.forEach { sample ->
      engine.ingest(sample.text, DomainType.LOGS, sample.label)
    }
    SampleCorpora.medicalSamples.forEach { sample ->
      engine.ingest(sample.text, DomainType.MEDICAL, sample.label)
    }

    // Switch to frozen Inference mode and classify
    engine.setMode(DeploymentMode.INFERENCE)
    val cls = engine.classify(
      "[2026-12-13 09:22:00] ERROR Disk I/O timeout on /dev/sda1",
      SampleCorpora.defaultClassesFor(DomainType.LOGS),
    )
    assertEquals("error", cls.prediction)
    assertTrue(cls.responsibleBots.isNotEmpty())
    assertTrue(cls.traces.all { it.activeBotIds.size <= NBotMath.MAX_ACTIVE_BOTS })

    // Structured extraction on medical clinical note
    engine.setDomain(DomainType.MEDICAL)
    val ext = engine.extract(
      "Patient presents with persistent cough 3 weeks duration history of Type 2 diabetes current metformin 500mg",
      SampleCorpora.defaultSchemaFor(DomainType.MEDICAL),
    )
    val medField = ext.fields.first { it.fieldName == "medications" }
    assertTrue(medField.values.any { it.contains("metformin", ignoreCase = true) })

    // Constrained generation dial
    engine.setDomain(DomainType.LOGS)
    val gen = engine.generate(
      prompt = "Database connection failed timeout on primary",
      formatTemplate = SampleCorpora.defaultFormatFor(DomainType.LOGS),
      maxLength = 120,
      constraintStrengthOverride = 1.0f,
    )
    assertEquals(0, gen.constraintViolations)
    assertTrue(gen.generatedText.contains("[ERROR]"))
  }

  @Test
  fun evaluationSuite_allWeek1To7ChecksPass() {
    val engine = NBotEngine()
    val checks = engine.runEvaluationSuite()
    assertEquals(7, checks.size)
    val failures = checks.filter { !it.passed }
    assertTrue(
      "Expected all Week 1-7 evaluation checks to pass, failed: ${failures.joinToString { "${it.id}(${it.measuredValue})" }}",
      failures.isEmpty(),
    )
  }
}
