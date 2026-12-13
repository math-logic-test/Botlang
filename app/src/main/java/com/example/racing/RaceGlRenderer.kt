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
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class RaceGlRenderer(
  private val context: Context,
  private val physics: RacePhysics,
  private val input: RaceInputState,
  private val audio: RaceAudio,
  private val onHudUpdate: (RaceHudSnapshot) -> Unit,
) : GLSurfaceView.Renderer {

  private data class StaticMesh(
    val vbo: Int,
    val ibo: Int,
    val indexCount: Int,
    val texId: Int,
    val normalTexId: Int = 0,
    val useRoadShader: Boolean = false,
  )

  private var skyProgram = 0
  private var worldProgram = 0
  private var carProgram = 0
  private var fxProgram = 0

  private lateinit var skyMesh: StaticMesh
  private lateinit var groundMesh: StaticMesh
  private lateinit var roadMesh: StaticMesh
  private lateinit var curbMesh: StaticMesh
  private lateinit var wallMesh: StaticMesh
  private lateinit var gantryMesh: StaticMesh
  private lateinit var padMesh: StaticMesh
  private lateinit var shadowMesh: StaticMesh
  private lateinit var flameMesh: StaticMesh
  private lateinit var lightGlowMesh: StaticMesh

  private val carModels = HashMap<CarType, GlModel>()
  private var treeModel: GlModel? = null
  private var coneModel: GlModel? = null

  private val projMatrix = FloatArray(16)
  private val viewMatrix = FloatArray(16)
  private val vpMatrix = FloatArray(16)
  private val modelMatrix = FloatArray(16)
  private val childMatrix = FloatArray(16)
  private val mvpMatrix = FloatArray(16)
  private val normalMatrix = FloatArray(9)

  private var lastFrameNs = 0L
  private var hudAccumSec = 0f
  private var elapsedSec = 0f
  private var viewportAspect = 1.6f

  private val sunDir = floatArrayOf(0.55f, 0.36f, 0.75f)

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES30.glClearColor(0.06f, 0.09f, 0.16f, 1f)
    GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    GLES30.glEnable(GLES30.GL_CULL_FACE)
    GLES30.glCullFace(GLES30.GL_BACK)

    skyProgram = linkProgram(SKY_VERT, SKY_FRAG)
    worldProgram = linkProgram(WORLD_VERT, WORLD_FRAG)
    carProgram = linkProgram(CAR_VERT, CAR_FRAG)
    fxProgram = linkProgram(FX_VERT, FX_FRAG)

    val asphaltDiff = loadAssetTexture("textures/asphalt_diff.jpg", repeat = true)
    val asphaltNor = loadAssetTexture("textures/asphalt_nor.jpg", repeat = true)
    val grassDiff = loadAssetTexture("textures/grass_diff.jpg", repeat = true)
    val concreteDiff = loadAssetTexture("textures/concrete_diff.jpg", repeat = true)
    val curbTex = createCurbTexture()
    val checkerTex = createCheckerTexture()
    val nitroPadTex = createNitroPadTexture()
    val shadowTex = createRadialTexture(0, 0, 0, 175)
    val flameTex = createFlameTexture()
    val tailTex = createRadialTexture(255, 35, 35, 225)

    skyMesh = buildSkyDomeMesh()
    groundMesh = buildGroundMesh(grassDiff)
    roadMesh = buildTrackRoadMesh(asphaltDiff, asphaltNor)
    curbMesh = buildTrackCurbMesh(curbTex)
    wallMesh = buildTrackWallMesh(concreteDiff)
    gantryMesh = buildStartGantryMesh(checkerTex)
    padMesh = buildUnitPadMesh(nitroPadTex)
    shadowMesh = buildUnitPadMesh(shadowTex)
    flameMesh = buildFlameConeMesh(flameTex)
    lightGlowMesh = buildUnitPadMesh(tailTex)

    CarType.entries.forEach { car ->
      carModels[car] = GlbLoader.loadGlb(context.assets, car.assetPath)
    }
    treeModel = GlbLoader.loadGlb(context.assets, "models/tree_large.glb")
    coneModel = GlbLoader.loadGlb(context.assets, "models/cone.glb")

    lastFrameNs = System.nanoTime()
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    GLES30.glViewport(0, 0, width, height)
    viewportAspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
  }

  override fun onDrawFrame(gl: GL10?) {
    val nowNs = System.nanoTime()
    val rawDt = if (lastFrameNs == 0L) 0.016f else (nowNs - lastFrameNs) / 1_000_000_000f
    lastFrameNs = nowNs
    val dt = rawDt.coerceIn(0.001f, 0.05f)
    elapsedSec += dt

    val events = physics.step(dt, input)
    if (events.countdownTick > 0) audio.playCountdownTone(finalGo = false)
    if (events.startedGo) audio.playCountdownTone(finalGo = true)
    if (events.pickedUpNitroPad) audio.playPadPickup()
    if (events.finishedLap) audio.playFinishChime()

    val isMovingAudio = physics.phase == RacePhase.RACING || physics.phase == RacePhase.COUNTDOWN
    val rpmNorm =
      if (!isMovingAudio) 0f
      else if (physics.phase == RacePhase.COUNTDOWN) 0.28f + 0.08f * sin(elapsedSec * 12f)
      else (kotlin.math.abs(physics.forwardSpeedMs) / physics.selectedCar.nitroMaxSpeedMs).coerceIn(0.08f, 1.0f)
    audio.updateEngine(rpmNorm, physics.nitroActive, isMovingAudio)

    hudAccumSec += dt
    if (hudAccumSec >= 0.04f) { // ~25 Hz smooth Compose HUD refresh
      hudAccumSec = 0f
      onHudUpdate(physics.snapshot(audio.soundEnabled, input.autoAccelerate))
    }

    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

    val shakeX = if (physics.nitroActive) sin(elapsedSec * 52f) * 0.035f else 0f
    val shakeY = if (physics.nitroActive) cos(elapsedSec * 61f) * 0.025f else 0f

    Matrix.perspectiveM(projMatrix, 0, physics.camFovDeg, viewportAspect, 0.35f, 1400f)
    Matrix.setLookAtM(
      viewMatrix, 0,
      physics.camX + shakeX, physics.camY + shakeY, physics.camZ,
      physics.camLookX, physics.camLookY, physics.camLookZ,
      0f, 1f, 0f,
    )
    Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

    // 1. Sky Dome
    drawSkyDome()

    // 2. Terrain, Asphalt Road (normal mapped), Curbs, Concrete Walls, Start Gantry
    Matrix.setIdentityM(modelMatrix, 0)
    drawWorldMesh(groundMesh, modelMatrix)
    drawWorldMesh(roadMesh, modelMatrix)
    drawWorldMesh(curbMesh, modelMatrix)
    drawWorldMesh(wallMesh, modelMatrix)
    drawWorldMesh(gantryMesh, modelMatrix)

    // 3. Trackside Trees & Cones
    for (prop in physics.track.props) {
      val dx = prop.x - physics.camX
      val dz = prop.z - physics.camZ
      if (dx * dx + dz * dz > 220f * 220f) continue
      val model = if (prop.isTree) treeModel else coneModel
      if (model != null) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, prop.x, prop.y, prop.z)
        Matrix.rotateM(modelMatrix, 0, prop.yawRad * RAD_TO_DEG, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, prop.scale, prop.scale, prop.scale)
        drawSimpleGlModel(model, modelMatrix)
      }
    }

    // 4. Glowing Nitro Pads
    GLES30.glEnable(GLES30.GL_BLEND)
    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
    GLES30.glDepthMask(false)
    val pulse = 0.85f + 0.25f * sin(elapsedSec * 7f)
    for (pad in physics.track.nitroPads) {
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, pad.x, pad.y + 0.08f, pad.z)
      Matrix.rotateM(modelMatrix, 0, pad.yawRad * RAD_TO_DEG, 0f, 1f, 0f)
      Matrix.scaleM(modelMatrix, 0, 2.2f * pulse, 1f, 3.8f * pulse)
      drawFxMesh(padMesh, modelMatrix, 0.15f, 0.92f, 1.0f, 0.85f)
    }

    // 5. Grounded Contact Shadows under Player & Rival Cars
    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
    drawCarShadow(physics.carX, physics.carY, physics.carZ, physics.carYaw)
    if (physics.phase != RacePhase.GARAGE) {
      drawCarShadow(physics.rivalX, physics.rivalY, physics.rivalZ, physics.rivalYaw)
    }
    GLES30.glDepthMask(true)
    GLES30.glDisable(GLES30.GL_BLEND)

    // 6. Player Car & Rival Pace Car (.glb with spinning + steering wheels)
    val playerModel = carModels[physics.selectedCar]
    if (playerModel != null) {
      drawCarModel(
        model = playerModel,
        x = physics.carX,
        y = physics.carY,
        z = physics.carZ,
        yawRad = physics.carYaw,
        pitchRad = physics.carPitch,
        rollRad = physics.carRoll,
        wheelSpinRad = physics.wheelSpinRad,
        steerRad = physics.steerVisualRad,
        scale = 1.85f,
      )
    }

    if (physics.phase != RacePhase.GARAGE) {
      val rivalType = if (physics.selectedCar == CarType.HYPER_GT) CarType.VORTEX_PROTO else CarType.HYPER_GT
      val rivalModel = carModels[rivalType]
      if (rivalModel != null) {
        drawCarModel(
          model = rivalModel,
          x = physics.rivalX,
          y = physics.rivalY,
          z = physics.rivalZ,
          yawRad = physics.rivalYaw,
          pitchRad = 0f,
          rollRad = physics.rivalRoll,
          wheelSpinRad = physics.rivalWheelSpinRad,
          steerRad = 0f,
          scale = 1.85f,
        )
      }
    }

    // 7. Additive Nitro Flames & Brake Lights
    GLES30.glEnable(GLES30.GL_BLEND)
    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
    GLES30.glDepthMask(false)
    GLES30.glDisable(GLES30.GL_CULL_FACE)

    if (physics.nitroActive) {
      drawTwinNitroFlames(physics.carX, physics.carY, physics.carZ, physics.carYaw, physics.carPitch, physics.carRoll)
    }
    if (physics.phase != RacePhase.GARAGE && physics.rivalNitroActive) {
      drawTwinNitroFlames(physics.rivalX, physics.rivalY, physics.rivalZ, physics.rivalYaw, 0f, physics.rivalRoll)
    }
    if (physics.brakingActive) {
      drawTailLights(physics.carX, physics.carY, physics.carZ, physics.carYaw)
    }

    GLES30.glEnable(GLES30.GL_CULL_FACE)
    GLES30.glDepthMask(true)
    GLES30.glDisable(GLES30.GL_BLEND)
  }

  private fun drawSkyDome() {
    GLES30.glUseProgram(skyProgram)
    GLES30.glDepthMask(false)
    GLES30.glDisable(GLES30.GL_CULL_FACE)

    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, physics.camX, physics.camY - 25f, physics.camZ)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

    GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(skyProgram, "uMvp"), 1, false, mvpMatrix, 0)
    GLES30.glUniform3fv(GLES30.glGetUniformLocation(skyProgram, "uSunDir"), 1, sunDir, 0)

    bindStaticInterleaved(skyMesh.vbo, skyMesh.ibo, skyProgram, hasUv = false)
    GLES30.glDrawElements(GLES30.GL_TRIANGLES, skyMesh.indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
    unbindBuffers()

    GLES30.glEnable(GLES30.GL_CULL_FACE)
    GLES30.glDepthMask(true)
  }

  private fun drawWorldMesh(mesh: StaticMesh, model: FloatArray) {
    GLES30.glUseProgram(worldProgram)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
    GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(worldProgram, "uMvp"), 1, false, mvpMatrix, 0)
    GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(worldProgram, "uModel"), 1, false, model, 0)
    GLES30.glUniform3fv(GLES30.glGetUniformLocation(worldProgram, "uSunDir"), 1, sunDir, 0)
    GLES30.glUniform3f(GLES30.glGetUniformLocation(worldProgram, "uCamPos"), physics.camX, physics.camY, physics.camZ)
    GLES30.glUniform1i(GLES30.glGetUniformLocation(worldProgram, "uIsRoad"), if (mesh.useRoadShader) 1 else 0)

    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mesh.texId)
    GLES30.glUniform1i(GLES30.glGetUniformLocation(worldProgram, "uTex"), 0)

    GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (mesh.normalTexId != 0) mesh.normalTexId else mesh.texId)
    GLES30.glUniform1i(GLES30.glGetUniformLocation(worldProgram, "uNorTex"), 1)

    bindStaticInterleaved(mesh.vbo, mesh.ibo, worldProgram, hasUv = true)
    GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
    unbindBuffers()
  }

  private fun drawCarModel(
    model: GlModel,
    x: Float,
    y: Float,
    z: Float,
    yawRad: Float,
    pitchRad: Float,
    rollRad: Float,
    wheelSpinRad: Float,
    steerRad: Float,
    scale: Float,
  ) {
    GLES30.glUseProgram(carProgram)
    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, model.textureId)
    GLES30.glUniform1i(GLES30.glGetUniformLocation(carProgram, "uTex"), 0)
    GLES30.glUniform3fv(GLES30.glGetUniformLocation(carProgram, "uSunDir"), 1, sunDir, 0)
    GLES30.glUniform3f(GLES30.glGetUniformLocation(carProgram, "uCamPos"), physics.camX, physics.camY, physics.camZ)
    GLES30.glUniform1f(GLES30.glGetUniformLocation(carProgram, "uGloss"), 1.0f)

    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, x, y, z)
    Matrix.rotateM(modelMatrix, 0, yawRad * RAD_TO_DEG, 0f, 1f, 0f)
    Matrix.rotateM(modelMatrix, 0, pitchRad * RAD_TO_DEG, 1f, 0f, 0f)
    Matrix.rotateM(modelMatrix, 0, rollRad * RAD_TO_DEG, 0f, 0f, 1f)
    Matrix.scaleM(modelMatrix, 0, scale, scale, scale)

    for (part in model.parts) {
      System.arraycopy(modelMatrix, 0, childMatrix, 0, 16)
      Matrix.translateM(childMatrix, 0, part.tx, part.ty, part.tz)
      val lower = part.nodeName.lowercase()
      if ("wheel" in lower) {
        if ("front" in lower) {
          Matrix.rotateM(childMatrix, 0, steerRad * RAD_TO_DEG, 0f, 1f, 0f)
        }
        Matrix.rotateM(childMatrix, 0, wheelSpinRad * RAD_TO_DEG, 1f, 0f, 0f)
      }
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, childMatrix, 0)
      computeNormalMatrix(childMatrix, normalMatrix)

      GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(carProgram, "uMvp"), 1, false, mvpMatrix, 0)
      GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(carProgram, "uModel"), 1, false, childMatrix, 0)
      GLES30.glUniformMatrix3fv(GLES30.glGetUniformLocation(carProgram, "uNormMat"), 1, false, normalMatrix, 0)

      bindStaticInterleaved(part.vboId, part.iboId, carProgram, hasUv = true)
      GLES30.glDrawElements(GLES30.GL_TRIANGLES, part.indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
    }
    unbindBuffers()
  }

  private fun drawSimpleGlModel(model: GlModel, worldMat: FloatArray) {
    GLES30.glUseProgram(carProgram)
    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, model.textureId)
    GLES30.glUniform1i(GLES30.glGetUniformLocation(carProgram, "uTex"), 0)
    GLES30.glUniform3fv(GLES30.glGetUniformLocation(carProgram, "uSunDir"), 1, sunDir, 0)
    GLES30.glUniform3f(GLES30.glGetUniformLocation(carProgram, "uCamPos"), physics.camX, physics.camY, physics.camZ)
    GLES30.glUniform1f(GLES30.glGetUniformLocation(carProgram, "uGloss"), 0.15f)

    for (part in model.parts) {
      System.arraycopy(worldMat, 0, childMatrix, 0, 16)
      Matrix.translateM(childMatrix, 0, part.tx, part.ty, part.tz)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, childMatrix, 0)
      computeNormalMatrix(childMatrix, normalMatrix)

      GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(carProgram, "uMvp"), 1, false, mvpMatrix, 0)
      GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(carProgram, "uModel"), 1, false, childMatrix, 0)
      GLES30.glUniformMatrix3fv(GLES30.glGetUniformLocation(carProgram, "uNormMat"), 1, false, normalMatrix, 0)

      bindStaticInterleaved(part.vboId, part.iboId, carProgram, hasUv = true)
      GLES30.glDrawElements(GLES30.GL_TRIANGLES, part.indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
    }
    unbindBuffers()
  }

  private fun drawCarShadow(x: Float, y: Float, z: Float, yawRad: Float) {
    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, x, y + 0.04f, z)
    Matrix.rotateM(modelMatrix, 0, yawRad * RAD_TO_DEG, 0f, 1f, 0f)
    Matrix.scaleM(modelMatrix, 0, 1.55f, 1f, 2.85f)
    drawFxMesh(shadowMesh, modelMatrix, 0f, 0f, 0f, 0.72f)
  }

  private fun drawTwinNitroFlames(x: Float, y: Float, z: Float, yawRad: Float, pitchRad: Float, rollRad: Float) {
    val flicker = 0.85f + 0.35f * sin(elapsedSec * 58f)
    val lenScale = 1.6f * flicker
    for (side in floatArrayOf(-0.32f, 0.32f)) {
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, x, y, z)
      Matrix.rotateM(modelMatrix, 0, yawRad * RAD_TO_DEG, 0f, 1f, 0f)
      Matrix.rotateM(modelMatrix, 0, pitchRad * RAD_TO_DEG, 1f, 0f, 0f)
      Matrix.rotateM(modelMatrix, 0, rollRad * RAD_TO_DEG, 0f, 0f, 1f)
      Matrix.translateM(modelMatrix, 0, side, 0.42f, -2.35f)
      Matrix.scaleM(modelMatrix, 0, 0.24f, 0.24f, lenScale)
      drawFxMesh(flameMesh, modelMatrix, 0.22f, 0.90f, 1.0f, 0.92f)
    }
  }

  private fun drawTailLights(x: Float, y: Float, z: Float, yawRad: Float) {
    for (side in floatArrayOf(-0.68f, 0.68f)) {
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, x, y, z)
      Matrix.rotateM(modelMatrix, 0, yawRad * RAD_TO_DEG, 0f, 1f, 0f)
      Matrix.translateM(modelMatrix, 0, side, 0.68f, -2.32f)
      Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
      Matrix.scaleM(modelMatrix, 0, 0.35f, 1f, 0.22f)
      drawFxMesh(lightGlowMesh, modelMatrix, 1.0f, 0.16f, 0.12f, 0.9f)
    }
  }

  private fun drawFxMesh(mesh: StaticMesh, model: FloatArray, r: Float, g: Float, b: Float, a: Float) {
    GLES30.glUseProgram(fxProgram)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
    GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(fxProgram, "uMvp"), 1, false, mvpMatrix, 0)
    GLES30.glUniform4f(GLES30.glGetUniformLocation(fxProgram, "uColor"), r, g, b, a)
    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mesh.texId)
    GLES30.glUniform1i(GLES30.glGetUniformLocation(fxProgram, "uTex"), 0)

    bindStaticInterleaved(mesh.vbo, mesh.ibo, fxProgram, hasUv = true)
    GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
    unbindBuffers()
  }

  private fun bindStaticInterleaved(vbo: Int, ibo: Int, program: Int, hasUv: Boolean) {
    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
    GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
    val stride = 8 * 4
    val aPos = GLES30.glGetAttribLocation(program, "aPos")
    val aNor = GLES30.glGetAttribLocation(program, "aNor")
    val aUv = GLES30.glGetAttribLocation(program, "aUv")

    if (aPos >= 0) {
      GLES30.glEnableVertexAttribArray(aPos)
      GLES30.glVertexAttribPointer(aPos, 3, GLES30.GL_FLOAT, false, stride, 0)
    }
    if (aNor >= 0) {
      GLES30.glEnableVertexAttribArray(aNor)
      GLES30.glVertexAttribPointer(aNor, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
    }
    if (hasUv && aUv >= 0) {
      GLES30.glEnableVertexAttribArray(aUv)
      GLES30.glVertexAttribPointer(aUv, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
    }
  }

  private fun unbindBuffers() {
    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
  }

  // --- Geometry Builders ---

  private fun buildSkyDomeMesh(): StaticMesh {
    val rings = 12
    val sectors = 24
    val radius = 1100f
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
    return uploadMesh(verts.toFloatArray(), idxs.toShortArray(), 0)
  }

  private fun buildGroundMesh(grassTex: Int): StaticMesh {
    val half = 750f
    val y = -0.18f
    val uv = 48f
    val verts =
      floatArrayOf(
        -half, y, -half, 0f, 1f, 0f, 0f, 0f,
        half, y, -half, 0f, 1f, 0f, uv, 0f,
        half, y, half, 0f, 1f, 0f, uv, uv,
        -half, y, half, 0f, 1f, 0f, 0f, uv,
      )
    val idxs = shortArrayOf(0, 2, 1, 0, 3, 2)
    return uploadMesh(verts, idxs, grassTex)
  }

  private fun buildTrackRoadMesh(diffTex: Int, norTex: Int): StaticMesh {
    val samples = physics.track.samples
    val n = samples.size
    val hw = RaceTrack.ROAD_HALF_WIDTH
    val verts = FloatArray((n + 1) * 2 * 8)
    val idxs = ShortArray(n * 6)

    for (i in 0..n) {
      val s = samples[i % n]
      val distV = if (i == n) physics.track.totalLength / 10f else s.sDist / 10f
      val lx = s.x - s.rx * hw
      val ly = s.y - s.ry * hw + 0.01f
      val lz = s.z - s.rz * hw
      val rx = s.x + s.rx * hw
      val ry = s.y + s.ry * hw + 0.01f
      val rz = s.z + s.rz * hw

      val base = i * 16
      // Left edge (u=0)
      verts[base + 0] = lx; verts[base + 1] = ly; verts[base + 2] = lz
      verts[base + 3] = s.nx; verts[base + 4] = s.ny; verts[base + 5] = s.nz
      verts[base + 6] = 0f; verts[base + 7] = distV
      // Right edge (u=1)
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
      idxs[o + 0] = v0; idxs[o + 1] = v2; idxs[o + 2] = v1
      idxs[o + 3] = v1; idxs[o + 4] = v2; idxs[o + 5] = v3
    }
    return uploadMesh(verts, idxs, diffTex, normalTexId = norTex, useRoadShader = true)
  }

  private fun buildTrackCurbMesh(curbTex: Int): StaticMesh {
    val samples = physics.track.samples
    val n = samples.size
    val inner = RaceTrack.ROAD_HALF_WIDTH - 0.05f
    val outer = RaceTrack.ROAD_HALF_WIDTH + RaceTrack.CURB_WIDTH
    val verts = ArrayList<Float>()
    val idxs = ArrayList<Short>()

    for (side in floatArrayOf(-1f, 1f)) {
      val baseVertex = (verts.size / 8)
      for (i in 0..n) {
        val s = samples[i % n]
        val vCoord = if (i == n) physics.track.totalLength / 3.2f else s.sDist / 3.2f
        val x0 = s.x + s.rx * side * inner
        val y0 = s.y + s.ry * side * inner + 0.025f
        val z0 = s.z + s.rz * side * inner
        val x1 = s.x + s.rx * side * outer
        val y1 = s.y + s.ry * side * outer + 0.06f
        val z1 = s.z + s.rz * side * outer
        verts.addAll(listOf(x0, y0, z0, s.nx, s.ny, s.nz, 0f, vCoord))
        verts.addAll(listOf(x1, y1, z1, s.nx, s.ny, s.nz, 1f, vCoord))
      }
      for (i in 0 until n) {
        val a = (baseVertex + i * 2).toShort()
        val b = (baseVertex + i * 2 + 1).toShort()
        val c = (baseVertex + i * 2 + 2).toShort()
        val d = (baseVertex + i * 2 + 3).toShort()
        if (side > 0f) {
          idxs.addAll(listOf(a, c, b, b, c, d))
        } else {
          idxs.addAll(listOf(a, b, c, b, d, c))
        }
      }
    }
    return uploadMesh(verts.toFloatArray(), idxs.toShortArray(), curbTex)
  }

  private fun buildTrackWallMesh(concreteTex: Int): StaticMesh {
    val samples = physics.track.samples
    val n = samples.size
    val wallDist = RaceTrack.WALL_HALF_WIDTH
    val wallHeight = 1.25f
    val verts = ArrayList<Float>()
    val idxs = ArrayList<Short>()

    for (side in floatArrayOf(-1f, 1f)) {
      val baseVertex = verts.size / 8
      for (i in 0..n) {
        val s = samples[i % n]
        val u = if (i == n) physics.track.totalLength / 6f else s.sDist / 6f
        val x = s.x + s.rx * side * wallDist
        val y = s.y + s.ry * side * wallDist - 0.1f
        val z = s.z + s.rz * side * wallDist
        val nx = -s.rx * side
        val nz = -s.rz * side
        verts.addAll(listOf(x, y, z, nx, 0.2f, nz, u, 1f))
        verts.addAll(listOf(x, y + wallHeight, z, nx, 0.2f, nz, u, 0f))
      }
      for (i in 0 until n) {
        val a = (baseVertex + i * 2).toShort()
        val b = (baseVertex + i * 2 + 1).toShort()
        val c = (baseVertex + i * 2 + 2).toShort()
        val d = (baseVertex + i * 2 + 3).toShort()
        if (side > 0f) {
          idxs.addAll(listOf(a, b, c, b, d, c))
        } else {
          idxs.addAll(listOf(a, c, b, b, c, d))
        }
      }
    }
    return uploadMesh(verts.toFloatArray(), idxs.toShortArray(), concreteTex)
  }

  private fun buildStartGantryMesh(checkerTex: Int): StaticMesh {
    val s = physics.track.sampleAtDistance(4f)
    val hw = RaceTrack.ROAD_HALF_WIDTH + 1.2f
    val verts = ArrayList<Float>()
    val idxs = ArrayList<Short>()

    fun addBox(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, uScale: Float, vScale: Float) {
      val b = verts.size / 8
      val px = s.rx * sx
      val pz = s.rz * sx
      val fx = s.tx * sz
      val fz = s.tz * sz
      // Front face (facing incoming cars along -tangent) & Back face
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
        val fb = verts.size / 8
        val c0 = corners[f[0]]
        val c1 = corners[f[1]]
        val c2 = corners[f[2]]
        val c3 = corners[f[3]]
        verts.addAll(listOf(c0[0], c0[1], c0[2], 0f, 1f, 0f, 0f, vScale))
        verts.addAll(listOf(c1[0], c1[1], c1[2], 0f, 1f, 0f, uScale, vScale))
        verts.addAll(listOf(c2[0], c2[1], c2[2], 0f, 1f, 0f, uScale, 0f))
        verts.addAll(listOf(c3[0], c3[1], c3[2], 0f, 1f, 0f, 0f, 0f))
        idxs.addAll(listOf(fb.toShort(), (fb + 1).toShort(), (fb + 2).toShort(), fb.toShort(), (fb + 2).toShort(), (fb + 3).toShort()))
      }
      @Suppress("UNUSED_VARIABLE")
      val unused = b
    }

    // Left pillar, right pillar, overhead checkered banner
    addBox(s.x - s.rx * hw, s.y + 3.0f, s.z - s.rz * hw, 0.55f, 3.2f, 0.55f, 1f, 4f)
    addBox(s.x + s.rx * hw, s.y + 3.0f, s.z + s.rz * hw, 0.55f, 3.2f, 0.55f, 1f, 4f)
    addBox(s.x, s.y + 5.6f, s.z, hw + 0.6f, 0.85f, 0.6f, 8f, 1f)
    // Crisp checkered start/finish stripe embedded slightly above asphalt
    addBox(s.x, s.y + 0.025f, s.z, RaceTrack.ROAD_HALF_WIDTH, 0.01f, 1.3f, 8f, 1f)

    return uploadMesh(verts.toFloatArray(), idxs.toShortArray(), checkerTex)
  }

  private fun buildUnitPadMesh(texId: Int): StaticMesh {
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

  private fun buildFlameConeMesh(texId: Int): StaticMesh {
    val segs = 10
    val verts = ArrayList<Float>()
    val idxs = ArrayList<Short>()
    // Tip at z = -1.0, base circle at z = 0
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

  private fun uploadMesh(
    verts: FloatArray,
    idxs: ShortArray,
    texId: Int,
    normalTexId: Int = 0,
    useRoadShader: Boolean = false,
  ): StaticMesh {
    val ids = IntArray(2)
    GLES30.glGenBuffers(2, ids, 0)
    val vBuf: FloatBuffer = GlbLoader.toFloatBuffer(verts)
    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, ids[0])
    GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, vBuf, GLES30.GL_STATIC_DRAW)

    val iBuf: ShortBuffer = GlbLoader.toShortBuffer(idxs)
    GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ids[1])
    GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, idxs.size * 2, iBuf, GLES30.GL_STATIC_DRAW)
    unbindBuffers()
    return StaticMesh(ids[0], ids[1], idxs.size, texId, normalTexId, useRoadShader)
  }

  // --- Procedural + Asset Textures ---

  private fun loadAssetTexture(path: String, repeat: Boolean): Int {
    val opts = BitmapFactory.Options().apply { inScaled = false }
    val bmp = context.assets.open(path).use { BitmapFactory.decodeStream(it, null, opts) }
    return uploadBitmapTexture(requireNotNull(bmp) { "Failed to decode $path" }, repeat)
  }

  private fun createCurbTexture(): Int {
    val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    for (y in 0 until 64) {
      val isRed = y < 32
      val col = if (isRed) Color.rgb(225, 29, 72) else Color.rgb(245, 247, 250)
      for (x in 0 until 64) bmp.setPixel(x, y, col)
    }
    return uploadBitmapTexture(bmp, repeat = true)
  }

  private fun createCheckerTexture(): Int {
    val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    for (y in 0 until 64) {
      for (x in 0 until 64) {
        val white = ((x / 32) + (y / 32)) % 2 == 0
        bmp.setPixel(x, y, if (white) Color.rgb(245, 247, 250) else Color.rgb(22, 26, 36))
      }
    }
    return uploadBitmapTexture(bmp, repeat = true)
  }

  private fun createNitroPadTexture(): Int {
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

  private fun createRadialTexture(r: Int, g: Int, b: Int, maxAlpha: Int): Int {
    val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    for (y in 0 until 64) {
      for (x in 0 until 64) {
        val dx = (x - 31.5f) / 31.5f
        val dy = (y - 31.5f) / 31.5f
        val d = kotlin.math.sqrt(dx * dx + dy * dy).coerceIn(0f, 1f)
        val a = ((1f - d) * (1f - d) * maxAlpha).toInt().coerceIn(0, 255)
        bmp.setPixel(x, y, Color.argb(a, r, g, b))
      }
    }
    return uploadBitmapTexture(bmp, repeat = false)
  }

  private fun createFlameTexture(): Int {
    val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    for (y in 0 until 64) {
      val v = y / 63f // 0 = base at exhaust, 1 = tip
      val fade = (1f - v)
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

  private fun computeNormalMatrix(m: FloatArray, out: FloatArray) {
    out[0] = m[0]; out[1] = m[1]; out[2] = m[2]
    out[3] = m[4]; out[4] = m[5]; out[5] = m[6]
    out[6] = m[8]; out[7] = m[9]; out[8] = m[10]
  }

  private fun linkProgram(vertSrc: String, fragSrc: String): Int {
    val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
    val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
    val prog = GLES30.glCreateProgram()
    GLES30.glAttachShader(prog, vs)
    GLES30.glAttachShader(prog, fs)
    GLES30.glLinkProgram(prog)
    return prog
  }

  private fun compileShader(type: Int, src: String): Int {
    val shader = GLES30.glCreateShader(type)
    GLES30.glShaderSource(shader, src)
    GLES30.glCompileShader(shader)
    return shader
  }

  companion object {
    private const val RAD_TO_DEG = (180.0 / PI).toFloat()

    private const val SKY_VERT = """#version 300 es
      layout(location = 0) in vec3 aPos;
      layout(location = 1) in vec3 aNor;
      uniform mat4 uMvp;
      out vec3 vDir;
      void main() {
        vDir = normalize(aPos);
        gl_Position = uMvp * vec4(aPos, 1.0);
      }
    """

    private const val SKY_FRAG = """#version 300 es
      precision mediump float;
      in vec3 vDir;
      uniform vec3 uSunDir;
      out vec4 fragColor;
      void main() {
        vec3 d = normalize(vDir);
        float h = clamp(d.y, 0.0, 1.0);
        vec3 zenith = vec3(0.05, 0.11, 0.24);
        vec3 midSky = vec3(0.18, 0.34, 0.56);
        vec3 horizon = vec3(0.95, 0.55, 0.28);
        vec3 col = mix(horizon, midSky, smoothstep(0.0, 0.26, h));
        col = mix(col, zenith, smoothstep(0.22, 0.82, h));
        float sunDot = max(dot(d, normalize(uSunDir)), 0.0);
        col += vec3(1.0, 0.72, 0.42) * pow(sunDot, 12.0) * 0.45;
        col += vec3(1.0, 0.95, 0.85) * smoothstep(0.996, 0.9992, sunDot) * 1.4;
        fragColor = vec4(col, 1.0);
      }
    """

    private const val WORLD_VERT = """#version 300 es
      layout(location = 0) in vec3 aPos;
      layout(location = 1) in vec3 aNor;
      layout(location = 2) in vec2 aUv;
      uniform mat4 uMvp;
      uniform mat4 uModel;
      out vec3 vWorldPos;
      out vec3 vNormal;
      out vec2 vUv;
      void main() {
        vec4 wp = uModel * vec4(aPos, 1.0);
        vWorldPos = wp.xyz;
        vNormal = normalize(aNor);
        vUv = aUv;
        gl_Position = uMvp * vec4(aPos, 1.0);
      }
    """

    private const val WORLD_FRAG = """#version 300 es
      precision mediump float;
      in vec3 vWorldPos;
      in vec3 vNormal;
      in vec2 vUv;
      uniform sampler2D uTex;
      uniform sampler2D uNorTex;
      uniform vec3 uSunDir;
      uniform vec3 uCamPos;
      uniform int uIsRoad;
      out vec4 fragColor;
      void main() {
        vec2 texUv = (uIsRoad == 1) ? vec2(vUv.x * 2.5, vUv.y) : vUv;
        vec3 albedo = texture(uTex, texUv).rgb;
        vec3 n = normalize(vNormal);
        float specStrength = 0.08;

        if (uIsRoad == 1) {
          vec3 nmap = texture(uNorTex, texUv).rgb * 2.0 - 1.0;
          n = normalize(vNormal + vec3(nmap.x * 0.35, 0.0, nmap.y * 0.35));
          // Darken subtle racing groove in center and crisp white edge lines
          float edgeDist = abs(vUv.x - 0.5) * 2.0;
          float centerDash = step(0.985, 1.0 - edgeDist) * step(0.45, fract(vUv.y * 0.8));
          float edgeLine = smoothstep(0.915, 0.935, edgeDist) * (1.0 - smoothstep(0.955, 0.975, edgeDist));
          float groove = 1.0 - 0.14 * exp(-edgeDist * edgeDist * 4.5);
          albedo *= groove;
          albedo = mix(albedo, vec3(0.94, 0.96, 0.98), clamp(edgeLine + centerDash * 0.45, 0.0, 1.0));
          specStrength = 0.34;
        }

        vec3 sun = normalize(uSunDir);
        vec3 viewDir = normalize(uCamPos - vWorldPos);
        vec3 halfDir = normalize(sun + viewDir);
        float ndotl = max(dot(n, sun), 0.0);
        float spec = pow(max(dot(n, halfDir), 0.0), 40.0) * specStrength;

        vec3 skyAmbient = vec3(0.28, 0.35, 0.48);
        vec3 sunLight = vec3(1.05, 0.88, 0.72) * ndotl;
        vec3 color = albedo * (skyAmbient + sunLight) + vec3(1.0, 0.84, 0.65) * spec;

        float dist = length(uCamPos - vWorldPos);
        float fog = 1.0 - exp(-pow(dist * 0.0028, 1.6));
        vec3 fogColor = vec3(0.56, 0.43, 0.44);
        color = mix(color, fogColor, clamp(fog, 0.0, 0.92));
        fragColor = vec4(color, 1.0);
      }
    """

    private const val CAR_VERT = """#version 300 es
      layout(location = 0) in vec3 aPos;
      layout(location = 1) in vec3 aNor;
      layout(location = 2) in vec2 aUv;
      uniform mat4 uMvp;
      uniform mat4 uModel;
      uniform mat3 uNormMat;
      out vec3 vWorldPos;
      out vec3 vNormal;
      out vec2 vUv;
      void main() {
        vec4 wp = uModel * vec4(aPos, 1.0);
        vWorldPos = wp.xyz;
        vNormal = normalize(uNormMat * aNor);
        vUv = aUv;
        gl_Position = uMvp * vec4(aPos, 1.0);
      }
    """

    private const val CAR_FRAG = """#version 300 es
      precision mediump float;
      in vec3 vWorldPos;
      in vec3 vNormal;
      in vec2 vUv;
      uniform sampler2D uTex;
      uniform vec3 uSunDir;
      uniform vec3 uCamPos;
      uniform float uGloss;
      out vec4 fragColor;
      void main() {
        vec3 albedo = texture(uTex, vUv).rgb;
        vec3 n = normalize(vNormal);
        vec3 sun = normalize(uSunDir);
        vec3 viewDir = normalize(uCamPos - vWorldPos);
        vec3 halfDir = normalize(sun + viewDir);

        float ndotl = max(dot(n, sun), 0.0);
        float hemi = 0.5 + 0.5 * n.y;
        vec3 ambient = mix(vec3(0.18, 0.16, 0.18), vec3(0.36, 0.46, 0.62), hemi);
        float spec = pow(max(dot(n, halfDir), 0.0), 64.0) * (0.65 * uGloss);
        float fresnel = pow(1.0 - max(dot(n, viewDir), 0.0), 3.2) * (0.42 * uGloss);
        vec3 skyBounce = mix(vec3(0.95, 0.58, 0.34), vec3(0.45, 0.75, 1.0), hemi);

        vec3 color = albedo * (ambient + vec3(1.08, 0.92, 0.76) * ndotl)
                   + vec3(1.0, 0.92, 0.80) * spec
                   + skyBounce * fresnel;

        float dist = length(uCamPos - vWorldPos);
        float fog = 1.0 - exp(-pow(dist * 0.0026, 1.6));
        color = mix(color, vec3(0.56, 0.43, 0.44), clamp(fog, 0.0, 0.85));
        fragColor = vec4(color, 1.0);
      }
    """

    private const val FX_VERT = """#version 300 es
      layout(location = 0) in vec3 aPos;
      layout(location = 2) in vec2 aUv;
      uniform mat4 uMvp;
      out vec2 vUv;
      void main() {
        vUv = aUv;
        gl_Position = uMvp * vec4(aPos, 1.0);
      }
    """

    private const val FX_FRAG = """#version 300 es
      precision mediump float;
      in vec2 vUv;
      uniform sampler2D uTex;
      uniform vec4 uColor;
      out vec4 fragColor;
      void main() {
        vec4 tex = texture(uTex, vUv);
        fragColor = tex * uColor;
      }
    """
  }
}
