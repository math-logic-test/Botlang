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

import kotlin.math.max

/**
 * Layer 0a & FreqBot: Subword tokenization (max 8,192 vocab) + 4-class frequency routing.
 */
class TokenizerBot(private val maxVocab: Int = 8192) {
  private val vocab = LinkedHashMap<String, Int>()
  private val idToToken = mutableListOf<String>()
  private val frequencies = HashMap<Int, Int>()
  private var totalTokens = 0L

  private val suffixes = listOf("ing", "tion", "ment", "ness", "able", "ers", "ed", "ly", "er", "mg")

  fun subwordSplit(rawToken: String): List<String> {
    val clean = rawToken.trim()
    if (clean.length <= 4) return listOf(clean)
    val lower = clean.lowercase()
    for (suf in suffixes) {
      if (lower.endsWith(suf) && clean.length > suf.length + 2) {
        val stem = clean.substring(0, clean.length - suf.length)
        val tail = clean.substring(clean.length - suf.length)
        return listOf(stem, "##$tail")
      }
    }
    return listOf(clean)
  }

  fun tokenizeWithWords(text: String): List<Pair<String, List<Int>>> {
    val wordRegex = Regex("[A-Za-z0-9_./:-]+|[^\\sA-Za-z0-9_]")
    val matches = wordRegex.findAll(text).map { it.value }.toList()
    return matches.map { word ->
      val subs = subwordSplit(word)
      val ids = subs.map { getOrCreateId(it) }
      word to ids
    }
  }

  fun getOrCreateId(subword: String): Int {
    val key = subword.lowercase()
    val existing = vocab[key]
    if (existing != null) return existing
    if (vocab.size >= maxVocab) {
      return Math.floorMod(key.hashCode(), maxVocab)
    }
    val id = idToToken.size
    vocab[key] = id
    idToToken.add(key)
    return id
  }

  fun recordOccurrence(id: Int) {
    frequencies[id] = (frequencies[id] ?: 0) + 1
    totalTokens++
  }

  fun tokenText(id: Int): String = idToToken.getOrNull(id) ?: "#$id"

  fun freqBucket(id: Int): FrequencyBucket {
    val count = frequencies[id] ?: 1
    val ratio = if (totalTokens == 0L) 0f else count.toFloat() / totalTokens.toFloat()
    return when {
      count >= 12 || ratio > 0.03f -> FrequencyBucket.HIGH
      count >= 4 || ratio > 0.008f -> FrequencyBucket.MID
      count >= 2 -> FrequencyBucket.LOW
      else -> FrequencyBucket.RARE
    }
  }

  fun vocabSize(): Int = vocab.size
}

/**
 * Layer 0b: 64-dim subword embedding table with local co-occurrence refinement.
 */
class EmbeddingBot {
  private val embeddings = HashMap<Int, FloatArray>()
  private val wordSeedMap = HashMap<Int, String>()

  fun getEmbedding(id: Int, tokenLabel: String): FloatArray {
    return embeddings.getOrPut(id) {
      wordSeedMap[id] = tokenLabel.lowercase()
      NBotMath.seededUnitVector(tokenLabel.lowercase(), NBotMath.EMBED_DIM)
    }
  }

  /**
   * Local Adam-lite / Hebbian co-occurrence refinement (no global backprop).
   */
  fun refinePair(targetId: Int, targetLabel: String, contextVec: FloatArray, lr: Float = 0.03f) {
    val emb = getEmbedding(targetId, targetLabel)
    for (i in emb.indices) {
      emb[i] = emb[i] + lr * (contextVec[i] - emb[i]) * 0.25f
    }
    val normalized = NBotMath.normalizeL2(emb)
    for (i in emb.indices) emb[i] = normalized[i]
  }

  fun meanPairwiseCosine(sampleLimit: Int = 24): Float {
    val keys = embeddings.keys.take(sampleLimit)
    if (keys.size < 2) return 0f
    var sum = 0f
    var pairs = 0
    for (i in keys.indices) {
      val vi = embeddings[keys[i]] ?: continue
      for (j in i + 1 until keys.size) {
        val vj = embeddings[keys[j]] ?: continue
        sum += kotlin.math.abs(NBotMath.cosineSimilarity(vi, vj))
        pairs++
      }
    }
    return if (pairs == 0) 0f else sum / pairs
  }

  fun allEmbeddings(): Map<Int, FloatArray> = embeddings

  fun reset() {
    embeddings.clear()
    wordSeedMap.clear()
  }
}

/**
 * Layer 1a & 1c: 4 Multi-Aspect EMA Registers (R^32 each) with L2 saturation guard & 50-token compression.
 */
class MultiAspectContext {
  private val tracks =
    ContextTrackType.entries.associateWith { FloatArray(NBotMath.TRACK_DIM) }

  private var tokensSinceCompression = 0

  fun updateTrack(type: ContextTrackType, signal: FloatArray) {
    val reg = tracks.getValue(type)
    val alpha = type.alpha
    for (i in 0 until NBotMath.TRACK_DIM) {
      reg[i] = alpha * reg[i] + (1f - alpha) * signal[i % signal.size]
    }
    // L2 saturation guard (Failure Mode 3 recovery)
    val norm = NBotMath.l2Norm(reg)
    if (norm > 4.0f) {
      val scale = 4.0f / norm
      for (i in reg.indices) reg[i] *= scale
    }
  }

  fun stepCompressionIfNeeded(): Boolean {
    tokensSinceCompression++
    if (tokensSinceCompression < 50) return false
    tokensSinceCompression = 0
    // Lightweight decorrelating compression across tracks to remove accumulated drift
    val types = ContextTrackType.entries
    for (i in types.indices) {
      val cur = tracks.getValue(types[i])
      val prev = tracks.getValue(types[(i + types.size - 1) % types.size])
      val sim = NBotMath.cosineSimilarity(cur, prev)
      if (sim > 0.7f) {
        for (d in cur.indices) {
          cur[d] = (cur[d] - 0.15f * sim * prev[d]) * 0.92f
        }
      } else {
        for (d in cur.indices) cur[d] *= 0.96f
      }
    }
    return true
  }

  fun getTrack(type: ContextTrackType): FloatArray = tracks.getValue(type)

  fun interTrackMeanCosine(): Float {
    val list = ContextTrackType.entries.map { tracks.getValue(it) }
    var sum = 0f
    var count = 0
    for (i in list.indices) {
      for (j in i + 1 until list.size) {
        sum += kotlin.math.abs(NBotMath.cosineSimilarity(list[i], list[j]))
        count++
      }
    }
    return if (count == 0) 0f else sum / count
  }

  fun statusList(): List<ContextTrackStatus> =
    ContextTrackType.entries.map { type ->
      val vec = tracks.getValue(type)
      val norm = NBotMath.l2Norm(vec)
      val sat =
        when {
          norm < 0.05f -> "idle"
          norm > 3.2f -> "elevated"
          else -> "healthy"
        }
      ContextTrackStatus(
        type = type,
        alpha = type.alpha,
        norm = norm,
        saturationLabel = sat,
        previewValues = vec.take(6),
      )
    }

  fun reset() {
    tracks.values.forEach { it.fill(0f) }
    tokensSinceCompression = 0
  }
}

/**
 * Layer 1b: Sparse Retrieval Store (K=64) with NoveltyBot gating & Importance-Weighted Eviction.
 */
class SparseRetrievalStore(private val capacity: Int = 64) {
  internal data class Entry(
    val id: String,
    val tokenLabel: String,
    val key: FloatArray,
    val value: FloatArray,
    var age: Int,
    var retrievalCount: Int,
    val creationScore: Float,
  )

  private val entries = mutableListOf<Entry>()
  private var nextId = 1
  private var totalQueries = 0
  private var totalHits = 0

  fun projectKey(vec64: FloatArray): FloatArray {
    val key = FloatArray(NBotMath.TRACK_DIM)
    for (i in 0 until NBotMath.TRACK_DIM) {
      key[i] = 0.7f * vec64[i] + 0.3f * vec64[i + NBotMath.TRACK_DIM]
    }
    return NBotMath.normalizeL2(key)
  }

  fun considerStore(
    tokenLabel: String,
    vec64: FloatArray,
    forceNotable: Boolean = false,
    noveltyThreshold: Float = 0.70f,
  ): Boolean {
    val key = projectKey(vec64)
    val maxSim =
      if (entries.isEmpty()) 0f
      else entries.maxOf { NBotMath.cosineSimilarity(key, it.key) }
    val novelty = (1f - maxSim).coerceIn(0f, 1f)

    // Age existing entries
    for (e in entries) e.age++

    val existingSame = entries.firstOrNull { it.tokenLabel.equals(tokenLabel, ignoreCase = true) }
    if (existingSame != null) {
      existingSame.age = 0
      existingSame.retrievalCount++
      return false
    }

    if (!forceNotable && novelty < noveltyThreshold && entries.size >= 8) {
      return false
    }

    if (entries.size >= capacity) {
      val victim =
        entries.minByOrNull {
          NBotMath.computeImportance(it.age, it.retrievalCount, it.creationScore)
        }
      if (victim != null) entries.remove(victim)
    }

    entries.add(
      Entry(
        id = "mem_${nextId++}",
        tokenLabel = tokenLabel,
        key = key,
        value = vec64.copyOf(),
        age = 0,
        retrievalCount = if (forceNotable) 1 else 0,
        creationScore = max(novelty, if (forceNotable) 0.85f else 0.5f),
      )
    )
    return true
  }

  fun retrieveTop3(queryVec64: FloatArray, minSimilarity: Float = 0.20f): Pair<FloatArray, List<String>> {
    totalQueries++
    val out = FloatArray(NBotMath.EMBED_DIM * 3)
    if (entries.isEmpty()) return out to emptyList()
    val qKey = projectKey(queryVec64)
    val scored =
      entries
        .map { it to NBotMath.dot(qKey, it.key) }
        .filter { it.second >= minSimilarity }
        .sortedByDescending { it.second }
        .take(3)

    if (scored.isNotEmpty()) totalHits++

    val labels = mutableListOf<String>()
    scored.forEachIndexed { idx, (entry, _) ->
      entry.retrievalCount++
      entry.age = 0
      labels.add(entry.tokenLabel)
      System.arraycopy(entry.value, 0, out, idx * NBotMath.EMBED_DIM, NBotMath.EMBED_DIM)
    }
    return out to labels
  }

  fun hitRate(): Float = if (totalQueries == 0) 0f else totalHits.toFloat() / totalQueries.toFloat()

  fun size(): Int = entries.size

  fun snapshot(): List<RetrievalEntryInfo> =
    entries
      .map {
        RetrievalEntryInfo(
          id = it.id,
          tokenLabel = it.tokenLabel,
          keySnippet = it.key.take(4).joinToString(", ") { v -> "%.2f".format(v) },
          age = it.age,
          retrievalCount = it.retrievalCount,
          creationScore = it.creationScore,
          importanceScore = NBotMath.computeImportance(it.age, it.retrievalCount, it.creationScore),
        )
      }
      .sortedBy { it.importanceScore } // Lowest importance at top (next to be evicted)

  fun reset() {
    entries.clear()
    nextId = 1
    totalQueries = 0
    totalHits = 0
  }
}

/**
 * Layer 2b: Co-Activation Gated Pattern Graph with strict DAG enforcement & lifecycle handlers.
 */
class PatternGraph {
  private data class MutableEdge(
    val fromId: String,
    var toId: String,
    var weight: Float,
    var velocity: Float = 0f,
    var coActivationCount: Int = 0,
  )

  private val edges = mutableListOf<MutableEdge>()
  private val coActivations = HashMap<Pair<String, String>, Int>()

  fun recordCoActivation(
    activeOrderedIds: List<String>,
    outputs: Map<String, FloatArray>,
    targetSignal: FloatArray,
    lr: Float = 0.05f,
    momentum: Float = 0.9f,
  ): Int {
    if (activeOrderedIds.size < 2) return 0
    var created = 0
    for (i in 0 until activeOrderedIds.size - 1) {
      val a = activeOrderedIds[i]
      val b = activeOrderedIds[i + 1]
      if (a == b) continue
      val key = a to b
      val count = (coActivations[key] ?: 0) + 1
      coActivations[key] = count

      if (count >= 3) {
        val existing = edges.firstOrNull { it.fromId == a && it.toId == b }
        val outA = outputs[a] ?: FloatArray(NBotMath.BOT_OUT_DIM)
        val outB = outputs[b] ?: FloatArray(NBotMath.BOT_OUT_DIM)
        val deltaQuality =
          NBotMath.cosineSimilarity(outA, targetSignal) * 0.5f +
            NBotMath.cosineSimilarity(outB, outA) * 0.5f

        if (existing != null) {
          existing.coActivationCount = count
          existing.velocity = momentum * existing.velocity + (1f - momentum) * deltaQuality
          existing.weight = (existing.weight + lr * existing.velocity).coerceIn(0.01f, 1.0f)
        } else if (!wouldCreateCycle(a, b)) {
          edges.add(
            MutableEdge(
              fromId = a,
              toId = b,
              weight = (0.12f + max(0f, deltaQuality) * 0.15f).coerceIn(0.05f, 0.8f),
              coActivationCount = count,
            )
          )
          created++
        }
      }
    }
    return created
  }

  fun predecessorsOf(botId: String): List<String> =
    edges.filter { it.toId == botId && it.weight > 0.05f }.map { it.fromId }

  fun isDag(): Boolean {
    val adj = edges.groupBy { it.fromId }.mapValues { entry -> entry.value.map { it.toId } }
    val state = HashMap<String, Int>() // 0=unvisited, 1=visiting, 2=done
    fun dfs(node: String): Boolean {
      when (state[node]) {
        1 -> return false
        2 -> return true
      }
      state[node] = 1
      for (next in adj[node].orEmpty()) {
        if (!dfs(next)) return false
      }
      state[node] = 2
      return true
    }
    return adj.keys.all { dfs(it) }
  }

  private fun wouldCreateCycle(from: String, to: String): Boolean {
    if (from == to) return true
    // Check if `from` is already reachable from `to`
    val adj = edges.groupBy { it.fromId }.mapValues { it.value.map { e -> e.toId } }
    val visited = HashSet<String>()
    val stack = ArrayDeque<String>()
    stack.add(to)
    while (stack.isNotEmpty()) {
      val cur = stack.removeFirst()
      if (cur == from) return true
      if (visited.add(cur)) {
        adj[cur].orEmpty().forEach { stack.add(it) }
      }
    }
    return false
  }

  fun handleBotMerged(removedId: String, survivingId: String) {
    val iterator = edges.iterator()
    val toAdd = mutableListOf<MutableEdge>()
    while (iterator.hasNext()) {
      val e = iterator.next()
      if (e.fromId == removedId && e.toId == survivingId || e.fromId == survivingId && e.toId == removedId) {
        iterator.remove()
      } else if (e.fromId == removedId) {
        iterator.remove()
        if (edges.none { it.fromId == survivingId && it.toId == e.toId } && !wouldCreateCycle(survivingId, e.toId)) {
          toAdd.add(e.copy(fromId = survivingId))
        }
      } else if (e.toId == removedId) {
        iterator.remove()
        if (edges.none { it.fromId == e.fromId && it.toId == survivingId } && !wouldCreateCycle(e.fromId, survivingId)) {
          toAdd.add(e.copy(toId = survivingId))
        }
      }
    }
    edges.addAll(toAdd)
  }

  fun handleBotPruned(removedId: String) {
    edges.removeAll { it.fromId == removedId || it.toId == removedId }
  }

  fun snapshot(): List<GraphEdgeInfo> =
    edges.map { GraphEdgeInfo(it.fromId, it.toId, it.weight, it.coActivationCount) }
      .sortedByDescending { it.weight }

  fun reset() {
    edges.clear()
    coActivations.clear()
  }
}
