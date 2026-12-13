/*
 * Botlang — NBot Language System
 * Copyright (C) 2026 Tamal Mitra
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.example.nbot

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

internal class SpecialistBot(
  val id: String,
  val name: String,
  val basis: BasisType,
  val aspect: ContextTrackType,
  val keywords: Set<String>,
  val gateWeights: FloatArray,
  var gateBias: Float,
  val weights: FloatArray,
  val rbfCenters: MutableList<FloatArray>,
  var depth: Int = 0,
  var parentId: String? = null,
) {
  var activationCount: Long = 0L
  var lastActivatedToken: Long = 0L
  var recentLoss: Float = 0.35f
  var lossVariance: Float = 0.04f
  var status: BotStatus = BotStatus.ACTIVE
  var lastOutput: FloatArray = FloatArray(NBotMath.BOT_OUT_DIM)

  fun computeGate(x0: FloatArray, aspectVec: FloatArray, tokenText: String): Float {
    var score = gateBias
    val len0 = minOf(x0.size, 64)
    for (i in 0 until len0) {
      score += gateWeights[i] * x0[i]
    }
    val lenA = minOf(aspectVec.size, 32)
    for (i in 0 until lenA) {
      score += gateWeights[64 + i] * aspectVec[i]
    }
    if (keywords.any { tokenText.equals(it, ignoreCase = true) || tokenText.lowercase().contains(it) }) {
      score += 1.35f
    }
    return NBotMath.sigmoid(score)
  }

  fun forward(x0: FloatArray, relevantContext: FloatArray, residualSignals: List<FloatArray>): FloatArray {
    val combined = FloatArray(x0.size + relevantContext.size + residualSignals.size * NBotMath.BOT_OUT_DIM)
    System.arraycopy(x0, 0, combined, 0, x0.size)
    System.arraycopy(relevantContext, 0, combined, x0.size, relevantContext.size)
    var offset = x0.size + relevantContext.size
    for (res in residualSignals) {
      System.arraycopy(res, 0, combined, offset, minOf(res.size, NBotMath.BOT_OUT_DIM))
      offset += NBotMath.BOT_OUT_DIM
    }
    val out = NBotMath.basisTransform(combined, basis, weights, rbfCenters)
    lastOutput = out
    return out
  }

  fun paramCount(): Int = gateWeights.size + 1 + weights.size

  fun toDeclarativeSpec(incoming: List<String>): String {
    val basisExpr =
      when (basis) {
        BasisType.LINEAR -> "linear(dim=32)"
        BasisType.POLYNOMIAL -> "poly(degree=2)"
        BasisType.FOURIER -> "fourier(harmonics=4)"
        BasisType.RBF -> "rbf(centers=${rbfCenters.size.coerceAtLeast(1)})"
      }
    val edgeLine = if (incoming.isEmpty()) "none" else incoming.joinToString(", ")
    val parentLine = parentId ?: "root"
    return buildString {
      appendLine("bot $id")
      appendLine("  in     tok: embed[64], ctx: track.${aspect.label.lowercase()}[32]")
      appendLine("  expand $basisExpr")
      appendLine("  out    h: vec[32]")
      appendLine("  learn  adam_lite(lr=0.02) loss=mse_local")
      appendLine("  gate   sigmoid, top_k=5")
      appendLine("  edges  <- $edgeLine")
      append("  meta   depth=$depth parent=$parentLine status=${status.label.lowercase()}")
    }
  }
}

class NBotEngine {
  internal val tokenizer = TokenizerBot()
  internal val embedder = EmbeddingBot()
  internal val context = MultiAspectContext()
  internal val retrievalStore = SparseRetrievalStore(capacity = 64)
  internal val patternGraph = PatternGraph()
  internal val bots = mutableListOf<SpecialistBot>()

  // IntegrationBot fixed 5x32 -> 128 projection (prevents variable-dimension crashes)
  private val integrationWeights =
    FloatArray(NBotMath.INTEGRATION_OUT_DIM * NBotMath.INTEGRATION_IN_DIM) { idx ->
      val seeded = ((idx * 1103515245 + 12345) and 0x7FFF) / 32767f
      (seeded - 0.5f) * 0.25f
    }

  // Supervised & online class prototypes (label -> 128-dim semantic vector)
  private val classPrototypes = LinkedHashMap<String, FloatArray>()
  private val classCounts = HashMap<String, Int>()
  private val classKeywords = HashMap<String, MutableSet<String>>()

  private val vitalsHistory = mutableListOf<VitalsHistoryPoint>()
  private val recentIntegrationVectors = ArrayDeque<FloatArray>(8)
  private val recentTraces = ArrayDeque<TokenTrace>(48)

  var mode: DeploymentMode = DeploymentMode.LEARNING
    private set
  var domain: DomainType = DomainType.LOGS
    private set

  private var totalTokensProcessed = 0L
  private var nextBotSerial = 12
  private var lastGateEntropy = 1.6f
  private var lastCompressionTokens = 0L

  init {
    seedStarterBots()
  }

  @Synchronized
  fun setMode(newMode: DeploymentMode) {
    mode = newMode
  }

  @Synchronized
  fun setDomain(newDomain: DomainType) {
    domain = newDomain
  }

  @Synchronized
  fun reset() {
    tokenizer.let { /* keep or recreate */ }
    embedder.reset()
    context.reset()
    retrievalStore.reset()
    patternGraph.reset()
    bots.clear()
    classPrototypes.clear()
    classCounts.clear()
    classKeywords.clear()
    vitalsHistory.clear()
    recentIntegrationVectors.clear()
    recentTraces.clear()
    totalTokensProcessed = 0L
    nextBotSerial = 12
    lastGateEntropy = 1.6f
    lastCompressionTokens = 0L
    seedStarterBots()
  }

  private fun seedStarterBots() {
    val definitions =
      listOf(
        Triple("DeterminerBot#1", BasisType.LINEAR, ContextTrackType.SYNTACTIC) to setOf("the", "a", "an", "this", "that", "either", "on", "in", "for"),
        Triple("NounPhraseBot#2", BasisType.POLYNOMIAL, ContextTrackType.SYNTACTIC) to setOf("patient", "disk", "database", "agreement", "clause", "cache", "service", "function"),
        Triple("VerbPhraseBot#3", BasisType.POLYNOMIAL, ContextTrackType.SYNTACTIC) to setOf("failed", "presents", "started", "completed", "retrying", "shall", "return", "parse"),
        Triple("LogPatternBot#4", BasisType.FOURIER, ContextTrackType.SEMANTIC) to setOf("error", "warn", "info", "debug", "timeout", "latency", "sector", "port", "sda1"),
        Triple("SeverityBot#5", BasisType.LINEAR, ContextTrackType.STYLE) to setOf("error", "warn", "urgent", "critical", "acute", "fatal", "breach", "timeout"),
        Triple("MedicalTermBot#6", BasisType.RBF, ContextTrackType.SEMANTIC) to setOf("diabetes", "cough", "metformin", "lisinopril", "hypertension", "troponin", "glucose", "fever", "pneumonia"),
        Triple("EntityBot#7", BasisType.RBF, ContextTrackType.ENTITY) to setOf("admin", "acme", "beta", "primary", "worker-node-03", "diabetes", "metformin", "cardiology"),
        Triple("RelationBot#8", BasisType.POLYNOMIAL, ContextTrackType.ENTITY) to setOf("between", "from", "with", "daily", "duration", "against", "after", "within"),
        Triple("LegalClauseBot#9", BasisType.RBF, ContextTrackType.SEMANTIC) to setOf("indemnify", "terminate", "confidentiality", "proprietary", "agreement", "licensor", "licensee"),
        Triple("CodeTokenBot#10", BasisType.FOURIER, ContextTrackType.SYNTACTIC) to setOf("fun", "class", "val", "def", "import", "select", "where", "return", "floatarray"),
        Triple("StyleBot#11", BasisType.LINEAR, ContextTrackType.STYLE) to setOf("clinical", "summary", "report", "clause", "notice", "error", "info", "debug"),
      )

    definitions.forEachIndexed { idx, (triple, kw) ->
      val (name, basis, aspect) = triple
      val w = NBotMath.seededUnitVector("${name}_w", 256)
      val gw = NBotMath.seededUnitVector("${name}_gw", 96)
      val rbf =
        if (basis == BasisType.RBF) {
          mutableListOf(
            NBotMath.seededUnitVector("${name}_c1", 96),
            NBotMath.seededUnitVector("${name}_c2", 96),
          )
        } else {
          mutableListOf()
        }
      bots.add(
        SpecialistBot(
          id = name,
          name = name.substringBefore('#'),
          basis = basis,
          aspect = aspect,
          keywords = kw,
          gateWeights = gw,
          gateBias = if (idx < 5) 0.1f else -0.05f,
          weights = w,
          rbfCenters = rbf,
        )
      )
    }
  }

  @Synchronized
  fun ingest(
    text: String,
    targetDomain: DomainType = domain,
    label: String? = null,
  ): IngestResult {
    val startNs = System.nanoTime()
    domain = targetDomain
    val tokens = tokenizer.tokenizeWithWords(text)
    if (tokens.isEmpty()) {
      return IngestResult(0, 0, 0, 0, 0, 0, computeVitals(), emptyList(), 0f)
    }

    var newBotsCreated = 0
    var botsMerged = 0
    var botsPruned = 0
    var storeAdded = 0
    var edgesAdded = 0
    val traces = mutableListOf<TokenTrace>()
    val sentenceVectors = mutableListOf<FloatArray>()

    val isLearning = mode == DeploymentMode.LEARNING

    tokens.forEachIndexed { pos, (word, subwordIds) ->
      subwordIds.forEach { tokenizer.recordOccurrence(it) }
      val primaryId = subwordIds.first()
      val tokenEmb = combineSubwordEmbeddings(word, subwordIds)
      val posVec = NBotMath.positionalEncoding(pos)
      val x0 = FloatArray(NBotMath.EMBED_DIM) { i -> tokenEmb[i] + 0.35f * posVec[i] }

      // Layer 0b: local embedding refinement with previous token context
      if (isLearning && pos > 0) {
        val prevWord = tokens[pos - 1].first
        val prevVec = embedder.getEmbedding(tokens[pos - 1].second.first(), prevWord)
        embedder.refinePair(primaryId, word, prevVec)
      }

      // Layer 1b: Sparse retrieval & NoveltyBot
      val (retrievedVec, retrievedLabels) = retrievalStore.retrieveTop3(x0)
      val isNotable =
        word.length >= 6 ||
          word.any { it.isDigit() } ||
          word.firstOrNull()?.isUpperCase() == true ||
          bots.any { it.aspect == ContextTrackType.ENTITY && word.lowercase() in it.keywords }

      if (isLearning && retrievalStore.considerStore(word, x0, forceNotable = isNotable)) {
        storeAdded++
      }

      // Layer 2e: FreqBot + retrieved override -> RBF
      val bucket =
        if (retrievedLabels.isNotEmpty() && word.lowercase() in retrievedLabels.map { it.lowercase() }) {
          FrequencyBucket.RARE
        } else {
          tokenizer.freqBucket(primaryId)
        }

      // Layer 2a: Competitive Top-5 Gating
      val gateScoresAll = LinkedHashMap<String, Float>()
      bots.filter { it.status == BotStatus.ACTIVE }.forEach { bot ->
        val aspectVec = context.getTrack(bot.aspect)
        gateScoresAll[bot.id] = bot.computeGate(x0, aspectVec, word)
      }

      val activeBots =
        bots
          .filter { it.status == BotStatus.ACTIVE }
          .map { it to (gateScoresAll[it.id] ?: 0f) }
          .sortedByDescending { it.second }
          .filterIndexed { idx, (_, g) -> idx < NBotMath.MAX_ACTIVE_BOTS && (g > 0.50f || idx < 2) }
          .map { it.first }

      lastGateEntropy = NBotMath.gateEntropy(gateScoresAll.values)

      // Layer 2b/2c/2d: Forward active bots with aspect routing & residual connections
      val outputsByBot = HashMap<String, FloatArray>()
      val trackAccum = HashMap<ContextTrackType, MutableList<FloatArray>>()

      for (bot in activeBots) {
        bot.activationCount++
        bot.lastActivatedToken = totalTokensProcessed + 1
        val aspectTrack = context.getTrack(bot.aspect)
        val retrievedSlice = sliceRetrievedForAspect(retrievedVec, bot.aspect)
        val relCtx = FloatArray(aspectTrack.size + retrievedSlice.size)
        System.arraycopy(aspectTrack, 0, relCtx, 0, aspectTrack.size)
        System.arraycopy(retrievedSlice, 0, relCtx, aspectTrack.size, retrievedSlice.size)

        val predecessors = patternGraph.predecessorsOf(bot.id)
        val residuals = predecessors.mapNotNull { outputsByBot[it] }
        val botOut = bot.forward(x0, relCtx, residuals)
        outputsByBot[bot.id] = botOut
        trackAccum.getOrPut(bot.aspect) { mutableListOf() }.add(botOut)

        // Local per-bot weight refinement during Learning
        if (isLearning) {
          val targetSlice = FloatArray(NBotMath.BOT_OUT_DIM) { idx -> x0[idx % x0.size] }
          val sim = NBotMath.cosineSimilarity(botOut, targetSlice)
          val err = (1f - sim).coerceIn(0f, 2f) * 0.5f
          bot.lossVariance = 0.9f * bot.lossVariance + 0.1f * abs(err - bot.recentLoss)
          bot.recentLoss = 0.88f * bot.recentLoss + 0.12f * err
          for (o in 0 until NBotMath.BOT_OUT_DIM) {
            val grad = (targetSlice[o] - botOut[o]).coerceIn(-1f, 1f)
            for (k in 0 until 8) {
              val wIdx = (o * 37 + k) % bot.weights.size
              val xVal = x0[(o * 7 + k) % x0.size]
              bot.weights[wIdx] = (bot.weights[wIdx] + 0.015f * grad * xVal).coerceIn(-2f, 2f)
            }
          }
          // Gentle gate reinforcement
          bot.gateBias = (bot.gateBias + 0.004f * (0.65f - err)).coerceIn(-1.5f, 1.5f)
        }
      }

      // Layer 2g: Average outputs per track & update EMA registers
      for ((trackType, vecs) in trackAccum) {
        val avg = FloatArray(NBotMath.TRACK_DIM)
        for (v in vecs) {
          for (i in 0 until NBotMath.TRACK_DIM) avg[i] += v[i]
        }
        val inv = 1f / vecs.size.coerceAtLeast(1)
        for (i in avg.indices) avg[i] *= inv
        context.updateTrack(trackType, avg)
      }
      if (isLearning && context.stepCompressionIfNeeded()) {
        lastCompressionTokens = totalTokensProcessed
      }

      // Layer 2b: Co-activation gated Pattern Graph update
      if (isLearning && activeBots.size >= 2) {
        val target32 = FloatArray(NBotMath.BOT_OUT_DIM) { x0[it] }
        edgesAdded += patternGraph.recordCoActivation(activeBots.map { it.id }, outputsByBot, target32)
      }

      // Layer 3a: Fixed-dim zero-padded IntegrationBot (5 x 32 = 160 -> 128)
      val integrated = runIntegrationBot(activeBots.mapNotNull { outputsByBot[it.id] })
      sentenceVectors.add(integrated)

      // Layer 3b: AmbiguityBot variance check
      if (recentIntegrationVectors.size >= 8) recentIntegrationVectors.removeFirst()
      recentIntegrationVectors.addLast(integrated)
      val ambiguity = computeIntegrationVariance()

      totalTokensProcessed++

      if (mode == DeploymentMode.INSPECTION || traces.size < 24) {
        val trace =
          TokenTrace(
            tokenIndex = totalTokensProcessed,
            tokenText = word,
            subwords = tokenizer.subwordSplit(word),
            freqBucket = bucket,
            activeBotIds = activeBots.map { it.id },
            gateScores = activeBots.associate { it.id to (gateScoresAll[it.id] ?: 0f) },
            retrievedKeys = retrievedLabels,
            integrationNorm = NBotMath.l2Norm(integrated),
            ambiguityScore = ambiguity,
          )
        traces.add(trace)
        if (recentTraces.size >= 48) recentTraces.removeFirst()
        recentTraces.addLast(trace)
      }
    }

    // Layer 5: CreatorBot & Lifecycle Manager (only in Learning mode)
    if (isLearning) {
      val (spawned, merged, pruned) = runLifecyclePass(tokens.map { it.first }, sentenceVectors)
      newBotsCreated += spawned
      botsMerged += merged
      botsPruned += pruned

      // Update labeled prototype if label was supplied
      if (!label.isNullOrBlank() && sentenceVectors.isNotEmpty()) {
        trainLabelPrototype(label, averageVectors(sentenceVectors), tokens.map { it.first })
      }
    }

    val vitals = computeVitals()
    recordHistoryPoint(vitals)

    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000f
    return IngestResult(
      tokensProcessed = tokens.size,
      newBotsCreated = newBotsCreated,
      botsMerged = botsMerged,
      botsPruned = botsPruned,
      storeEntriesAdded = storeAdded,
      graphEdgesAdded = edgesAdded,
      vitals = vitals,
      traces = traces,
      processingTimeMs = elapsedMs,
    )
  }

  @Synchronized
  fun classify(text: String, candidateClasses: List<String>): ClassificationResult {
    val startNs = System.nanoTime()
    val classes = candidateClasses.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (classes.isEmpty()) {
      return ClassificationResult("unknown", 0f, emptyMap(), emptyList(), emptyMap(), 0f, emptyList())
    }

    val previousMode = mode
    if (mode == DeploymentMode.LEARNING) {
      // Classify without mutating bot registry
      mode = DeploymentMode.INFERENCE
    }
    val ingestPass = ingest(text, domain, label = null)
    mode = previousMode

    val tokens = tokenizer.tokenizeWithWords(text).map { it.first.lowercase() }
    val semVec = computeSentenceSemanticVector(text)

    val rawScores =
      classes.map { cls ->
        val proto = classPrototypes[cls.lowercase()]
        val protoSim = if (proto != null) NBotMath.cosineSimilarity(semVec, proto) * 3.2f else 0f
        val kwSet = classKeywords[cls.lowercase()].orEmpty()
        val exactMatch = tokens.count { it == cls.lowercase() } * 1.4f
        val kwOverlap = tokens.count { it in kwSet } * 0.65f
        val botBonus =
          ingestPass.traces
            .flatMap { it.activeBotIds }
            .count { botId ->
              val bot = bots.firstOrNull { it.id == botId }
              bot != null && bot.keywords.any { it.contains(cls.lowercase()) || cls.lowercase().contains(it) }
            } * 0.4f
        protoSim + exactMatch + kwOverlap + botBonus
      }

    val probs = NBotMath.softmax(rawScores)
    val scoreMap = LinkedHashMap<String, Float>()
    classes.forEachIndexed { idx, cls -> scoreMap[cls] = probs[idx] }

    val bestIdx = probs.indices.maxByOrNull { probs[it] } ?: 0
    val gateMap = LinkedHashMap<String, Float>()
    val botFreq = HashMap<String, Int>()
    for (t in ingestPass.traces) {
      for ((bId, score) in t.gateScores) {
        gateMap[bId] = max(gateMap[bId] ?: 0f, score)
        botFreq[bId] = (botFreq[bId] ?: 0) + 1
      }
    }
    val responsible = botFreq.entries.sortedByDescending { it.value }.take(4).map { it.key }

    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000f
    return ClassificationResult(
      prediction = classes[bestIdx],
      confidence = probs[bestIdx],
      allScores = scoreMap,
      responsibleBots = responsible,
      gateScores = gateMap,
      processingTimeMs = elapsedMs,
      traces = ingestPass.traces,
    )
  }

  @Synchronized
  fun extract(text: String, schema: List<ExtractionField>): ExtractionResult {
    val startNs = System.nanoTime()
    val prevMode = mode
    if (mode == DeploymentMode.LEARNING) mode = DeploymentMode.INFERENCE
    val pass = ingest(text, domain, label = null)
    mode = prevMode

    val fields = NBotEvaluation.extractFields(text, schema, pass.traces)
    val responsible =
      pass.traces
        .flatMap { it.activeBotIds }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .take(4)
        .map { it.key }

    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000f
    return ExtractionResult(fields, responsible, elapsedMs, pass.traces)
  }

  @Synchronized
  fun generate(
    prompt: String,
    formatTemplate: String,
    maxLength: Int = 140,
    constraintStrengthOverride: Float? = null,
  ): GenerationResult {
    val startNs = System.nanoTime()
    val prevMode = mode
    if (mode == DeploymentMode.LEARNING) mode = DeploymentMode.INFERENCE
    val pass = ingest(prompt, domain, label = null)
    mode = prevMode

    val styleNorm = NBotMath.l2Norm(context.getTrack(ContextTrackType.STYLE))
    val suggested = ((domain.defaultConstraintStrength + styleNorm * 0.05f)).coerceIn(0.15f, 1.0f)
    val applied = (constraintStrengthOverride ?: suggested).coerceIn(0f, 1f)

    val result =
      NBotEvaluation.generateConstrained(
        prompt = prompt,
        formatTemplate = formatTemplate,
        domain = domain,
        maxLength = maxLength,
        constraintStrength = applied,
        suggestedStrength = suggested,
        traces = pass.traces,
        integrationCheckFn = { candidate ->
          // Lightweight IntegrationBot-only self-correction check (Fix 6: ~15% overhead)
          val vec = computeSentenceSemanticVector(candidate)
          NBotMath.l2Norm(vec)
        },
        startNs = startNs,
      )
    return result
  }

  @Synchronized
  fun inspect(): InspectionSnapshot {
    val vitals = computeVitals()
    val alerts = computeHealthAlerts(vitals)
    val botInfos =
      bots.map { bot ->
        val incoming = patternGraph.predecessorsOf(bot.id)
        val rate =
          if (totalTokensProcessed == 0L) 0f
          else (bot.activationCount.toFloat() / totalTokensProcessed.toFloat()).coerceIn(0f, 1f)
        BotInfo(
          id = bot.id,
          name = bot.name,
          basis = bot.basis,
          aspect = bot.aspect,
          paramCount = bot.paramCount(),
          activationRate = rate,
          recentLoss = bot.recentLoss,
          lastActivatedToken = bot.lastActivatedToken,
          status = bot.status,
          depth = bot.depth,
          incomingEdges = incoming,
          specText = bot.toDeclarativeSpec(incoming),
        )
      }
    return InspectionSnapshot(
      mode = mode,
      domain = domain,
      bots = botInfos,
      edges = patternGraph.snapshot(),
      retrievalStore = retrievalStore.snapshot(),
      tracks = context.statusList(),
      vitals = vitals,
      history = vitalsHistory.toList(),
      lastTraces = recentTraces.toList(),
      healthAlerts = alerts,
    )
  }

  @Synchronized
  fun runEvaluationSuite(): List<EvaluationCheckResult> =
    NBotEvaluation.runWeek1To7Checks(this)

  private fun combineSubwordEmbeddings(word: String, ids: List<Int>): FloatArray {
    val sum = FloatArray(NBotMath.EMBED_DIM)
    val parts = tokenizer.subwordSplit(word)
    ids.forEachIndexed { idx, id ->
      val emb = embedder.getEmbedding(id, parts.getOrElse(idx) { word })
      for (i in sum.indices) sum[i] += emb[i]
    }
    return NBotMath.normalizeL2(sum)
  }

  private fun sliceRetrievedForAspect(retrieved: FloatArray, aspect: ContextTrackType): FloatArray {
    val start =
      when (aspect) {
        ContextTrackType.SYNTACTIC -> 0
        ContextTrackType.SEMANTIC -> 64
        ContextTrackType.ENTITY -> 128
        ContextTrackType.STYLE -> return FloatArray(0)
      }
    return retrieved.copyOfRange(start, start + 64)
  }

  private fun runIntegrationBot(activeOutputs: List<FloatArray>): FloatArray {
    // Fixed 5 x 32 = 160 input vector with zero-padding (Miss 1 fix)
    val fixedIn = FloatArray(NBotMath.INTEGRATION_IN_DIM)
    for (slot in 0 until minOf(activeOutputs.size, NBotMath.MAX_ACTIVE_BOTS)) {
      val vec = activeOutputs[slot]
      System.arraycopy(vec, 0, fixedIn, slot * NBotMath.BOT_OUT_DIM, minOf(vec.size, NBotMath.BOT_OUT_DIM))
    }
    val out = FloatArray(NBotMath.INTEGRATION_OUT_DIM)
    for (o in 0 until NBotMath.INTEGRATION_OUT_DIM) {
      var acc = 0f
      val rowOffset = o * NBotMath.INTEGRATION_IN_DIM
      for (i in 0 until NBotMath.INTEGRATION_IN_DIM) {
        acc += integrationWeights[rowOffset + i] * fixedIn[i]
      }
      out[o] = kotlin.math.tanh(acc)
    }
    return NBotMath.normalizeL2(out)
  }

  private fun computeIntegrationVariance(): Float {
    if (recentIntegrationVectors.size < 2) return 0f
    val mean = FloatArray(NBotMath.INTEGRATION_OUT_DIM)
    for (v in recentIntegrationVectors) {
      for (i in mean.indices) mean[i] += v[i]
    }
    val inv = 1f / recentIntegrationVectors.size
    for (i in mean.indices) mean[i] *= inv
    var varSum = 0f
    for (v in recentIntegrationVectors) {
      var d = 0f
      for (i in mean.indices) {
        val diff = v[i] - mean[i]
        d += diff * diff
      }
      varSum += d
    }
    return sqrt(varSum * inv)
  }

  private fun computeSentenceSemanticVector(text: String): FloatArray {
    val tokens = tokenizer.tokenizeWithWords(text)
    if (tokens.isEmpty()) return FloatArray(NBotMath.INTEGRATION_OUT_DIM)
    val acc = FloatArray(NBotMath.INTEGRATION_OUT_DIM)
    tokens.forEachIndexed { pos, (word, ids) ->
      val emb = combineSubwordEmbeddings(word, ids)
      val p = NBotMath.positionalEncoding(pos)
      for (i in 0 until 64) {
        acc[i] += emb[i]
        acc[64 + i] += 0.5f * (emb[i] + p[i])
      }
    }
    return NBotMath.normalizeL2(acc)
  }

  private fun trainLabelPrototype(label: String, vec: FloatArray, tokens: List<String>) {
    val key = label.lowercase()
    val count = classCounts[key] ?: 0
    val existing = classPrototypes[key]
    if (existing == null) {
      classPrototypes[key] = vec.copyOf()
    } else {
      val updated = FloatArray(vec.size) { i -> (existing[i] * count + vec[i]) / (count + 1) }
      classPrototypes[key] = NBotMath.normalizeL2(updated)
    }
    classCounts[key] = count + 1
    val kwSet = classKeywords.getOrPut(key) { mutableSetOf() }
    tokens.map { it.lowercase() }.filter { it.length >= 3 }.forEach { kwSet.add(it) }
  }

  private fun averageVectors(list: List<FloatArray>): FloatArray {
    if (list.isEmpty()) return FloatArray(NBotMath.INTEGRATION_OUT_DIM)
    val acc = FloatArray(list.first().size)
    for (v in list) {
      for (i in acc.indices) acc[i] += v[i]
    }
    return NBotMath.normalizeL2(acc)
  }

  private fun runLifecyclePass(words: List<String>, sentenceVecs: List<FloatArray>): Triple<Int, Int, Int> {
    var spawned = 0
    var merged = 0
    var pruned = 0

    // 1. CreatorBot: spawn specialist when unfamiliar high-entropy tokens appear & cap not exceeded
    val unknownKeywords =
      words
        .map { it.lowercase() }
        .filter { w -> w.length >= 5 && bots.none { b -> w in b.keywords } }
        .distinct()
    val avgLoss = bots.map { it.recentLoss }.average().toFloat()
    if (unknownKeywords.size >= 3 && avgLoss > 0.25f && bots.size < 22) {
      val domainPrefix =
        when (domain) {
          DomainType.LOGS -> "LogSpecBot"
          DomainType.MEDICAL -> "ClinSpecBot"
          DomainType.LEGAL -> "ClauseSpecBot"
          DomainType.CODE -> "SyntaxSpecBot"
          DomainType.GENERAL -> "RegimeBot"
        }
      val newBasis =
        when {
          unknownKeywords.size > 6 -> BasisType.RBF
          domain == DomainType.CODE || domain == DomainType.LOGS -> BasisType.FOURIER
          else -> BasisType.POLYNOMIAL
        }
      val newAspect =
        if (unknownKeywords.any { it.any(Char::isDigit) }) ContextTrackType.ENTITY
        else ContextTrackType.SEMANTIC
      val newId = "$domainPrefix#${nextBotSerial++}"
      val rbfCenters =
        if (newBasis == BasisType.RBF && sentenceVecs.isNotEmpty()) {
          mutableListOf(sentenceVecs.first().copyOf(96))
        } else {
          mutableListOf()
        }
      bots.add(
        SpecialistBot(
          id = newId,
          name = domainPrefix,
          basis = newBasis,
          aspect = newAspect,
          keywords = unknownKeywords.take(5).toSet(),
          gateWeights = NBotMath.seededUnitVector("${newId}_gw", 96),
          gateBias = 0.05f,
          weights = NBotMath.seededUnitVector("${newId}_w", 256),
          rbfCenters = rbfCenters,
        )
      )
      spawned++
    }

    // 2. Recursive Specialization (depth <= 2): split high-variance bot if capacity allows
    val highVarBot = bots.firstOrNull { it.lossVariance > 0.14f && it.depth < 2 && bots.size < 22 }
    if (highVarBot != null && totalTokensProcessed > 40) {
      val childId = "${highVarBot.name}Sub#${nextBotSerial++}"
      bots.add(
        SpecialistBot(
          id = childId,
          name = "${highVarBot.name}Sub",
          basis = highVarBot.basis,
          aspect = highVarBot.aspect,
          keywords = highVarBot.keywords,
          gateWeights = highVarBot.gateWeights.copyOf(),
          gateBias = highVarBot.gateBias - 0.05f,
          weights = highVarBot.weights.copyOf(),
          rbfCenters = highVarBot.rbfCenters.toMutableList(),
          depth = highVarBot.depth + 1,
          parentId = highVarBot.id,
        )
      )
      highVarBot.lossVariance *= 0.5f
      spawned++
    }

    // 3. Pairwise Correlation Merge (> 0.95)
    if (bots.size > 8 && totalTokensProcessed >= 30) {
      var toRemove: SpecialistBot? = null
      var survivor: SpecialistBot? = null
      outer@ for (i in bots.indices) {
        for (j in i + 1 until bots.size) {
          val a = bots[i]
          val b = bots[j]
          if (a.aspect == b.aspect && a.activationCount > 2 && b.activationCount > 2) {
            val corr = NBotMath.pearsonCorrelation(a.lastOutput, b.lastOutput)
            if (corr > 0.95f) {
              survivor = a
              toRemove = b
              break@outer
            }
          }
        }
      }
      if (survivor != null && toRemove != null) {
        for (k in survivor.weights.indices) {
          survivor.weights[k] = 0.5f * (survivor.weights[k] + toRemove.weights[k])
        }
        patternGraph.handleBotMerged(toRemove.id, survivor.id)
        bots.remove(toRemove)
        merged++
      }
    }

    // 4. Dormancy Pruning (keep at least 6 core specialists)
    if (totalTokensProcessed > 150 && bots.size > 11) {
      val dormant =
        bots.firstOrNull {
          it.activationCount.toFloat() / totalTokensProcessed.toFloat() < 0.001f &&
            it.recentLoss > 0.4f
        }
      if (dormant != null) {
        patternGraph.handleBotPruned(dormant.id)
        bots.remove(dormant)
        pruned++
      }
    }

    return Triple(spawned, merged, pruned)
  }

  private fun computeVitals(): SystemVitals {
    val activeCount = bots.count { it.status == BotStatus.ACTIVE }
    val embedKb = (tokenizer.vocabSize().coerceAtLeast(64) * 64 * 4) / 1024
    val botKb = (bots.sumOf { it.paramCount() } * 4) / 1024
    val memKb = max(16, embedKb + botKb + 26 + 2)
    return SystemVitals(
      embedMeanCosine = embedder.meanPairwiseCosine(),
      gateEntropy = lastGateEntropy,
      retrievalHitRate = retrievalStore.hitRate(),
      trackInterCosine = context.interTrackMeanCosine(),
      activeBotCount = activeCount,
      totalBotCount = bots.size,
      edgeCount = patternGraph.snapshot().size,
      isDag = patternGraph.isDag(),
      tokensProcessed = totalTokensProcessed,
      memoryKbEstimate = memKb,
    )
  }

  private fun computeHealthAlerts(vitals: SystemVitals): List<String> {
    val alerts = mutableListOf<String>()
    if (vitals.tokensProcessed > 20 && vitals.gateEntropy < 0.6f) {
      alerts.add("Gate Collapse warning: low gating entropy (${"%.2f".format(vitals.gateEntropy)}).")
    }
    if (vitals.tokensProcessed > 20 && vitals.trackInterCosine > 0.85f) {
      alerts.add("Context Saturation warning: inter-track cosine high (${"%.2f".format(vitals.trackInterCosine)}).")
    }
    if (!vitals.isDag) {
      alerts.add("Pattern Graph cycle detected.")
    }
    if (vitals.totalBotCount > 20) {
      alerts.add("Bot count elevated (${vitals.totalBotCount}); lifecycle pruning active.")
    }
    return alerts
  }

  private fun recordHistoryPoint(vitals: SystemVitals) {
    if (vitalsHistory.size >= 40) vitalsHistory.removeAt(0)
    vitalsHistory.add(
      VitalsHistoryPoint(
        step = vitals.tokensProcessed,
        embedMeanCosine = vitals.embedMeanCosine,
        gateEntropy = vitals.gateEntropy,
        retrievalHitRate = vitals.retrievalHitRate,
        trackInterCosine = vitals.trackInterCosine,
        activeBotCount = vitals.activeBotCount,
      )
    )
  }
}
