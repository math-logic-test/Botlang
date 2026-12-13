/*
 * Nitro Lap — 3D Sprint Racing Game
 * Copyright (C) 2026 Tamal Mitra
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.example.racing

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Closed Catmull-Rom 3D sprint circuit (~1,180m perimeter, tuned for a thrilling ~20s single lap).
 */
class RaceTrack {
  companion object {
    const val ROAD_HALF_WIDTH = 7.6f
    const val CURB_WIDTH = 1.15f
    const val WALL_HALF_WIDTH = 10.6f
    const val TARGET_LAP_SECONDS = 20.0f
  }

  val samples: List<TrackSample>
  val totalLength: Float
  val nitroPads: List<NitroPad>
  val props: List<SceneryProp>
  val minimapPath: List<MinimapPoint>

  private val minX: Float
  private val maxX: Float
  private val minZ: Float
  private val maxZ: Float

  init {
    // Control points forming an exciting fast sprint circuit (~1180m) with sweeping curves, chicane & elevation
    val rawWaypoints =
      listOf(
        floatArrayOf(0f, 0.0f, 0f),        // Start/Finish straight
        floatArrayOf(0f, 0.4f, 115f),     // Main straight acceleration zone
        floatArrayOf(28f, 1.8f, 225f),    // Sweeping Turn 1 entry
        floatArrayOf(115f, 3.2f, 285f),   // Turn 1 crest apex
        floatArrayOf(205f, 2.5f, 250f),   // Fast right sweep exit
        floatArrayOf(250f, 1.2f, 160f),   // Downhill braking into chicane
        floatArrayOf(205f, 0.6f, 80f),    // Chicane left
        floatArrayOf(275f, 1.0f, -15f),   // Chicane right
        floatArrayOf(260f, 2.2f, -125f),  // Back hairpin entry
        floatArrayOf(165f, 2.8f, -185f),  // Wide banked hairpin apex
        floatArrayOf(55f, 1.6f, -165f),   // Final straight approach
        floatArrayOf(4f, 0.4f, -95f),     // Final corner into pit straight
      )

    // Evaluate dense spline first, then measure exact perimeter & scale cleanly to ~1180m
    val denseRaw = buildCatmullRomPoints(rawWaypoints, segmentsPerSpan = 30)
    var rawLen = 0f
    for (i in denseRaw.indices) {
      val a = denseRaw[i]
      val b = denseRaw[(i + 1) % denseRaw.size]
      rawLen += dist3(a, b)
    }
    val desiredPerimeter = 1180f
    val scale = desiredPerimeter / rawLen.coerceAtLeast(1f)
    val scaledPts = denseRaw.map { floatArrayOf(it[0] * scale, it[1], it[2] * scale) }

    val count = scaledPts.size
    val cumDist = FloatArray(count)
    var acc = 0f
    for (i in 0 until count) {
      cumDist[i] = acc
      val a = scaledPts[i]
      val b = scaledPts[(i + 1) % count]
      acc += dist3(a, b)
    }
    totalLength = acc

    val built = ArrayList<TrackSample>(count)
    for (i in 0 until count) {
      val prev = scaledPts[(i - 1 + count) % count]
      val cur = scaledPts[i]
      val next = scaledPts[(i + 1) % count]

      var tx = next[0] - prev[0]
      var ty = next[1] - prev[1]
      var tz = next[2] - prev[2]
      val tLen = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-5f)
      tx /= tLen
      ty /= tLen
      tz /= tLen

      // Curvature estimate for subtle banking camber on fast corners
      val prevNext = scaledPts[(i + 2) % count]
      val t2x = prevNext[0] - cur[0]
      val t2z = prevNext[2] - cur[2]
      val crossY = tx * t2z - tz * t2x
      val bank = (crossY * 0.015f).coerceIn(-0.11f, 0.11f)

      // Right vector = normalize(cross(tangent, up))
      var rx = -tz
      var ry = sin(bank)
      var rz = tx
      val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-5f)
      rx /= rLen
      ry /= rLen
      rz /= rLen

      // Surface normal = normalize(cross(right, tangent)) — wait: cross(right, tangent) = up when tangent=(0,0,1), right=(-1,0,0) -> (0,1,0)
      var nx = ry * tz - rz * ty
      var ny = rz * tx - rx * tz
      var nz = rx * ty - ry * tx
      if (ny < 0f) {
        nx = -nx
        ny = -ny
        nz = -nz
      }
      val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
      nx /= nLen
      ny /= nLen
      nz /= nLen

      val yaw = atan2(tx, tz)
      built.add(
        TrackSample(
          index = i,
          x = cur[0],
          y = cur[1],
          z = cur[2],
          tx = tx,
          ty = ty,
          tz = tz,
          rx = rx,
          ry = ry,
          rz = rz,
          nx = nx,
          ny = ny,
          nz = nz,
          bankAngleRad = bank,
          sDist = cumDist[i],
          yawRad = yaw,
        )
      )
    }
    samples = built

    // Compute minimap bounding box
    var loX = Float.MAX_VALUE
    var hiX = -Float.MAX_VALUE
    var loZ = Float.MAX_VALUE
    var hiZ = -Float.MAX_VALUE
    for (s in samples) {
      loX = min(loX, s.x)
      hiX = max(hiX, s.x)
      loZ = min(loZ, s.z)
      hiZ = max(hiZ, s.z)
    }
    val pad = 16f
    minX = loX - pad
    maxX = hiX + pad
    minZ = loZ - pad
    maxZ = hiZ + pad

    minimapPath =
      samples
        .filterIndexed { idx, _ -> idx % 4 == 0 }
        .map { toMinimapPoint(it.x, it.z) }

    // Strategic Nitro Boost Pads on fast straights / corner exits
    val padDistances = listOf(0.08f, 0.34f, 0.62f, 0.87f).map { it * totalLength }
    nitroPads =
      padDistances.map { s ->
        val smp = sampleAtDistance(s)
        NitroPad(s, smp.x, smp.y, smp.z, smp.yawRad)
      }

    // Trackside trees and corner cones cleanly outside walls
    val propList = mutableListOf<SceneryProp>()
    for (i in samples.indices step 5) {
      val smp = samples[i]
      val side = if ((i / 5) % 2 == 0) 1f else -1f
      val offset = WALL_HALF_WIDTH + 5.5f + ((i * 17) % 11).toFloat()
      val tx = smp.x + smp.rx * side * offset
      val tz = smp.z + smp.rz * side * offset
      if (isClearOfTrack(tx, tz, minWallDist = WALL_HALF_WIDTH + 3.2f)) {
        propList.add(
          SceneryProp(
            isTree = true,
            x = tx,
            y = 0f,
            z = tz,
            yawRad = ((i * 53) % 360) * (PI.toFloat() / 180f),
            scale = 2.8f + ((i * 7) % 4) * 0.45f,
          )
        )
      }
      // Occasional orange apex cones just inside wall / outside curb on sharp corners
      if (abs(smp.bankAngleRad) > 0.045f && i % 10 == 0) {
        val coneSide = if (smp.bankAngleRad > 0f) 1f else -1f
        val cx = smp.x + smp.rx * coneSide * (ROAD_HALF_WIDTH + CURB_WIDTH + 1.1f)
        val cz = smp.z + smp.rz * coneSide * (ROAD_HALF_WIDTH + CURB_WIDTH + 1.1f)
        propList.add(
          SceneryProp(
            isTree = false,
            x = cx,
            y = smp.y,
            z = cz,
            yawRad = smp.yawRad,
            scale = 1.65f,
          )
        )
      }
    }
    props = propList
  }

  fun toMinimapPoint(x: Float, z: Float): MinimapPoint {
    val span = max(maxX - minX, maxZ - minZ).coerceAtLeast(1f)
    val cx = (minX + maxX) * 0.5f
    val cz = (minZ + maxZ) * 0.5f
    val nx = 0.5f + (x - cx) / span
    val ny = 0.5f - (z - cz) / span
    return MinimapPoint(nx.coerceIn(0.05f, 0.95f), ny.coerceIn(0.05f, 0.95f))
  }

  fun wrapDistance(s: Float): Float {
    var r = s % totalLength
    if (r < 0f) r += totalLength
    return r
  }

  fun sampleAtDistance(s: Float): TrackSample {
    val target = wrapDistance(s)
    // Binary search on monotonically increasing sDist
    var lo = 0
    var hi = samples.size - 1
    while (lo < hi) {
      val mid = (lo + hi + 1) ushr 1
      if (samples[mid].sDist <= target) lo = mid else hi = mid - 1
    }
    val a = samples[lo]
    val b = samples[(lo + 1) % samples.size]
    val segLen =
      if (lo == samples.size - 1) (totalLength - a.sDist) else (b.sDist - a.sDist)
    val t = if (segLen > 1e-4f) ((target - a.sDist) / segLen).coerceIn(0f, 1f) else 0f

    val tx = lerp(a.tx, b.tx, t)
    val ty = lerp(a.ty, b.ty, t)
    val tz = lerp(a.tz, b.tz, t)
    val rx = lerp(a.rx, b.rx, t)
    val ry = lerp(a.ry, b.ry, t)
    val rz = lerp(a.rz, b.rz, t)
    val nx = lerp(a.nx, b.nx, t)
    val ny = lerp(a.ny, b.ny, t)
    val nz = lerp(a.nz, b.nz, t)

    return TrackSample(
      index = lo,
      x = lerp(a.x, b.x, t),
      y = lerp(a.y, b.y, t),
      z = lerp(a.z, b.z, t),
      tx = tx,
      ty = ty,
      tz = tz,
      rx = rx,
      ry = ry,
      rz = rz,
      nx = nx,
      ny = ny,
      nz = nz,
      bankAngleRad = lerp(a.bankAngleRad, b.bankAngleRad, t),
      sDist = target,
      yawRad = atan2(tx, tz),
    )
  }

  data class ProjectionResult(
    val sample: TrackSample,
    val lateralOffset: Float,
    val distanceSq: Float,
  )

  fun projectPosition(x: Float, z: Float, hintIndex: Int = -1): ProjectionResult {
    var bestIdx = 0
    var bestDistSq = Float.MAX_VALUE
    val n = samples.size

    if (hintIndex in samples.indices) {
      for (delta in -24..24) {
        val idx = (hintIndex + delta + n) % n
        val s = samples[idx]
        val dx = x - s.x
        val dz = z - s.z
        val d2 = dx * dx + dz * dz
        if (d2 < bestDistSq) {
          bestDistSq = d2
          bestIdx = idx
        }
      }
    }

    // Fallback global scan if far from hint
    if (bestDistSq > 400f) {
      for (i in samples.indices) {
        val s = samples[i]
        val dx = x - s.x
        val dz = z - s.z
        val d2 = dx * dx + dz * dz
        if (d2 < bestDistSq) {
          bestDistSq = d2
          bestIdx = i
        }
      }
    }

    val best = samples[bestIdx]
    val dx = x - best.x
    val dz = z - best.z
    val along = dx * best.tx + dz * best.tz
    val refined = sampleAtDistance(best.sDist + along)
    val rdx = x - refined.x
    val rdz = z - refined.z
    val lateral = rdx * refined.rx + rdz * refined.rz
    return ProjectionResult(refined, lateral, rdx * rdx + rdz * rdz)
  }

  private fun isClearOfTrack(x: Float, z: Float, minWallDist: Float): Boolean {
    val minSq = minWallDist * minWallDist
    for (s in samples) {
      val dx = x - s.x
      val dz = z - s.z
      if (dx * dx + dz * dz < minSq) return false
    }
    return true
  }

  private fun buildCatmullRomPoints(control: List<FloatArray>, segmentsPerSpan: Int): List<FloatArray> {
    val result = ArrayList<FloatArray>(control.size * segmentsPerSpan)
    val n = control.size
    for (i in 0 until n) {
      val p0 = control[(i - 1 + n) % n]
      val p1 = control[i]
      val p2 = control[(i + 1) % n]
      val p3 = control[(i + 2) % n]
      for (step in 0 until segmentsPerSpan) {
        val t = step.toFloat() / segmentsPerSpan.toFloat()
        result.add(
          floatArrayOf(
            catmull(p0[0], p1[0], p2[0], p3[0], t),
            catmull(p0[1], p1[1], p2[1], p3[1], t),
            catmull(p0[2], p1[2], p2[2], p3[2], t),
          )
        )
      }
    }
    return result
  }

  private fun catmull(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
    val t2 = t * t
    val t3 = t2 * t
    return 0.5f * (
      (2f * p1) +
        (-p0 + p2) * t +
        (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 +
        (-p0 + 3f * p1 - 3f * p2 + p3) * t3
      )
  }

  private fun dist3(a: FloatArray, b: FloatArray): Float {
    val dx = b[0] - a[0]
    val dy = b[1] - a[1]
    val dz = b[2] - a[2]
    return sqrt(dx * dx + dy * dy + dz * dz)
  }

  private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
