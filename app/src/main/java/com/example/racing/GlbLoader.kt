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

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer

data class GlMeshPart(
  val nodeName: String,
  val tx: Float,
  val ty: Float,
  val tz: Float,
  val vboId: Int,
  val iboId: Int,
  val indexCount: Int,
)

data class GlModel(
  val parts: List<GlMeshPart>,
  val textureId: Int,
)

/**
 * Minimal pure-Kotlin glTF 2.0 binary (.glb) loader uploading node transforms,
 * POSITION / NORMAL / TEXCOORD_0 attributes, indices, and embedded PNG baseColorTexture to GLES 3.0.
 */
object GlbLoader {

  fun loadGlb(assets: AssetManager, assetPath: String): GlModel {
    val bytes = assets.open(assetPath).use { it.readBytes() }
    val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

    val magic = bb.getInt()
    require(magic == 0x46546C67) { "Invalid GLB magic in $assetPath" }
    bb.getInt() // version
    bb.getInt() // total length

    var jsonBytes: ByteArray? = null
    var binStart = 0
    var binLen = 0

    while (bb.remaining() >= 8) {
      val chunkLen = bb.getInt()
      val chunkType = bb.getInt()
      if (chunkType == 0x4E4F534A) { // JSON
        jsonBytes = ByteArray(chunkLen)
        bb.get(jsonBytes)
      } else if (chunkType == 0x004E4942) { // BIN
        binStart = bb.position()
        binLen = chunkLen
        bb.position(binStart + chunkLen)
      } else {
        bb.position(bb.position() + chunkLen)
      }
    }

    val json = JSONObject(String(requireNotNull(jsonBytes) { "Missing JSON chunk in $assetPath" }))
    val binBuf = ByteBuffer.wrap(bytes, binStart, binLen).order(ByteOrder.LITTLE_ENDIAN)

    val bufferViews = json.getJSONArray("bufferViews")
    val accessors = json.getJSONArray("accessors")
    val meshes = json.getJSONArray("meshes")
    val nodes = json.optJSONArray("nodes") ?: JSONArray()

    // Upload embedded texture if present
    val textureId = loadEmbeddedTexture(json, bufferViews, bytes, binStart)

    val parts = mutableListOf<GlMeshPart>()
    for (i in 0 until nodes.length()) {
      val node = nodes.getJSONObject(i)
      if (!node.has("mesh")) continue
      val meshIdx = node.getInt("mesh")
      val nodeName = node.optString("name", "part_$i")
      val trans = node.optJSONArray("translation")
      val tx = trans?.optDouble(0, 0.0)?.toFloat() ?: 0f
      val ty = trans?.optDouble(1, 0.0)?.toFloat() ?: 0f
      val tz = trans?.optDouble(2, 0.0)?.toFloat() ?: 0f

      val meshObj = meshes.getJSONObject(meshIdx)
      val primitives = meshObj.getJSONArray("primitives")
      for (pIdx in 0 until primitives.length()) {
        val prim = primitives.getJSONObject(pIdx)
        val attrs = prim.getJSONObject("attributes")
        val posAcc = accessors.getJSONObject(attrs.getInt("POSITION"))
        val normAcc = if (attrs.has("NORMAL")) accessors.getJSONObject(attrs.getInt("NORMAL")) else null
        val uvAcc = if (attrs.has("TEXCOORD_0")) accessors.getJSONObject(attrs.getInt("TEXCOORD_0")) else null

        val vertCount = posAcc.getInt("count")
        val posData = readFloatAccessor(posAcc, bufferViews, binBuf, binStart, 3)
        val normData =
          if (normAcc != null) readFloatAccessor(normAcc, bufferViews, binBuf, binStart, 3)
          else FloatArray(vertCount * 3) { idx -> if (idx % 3 == 1) 1f else 0f }
        val uvData =
          if (uvAcc != null) readFloatAccessor(uvAcc, bufferViews, binBuf, binStart, 2)
          else FloatArray(vertCount * 2)

        // Interleave [px, py, pz, nx, ny, nz, u, v] = 8 floats per vertex
        val interleaved = FloatArray(vertCount * 8)
        for (v in 0 until vertCount) {
          val o = v * 8
          interleaved[o + 0] = posData[v * 3 + 0]
          interleaved[o + 1] = posData[v * 3 + 1]
          interleaved[o + 2] = posData[v * 3 + 2]
          interleaved[o + 3] = normData[v * 3 + 0]
          interleaved[o + 4] = normData[v * 3 + 1]
          interleaved[o + 5] = normData[v * 3 + 2]
          interleaved[o + 6] = uvData[v * 2 + 0]
          interleaved[o + 7] = uvData[v * 2 + 1]
        }

        val indices =
          if (prim.has("indices")) {
            readIndicesAsShort(accessors.getJSONObject(prim.getInt("indices")), bufferViews, binBuf, binStart)
          } else {
            ShortArray(vertCount) { it.toShort() }
          }

        val ids = IntArray(2)
        GLES30.glGenBuffers(2, ids, 0)
        val vbo = ids[0]
        val ibo = ids[1]

        val vBuf = toFloatBuffer(interleaved)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, interleaved.size * 4, vBuf, GLES30.GL_STATIC_DRAW)

        val iBuf = toShortBuffer(indices)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 2, iBuf, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)

        parts.add(GlMeshPart(nodeName, tx, ty, tz, vbo, ibo, indices.size))
      }
    }

    return GlModel(parts, textureId)
  }

  private fun loadEmbeddedTexture(
    json: JSONObject,
    bufferViews: JSONArray,
    bytes: ByteArray,
    binStart: Int,
  ): Int {
    val images = json.optJSONArray("images") ?: return 0
    if (images.length() == 0) return 0
    val img0 = images.getJSONObject(0)
    if (!img0.has("bufferView")) return 0
    val bv = bufferViews.getJSONObject(img0.getInt("bufferView"))
    val offset = binStart + bv.optInt("byteOffset", 0)
    val len = bv.getInt("byteLength")

    val opts = BitmapFactory.Options().apply { inScaled = false }
    val bmp = BitmapFactory.decodeByteArray(bytes, offset, len, opts) ?: return 0
    val texIds = IntArray(1)
    GLES30.glGenTextures(1, texIds, 0)
    val texId = texIds[0]
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
    GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
    GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
    bmp.recycle()
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    return texId
  }

  private fun readFloatAccessor(
    acc: JSONObject,
    bufferViews: JSONArray,
    binBuf: ByteBuffer,
    binStart: Int,
    components: Int,
  ): FloatArray {
    val count = acc.getInt("count")
    val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
    val base = binStart + bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
    val stride = bv.optInt("byteStride", components * 4).coerceAtLeast(components * 4)
    val out = FloatArray(count * components)
    for (i in 0 until count) {
      val rowOffset = base + i * stride
      for (c in 0 until components) {
        out[i * components + c] = binBuf.getFloat(rowOffset + c * 4)
      }
    }
    return out
  }

  private fun readIndicesAsShort(
    acc: JSONObject,
    bufferViews: JSONArray,
    binBuf: ByteBuffer,
    binStart: Int,
  ): ShortArray {
    val count = acc.getInt("count")
    val compType = acc.getInt("componentType")
    val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
    val base = binStart + bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
    val out = ShortArray(count)
    when (compType) {
      5121 -> { // UNSIGNED_BYTE
        for (i in 0 until count) {
          out[i] = (binBuf.get(base + i).toInt() and 0xFF).toShort()
        }
      }
      5123 -> { // UNSIGNED_SHORT
        for (i in 0 until count) {
          out[i] = binBuf.getShort(base + i * 2)
        }
      }
      5125 -> { // UNSIGNED_INT (all Kenney models have < 65K vertices per primitive)
        for (i in 0 until count) {
          out[i] = binBuf.getInt(base + i * 4).toShort()
        }
      }
    }
    return out
  }

  fun toFloatBuffer(arr: FloatArray): FloatBuffer =
    ByteBuffer.allocateDirect(arr.size * 4)
      .order(ByteOrder.nativeOrder())
      .asFloatBuffer()
      .apply {
        put(arr)
        position(0)
      }

  fun toShortBuffer(arr: ShortArray): ShortBuffer =
    ByteBuffer.allocateDirect(arr.size * 2)
      .order(ByteOrder.nativeOrder())
      .asShortBuffer()
      .apply {
        put(arr)
        position(0)
      }
}
