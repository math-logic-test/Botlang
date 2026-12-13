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
 * Deterministic 60Hz-friendly arcade-sim vehicle physics, nitro boost, rival pace car, and 20s sprint lap timer.
 */
class RacePhysics(val track: RaceTrack) {

  var phase: RacePhase = RacePhase.GARAGE
    private set
  var selectedCar: CarType = CarType.CORSA_F458
    private set
  var bestLapSec: Float? = null

  // Player car world state
  var carX: Float = 0f
    private set
  var carY: Float = 0f
    private set
  var carZ: Float = 0f
    private set
  var carYaw: Float = 0f
    private set
  var carPitch: Float = 0f
    private set
  var carRoll: Float = 0f
    private set
  var steerVisualRad: Float = 0f
    private set
  var wheelSpinRad: Float = 0f
    private set

  var forwardSpeedMs: Float = 0f
    private set
  var lateralSpeedMs: Float = 0f
    private set
  var nitroLevel: Float = 1.0f
    private set
  var nitroActive: Boolean = false
    private set
  var brakingActive: Boolean = false
    private set

  var lapTimeSec: Float = 0f
    private set
  var topSpeedKmh: Int = 0
    private set
  var nitroUses: Int = 0
    private set
  var isNewBest: Boolean = false
    private set
  var offTrack: Boolean = false
    private set
  var wrongWay: Boolean = false
    private set

  // Rival pace car state (~20.2s sprint pace)
  var rivalX: Float = 0f
    private set
  var rivalY: Float = 0f
    private set
  var rivalZ: Float = 0f
    private set
  var rivalYaw: Float = 0f
    private set
  var rivalRoll: Float = 0f
    private set
  var rivalWheelSpinRad: Float = 0f
    private set
  var rivalNitroActive: Boolean = false
    private set
  var rivalProgressDist: Float = 0f
    private set

  private var countdownTimerSec: Float = 0f
  private var goBannerTimerSec: Float = 0f
  private var playerTrackHint: Int = 0
  private var lastTrackS: Float = 0f
  private var lapProgressDist: Float = 0f
  private var maxSectorReached: Int = 0
  private var rivalSpeedMs: Float = 0f
  private var padCooldowns = FloatArray(track.nitroPads.size)
  private var wasNitroOnLastFrame: Boolean = false
  private var garageOrbitAngle: Float = 0.55f

  // Camera smoothing state
  var camX: Float = 0f
    private set
  var camY: Float = 3f
    private set
  var camZ: Float = -8f
    private set
  var camLookX: Float = 0f
    private set
  var camLookY: Float = 1f
    private set
  var camLookZ: Float = 6f
    private set
  var camFovDeg: Float = 58f
    private set

  init {
    resetToGrid(RacePhase.GARAGE)
  }

  fun selectCar(car: CarType) {
    selectedCar = car
  }

  fun startRaceCountdown() {
    resetToGrid(RacePhase.COUNTDOWN)
  }

  fun returnToGarage() {
    resetToGrid(RacePhase.GARAGE)
  }

  fun resetToGrid(targetPhase: RacePhase) {
    phase = targetPhase
    val startSample = track.sampleAtDistance(4f)
    // Player starts slightly right of center on grid; rival starts slightly left
    carX = startSample.x + startSample.rx * 2.2f
    carY = startSample.y
    carZ = startSample.z + startSample.rz * 2.2f
    carYaw = startSample.yawRad
    carPitch = 0f
    carRoll = startSample.bankAngleRad
    steerVisualRad = 0f
    wheelSpinRad = 0f
    forwardSpeedMs = 0f
    lateralSpeedMs = 0f
    nitroLevel = 1.0f
    nitroActive = false
    brakingActive = false
    wasNitroOnLastFrame = false

    lapTimeSec = 0f
    topSpeedKmh = 0
    nitroUses = 0
    isNewBest = false
    offTrack = false
    wrongWay = false
    playerTrackHint = startSample.index
    lastTrackS = startSample.sDist
    lapProgressDist = 0f
    maxSectorReached = 0
    padCooldowns.fill(0f)

    // Rival car starts 3m ahead on left grid slot
    val rivalStart = track.sampleAtDistance(7f)
    rivalX = rivalStart.x - rivalStart.rx * 2.2f
    rivalY = rivalStart.y
    rivalZ = rivalStart.z - rivalStart.rz * 2.2f
    rivalYaw = rivalStart.yawRad
    rivalRoll = rivalStart.bankAngleRad
    rivalProgressDist = 3f
    rivalSpeedMs = 0f
    rivalNitroActive = false

    countdownTimerSec = if (targetPhase == RacePhase.COUNTDOWN) 2.7f else 0f
    goBannerTimerSec = 0f

    // Initialize camera behind car
    val fwdX = sin(carYaw)
    val fwdZ = cos(carYaw)
    camX = carX - fwdX * 6.4f
    camY = carY + 2.55f
    camZ = carZ - fwdZ * 6.4f
    camLookX = carX + fwdX * 7.5f
    camLookY = carY + 1.05f
    camLookZ = carZ + fwdZ * 7.5f
    camFovDeg = 58f
  }

  fun step(rawDt: Float, input: RaceInputState): StepEvents {
    val dt = rawDt.coerceIn(0.001f, 0.05f)
    var countdownTick = 0
    var startedGo = false
    var pickedUpNitroPad = false
    var finishedNow = false

    if (phase == RacePhase.GARAGE) {
      garageOrbitAngle += dt * 0.45f
      val r = 5.6f
      camX = carX + sin(garageOrbitAngle) * r
      camY = carY + 1.85f + 0.12f * sin(garageOrbitAngle * 0.7f)
      camZ = carZ + cos(garageOrbitAngle) * r
      camLookX = carX
      camLookY = carY + 0.58f
      camLookZ = carZ
      camFovDeg = 46f
      return StepEvents()
    }

    if (phase == RacePhase.COUNTDOWN) {
      val prevSec = countdownSecondsRemaining()
      countdownTimerSec -= dt
      val nextSec = countdownSecondsRemaining()
      if (nextSec != prevSec && nextSec > 0) {
        countdownTick = nextSec
      }
      if (countdownTimerSec <= 0f) {
        phase = RacePhase.RACING
        goBannerTimerSec = 1.0f
        startedGo = true
      }
      updateChaseCamera(dt, nitroActive = false)
      return StepEvents(countdownTick = countdownTick, startedGo = startedGo)
    }

    if (goBannerTimerSec > 0f) {
      goBannerTimerSec = max(0f, goBannerTimerSec - dt)
    }

    // Cool down nitro pads
    for (i in padCooldowns.indices) {
      if (padCooldowns[i] > 0f) padCooldowns[i] = max(0f, padCooldowns[i] - dt)
    }

    val spec = selectedCar
    val isRacing = phase == RacePhase.RACING

    if (isRacing) {
      lapTimeSec += dt
    }

    // 1. Steering input
    val targetSteer =
      if (!isRacing) 0f
      else when {
        input.steerLeft && !input.steerRight -> 1f
        input.steerRight && !input.steerLeft -> -1f
        else -> 0f
      }
    steerVisualRad = lerp(steerVisualRad, targetSteer * 0.42f, (dt * 12f).coerceAtMost(1f))

    // 2. Throttle / Brake / Nitro
    brakingActive = isRacing && input.brakePressed
    val throttleOn = isRacing && !brakingActive && (input.autoAccelerate || input.throttlePressed || input.nitroPressed)
    val wantNitro = isRacing && input.nitroPressed && !brakingActive && nitroLevel > 0.03f
    nitroActive = wantNitro

    if (wantNitro && !wasNitroOnLastFrame) {
      nitroUses++
    }
    wasNitroOnLastFrame = wantNitro

    if (wantNitro) {
      nitroLevel = max(0f, nitroLevel - dt / 3.2f)
    } else if (isRacing) {
      val regenRate = if (offTrack) 0.02f else 0.085f
      nitroLevel = min(1.0f, nitroLevel + dt * regenRate)
    }

    val maxSpeed =
      when {
        offTrack && !wantNitro -> spec.baseMaxSpeedMs * 0.62f
        wantNitro -> spec.nitroMaxSpeedMs
        else -> spec.baseMaxSpeedMs
      }

    if (brakingActive) {
      if (forwardSpeedMs > 1f) {
        forwardSpeedMs = max(0f, forwardSpeedMs - 52.0f * dt)
      } else {
        forwardSpeedMs = max(-14f, forwardSpeedMs - 16.0f * dt)
      }
    } else if (throttleOn) {
      val accel = if (wantNitro) spec.nitroAccelMs2 else spec.accelMs2
      val curveFactor = (1.15f - (forwardSpeedMs / maxSpeed) * 0.55f).coerceIn(0.25f, 1.15f)
      forwardSpeedMs += accel * curveFactor * dt
      if (forwardSpeedMs > maxSpeed) {
        forwardSpeedMs = lerp(forwardSpeedMs, maxSpeed, (dt * 4.5f).coerceAtMost(1f))
      }
    } else {
      // Coasting / finish cooldown
      val drag = if (phase == RacePhase.FINISHED) 18.0f else 11.5f
      if (forwardSpeedMs > 0f) forwardSpeedMs = max(0f, forwardSpeedMs - drag * dt)
      else if (forwardSpeedMs < 0f) forwardSpeedMs = min(0f, forwardSpeedMs + drag * dt)
    }

    // 3. Yaw & drift lateral physics
    val speedRatio = (abs(forwardSpeedMs) / 28f).coerceIn(0f, 1.3f)
    val steeringAuthority =
      if (abs(forwardSpeedMs) < 1.2f) 0f
      else {
        val dirSign = if (forwardSpeedMs >= 0f) 1f else -1f
        val highSpeedDamp = 1f - 0.28f * (abs(forwardSpeedMs) / spec.nitroMaxSpeedMs).coerceIn(0f, 1f)
        targetSteer * spec.turnRateRad * speedRatio.coerceAtMost(1.05f) * highSpeedDamp * dirSign
      }
    val oldYaw = carYaw
    carYaw += steeringAuthority * dt

    // Turning shifts part of forward momentum into outward lateral slip, damped by tire grip
    val dYaw = carYaw - oldYaw
    lateralSpeedMs += forwardSpeedMs * dYaw * 0.42f
    val lateralGrip = if (offTrack) 3.8f else 7.8f
    lateralSpeedMs *= kotlin.math.exp((-lateralGrip * dt).toDouble()).toFloat()

    // Integrate world position
    val fwdX = sin(carYaw)
    val fwdZ = cos(carYaw)
    val rightX = -cos(carYaw)
    val rightZ = sin(carYaw)
    carX += (fwdX * forwardSpeedMs + rightX * lateralSpeedMs) * dt
    carZ += (fwdZ * forwardSpeedMs + rightZ * lateralSpeedMs) * dt

    // Wheel spin visual
    wheelSpinRad += (forwardSpeedMs / 0.42f) * dt

    // 4. Track projection, elevation, banking, wall collisions & lap progress
    val proj = track.projectPosition(carX, carZ, playerTrackHint)
    playerTrackHint = proj.sample.index
    val smp = proj.sample

    carY = smp.y
    val fwdDotTrack = fwdX * smp.tx + fwdZ * smp.tz
    wrongWay = isRacing && forwardSpeedMs > 4f && fwdDotTrack < -0.35f

    val absLat = abs(proj.lateralOffset)
    offTrack = absLat > RaceTrack.ROAD_HALF_WIDTH + 0.55f

    // Soft barrier deflection at concrete walls
    val maxWallLat = RaceTrack.WALL_HALF_WIDTH - 1.15f
    if (absLat > maxWallLat) {
      val sign = if (proj.lateralOffset > 0f) 1f else -1f
      val excess = absLat - maxWallLat
      carX -= smp.rx * sign * excess
      carZ -= smp.rz * sign * excess
      forwardSpeedMs *= (1f - 0.85f * dt).coerceIn(0.85f, 0.99f)
      lateralSpeedMs = -sign * 2.0f
      // Nudge heading gently toward track tangent to avoid getting stuck perpendicular
      val diffYaw = normalizeAngle(smp.yawRad - carYaw)
      carYaw += diffYaw * (dt * 7.5f).coerceAtMost(0.45f)
    }

    // Chassis roll & pitch suspension dynamics
    val targetRoll = smp.bankAngleRad + targetSteer * 0.065f * (forwardSpeedMs / spec.baseMaxSpeedMs).coerceIn(0f, 1.2f)
    val targetPitch =
      when {
        brakingActive && forwardSpeedMs > 3f -> 0.045f
        wantNitro -> -0.042f
        throttleOn && forwardSpeedMs < 20f -> -0.025f
        else -> 0f
      }
    carRoll = lerp(carRoll, targetRoll, (dt * 9f).coerceAtMost(1f))
    carPitch = lerp(carPitch, targetPitch, (dt * 8f).coerceAtMost(1f))

    // Nitro Pad pickup check
    if (isRacing) {
      for (i in track.nitroPads.indices) {
        if (padCooldowns[i] <= 0f) {
          val pad = track.nitroPads[i]
          val dx = carX - pad.x
          val dz = carZ - pad.z
          if (dx * dx + dz * dz < 18.0f) { // ~4.2m trigger radius across lane
            padCooldowns[i] = 4.0f
            nitroLevel = min(1.0f, nitroLevel + 0.35f)
            forwardSpeedMs = min(spec.nitroMaxSpeedMs, forwardSpeedMs + 8.5f)
            pickedUpNitroPad = true
          }
        }
      }
    }

    // 5. Lap progress & finish crossing
    if (isRacing) {
      var ds = smp.sDist - lastTrackS
      if (ds < -track.totalLength * 0.5f) ds += track.totalLength
      else if (ds > track.totalLength * 0.5f) ds -= track.totalLength
      lapProgressDist = (lapProgressDist + ds).coerceAtLeast(0f)
      lastTrackS = smp.sDist

      val frac = lapProgressDist / track.totalLength
      if (frac > 0.25f && maxSectorReached < 1) maxSectorReached = 1
      if (frac > 0.55f && maxSectorReached < 2) maxSectorReached = 2
      if (frac > 0.80f && maxSectorReached < 3) maxSectorReached = 3

      if (maxSectorReached >= 3 && lapProgressDist >= track.totalLength - 4f) {
        phase = RacePhase.FINISHED
        finishedNow = true
        val prevBest = bestLapSec
        if (prevBest == null || lapTimeSec < prevBest) {
          bestLapSec = lapTimeSec
          isNewBest = true
        }
      }
    }

    val kmh = (abs(forwardSpeedMs) * 3.6f).toInt()
    if (isRacing && kmh > topSpeedKmh) topSpeedKmh = kmh

    // 6. Step Rival Pace Car (~20.2s sprint pace)
    if (isRacing || phase == RacePhase.FINISHED) {
      stepRivalCar(dt)
    }

    // 7. Update 3rd-person Chase Camera
    updateChaseCamera(dt, nitroActive = wantNitro)

    return StepEvents(
      countdownTick = countdownTick,
      startedGo = startedGo,
      pickedUpNitroPad = pickedUpNitroPad,
      finishedLap = finishedNow,
    )
  }

  private fun stepRivalCar(dt: Float) {
    val sNow = track.wrapDistance(rivalProgressDist + 4f)
    val smp = track.sampleAtDistance(sNow)
    // Slow slightly on sharp corners, surge on straights with periodic nitro
    val cornerFactor = (1f - abs(smp.bankAngleRad) * 2.1f).coerceIn(0.76f, 1.0f)
    val inStraightZone = (rivalProgressDist / track.totalLength) in 0.04f..0.18f || (rivalProgressDist / track.totalLength) in 0.82f..0.98f
    rivalNitroActive = inStraightZone && phase == RacePhase.RACING
    val targetSpeed =
      if (phase == RacePhase.FINISHED) 22f
      else (if (rivalNitroActive) 68.5f else 57.5f) * cornerFactor
    rivalSpeedMs = lerp(rivalSpeedMs, targetSpeed, (dt * 2.8f).coerceAtMost(1f))
    rivalProgressDist += rivalSpeedMs * dt

    val nextSmp = track.sampleAtDistance(rivalProgressDist + 4f)
    // Smooth lane weaving along racing apex (-1.8m left-ish)
    val laneOffset = -1.6f * cos(rivalProgressDist * 0.015f)
    rivalX = nextSmp.x + nextSmp.rx * laneOffset
    rivalY = nextSmp.y
    rivalZ = nextSmp.z + nextSmp.rz * laneOffset
    rivalYaw = nextSmp.yawRad
    rivalRoll = nextSmp.bankAngleRad
    rivalWheelSpinRad += (rivalSpeedMs / 0.42f) * dt
  }

  private fun updateChaseCamera(dt: Float, nitroActive: Boolean) {
    val fwdX = sin(carYaw)
    val fwdZ = cos(carYaw)
    val speedFrac = (abs(forwardSpeedMs) / 80f).coerceIn(0f, 1f)
    val chaseDist = 5.9f + speedFrac * 1.1f - (if (nitroActive) 0.45f else 0f)
    val chaseHeight = 2.25f + speedFrac * 0.35f

    val desiredCamX = carX - fwdX * chaseDist
    val desiredCamY = carY + chaseHeight
    val desiredCamZ = carZ - fwdZ * chaseDist

    val desiredLookX = carX + fwdX * (8.5f + speedFrac * 4.0f)
    val desiredLookY = carY + 0.95f
    val desiredLookZ = carZ + fwdZ * (8.5f + speedFrac * 4.0f)

    val posSmooth = (dt * 11f).coerceAtMost(1f)
    val lookSmooth = (dt * 15f).coerceAtMost(1f)
    camX = lerp(camX, desiredCamX, posSmooth)
    camY = lerp(camY, desiredCamY, posSmooth)
    camZ = lerp(camZ, desiredCamZ, posSmooth)
    camLookX = lerp(camLookX, desiredLookX, lookSmooth)
    camLookY = lerp(camLookY, desiredLookY, lookSmooth)
    camLookZ = lerp(camLookZ, desiredLookZ, lookSmooth)

    val targetFov = 56f + speedFrac * 9f + (if (nitroActive) 10f else 0f)
    camFovDeg = lerp(camFovDeg, targetFov, (dt * 7f).coerceAtMost(1f))
  }

  fun countdownSecondsRemaining(): Int {
    if (phase != RacePhase.COUNTDOWN) return 0
    return kotlin.math.ceil((countdownTimerSec / 0.9f).toDouble()).toInt().coerceIn(1, 3)
  }

  fun snapshot(soundEnabled: Boolean, autoAccelerate: Boolean): RaceHudSnapshot {
    val kmh = (abs(forwardSpeedMs) * 3.6f).toInt()
    val gear =
      when {
        kmh < 28 -> 1
        kmh < 72 -> 2
        kmh < 120 -> 3
        kmh < 172 -> 4
        kmh < 228 -> 5
        else -> 6
      }
    val progress = (lapProgressDist / track.totalLength).coerceIn(0f, 1f)
    val position = if (lapProgressDist >= rivalProgressDist - 0.5f) 1 else 2
    val pMap = track.toMinimapPoint(carX, carZ)
    val rMap = track.toMinimapPoint(rivalX, rivalZ)

    return RaceHudSnapshot(
      phase = phase,
      selectedCar = selectedCar,
      countdownSeconds = countdownSecondsRemaining(),
      goBannerVisible = goBannerTimerSec > 0f,
      lapTimeSec = lapTimeSec,
      targetTimeSec = RaceTrack.TARGET_LAP_SECONDS,
      bestLapSec = bestLapSec,
      speedKmh = kmh,
      topSpeedKmh = topSpeedKmh,
      gear = gear,
      nitroLevel = nitroLevel,
      nitroActive = nitroActive,
      nitroUses = nitroUses,
      lapProgress = progress,
      position = position,
      rivalBeat = lapProgressDist >= rivalProgressDist,
      isNewBest = isNewBest,
      offTrack = offTrack,
      wrongWay = wrongWay,
      soundEnabled = soundEnabled,
      autoAccelerate = autoAccelerate,
      minimapPath = track.minimapPath,
      playerMinimapX = pMap.nx,
      playerMinimapY = pMap.ny,
      rivalMinimapX = rMap.nx,
      rivalMinimapY = rMap.ny,
    )
  }

  private fun normalizeAngle(rad: Float): Float {
    var a = rad
    val twoPi = (2.0 * PI).toFloat()
    while (a > PI.toFloat()) a -= twoPi
    while (a < -PI.toFloat()) a += twoPi
    return a
  }

  private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

  data class StepEvents(
    val countdownTick: Int = 0,
    val startedGo: Boolean = false,
    val pickedUpNitroPad: Boolean = false,
    val finishedLap: Boolean = false,
  )
}
