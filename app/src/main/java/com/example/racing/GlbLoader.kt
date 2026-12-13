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
import android.opengl.Matrix
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.nio.ShortBuffer

enum class WheelRole {
  NONE,
  FRONT_LEFT,
  FRONT_RIGHT,
  REAR_LEFT,
  REAR_RIGHT,
}

data class GlMaterial(
  val name: String,
  val baseColor: FloatArray,
  val baseColorTexId: Int,
  val metallic: Float,
  val roughness: Float,
  val metallicRoughnessTexId: Int,
  val normalTexId: Int,
  val emissive: FloatArray,
  val isBodyPaint: Boolean,
  val isTailLight: Boolean,
)

data class GlMeshPart(
  val nodeName: String,
  val carSpaceMatrix: FloatArray,
  val wheelRole: WheelRole,
  val pivotX: Float,
  val pivotY: Float,
  val pivotZ: Float,
  val spinWithWheel: Boolean,
  val vboId: Int,
  val iboId: Int,
  val indexCount: Int,
  val indexType: Int,
  val materialIndex: Int,
)

data class GlModel(
  val parts: List<GlMeshPart>,
  val materials: List<GlMaterial>,
)

/**
 * Pure-Kotlin glTF 2.0 binary (.glb) loader supporting full scene node hierarchy,
 * T*R*S / matrix transforms, multi-material PBR factors + embedded textures,
 * wheel pivot subtree tagging, and 16/32-bit element buffers.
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

    // Upload all referenced images once, cached by glTF image index
    val imageTexCache = HashMap<Int, Int>()
    val texturesJson = json.optJSONArray("textures")
    val imagesJson = json.optJSONArray("images")

    fun resolveTextureId(texInfo: JSONObject?): Int {
      if (texInfo == null || texturesJson == null || imagesJson == null) return 0
      val texIdx = texInfo.optInt("index", -1)
      if (texIdx !in 0 until texturesJson.length()) return 0
      val imgIdx = texturesJson.getJSONObject(texIdx).optInt("source", -1)
      if (imgIdx !in 0 until imagesJson.length()) return 0
      return imageTexCache.getOrPut(imgIdx) {
        uploadImageFromBufferView(imagesJson.getJSONObject(imgIdx), bufferViews, bytes, binStart)
      }
    }

    val materials = mutableListOf<GlMaterial>()
    val matsJson = json.optJSONArray("materials")
    if (matsJson != null) {
      for (i in 0 until matsJson.length()) {
        val m = matsJson.getJSONObject(i)
        val matName = m.optString("name", "mat_$i")
        val pbr = m.optJSONObject("pbrMetallicRoughness") ?: JSONObject()
        val baseArr = pbr.optJSONArray("baseColorFactor")
        val baseColor =
          if (baseArr != null && baseArr.length() >= 3) {
            floatArrayOf(
              baseArr.optDouble(0, 1.0).toFloat(),
              baseArr.optDouble(1, 1.0).toFloat(),
              baseArr.optDouble(2, 1.0).toFloat(),
              baseArr.optDouble(3, 1.0).toFloat(),
            )
          } else {
            floatArrayOf(1f, 1f, 1f, 1f)
          }
        val baseTex = resolveTextureId(pbr.optJSONObject("baseColorTexture"))
        val mrTex = resolveTextureId(pbr.optJSONObject("metallicRoughnessTexture"))
        val norTex = resolveTextureId(m.optJSONObject("normalTexture"))
        val metallic = pbr.optDouble("metallicFactor", 0.2).toFloat().coerceIn(0f, 1f)
        val roughness = pbr.optDouble("roughnessFactor", 0.55).toFloat().coerceIn(0.04f, 1f)
        val emArr = m.optJSONArray("emissiveFactor")
        val emissive =
          if (emArr != null && emArr.length() >= 3) {
            floatArrayOf(
              emArr.optDouble(0, 0.0).toFloat(),
              emArr.optDouble(1, 0.0).toFloat(),
              emArr.optDouble(2, 0.0).toFloat(),
            )
          } else {
            floatArrayOf(0f, 0f, 0f)
          }
        val lowerMat = matName.lowercase()
        val isPaint = "body_color" in lowerMat || "paint 1" in lowerMat
        val isTail = "taillight" in lowerMat || "brakelight" in lowerMat
        materials.add(
          GlMaterial(
            name = matName,
            baseColor = baseColor,
            baseColorTexId = baseTex,
            metallic = metallic,
            roughness = roughness,
            metallicRoughnessTexId = mrTex,
            normalTexId = norTex,
            emissive = emissive,
            isBodyPaint = isPaint,
            isTailLight = isTail,
          )
        )
      }
    }
    if (materials.isEmpty()) {
      materials.add(
        GlMaterial(
          name = "default",
          baseColor = floatArrayOf(0.8f, 0.8f, 0.8f, 1f),
          baseColorTexId = 0,
          metallic = 0.1f,
          roughness = 0.6f,
          metallicRoughnessTexId = 0,
          normalTexId = 0,
          emissive = floatArrayOf(0f, 0f, 0f),
          isBodyPaint = false,
          isTailLight = false,
        )
      )
    }

    val parts = mutableListOf<GlMeshPart>()

    fun walkNode(
      nodeIdx: Int,
      parentWorld: FloatArray,
      inheritedWheelRole: WheelRole,
      inheritedPivot: FloatArray,
    ) {
      val node = nodes.getJSONObject(nodeIdx)
      val nodeName = node.optString("name", "node_$nodeIdx")
      val localMat = computeNodeLocalMatrix(node)
      val worldMat = FloatArray(16)
      Matrix.multiplyMM(worldMat, 0, parentWorld, 0, localMat, 0)

      val detectedRole = detectWheelRole(nodeName)
      val activeRole = if (detectedRole != WheelRole.NONE) detectedRole else inheritedWheelRole
      val activePivot =
        if (detectedRole != WheelRole.NONE) floatArrayOf(worldMat[12], worldMat[13], worldMat[14])
        else inheritedPivot

      if (node.has("mesh")) {
        val meshIdx = node.getInt("mesh")
        val meshObj = meshes.getJSONObject(meshIdx)
        val primitives = meshObj.getJSONArray("primitives")
        val lowerNode = nodeName.lowercase()
        val spinWithWheel = activeRole != WheelRole.NONE &&
          !lowerNode.contains("brakepad") &&
          lowerNode != "brake"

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

          val ids = IntArray(2)
          GLES30.glGenBuffers(2, ids, 0)
          val vbo = ids[0]
          val ibo = ids[1]

          val vBuf = toFloatBuffer(interleaved)
          GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
          GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, interleaved.size * 4, vBuf, GLES30.GL_STATIC_DRAW)

          val indexCount: Int
          val indexType: Int
          if (prim.has("indices")) {
            val idxAcc = accessors.getJSONObject(prim.getInt("indices"))
            val intIndices = readIndicesAsInt(idxAcc, bufferViews, binBuf, binStart)
            indexCount = intIndices.size
            if (vertCount <= 65535) {
              indexType = GLES30.GL_UNSIGNED_SHORT
              val shortArr = ShortArray(indexCount) { intIndices[it].toShort() }
              val iBuf = toShortBuffer(shortArr)
              GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
              GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, shortArr.size * 2, iBuf, GLES30.GL_STATIC_DRAW)
            } else {
              indexType = GLES30.GL_UNSIGNED_INT
              val iBuf = toIntBuffer(intIndices)
              GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
              GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, intIndices.size * 4, iBuf, GLES30.GL_STATIC_DRAW)
            }
          } else {
            indexCount = vertCount
            indexType = GLES30.GL_UNSIGNED_SHORT
            val shortArr = ShortArray(vertCount) { it.toShort() }
            val iBuf = toShortBuffer(shortArr)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, shortArr.size * 2, iBuf, GLES30.GL_STATIC_DRAW)
          }

          GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
          GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)

          val matIdx = prim.optInt("material", 0).coerceIn(0, materials.lastIndex)
          parts.add(
            GlMeshPart(
              nodeName = nodeName,
              carSpaceMatrix = worldMat,
              wheelRole = activeRole,
              pivotX = activePivot[0],
              pivotY = activePivot[1],
              pivotZ = activePivot[2],
              spinWithWheel = spinWithWheel,
              vboId = vbo,
              iboId = ibo,
              indexCount = indexCount,
              indexType = indexType,
              materialIndex = matIdx,
            )
          )
        }
      }

      val children = node.optJSONArray("children")
      if (children != null) {
        for (c in 0 until children.length()) {
          walkNode(children.getInt(c), worldMat, activeRole, activePivot)
        }
      }
    }

    val identity = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    val zeroPivot = floatArrayOf(0f, 0f, 0f)
    val scenesJson = json.optJSONArray("scenes")
    val defaultScene = json.optInt("scene", 0)
    if (scenesJson != null && defaultScene in 0 until scenesJson.length()) {
      val rootNodes = scenesJson.getJSONObject(defaultScene).optJSONArray("nodes") ?: JSONArray()
      for (r in 0 until rootNodes.length()) {
        walkNode(rootNodes.getInt(r), identity, WheelRole.NONE, zeroPivot)
      }
    } else if (nodes.length() > 0) {
      walkNode(0, identity, WheelRole.NONE, zeroPivot)
    }

    return GlModel(parts, materials)
  }

  private fun detectWheelRole(nodeName: String): WheelRole =
    when (nodeName.lowercase()) {
      "wheel_fl", "wheelfrontl" -> WheelRole.FRONT_LEFT
      "wheel_fr", "wheelfrontr" -> WheelRole.FRONT_RIGHT
      "wheel_rl", "wheelrearl" -> WheelRole.REAR_LEFT
      "wheel_rr", "wheelrearr" -> WheelRole.REAR_RIGHT
      else -> WheelRole.NONE
    }

  private fun computeNodeLocalMatrix(node: JSONObject): FloatArray {
    val out = FloatArray(16)
    val matArr = node.optJSONArray("matrix")
    if (matArr != null && matArr.length() == 16) {
      for (i in 0 until 16) out[i] = matArr.getDouble(i).toFloat()
      return out
    }
    val t = node.optJSONArray("translation")
    val tx = t?.optDouble(0, 0.0)?.toFloat() ?: 0f
    val ty = t?.optDouble(1, 0.0)?.toFloat() ?: 0f
    val tz = t?.optDouble(2, 0.0)?.toFloat() ?: 0f

    val r = node.optJSONArray("rotation")
    val qx = r?.optDouble(0, 0.0)?.toFloat() ?: 0f
    val qy = r?.optDouble(1, 0.0)?.toFloat() ?: 0f
    val qz = r?.optDouble(2, 0.0)?.toFloat() ?: 0f
    val qw = r?.optDouble(3, 1.0)?.toFloat() ?: 1f

    val s = node.optJSONArray("scale")
    val sx = s?.optDouble(0, 1.0)?.toFloat() ?: 1f
    val sy = s?.optDouble(1, 1.0)?.toFloat() ?: 1f
    val sz = s?.optDouble(2, 1.0)?.toFloat() ?: 1f

    // Column-major rotation from unit quaternion * scale + translation
    out[0] = (1f - 2f * (qy * qy + qz * qz)) * sx
    out[1] = (2f * (qx * qy + qz * qw)) * sx
    out[2] = (2f * (qx * qz - qy * qw)) * sx
    out[3] = 0f

    out[4] = (2f * (qx * qy - qz * qw)) * sy
    out[5] = (1f - 2f * (qx * qx + qz * qz)) * sy
    out[6] = (2f * (qy * qz + qx * qw)) * sy
    out[7] = 0f

    out[8] = (2f * (qx * qz + qy * qw)) * sz
    out[9] = (2f * (qy * qz - qx * qw)) * sz
    out[10] = (1f - 2f * (qx * qx + qy * qy)) * sz
    out[11] = 0f

    out[12] = tx
    out[13] = ty
    out[14] = tz
    out[15] = 1f
    return out
  }

  private fun uploadImageFromBufferView(
    imgObj: JSONObject,
    bufferViews: JSONArray,
    bytes: ByteArray,
    binStart: Int,
  ): Int {
    if (!imgObj.has("bufferView")) return 0
    val bv = bufferViews.getJSONObject(imgObj.getInt("bufferView"))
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

  private fun readIndicesAsInt(
    acc: JSONObject,
    bufferViews: JSONArray,
    binBuf: ByteBuffer,
    binStart: Int,
  ): IntArray {
    val count = acc.getInt("count")
    val compType = acc.getInt("componentType")
    val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
    val base = binStart + bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
    val out = IntArray(count)
    when (compType) {
      5121 -> { // UNSIGNED_BYTE
        for (i in 0 until count) {
          out[i] = binBuf.get(base + i).toInt() and 0xFF
        }
      }
      5123 -> { // UNSIGNED_SHORT
        for (i in 0 until count) {
          out[i] = binBuf.getShort(base + i * 2).toInt() and 0xFFFF
        }
      }
      5125 -> { // UNSIGNED_INT
        for (i in 0 until count) {
          out[i] = binBuf.getInt(base + i * 4)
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

  fun toIntBuffer(arr: IntArray): IntBuffer =
    ByteBuffer.allocateDirect(arr.size * 4)
      .order(ByteOrder.nativeOrder())
      .asIntBuffer()
      .apply {
        put(arr)
        position(0)
      }
}
