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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.opengl.GLES30
import android.opengl.GLUtils
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class WorldMesh(
  val vbo: Int,
  val ibo: Int,
  val indexCount: Int,
  val texId: Int,
  val normalTexId: Int = 0,
  val roughTexId: Int = 0,
  val surfaceMode: Int = 0, // 0=generic, 1=road, 2=grass, 3=concrete, 4=foliage, 5=mountain
)

/**
 * Builds procedural track geometry (road, curbs, 3D concrete barriers, start gantry,
 * distant horizon mountains, textured pine trees, and FX billboards) with verified CCW winding.
 */
object TrackMeshBuilder {

  fun loadAssetTexture(context: Context, path: String, repeat: Boolean): Int {
    val opts = BitmapFactory.Options().apply { inScaled = false }
    val bmp = context.assets.open(path).use { BitmapFactory.decodeStream(it, null, opts) }
    return uploadBitmapTexture(requireNotNull(bmp) { "Failed to decode $path" }, repeat)
  }

  fun buildSkyDomeMesh(): WorldMesh {
    val rings = 12
    val sectors = 24
    val radius = 1150f
    val verts = ArrayList<Float>()
    val idxs = ArrayList<Short>()
    for (r in 0..rings) {
      val phi = PI * r / rings
      val y = cos(phi).toFloat()
      val sinPhi = sin(phi).toFloat()
      for (s in 0..sectors) {
        val theta = 2.0 * PI * s / sectors
        val x = sinPhi * cos(theta).toFloat()
        val z = sinPhi * sin(theta).toFloat()
        verts.addAll(listOf(x * radius, y * radius, z * radius, x, y, z, 0f, 0f))
      }
    }
    for (r in 0 until rings) {
      for (s in 0 until sectors) {
        val a = (r * (sectors + 1) + s).toShort()
        val b = ((r + 1) * (sectors + 1) + s).toShort()
        val c = ((r + 1) * (sectors + 1) + s + 1).toShort()
        val d = (r * (sectors + 1) + s + 1).toShort()
        idxs.addAll(listOf(a, b, c, a, c, d))
      }
    }
    return uploadMesh(verts.toFloatArray(), idxs.toShortArray(), texId = 0)
  }

  fun buildDistantMountainsMesh(): WorldMesh {
    val segs = 72
    val innerR = 460f
    val outerR = 560f
    val verts = ArrayList<Float>()
    val idxs = ArrayList<Short>()
    for (i in 0..segs) {
      val a = (2.0 * PI * i / segs).toFloat()
      val ca = cos(a)
      val sa = sin(a)
      val h = 28f + 34f * kotlin.math.abs(sin(a * 3f + 0.4f)) + 24f * kotlin.math.abs(cos(a * 7f - 1.1f))
      val bx = ca * outerR
      val bz = sa * outerR
      val px = ca * innerR
      val pz = sa * innerR
      verts.addAll(listOf(px, -2f, pz, -ca, 0.2f, -sa, i.toFloat() / segs, 1f))
      verts.addAll(listOf((px + bx) * 0.5f, h, (pz + bz) * 0.5f, -ca, 0.35f, -sa, i.toFloat() / segs, 0f))
    }
    for (i in 0 until segs) {
      val a = (i * 2).toShort()
      val b = (i * 2 + 1).toShort()
      val c = ((i + 1) * 2).toShort()
      val d = ((i + 1) * 2 + 1).toShort()
      idxs.addAll(listOf(a, b, c, b, d, c))
    }
    return uploadMesh(verts.toFloatArray(), idxs.toShortArray(), texId = 0, surfaceMode = 5)
  }

  fun buildGroundMesh(grassDiff: Int, grassNor: Int): WorldMesh {
    val half = 780f
    val y = -0.20f
    val uv = 56f
    val verts =
      floatArrayOf(
        -half, y, -half, 0f, 1f, 0f, 0f, 0f,
        half, y, -half, 0f, 1f, 0f, uv, 0f,
        half, y, half, 0f, 1f, 0f, uv, uv,
        -half, y, half, 0f, 1f, 0f, 0f, uv,
      )
    val idxs = shortArrayOf(0, 2, 1, 0, 3, 2)
    return uploadMesh(verts, idxs, grassDiff, normalTexId = grassNor, surfaceMode = 2)
  }

  fun buildTrackRoadMesh(track: RaceTrack, diffTex: Int, norTex: Int, roughTex: Int): WorldMesh {
    val samples = track.samples
    val n = samples.size
    val hw = RaceTrack.ROAD_HALF_WIDTH
    val verts = FloatArray((n + 1) * 2 * 8)
    val idxs = ShortArray(n * 6)

    for (i in 0..n) {
      val s = samples[i % n]
      val distV = if (i == n) track.totalLength / 10f else s.sDist / 10f
      val lx = s.x - s.rx * hw
      val ly = s.y - s.ry * hw + 0.01f
      val lz = s.z - s.rz * hw
      val rx = s.x + s.rx * hw
      val ry = s.y + s.ry * hw + 0.01f
      val rz = s.z + s.rz * hw

      val base = i * 16
      verts[base + 0] = lx; verts[base + 1] = ly; verts[base + 2] = lz
      verts[base + 3] = s.nx; verts[base + 4] = s.ny; verts[base + 5] = s.nz
      verts[base + 6] = 0f; verts[base + 7] = distV

      verts[base + 8] = rx; verts[base + 9] = ry; verts[base + 10] = rz
      verts[base + 11] = s.nx; verts[base + 12] = s.ny; verts[base + 13] = s.nz
      verts[base + 14] = 1f; verts[base + 15] = distV
    }
    for (i in 0 until n) {
      val v0 = (i * 2).toShort()
      val v1 = (i * 2 + 1).toShort()
      val v2 = (i * 2 + 2).toShort()
      val v3 = (i * 2 + 3).toShort()
      val o = i * 6
      // Verified CCW winding so cross(v1-v0, v2-v0) points +Y upward
      idxs[o + 0] = v0; idxs[o + 1] = v1; idxs[o + 2] = v2
      idxs[o + 3] = v1; idxs[o + 4] = v3; idxs[o + 5] = v2
    }
    return uploadMesh(verts, idxs, diffTex, normalTexId = norTex, roughTexId = roughTex, surfaceMode = 1)
  }

  fun buildTrackCurbMesh(track: RaceTrack, curbTex: Int): WorldMesh {
    val samples = track.samples
    val n = samples.size
    val inner = RaceTrack.ROAD_HALF_WIDTH - 0.05f
    val outer = RaceTrack.ROAD_HALF_WIDTH + RaceTrack.CURB_WIDTH
    val verts = ArrayList<Float>()
    val idxs = ArrayList<Short>()

    for (side in floatArrayOf(-1f, 1f)) {
      val baseVertex = verts.size / 8
      for (i in 0..n) {
        val s = samples[i % n]
        val vCoord = if (i == n) track.totalLength / 3.2f else s.sDist / 3.2f
        val x0 = s.x + s.rx * side * inner
        val y0 = s.y + s.ry * side * inner + 0.025f
        val z0 = s.z + s.rz * side * inner
        val x1 = s.x + s.rx * side * outer
        val y1 = s.y + s.ry * side * outer + 0.065f
        val z1 = s.z + s.rz * side * outer
        verts.addAll(listOf(x0, y0, z0, s.nx, s.ny, s.nz, 0f, vCoord))
        verts.addAll(listOf(x1, y1, z1, s.nx, s.ny, s.nz, 1f, vCoord))
      }
      for (i in 0 until n) {
        val a = (baseVertex + i * 2).toShort()
        val b = (baseVertex + i * 2 + 1).toShort()
        val c = (baseVertex + i * 2 + 2).toShort()
        val d = (baseVertex + i * 2 + 3).toShort()
        // Verified +Y upward CCW winding for both left (-1) and right (+1) curbs
        if (side > 0f) {
          idxs.addAll(listOf(a, b, c, b, d, c))
        } else {
          idxs.addAll(listOf(a, c, b, b, c, d))
        }
      }
    }
    return uploadMesh(verts.toFloatArray(), idxs.toShortArray(), curbTex)
  }

  fun buildTrackWallMesh(track: RaceTrack, concreteDiff: Int, concreteNor: Int): WorldMesh {
    val samples = track.samples
    val n = samples.size
    val innerDist = RaceTrack.WALL_HALF_WIDTH
    val outerDist = RaceTrack.WALL_HALF_WIDTH + 0.55f
    val wallHeight = 1.15f
    val verts = ArrayList<Float>()
    val idxs = ArrayList<Short>()

    for (side in floatArrayOf(-1f, 1f)) {
      for (i in 0 until n) {
        val s0 = samples[i]
        val s1 = samples[(i + 1) % n]
        val u0 = s0.sDist / 5f
        val u1 = if (i == n - 1) track.totalLength / 5f else s1.sDist / 5f

        val ix0 = s0.x + s0.rx * side * innerDist; val iy0 = s0.y + s0.ry * side * innerDist - 0.15f; val iz0 = s0.z + s0.rz * side * innerDist
        val ix1 = s1.x + s1.rx * side * innerDist; val iy1 = s1.y + s1.ry * side * innerDist - 0.15f; val iz1 = s1.z + s1.rz * side * innerDist
        val ox0 = s0.x + s0.rx * side * outerDist; val oy0 = iy0; val oz0 = s0.z + s0.rz * side * outerDist
        val ox1 = s1.x + s1.rx * side * outerDist; val oy1 = iy1; val oz1 = s1.z + s1.rz * side * outerDist

        val inNorm = floatArrayOf(-s0.rx * side, 0.1f, -s0.rz * side)
        val outNorm = floatArrayOf(s0.rx * side, 0.1f, s0.rz * side)
        val upNorm = floatArrayOf(0f, 1f, 0f)

        // Inner face
        addOrientedQuad(
          verts, idxs,
          floatArrayOf(ix0, iy0, iz0), floatArrayOf(ix1, iy1, iz1),
          floatArrayOf(ix1, iy1 + wallHeight, iz1), floatArrayOf(ix0, iy0 + wallHeight, iz0),
          inNorm, u0, u1, 1f, 0f,
        )
        // Top cap
        addOrientedQuad(
          verts, idxs,
          floatArrayOf(ix0, iy0 + wallHeight, iz0), floatArrayOf(ix1, iy1 + wallHeight, iz1),
          floatArrayOf(ox1, oy1 + wallHeight, oz1), floatArrayOf(ox0, oy0 + wallHeight, oz0),
          upNorm, u0, u1, 0.4f, 0f,
        )
        // Outer face
        addOrientedQuad(
          verts, idxs,
          floatArrayOf(ox1, oy1, oz1), floatArrayOf(ox0, oy0, oz0),
          floatArrayOf(ox0, oy0 + wallHeight, oz0), floatArrayOf(ox1, oy1 + wallHeight, oz1),
          outNorm, u1, u0, 1f, 0f,
        )
      }
    }
    return uploadMesh(verts.toFloatArray(), idxs.toShortArray(), concreteDiff, normalTexId = concreteNor, surfaceMode = 3)
  }

  fun buildStartGantryMesh(track: RaceTrack, checkerTex: Int): WorldMesh {
    val s = track.sampleAtDistance(4f)
    val hw = RaceTrack.ROAD_HALF_WIDTH + 1.3f
    val verts = ArrayList<Float>()
    val idxs = ArrayList<Short>()

    fun addBox(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, uScale: Float, vScale: Float) {
      val px = s.rx * sx; val pz = s.rz * sx
      val fx = s.tx * sz; val fz = s.tz * sz
      val corners = arrayOf(
        floatArrayOf(cx - px - fx, cy - sy, cz - pz - fz),
        floatArrayOf(cx + px - fx, cy - sy, cz + pz - fz),
        floatArrayOf(cx + px - fx, cy + sy, cz + pz - fz),
        floatArrayOf(cx - px - fx, cy + sy, cz - pz - fz),
        floatArrayOf(cx - px + fx, cy - sy, cz - pz + fz),
        floatArrayOf(cx + px + fx, cy - sy, cz + pz + fz),
        floatArrayOf(cx + px + fx, cy + sy, cz + pz + fz),
        floatArrayOf(cx - px + fx, cy + sy, cz - pz + fz),
      )
      val faces = arrayOf(
        intArrayOf(0, 1, 2, 3),
        intArrayOf(5, 4, 7, 6),
        intArrayOf(4, 0, 3, 7),
        intArrayOf(1, 5, 6, 2),
        intArrayOf(3, 2, 6, 7),
        intArrayOf(4, 5, 1, 0),
      )
      for (f in faces) {
        val c0 = corners[f[0]]; val c1 = corners[f[1]]; val c2 = corners[f[2]]; val c3 = corners[f[3]]
        val fcx = (c0[0] + c1[0] + c2[0] + c3[0]) * 0.25f - cx
        val fcy = (c0[1] + c1[1] + c2[1] + c3[1]) * 0.25f - cy
        val fcz = (c0[2] + c1[2] + c2[2] + c3[2]) * 0.25f - cz
        addOrientedQuad(verts, idxs, c0, c1, c2, c3, floatArrayOf(fcx, fcy, fcz), 0f, uScale, vScale, 0f)
      }
    }

    addBox(s.x - s.rx * hw, s.y + 3.0f, s.z - s.rz * hw, 0.55f, 3.2f, 0.55f, 1f, 4f)
    addBox(s.x + s.rx * hw, s.y + 3.0f, s.z + s.rz * hw, 0.55f, 3.2f, 0.55f, 1f, 4f)
    addBox(s.x, s.y + 5.65f, s.z, hw + 0.6f, 0.9f, 0.65f, 8f, 1f)
    addBox(s.x, s.y + 0.025f, s.z, RaceTrack.ROAD_HALF_WIDTH, 0.01f, 1.25f, 8f, 1f)

    return uploadMesh(verts.toFloatArray(), idxs.toShortArray(), checkerTex)
  }

  fun buildPineTrunkMesh(barkTex: Int): WorldMesh {
    val segs = 7
    val h = 5.2f
    val rBot = 0.26f
    val rTop = 0.07f
    val verts = ArrayList<Float>()
    val idxs = ArrayList<Short>()
    for (i in 0..segs) {
      val a = (2.0 * PI * i / segs).toFloat()
      val ca = cos(a); val sa = sin(a)
      val u = i.toFloat() / segs
      verts.addAll(listOf(ca * rBot, 0f, sa * rBot, ca, 0.1f, sa, u, 2f))
      verts.addAll(listOf(ca * rTop, h, sa * rTop, ca, 0.1f, sa, u, 0f))
    }
    for (i in 0 until segs) {
      val a = (i * 2).toShort()
      val b = (i * 2 + 1).toShort()
      val c = ((i + 1) * 2).toShort()
      val d = ((i + 1) * 2 + 1).toShort()
      idxs.addAll(listOf(a, c, b, b, c, d))
    }
    return uploadMesh(verts.toFloatArray(), idxs.toShortArray(), barkTex)
  }

  fun buildPineFoliageMesh(twigTex: Int): WorldMesh {
    val verts = ArrayList<Float>()
    val idxs = ArrayList<Short>()
    // 5 stacked conifer branch whorls (skirts + crossed vertical bough cards)
    val tiers = listOf(
      floatArrayOf(1.6f, 3.4f, 2.5f),
      floatArrayOf(2.6f, 4.3f, 2.15f),
      floatArrayOf(3.5f, 5.1f, 1.75f),
      floatArrayOf(4.4f, 5.8f, 1.30f),
      floatArrayOf(5.2f, 6.5f, 0.80f),
    )
    val segs = 6
    for (tier in tiers) {
      val yBot = tier[0]
      val yTop = tier[1]
      val rad = tier[2]
      for (i in 0 until segs) {
        val a0 = (2.0 * PI * i / segs).toFloat()
        val a1 = (2.0 * PI * (i + 1) / segs).toFloat()
        val b = verts.size / 8
        verts.addAll(listOf(cos(a0) * rad, yBot, sin(a0) * rad, cos(a0), 0.5f, sin(a0), 0f, 1f))
        verts.addAll(listOf(cos(a1) * rad, yBot, sin(a1) * rad, cos(a1), 0.5f, sin(a1), 1f, 1f))
        verts.addAll(listOf(cos(a1) * rad * 0.25f, yTop, sin(a1) * rad * 0.25f, cos(a1), 0.7f, sin(a1), 1f, 0f))
        verts.addAll(listOf(cos(a0) * rad * 0.25f, yTop, sin(a0) * rad * 0.25f, cos(a0), 0.7f, sin(a0), 0f, 0f))
        idxs.addAll(listOf(b.toShort(), (b + 1).toShort(), (b + 2).toShort(), b.toShort(), (b + 2).toShort(), (b + 3).toShort()))
      }
    }
    return uploadMesh(verts.toFloatArray(), idxs.toShortArray(), twigTex, surfaceMode = 4)
  }

  fun buildUnitPadMesh(texId: Int): WorldMesh {
    val verts =
      floatArrayOf(
        -0.5f, 0f, -0.5f, 0f, 1f, 0f, 0f, 0f,
        0.5f, 0f, -0.5f, 0f, 1f, 0f, 1f, 0f,
        0.5f, 0f, 0.5f, 0f, 1f, 0f, 1f, 1f,
        -0.5f, 0f, 0.5f, 0f, 1f, 0f, 0f, 1f,
      )
    val idxs = shortArrayOf(0, 2, 1, 0, 3, 2)
    return uploadMesh(verts, idxs, texId)
  }

  fun buildFlameConeMesh(texId: Int): WorldMesh {
    val segs = 10
    val verts = ArrayList<Float>()
    val idxs = ArrayList<Short>()
    for (i in 0..segs) {
      val a = (2.0 * PI * i / segs).toFloat()
      val cx = cos(a)
      val cy = sin(a)
      verts.addAll(listOf(cx * 0.5f, cy * 0.5f, 0f, cx, cy, 0f, i.toFloat() / segs, 0f))
      verts.addAll(listOf(0f, 0f, -1.0f, cx, cy, -0.5f, i.toFloat() / segs, 1f))
    }
    for (i in 0 until segs) {
      val b0 = (i * 2).toShort()
      val t0 = (i * 2 + 1).toShort()
      val b1 = ((i + 1) * 2).toShort()
      idxs.addAll(listOf(b0, b1, t0))
    }
    return uploadMesh(verts.toFloatArray(), idxs.toShortArray(), texId)
  }

  private fun addOrientedQuad(
    verts: MutableList<Float>,
    idxs: MutableList<Short>,
    p0: FloatArray,
    p1: FloatArray,
    p2: FloatArray,
    p3: FloatArray,
    desiredDir: FloatArray,
    u0: Float,
    u1: Float,
    v0: Float,
    v1: Float,
  ) {
    val e1x = p1[0] - p0[0]; val e1y = p1[1] - p0[1]; val e1z = p1[2] - p0[2]
    val e2x = p2[0] - p0[0]; val e2y = p2[1] - p0[1]; val e2z = p2[2] - p0[2]
    var nx = e1y * e2z - e1z * e2y
    var ny = e1z * e2x - e1x * e2z
    var nz = e1x * e2y - e1y * e2x
    val dot = nx * desiredDir[0] + ny * desiredDir[1] + nz * desiredDir[2]
    val flip = dot < 0f
    if (flip) {
      nx = -nx; ny = -ny; nz = -nz
    }
    val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
    nx /= len; ny /= len; nz /= len

    val b = verts.size / 8
    verts.addAll(listOf(p0[0], p0[1], p0[2], nx, ny, nz, u0, v0))
    verts.addAll(listOf(p1[0], p1[1], p1[2], nx, ny, nz, u1, v0))
    verts.addAll(listOf(p2[0], p2[1], p2[2], nx, ny, nz, u1, v1))
    verts.addAll(listOf(p3[0], p3[1], p3[2], nx, ny, nz, u0, v1))
    if (!flip) {
      idxs.addAll(listOf(b.toShort(), (b + 1).toShort(), (b + 2).toShort(), b.toShort(), (b + 2).toShort(), (b + 3).toShort()))
    } else {
      idxs.addAll(listOf(b.toShort(), (b + 2).toShort(), (b + 1).toShort(), b.toShort(), (b + 3).toShort(), (b + 2).toShort()))
    }
  }

  private fun uploadMesh(
    verts: FloatArray,
    idxs: ShortArray,
    texId: Int,
    normalTexId: Int = 0,
    roughTexId: Int = 0,
    surfaceMode: Int = 0,
  ): WorldMesh {
    val ids = IntArray(2)
    GLES30.glGenBuffers(2, ids, 0)
    val vBuf: FloatBuffer = GlbLoader.toFloatBuffer(verts)
    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, ids[0])
    GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, vBuf, GLES30.GL_STATIC_DRAW)

    val iBuf: ShortBuffer = GlbLoader.toShortBuffer(idxs)
    GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ids[1])
    GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, idxs.size * 2, iBuf, GLES30.GL_STATIC_DRAW)
    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
    return WorldMesh(ids[0], ids[1], idxs.size, texId, normalTexId, roughTexId, surfaceMode)
  }

  fun createCurbTexture(): Int {
    val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    for (y in 0 until 64) {
      val isRed = y < 32
      val col = if (isRed) Color.rgb(225, 29, 72) else Color.rgb(245, 247, 250)
      for (x in 0 until 64) bmp.setPixel(x, y, col)
    }
    return uploadBitmapTexture(bmp, repeat = true)
  }

  fun createCheckerTexture(): Int {
    val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    for (y in 0 until 64) {
      for (x in 0 until 64) {
        val white = ((x / 32) + (y / 32)) % 2 == 0
        bmp.setPixel(x, y, if (white) Color.rgb(245, 247, 250) else Color.rgb(22, 26, 36))
      }
    }
    return uploadBitmapTexture(bmp, repeat = true)
  }

  fun createNitroPadTexture(): Int {
    val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
    for (y in 0 until 128) {
      for (x in 0 until 128) {
        val u = kotlin.math.abs(x - 64) / 64f
        val v = y / 128f
        val chevron = kotlin.math.abs(((v * 3.0f - u * 1.4f) % 1.0f + 1.0f) % 1.0f - 0.5f)
        val border = if (u > 0.85f) 0.9f else 0f
        val glow = if (chevron < 0.22f && u < 0.78f) 1.0f else border
        val alpha = (glow * 245f).toInt().coerceIn(25, 255)
        bmp.setPixel(x, y, Color.argb(alpha, 56, 232, 255))
      }
    }
    return uploadBitmapTexture(bmp, repeat = false)
  }

  fun createRadialTexture(r: Int, g: Int, b: Int, maxAlpha: Int): Int {
    val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    for (y in 0 until 64) {
      for (x in 0 until 64) {
        val dx = (x - 31.5f) / 31.5f
        val dy = (y - 31.5f) / 31.5f
        val d = sqrt(dx * dx + dy * dy).coerceIn(0f, 1f)
        val a = ((1f - d) * (1f - d) * maxAlpha).toInt().coerceIn(0, 255)
        bmp.setPixel(x, y, Color.argb(a, r, g, b))
      }
    }
    return uploadBitmapTexture(bmp, repeat = false)
  }

  fun createFlameTexture(): Int {
    val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    for (y in 0 until 64) {
      val v = y / 63f
      val fade = 1f - v
      val r = (80 + 175 * v).toInt().coerceIn(0, 255)
      val g = (230 - 95 * v).toInt().coerceIn(0, 255)
      val b = (255 - 200 * v).toInt().coerceIn(0, 255)
      val a = (fade * 240f).toInt().coerceIn(0, 255)
      for (x in 0 until 64) bmp.setPixel(x, y, Color.argb(a, r, g, b))
    }
    return uploadBitmapTexture(bmp, repeat = false)
  }

  private fun uploadBitmapTexture(bmp: Bitmap, repeat: Boolean): Int {
    val ids = IntArray(1)
    GLES30.glGenTextures(1, ids, 0)
    val id = ids[0]
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
    val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
    GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
    GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
    bmp.recycle()
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    return id
  }
}
