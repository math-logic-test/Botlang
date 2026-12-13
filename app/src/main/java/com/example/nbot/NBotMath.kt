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

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object NBotMath {
  const val EMBED_DIM = 64
  const val TRACK_DIM = 32
  const val BOT_OUT_DIM = 32
  const val MAX_ACTIVE_BOTS = 5
  const val INTEGRATION_IN_DIM = MAX_ACTIVE_BOTS * BOT_OUT_DIM // Fixed 160-dim zero-padded
  const val INTEGRATION_OUT_DIM = 128

  fun dot(a: FloatArray, b: FloatArray): Float {
    val n = minOf(a.size, b.size)
    var sum = 0f
    for (i in 0 until n) {
      sum += a[i] * b[i]
    }
    return sum
  }

  fun l2Norm(v: FloatArray): Float {
    var sum = 0f
    for (x in v) sum += x * x
    return sqrt(sum)
  }

  fun normalizeL2(v: FloatArray): FloatArray {
    val norm = l2Norm(v)
    if (norm < 1e-8f) return v.copyOf()
    val out = FloatArray(v.size)
    for (i in v.indices) out[i] = v[i] / norm
    return out
  }

  fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
    val na = l2Norm(a)
    val nb = l2Norm(b)
    if (na < 1e-8f || nb < 1e-8f) return 0f
    return (dot(a, b) / (na * nb)).coerceIn(-1f, 1f)
  }

  fun sigmoid(x: Float): Float {
    val clamped = x.coerceIn(-20f, 20f)
    return 1f / (1f + exp(-clamped))
  }

  fun softmax(logits: List<Float>): List<Float> {
    if (logits.isEmpty()) return emptyList()
    val maxVal = logits.maxOrNull() ?: 0f
    val exps = logits.map { exp((it - maxVal).coerceIn(-30f, 30f)) }
    val sum = exps.sum().coerceAtLeast(1e-8f)
    return exps.map { it / sum }
  }

  fun pearsonCorrelation(a: FloatArray, b: FloatArray): Float {
    val n = minOf(a.size, b.size)
    if (n == 0) return 0f
    var meanA = 0f
    var meanB = 0f
    for (i in 0 until n) {
      meanA += a[i]
      meanB += b[i]
    }
    meanA /= n
    meanB /= n
    var num = 0f
    var denA = 0f
    var denB = 0f
    for (i in 0 until n) {
      val da = a[i] - meanA
      val db = b[i] - meanB
      num += da * db
      denA += da * da
      denB += db * db
    }
    val den = sqrt(denA * denB)
    return if (den < 1e-8f) 0f else (num / den).coerceIn(-1f, 1f)
  }

  /**
   * Sinusoidal Fourier positional encoding over sequence position (Layer 0c).
   */
  fun positionalEncoding(position: Int, dim: Int = EMBED_DIM): FloatArray {
    val out = FloatArray(dim)
    for (i in 0 until dim) {
      val pairIdx = i / 2
      val angleRate = 1.0 / 10000.0.pow((2.0 * pairIdx) / dim)
      val angle = position * angleRate
      out[i] = (if (i % 2 == 0) sin(angle) else cos(angle)).toFloat()
    }
    return out
  }

  /**
   * Deterministic seeded hash vector in R^dim for initial subword embeddings before co-occurrence SVD/refinement.
   */
  fun seededUnitVector(seedKey: String, dim: Int = EMBED_DIM): FloatArray {
    var h = seedKey.hashCode().toLong() * 6364136223846793005L + 1442695040888963407L
    val out = FloatArray(dim)
    for (i in 0 until dim) {
      h = h * 6364136223846793005L + 1442695040888963407L
      val u = ((h ushr 33).toInt() and 0xFFFF) / 65535f
      out[i] = (u * 2f - 1f) * 0.25f
    }
    return normalizeL2(out)
  }

  /**
   * Basis feature transform into fixed 32-dim output signature (Layer 2e & 2f).
   */
  fun basisTransform(
    input: FloatArray,
    basis: BasisType,
    weights: FloatArray,
    rbfCenters: List<FloatArray>,
  ): FloatArray {
    val out = FloatArray(BOT_OUT_DIM)
    val inLen = input.size.coerceAtLeast(1)
    when (basis) {
      BasisType.LINEAR -> {
        for (o in 0 until BOT_OUT_DIM) {
          var acc = 0f
          val stride = (o * 37) % weights.size
          for (i in 0 until minOf(inLen, 64)) {
            acc += input[i] * weights[(stride + i) % weights.size]
          }
          out[o] = kotlin.math.tanh(acc * 2.0f)
        }
      }
      BasisType.POLYNOMIAL -> {
        for (o in 0 until BOT_OUT_DIM) {
          var acc = 0f
          val stride = (o * 41) % weights.size
          for (i in 0 until minOf(inLen, 48)) {
            val x = input[i] * 2.5f
            val w1 = weights[(stride + i) % weights.size]
            val w2 = weights[(stride + i * 3 + 17) % weights.size]
            acc += w1 * x + 0.45f * w2 * (x * x)
          }
          out[o] = kotlin.math.tanh(acc)
        }
      }
      BasisType.FOURIER -> {
        for (o in 0 until BOT_OUT_DIM) {
          val k = ((o % 4) + 1).toFloat()
          var proj = 0f
          val stride = (o * 43) % weights.size
          for (i in 0 until minOf(inLen, 64)) {
            proj += input[i] * weights[(stride + i) % weights.size]
          }
          val phase = k * proj * 4.5f
          out[o] = if (o % 2 == 0) sin(phase) else sin(phase + 1.0471976f)
        }
      }
      BasisType.RBF -> {
        val tauSq = 0.35f
        for (o in 0 until BOT_OUT_DIM) {
          val stride = (o * 47) % weights.size
          var proj = 0f
          for (i in 0 until minOf(inLen, 64)) {
            proj += input[i] * weights[(stride + i) % weights.size]
          }
          val center = rbfCenters.getOrNull(o % rbfCenters.size.coerceAtLeast(1))
          val rbfScale =
            if (center != null) {
              var distSq = 0f
              val n = minOf(input.size, center.size, 64)
              for (i in 0 until n) {
                val shift = center[(i + o * 5) % center.size]
                val d = input[i] - shift
                distSq += d * d
              }
              exp(-distSq / (2f * tauSq))
            } else {
              1f
            }
          out[o] = (0.3f + 0.7f * rbfScale) * kotlin.math.tanh(proj * 2.2f)
        }
      }
    }
    return normalizeL2(out)
  }

  /**
   * Importance-weighted eviction score (Friend Verification Point 1).
   */
  fun computeImportance(
    age: Int,
    retrievalCount: Int,
    creationScore: Float,
    w1: Float = 0.4f,
    w2: Float = 0.4f,
    w3: Float = 0.2f,
  ): Float {
    val recency = 1f / (1f + max(0, age))
    val usefulness = ln(1f + max(0, retrievalCount).toFloat())
    return w1 * recency + w2 * usefulness + w3 * creationScore.coerceIn(0f, 1f)
  }

  /**
   * Shannon entropy of gate activation probabilities.
   */
  fun gateEntropy(probabilities: Collection<Float>): Float {
    if (probabilities.isEmpty()) return 0f
    val sum = probabilities.sum().coerceAtLeast(1e-8f)
    var h = 0f
    for (p in probabilities) {
      val normP = (p / sum).coerceIn(1e-7f, 1f)
      h -= normP * ln(normP)
    }
    return h
  }
}
