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
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class RaceGlRenderer(
  private val context: Context,
  private val physics: RacePhysics,
  private val input: RaceInputState,
  private val audio: RaceAudio,
  private val onHudUpdate: (RaceHudSnapshot) -> Unit,
) : GLSurfaceView.Renderer {

  private var skyProgram = 0
  private var shadowProgram = 0
  private var worldProgram = 0
  private var pbrProgram = 0
  private var fxProgram = 0

  // Cached uniform locations for tight per-frame loops
  private var uSkyMvp = 0
  private var uSkySun = 0

  private var uShadLightMvp = 0
  private var uShadTex = 0
  private var uShadAlpha = 0

  private var uWorldMvp = 0
  private var uWorldModel = 0
  private var uWorldLightVp = 0
  private var uWorldTex = 0
  private var uWorldNorTex = 0
  private var uWorldRoughTex = 0
  private var uWorldShadowMap = 0
  private var uWorldSunDir = 0
  private var uWorldCamPos = 0
  private var uWorldSurfaceMode = 0
  private var uWorldHasShadows = 0

  private var uPbrMvp = 0
  private var uPbrModel = 0
  private var uPbrNormMat = 0
  private var uPbrLightVp = 0
  private var uPbrBaseTex = 0
  private var uPbrMrTex = 0
  private var uPbrNorTex = 0
  private var uPbrShadowMap = 0
  private var uPbrHasBaseTex = 0
  private var uPbrHasMrTex = 0
  private var uPbrHasNorTex = 0
  private var uPbrHasShadows = 0
  private var uPbrBaseColor = 0
  private var uPbrMetallic = 0
  private var uPbrRoughness = 0
  private var uPbrEmissive = 0
  private var uPbrSunDir = 0
  private var uPbrCamPos = 0

  private var uFxMvp = 0
  private var uFxTex = 0
  private var uFxColor = 0

  // Shadow map FBO (2048 x 2048 depth)
  private var shadowFbo = 0
  private var shadowDepthTex = 0
  private var shadowsSupported = false

  private lateinit var skyMesh: WorldMesh
  private lateinit var mountainMesh: WorldMesh
  private lateinit var groundMesh: WorldMesh
  private lateinit var roadMesh: WorldMesh
  private lateinit var curbMesh: WorldMesh
  private lateinit var wallMesh: WorldMesh
  private lateinit var gantryMesh: WorldMesh
  private lateinit var pineTrunkMesh: WorldMesh
  private lateinit var pineFoliageMesh: WorldMesh
  private lateinit var padMesh: WorldMesh
  private lateinit var shadowMesh: WorldMesh
  private lateinit var flameMesh: WorldMesh
  private lateinit var lightGlowMesh: WorldMesh

  private val modelCache = HashMap<String, GlModel>()
  private var barrierModel: GlModel? = null
  private var lampModel: GlModel? = null

  private val projMatrix = FloatArray(16)
  private val viewMatrix = FloatArray(16)
  private val vpMatrix = FloatArray(16)
  private val lightViewMatrix = FloatArray(16)
  private val lightProjMatrix = FloatArray(16)
  private val lightVpMatrix = FloatArray(16)
  private val lightMvpMatrix = FloatArray(16)

  private val modelMatrix = FloatArray(16)
  private val childMatrix = FloatArray(16)
  private val wheelMat = FloatArray(16)
  private val mvpMatrix = FloatArray(16)
  private val normalMatrix = FloatArray(9)

  private var lastFrameNs = 0L
  private var hudAccumSec = 0f
  private var elapsedSec = 0f
  private var viewportWidth = 1280
  private var viewportHeight = 720
  private var viewportAspect = 1.77f

  private val sunDir = floatArrayOf(0.56f, 0.38f, 0.73f)

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES30.glClearColor(0.06f, 0.09f, 0.16f, 1f)
    GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    GLES30.glEnable(GLES30.GL_CULL_FACE)
    GLES30.glCullFace(GLES30.GL_BACK)

    skyProgram = RaceShaders.linkProgram(RaceShaders.SKY_VERT, RaceShaders.SKY_FRAG, "sky")
    shadowProgram = RaceShaders.linkProgram(RaceShaders.SHADOW_VERT, RaceShaders.SHADOW_FRAG, "shadow")
    worldProgram = RaceShaders.linkProgram(RaceShaders.WORLD_VERT, RaceShaders.WORLD_FRAG, "world")
    pbrProgram = RaceShaders.linkProgram(RaceShaders.PBR_VERT, RaceShaders.PBR_FRAG, "pbr")
    fxProgram = RaceShaders.linkProgram(RaceShaders.FX_VERT, RaceShaders.FX_FRAG, "fx")
    cacheUniformLocations()
    initShadowFramebuffer()

    val asphaltDiff = TrackMeshBuilder.loadAssetTexture(context, "textures/asphalt_diff.jpg", repeat = true)
    val asphaltNor = TrackMeshBuilder.loadAssetTexture(context, "textures/asphalt_nor.jpg", repeat = true)
    val asphaltRough = TrackMeshBuilder.loadAssetTexture(context, "textures/asphalt_rough.jpg", repeat = true)
    val grassDiff = TrackMeshBuilder.loadAssetTexture(context, "textures/grass_diff.jpg", repeat = true)
    val grassNor = TrackMeshBuilder.loadAssetTexture(context, "textures/grass_nor.jpg", repeat = true)
    val concreteDiff = TrackMeshBuilder.loadAssetTexture(context, "textures/concrete_diff.jpg", repeat = true)
    val concreteNor = TrackMeshBuilder.loadAssetTexture(context, "textures/concrete_nor.jpg", repeat = true)
    val pineBarkTex = TrackMeshBuilder.loadAssetTexture(context, "textures/pine_bark.jpg", repeat = true)
    val pineTwigTex = TrackMeshBuilder.loadAssetTexture(context, "textures/pine_twig.png", repeat = false)

    val curbTex = TrackMeshBuilder.createCurbTexture()
    val checkerTex = TrackMeshBuilder.createCheckerTexture()
    val nitroPadTex = TrackMeshBuilder.createNitroPadTexture()
    val shadowTex = TrackMeshBuilder.createRadialTexture(0, 0, 0, 160)
    val flameTex = TrackMeshBuilder.createFlameTexture()
    val tailTex = TrackMeshBuilder.createRadialTexture(255, 42, 32, 225)

    skyMesh = TrackMeshBuilder.buildSkyDomeMesh()
    mountainMesh = TrackMeshBuilder.buildDistantMountainsMesh()
    groundMesh = TrackMeshBuilder.buildGroundMesh(grassDiff, grassNor)
    roadMesh = TrackMeshBuilder.buildTrackRoadMesh(physics.track, asphaltDiff, asphaltNor, asphaltRough)
    curbMesh = TrackMeshBuilder.buildTrackCurbMesh(physics.track, curbTex)
    wallMesh = TrackMeshBuilder.buildTrackWallMesh(physics.track, concreteDiff, concreteNor)
    gantryMesh = TrackMeshBuilder.buildStartGantryMesh(physics.track, checkerTex)
    pineTrunkMesh = TrackMeshBuilder.buildPineTrunkMesh(pineBarkTex)
    pineFoliageMesh = TrackMeshBuilder.buildPineFoliageMesh(pineTwigTex)
    padMesh = TrackMeshBuilder.buildUnitPadMesh(nitroPadTex)
    shadowMesh = TrackMeshBuilder.buildUnitPadMesh(shadowTex)
    flameMesh = TrackMeshBuilder.buildFlameConeMesh(flameTex)
    lightGlowMesh = TrackMeshBuilder.buildUnitPadMesh(tailTex)

    CarType.entries.forEach { car ->
      modelCache.getOrPut(car.assetPath) { GlbLoader.loadGlb(context.assets, car.assetPath) }
    }
    barrierModel = GlbLoader.loadGlb(context.assets, "models/barrier.glb")
    lampModel = GlbLoader.loadGlb(context.assets, "models/lamp.glb")

    lastFrameNs = System.nanoTime()
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    viewportWidth = width.coerceAtLeast(1)
    viewportHeight = height.coerceAtLeast(1)
    viewportAspect = viewportWidth.toFloat() / viewportHeight.toFloat()
    GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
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
      else (abs(physics.forwardSpeedMs) / physics.selectedCar.nitroMaxSpeedMs).coerceIn(0.08f, 1.0f)
    audio.updateEngine(rpmNorm, physics.nitroActive, isMovingAudio)

    hudAccumSec += dt
    if (hudAccumSec >= 0.04f) {
      hudAccumSec = 0f
      onHudUpdate(physics.snapshot(audio.soundEnabled, input.autoAccelerate))
    }

    val rivalType = if (physics.selectedCar == CarType.AETHER_CONCEPT) CarType.CORSA_F458 else CarType.AETHER_CONCEPT

    // Update orthographic sun light frustum centered on player car
    updateLightMatrix()
    if (shadowsSupported) {
      renderShadowPass(rivalType)
    }

    // Restore main framebuffer & viewport
    GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

    val shakeX = if (physics.nitroActive) sin(elapsedSec * 52f) * 0.032f else 0f
    val shakeY = if (physics.nitroActive) cos(elapsedSec * 61f) * 0.022f else 0f

    Matrix.perspectiveM(projMatrix, 0, physics.camFovDeg, viewportAspect, 0.30f, 1450f)
    Matrix.setLookAtM(
      viewMatrix, 0,
      physics.camX + shakeX, physics.camY + shakeY, physics.camZ,
      physics.camLookX, physics.camLookY, physics.camLookZ,
      0f, 1f, 0f,
    )
    Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

    // 1. Sunset Sky Dome
    drawSkyDome()

    // 2. Distant Mountains + Ground + Asphalt Road + Curbs + 3D Walls + Start Gantry
    Matrix.setIdentityM(modelMatrix, 0)
    drawWorldMesh(mountainMesh, modelMatrix)
    drawWorldMesh(groundMesh, modelMatrix)
    drawWorldMesh(roadMesh, modelMatrix)
    drawWorldMesh(curbMesh, modelMatrix)
    drawWorldMesh(wallMesh, modelMatrix)
    drawWorldMesh(gantryMesh, modelMatrix)

    // 3. Trackside Pine Trees (textured bark + alpha-cutout pine boughs), Poly Haven Barriers & Lamps
    for (prop in physics.track.props) {
      val dx = prop.x - physics.camX
      val dz = prop.z - physics.camZ
      if (dx * dx + dz * dz > 240f * 240f) continue
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, prop.x, prop.y, prop.z)
      Matrix.rotateM(modelMatrix, 0, prop.yawRad * RAD_TO_DEG, 0f, 1f, 0f)
      Matrix.scaleM(modelMatrix, 0, prop.scale, prop.scale, prop.scale)
      when (prop.kind) {
        PropKind.PINE_TREE -> {
          drawWorldMesh(pineTrunkMesh, modelMatrix)
          GLES30.glDisable(GLES30.GL_CULL_FACE)
          drawWorldMesh(pineFoliageMesh, modelMatrix)
          GLES30.glEnable(GLES30.GL_CULL_FACE)
        }
        PropKind.BARRIER -> barrierModel?.let { drawSimplePbrModel(it, modelMatrix) }
        PropKind.LAMP -> lampModel?.let { drawSimplePbrModel(it, modelMatrix, lampBulbGlow = true) }
      }
    }

    // 4. Glowing Nitro Pads & Soft Ground Contact Shadows
    GLES30.glEnable(GLES30.GL_BLEND)
    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
    GLES30.glDepthMask(false)
    val pulse = 0.85f + 0.25f * sin(elapsedSec * 7f)
    for (pad in physics.track.nitroPads) {
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, pad.x, pad.y + 0.06f, pad.z)
      Matrix.rotateM(modelMatrix, 0, pad.yawRad * RAD_TO_DEG, 0f, 1f, 0f)
      Matrix.scaleM(modelMatrix, 0, 2.2f * pulse, 1f, 3.8f * pulse)
      drawFxMesh(padMesh, modelMatrix, 0.15f, 0.92f, 1.0f, 0.85f)
    }

    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
    drawCarShadow(physics.carX, physics.carY, physics.carZ, physics.carYaw)
    if (physics.phase != RacePhase.GARAGE) {
      drawCarShadow(physics.rivalX, physics.rivalY, physics.rivalZ, physics.rivalYaw)
    }
    GLES30.glDepthMask(true)
    GLES30.glDisable(GLES30.GL_BLEND)

    // 5. Player Car & Rival Pace Car (Multi-Material GGX PBR + Steering/Spinning Wheels)
    modelCache[physics.selectedCar.assetPath]?.let { model ->
      drawCarModelPbr(
        carType = physics.selectedCar,
        model = model,
        x = physics.carX,
        y = physics.carY,
        z = physics.carZ,
        yawRad = physics.carYaw,
        pitchRad = physics.carPitch,
        rollRad = physics.carRoll,
        wheelSpinRad = physics.wheelSpinRad,
        steerRad = physics.steerVisualRad,
        braking = physics.brakingActive,
      )
    }

    if (physics.phase != RacePhase.GARAGE) {
      modelCache[rivalType.assetPath]?.let { rivalModel ->
        drawCarModelPbr(
          carType = rivalType,
          model = rivalModel,
          x = physics.rivalX,
          y = physics.rivalY,
          z = physics.rivalZ,
          yawRad = physics.rivalYaw,
          pitchRad = 0f,
          rollRad = physics.rivalRoll,
          wheelSpinRad = physics.rivalWheelSpinRad,
          steerRad = 0f,
          braking = false,
        )
      }
    }

    // 6. Additive Twin Nitro Exhaust Flames & Brake Taillight Bloom
    GLES30.glEnable(GLES30.GL_BLEND)
    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
    GLES30.glDepthMask(false)
    GLES30.glDisable(GLES30.GL_CULL_FACE)

    if (physics.nitroActive) {
      drawTwinNitroFlames(
        physics.selectedCar.exhaustZ * CAR_SCALE,
        physics.carX, physics.carY, physics.carZ,
        physics.carYaw, physics.carPitch, physics.carRoll,
      )
    }
    if (physics.phase != RacePhase.GARAGE && physics.rivalNitroActive) {
      drawTwinNitroFlames(
        rivalType.exhaustZ * CAR_SCALE,
        physics.rivalX, physics.rivalY, physics.rivalZ,
        physics.rivalYaw, 0f, physics.rivalRoll,
      )
    }
    if (physics.brakingActive) {
      drawTailLights(
        physics.selectedCar.exhaustZ * CAR_SCALE,
        physics.carX, physics.carY, physics.carZ, physics.carYaw,
      )
    }

    GLES30.glEnable(GLES30.GL_CULL_FACE)
    GLES30.glDepthMask(true)
    GLES30.glDisable(GLES30.GL_BLEND)
  }

  private fun updateLightMatrix() {
    val tx = physics.carX
    val ty = physics.carY
    val tz = physics.carZ
    val len = kotlin.math.sqrt(sunDir[0] * sunDir[0] + sunDir[1] * sunDir[1] + sunDir[2] * sunDir[2])
    val lx = tx + (sunDir[0] / len) * 72f
    val ly = ty + (sunDir[1] / len) * 72f
    val lz = tz + (sunDir[2] / len) * 72f
    Matrix.setLookAtM(lightViewMatrix, 0, lx, ly, lz, tx, ty, tz, 0f, 1f, 0f)
    Matrix.orthoM(lightProjMatrix, 0, -52f, 52f, -52f, 52f, 6f, 160f)
    Matrix.multiplyMM(lightVpMatrix, 0, lightProjMatrix, 0, lightViewMatrix, 0)
  }

  private fun renderShadowPass(rivalType: CarType) {
    GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
    GLES30.glViewport(0, 0, SHADOW_MAP_SIZE, SHADOW_MAP_SIZE)
    GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
    GLES30.glUseProgram(shadowProgram)
    GLES30.glCullFace(GLES30.GL_FRONT)

    Matrix.setIdentityM(modelMatrix, 0)
    drawShadowMesh(gantryMesh, modelMatrix, alphaCutout = false)
    drawShadowMesh(wallMesh, modelMatrix, alphaCutout = false)

    for (prop in physics.track.props) {
      val dx = prop.x - physics.carX
      val dz = prop.z - physics.carZ
      if (dx * dx + dz * dz > 60f * 60f) continue
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, prop.x, prop.y, prop.z)
      Matrix.rotateM(modelMatrix, 0, prop.yawRad * RAD_TO_DEG, 0f, 1f, 0f)
      Matrix.scaleM(modelMatrix, 0, prop.scale, prop.scale, prop.scale)
      when (prop.kind) {
        PropKind.PINE_TREE -> {
          drawShadowMesh(pineTrunkMesh, modelMatrix, alphaCutout = false)
          GLES30.glDisable(GLES30.GL_CULL_FACE)
          drawShadowMesh(pineFoliageMesh, modelMatrix, alphaCutout = true)
          GLES30.glEnable(GLES30.GL_CULL_FACE)
        }
        PropKind.BARRIER -> barrierModel?.let { drawShadowModel(it, modelMatrix) }
        PropKind.LAMP -> lampModel?.let { drawShadowModel(it, modelMatrix) }
      }
    }

    // Player & Rival Cars into Shadow Map
    modelCache[physics.selectedCar.assetPath]?.let { model ->
      buildCarWorldMatrix(physics.carX, physics.carY, physics.carZ, physics.carYaw, physics.carPitch, physics.carRoll)
      drawCarShadowPass(model, physics.wheelSpinRad, physics.steerVisualRad)
    }
    if (physics.phase != RacePhase.GARAGE) {
      modelCache[rivalType.assetPath]?.let { rivalModel ->
        buildCarWorldMatrix(physics.rivalX, physics.rivalY, physics.rivalZ, physics.rivalYaw, 0f, physics.rivalRoll)
        drawCarShadowPass(rivalModel, physics.rivalWheelSpinRad, 0f)
      }
    }

    GLES30.glCullFace(GLES30.GL_BACK)
  }

  private fun drawShadowMesh(mesh: WorldMesh, worldMat: FloatArray, alphaCutout: Boolean) {
    Matrix.multiplyMM(lightMvpMatrix, 0, lightVpMatrix, 0, worldMat, 0)
    GLES30.glUniformMatrix4fv(uShadLightMvp, 1, false, lightMvpMatrix, 0)
    GLES30.glUniform1i(uShadAlpha, if (alphaCutout) 1 else 0)
    if (alphaCutout) {
      GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mesh.texId)
      GLES30.glUniform1i(uShadTex, 0)
    }
    bindInterleavedAttrs(mesh.vbo, mesh.ibo, hasNor = false, hasUv = alphaCutout)
    GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
    unbindBuffers()
  }

  private fun drawShadowModel(model: GlModel, worldMat: FloatArray) {
    GLES30.glUniform1i(uShadAlpha, 0)
    for (part in model.parts) {
      Matrix.multiplyMM(childMatrix, 0, worldMat, 0, part.carSpaceMatrix, 0)
      Matrix.multiplyMM(lightMvpMatrix, 0, lightVpMatrix, 0, childMatrix, 0)
      GLES30.glUniformMatrix4fv(uShadLightMvp, 1, false, lightMvpMatrix, 0)
      bindInterleavedAttrs(part.vboId, part.iboId, hasNor = false, hasUv = false)
      GLES30.glDrawElements(GLES30.GL_TRIANGLES, part.indexCount, part.indexType, 0)
    }
    unbindBuffers()
  }

  private fun drawCarShadowPass(model: GlModel, wheelSpinRad: Float, steerRad: Float) {
    GLES30.glUniform1i(uShadAlpha, 0)
    for (part in model.parts) {
      computeCarPartWorldMatrix(part, wheelSpinRad, steerRad)
      Matrix.multiplyMM(lightMvpMatrix, 0, lightVpMatrix, 0, childMatrix, 0)
      GLES30.glUniformMatrix4fv(uShadLightMvp, 1, false, lightMvpMatrix, 0)
      bindInterleavedAttrs(part.vboId, part.iboId, hasNor = false, hasUv = false)
      GLES30.glDrawElements(GLES30.GL_TRIANGLES, part.indexCount, part.indexType, 0)
    }
    unbindBuffers()
  }

  private fun drawSkyDome() {
    GLES30.glUseProgram(skyProgram)
    GLES30.glDepthMask(false)
    GLES30.glDisable(GLES30.GL_CULL_FACE)

    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, physics.camX, physics.camY - 25f, physics.camZ)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
    GLES30.glUniformMatrix4fv(uSkyMvp, 1, false, mvpMatrix, 0)
    GLES30.glUniform3fv(uSkySun, 1, sunDir, 0)

    bindInterleavedAttrs(skyMesh.vbo, skyMesh.ibo, hasNor = false, hasUv = false)
    GLES30.glDrawElements(GLES30.GL_TRIANGLES, skyMesh.indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
    unbindBuffers()

    GLES30.glEnable(GLES30.GL_CULL_FACE)
    GLES30.glDepthMask(true)
  }

  private fun drawWorldMesh(mesh: WorldMesh, model: FloatArray) {
    GLES30.glUseProgram(worldProgram)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
    GLES30.glUniformMatrix4fv(uWorldMvp, 1, false, mvpMatrix, 0)
    GLES30.glUniformMatrix4fv(uWorldModel, 1, false, model, 0)
    GLES30.glUniformMatrix4fv(uWorldLightVp, 1, false, lightVpMatrix, 0)
    GLES30.glUniform3fv(uWorldSunDir, 1, sunDir, 0)
    GLES30.glUniform3f(uWorldCamPos, physics.camX, physics.camY, physics.camZ)
    GLES30.glUniform1i(uWorldSurfaceMode, mesh.surfaceMode)
    GLES30.glUniform1i(uWorldHasShadows, if (shadowsSupported) 1 else 0)

    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mesh.texId)
    GLES30.glUniform1i(uWorldTex, 0)

    GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (mesh.normalTexId != 0) mesh.normalTexId else mesh.texId)
    GLES30.glUniform1i(uWorldNorTex, 1)

    GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (mesh.roughTexId != 0) mesh.roughTexId else mesh.texId)
    GLES30.glUniform1i(uWorldRoughTex, 2)

    if (shadowsSupported) {
      GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowDepthTex)
      GLES30.glUniform1i(uWorldShadowMap, 3)
    }

    bindInterleavedAttrs(mesh.vbo, mesh.ibo, hasNor = true, hasUv = true)
    GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
    unbindBuffers()
  }

  private fun drawCarModelPbr(
    carType: CarType,
    model: GlModel,
    x: Float,
    y: Float,
    z: Float,
    yawRad: Float,
    pitchRad: Float,
    rollRad: Float,
    wheelSpinRad: Float,
    steerRad: Float,
    braking: Boolean,
  ) {
    setupPbrFrameUniforms()
    buildCarWorldMatrix(x, y, z, yawRad, pitchRad, rollRad)

    for (part in model.parts) {
      computeCarPartWorldMatrix(part, wheelSpinRad, steerRad)
      drawPbrPart(part, model.materials[part.materialIndex], carType.paintOverride, braking, lampBulbGlow = false)
    }
    unbindBuffers()
  }

  private fun drawSimplePbrModel(model: GlModel, worldMat: FloatArray, lampBulbGlow: Boolean = false) {
    setupPbrFrameUniforms()
    for (part in model.parts) {
      Matrix.multiplyMM(childMatrix, 0, worldMat, 0, part.carSpaceMatrix, 0)
      drawPbrPart(part, model.materials[part.materialIndex], paintOverride = null, braking = false, lampBulbGlow = lampBulbGlow)
    }
    unbindBuffers()
  }

  private fun setupPbrFrameUniforms() {
    GLES30.glUseProgram(pbrProgram)
    GLES30.glUniformMatrix4fv(uPbrLightVp, 1, false, lightVpMatrix, 0)
    GLES30.glUniform3fv(uPbrSunDir, 1, sunDir, 0)
    GLES30.glUniform3f(uPbrCamPos, physics.camX, physics.camY, physics.camZ)
    GLES30.glUniform1i(uPbrHasShadows, if (shadowsSupported) 1 else 0)
    if (shadowsSupported) {
      GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowDepthTex)
      GLES30.glUniform1i(uPbrShadowMap, 3)
    }
  }

  private fun drawPbrPart(
    part: GlMeshPart,
    mat: GlMaterial,
    paintOverride: FloatArray?,
    braking: Boolean,
    lampBulbGlow: Boolean,
  ) {
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, childMatrix, 0)
    computeNormalMatrix(childMatrix, normalMatrix)

    GLES30.glUniformMatrix4fv(uPbrMvp, 1, false, mvpMatrix, 0)
    GLES30.glUniformMatrix4fv(uPbrModel, 1, false, childMatrix, 0)
    GLES30.glUniformMatrix3fv(uPbrNormMat, 1, false, normalMatrix, 0)

    if (mat.isBodyPaint && paintOverride != null) {
      GLES30.glUniform4f(uPbrBaseColor, paintOverride[0], paintOverride[1], paintOverride[2], 1f)
      GLES30.glUniform1f(uPbrMetallic, 0.48f)
      GLES30.glUniform1f(uPbrRoughness, 0.14f)
    } else {
      GLES30.glUniform4f(uPbrBaseColor, mat.baseColor[0], mat.baseColor[1], mat.baseColor[2], mat.baseColor[3])
      GLES30.glUniform1f(uPbrMetallic, mat.metallic)
      GLES30.glUniform1f(uPbrRoughness, mat.roughness)
    }

    var emR = mat.emissive[0]
    var emG = mat.emissive[1]
    var emB = mat.emissive[2]
    if (mat.isTailLight && braking) {
      emR = 2.6f; emG = 0.08f; emB = 0.05f
    } else if (lampBulbGlow && "bulb" in mat.name.lowercase()) {
      emR = 2.8f; emG = 2.1f; emB = 1.1f
    }
    GLES30.glUniform3f(uPbrEmissive, emR, emG, emB)

    val hasBase = mat.baseColorTexId != 0 && !(mat.isBodyPaint && paintOverride != null)
    GLES30.glUniform1i(uPbrHasBaseTex, if (hasBase) 1 else 0)
    if (hasBase) {
      GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mat.baseColorTexId)
      GLES30.glUniform1i(uPbrBaseTex, 0)
    }

    val hasMr = mat.metallicRoughnessTexId != 0
    GLES30.glUniform1i(uPbrHasMrTex, if (hasMr) 1 else 0)
    if (hasMr) {
      GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mat.metallicRoughnessTexId)
      GLES30.glUniform1i(uPbrMrTex, 1)
    }

    val hasNor = mat.normalTexId != 0
    GLES30.glUniform1i(uPbrHasNorTex, if (hasNor) 1 else 0)
    if (hasNor) {
      GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mat.normalTexId)
      GLES30.glUniform1i(uPbrNorTex, 2)
    }

    bindInterleavedAttrs(part.vboId, part.iboId, hasNor = true, hasUv = true)
    GLES30.glDrawElements(GLES30.GL_TRIANGLES, part.indexCount, part.indexType, 0)
  }

  private fun buildCarWorldMatrix(
    x: Float,
    y: Float,
    z: Float,
    yawRad: Float,
    pitchRad: Float,
    rollRad: Float,
  ) {
    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, x, y, z)
    Matrix.rotateM(modelMatrix, 0, yawRad * RAD_TO_DEG, 0f, 1f, 0f)
    Matrix.rotateM(modelMatrix, 0, pitchRad * RAD_TO_DEG, 1f, 0f, 0f)
    Matrix.rotateM(modelMatrix, 0, rollRad * RAD_TO_DEG, 0f, 0f, 1f)
    Matrix.scaleM(modelMatrix, 0, CAR_SCALE, CAR_SCALE, CAR_SCALE)
  }

  private fun computeCarPartWorldMatrix(
    part: GlMeshPart,
    wheelSpinRad: Float,
    steerRad: Float,
  ) {
    if (part.wheelRole == WheelRole.NONE) {
      Matrix.multiplyMM(childMatrix, 0, modelMatrix, 0, part.carSpaceMatrix, 0)
      return
    }
    Matrix.setIdentityM(wheelMat, 0)
    Matrix.translateM(wheelMat, 0, part.pivotX, part.pivotY, part.pivotZ)
    if (part.wheelRole == WheelRole.FRONT_LEFT || part.wheelRole == WheelRole.FRONT_RIGHT) {
      Matrix.rotateM(wheelMat, 0, steerRad * RAD_TO_DEG, 0f, 1f, 0f)
    }
    if (part.spinWithWheel) {
      Matrix.rotateM(wheelMat, 0, wheelSpinRad * RAD_TO_DEG, 1f, 0f, 0f)
    }
    Matrix.translateM(wheelMat, 0, -part.pivotX, -part.pivotY, -part.pivotZ)

    val combinedCarLocal = FloatArray(16)
    Matrix.multiplyMM(combinedCarLocal, 0, wheelMat, 0, part.carSpaceMatrix, 0)
    Matrix.multiplyMM(childMatrix, 0, modelMatrix, 0, combinedCarLocal, 0)
  }

  private fun drawCarShadow(x: Float, y: Float, z: Float, yawRad: Float) {
    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, x, y + 0.03f, z)
    Matrix.rotateM(modelMatrix, 0, yawRad * RAD_TO_DEG, 0f, 1f, 0f)
    Matrix.scaleM(modelMatrix, 0, 1.45f, 1f, 2.70f)
    drawFxMesh(shadowMesh, modelMatrix, 0f, 0f, 0f, 0.60f)
  }

  private fun drawTwinNitroFlames(
    exhaustZ: Float,
    x: Float,
    y: Float,
    z: Float,
    yawRad: Float,
    pitchRad: Float,
    rollRad: Float,
  ) {
    val flicker = 0.85f + 0.35f * sin(elapsedSec * 58f)
    val lenScale = 1.65f * flicker
    for (side in floatArrayOf(-0.48f, 0.48f)) {
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, x, y, z)
      Matrix.rotateM(modelMatrix, 0, yawRad * RAD_TO_DEG, 0f, 1f, 0f)
      Matrix.rotateM(modelMatrix, 0, pitchRad * RAD_TO_DEG, 1f, 0f, 0f)
      Matrix.rotateM(modelMatrix, 0, rollRad * RAD_TO_DEG, 0f, 0f, 1f)
      Matrix.translateM(modelMatrix, 0, side, 0.28f, exhaustZ)
      Matrix.scaleM(modelMatrix, 0, 0.22f, 0.22f, lenScale)
      drawFxMesh(flameMesh, modelMatrix, 0.24f, 0.90f, 1.0f, 0.92f)
    }
  }

  private fun drawTailLights(exhaustZ: Float, x: Float, y: Float, z: Float, yawRad: Float) {
    for (side in floatArrayOf(-0.68f, 0.68f)) {
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, x, y, z)
      Matrix.rotateM(modelMatrix, 0, yawRad * RAD_TO_DEG, 0f, 1f, 0f)
      Matrix.translateM(modelMatrix, 0, side, 0.72f, exhaustZ - 0.04f)
      Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
      Matrix.scaleM(modelMatrix, 0, 0.34f, 1f, 0.20f)
      drawFxMesh(lightGlowMesh, modelMatrix, 1.0f, 0.14f, 0.10f, 0.85f)
    }
  }

  private fun drawFxMesh(mesh: WorldMesh, model: FloatArray, r: Float, g: Float, b: Float, a: Float) {
    GLES30.glUseProgram(fxProgram)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
    GLES30.glUniformMatrix4fv(uFxMvp, 1, false, mvpMatrix, 0)
    GLES30.glUniform4f(uFxColor, r, g, b, a)
    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mesh.texId)
    GLES30.glUniform1i(uFxTex, 0)

    bindInterleavedAttrs(mesh.vbo, mesh.ibo, hasNor = false, hasUv = true)
    GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
    unbindBuffers()
  }

  private fun bindInterleavedAttrs(vbo: Int, ibo: Int, hasNor: Boolean, hasUv: Boolean) {
    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
    GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
    val stride = 8 * 4
    GLES30.glEnableVertexAttribArray(0)
    GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
    if (hasNor) {
      GLES30.glEnableVertexAttribArray(1)
      GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
    } else {
      GLES30.glDisableVertexAttribArray(1)
    }
    if (hasUv) {
      GLES30.glEnableVertexAttribArray(2)
      GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
    } else {
      GLES30.glDisableVertexAttribArray(2)
    }
  }

  private fun unbindBuffers() {
    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
  }

  private fun computeNormalMatrix(m: FloatArray, out: FloatArray) {
    out[0] = m[0]; out[1] = m[1]; out[2] = m[2]
    out[3] = m[4]; out[4] = m[5]; out[5] = m[6]
    out[6] = m[8]; out[7] = m[9]; out[8] = m[10]
  }

  private fun initShadowFramebuffer() {
    val fbos = IntArray(1)
    val texs = IntArray(1)
    GLES30.glGenFramebuffers(1, fbos, 0)
    GLES30.glGenTextures(1, texs, 0)
    shadowFbo = fbos[0]
    shadowDepthTex = texs[0]

    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowDepthTex)
    GLES30.glTexImage2D(
      GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24,
      SHADOW_MAP_SIZE, SHADOW_MAP_SIZE, 0,
      GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null,
    )
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

    GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
    GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shadowDepthTex, 0)
    GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
    GLES30.glReadBuffer(GLES30.GL_NONE)
    shadowsSupported = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
    GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
  }

  private fun cacheUniformLocations() {
    uSkyMvp = GLES30.glGetUniformLocation(skyProgram, "uMvp")
    uSkySun = GLES30.glGetUniformLocation(skyProgram, "uSunDir")

    uShadLightMvp = GLES30.glGetUniformLocation(shadowProgram, "uLightMvp")
    uShadTex = GLES30.glGetUniformLocation(shadowProgram, "uTex")
    uShadAlpha = GLES30.glGetUniformLocation(shadowProgram, "uAlphaCutout")

    uWorldMvp = GLES30.glGetUniformLocation(worldProgram, "uMvp")
    uWorldModel = GLES30.glGetUniformLocation(worldProgram, "uModel")
    uWorldLightVp = GLES30.glGetUniformLocation(worldProgram, "uLightVp")
    uWorldTex = GLES30.glGetUniformLocation(worldProgram, "uTex")
    uWorldNorTex = GLES30.glGetUniformLocation(worldProgram, "uNorTex")
    uWorldRoughTex = GLES30.glGetUniformLocation(worldProgram, "uRoughTex")
    uWorldShadowMap = GLES30.glGetUniformLocation(worldProgram, "uShadowMap")
    uWorldSunDir = GLES30.glGetUniformLocation(worldProgram, "uSunDir")
    uWorldCamPos = GLES30.glGetUniformLocation(worldProgram, "uCamPos")
    uWorldSurfaceMode = GLES30.glGetUniformLocation(worldProgram, "uSurfaceMode")
    uWorldHasShadows = GLES30.glGetUniformLocation(worldProgram, "uHasShadows")

    uPbrMvp = GLES30.glGetUniformLocation(pbrProgram, "uMvp")
    uPbrModel = GLES30.glGetUniformLocation(pbrProgram, "uModel")
    uPbrNormMat = GLES30.glGetUniformLocation(pbrProgram, "uNormMat")
    uPbrLightVp = GLES30.glGetUniformLocation(pbrProgram, "uLightVp")
    uPbrBaseTex = GLES30.glGetUniformLocation(pbrProgram, "uBaseTex")
    uPbrMrTex = GLES30.glGetUniformLocation(pbrProgram, "uMrTex")
    uPbrNorTex = GLES30.glGetUniformLocation(pbrProgram, "uNorTex")
    uPbrShadowMap = GLES30.glGetUniformLocation(pbrProgram, "uShadowMap")
    uPbrHasBaseTex = GLES30.glGetUniformLocation(pbrProgram, "uHasBaseTex")
    uPbrHasMrTex = GLES30.glGetUniformLocation(pbrProgram, "uHasMrTex")
    uPbrHasNorTex = GLES30.glGetUniformLocation(pbrProgram, "uHasNorTex")
    uPbrHasShadows = GLES30.glGetUniformLocation(pbrProgram, "uHasShadows")
    uPbrBaseColor = GLES30.glGetUniformLocation(pbrProgram, "uBaseColor")
    uPbrMetallic = GLES30.glGetUniformLocation(pbrProgram, "uMetallic")
    uPbrRoughness = GLES30.glGetUniformLocation(pbrProgram, "uRoughness")
    uPbrEmissive = GLES30.glGetUniformLocation(pbrProgram, "uEmissive")
    uPbrSunDir = GLES30.glGetUniformLocation(pbrProgram, "uSunDir")
    uPbrCamPos = GLES30.glGetUniformLocation(pbrProgram, "uCamPos")

    uFxMvp = GLES30.glGetUniformLocation(fxProgram, "uMvp")
    uFxTex = GLES30.glGetUniformLocation(fxProgram, "uTex")
    uFxColor = GLES30.glGetUniformLocation(fxProgram, "uColor")
  }

  companion object {
    private const val RAD_TO_DEG = (180.0 / PI).toFloat()
    private const val SHADOW_MAP_SIZE = 2048
    private const val CAR_SCALE = 1.05f
  }
}
