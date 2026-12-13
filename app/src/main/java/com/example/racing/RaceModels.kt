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

enum class CarType(
  val title: String,
  val subtitle: String,
  val assetPath: String,
  val baseMaxSpeedMs: Float,
  val nitroMaxSpeedMs: Float,
  val accelMs2: Float,
  val nitroAccelMs2: Float,
  val turnRateRad: Float,
  val speedRating: Int,
  val nitroRating: Int,
  val gripRating: Int,
) {
  APEX_F1(
    title = "Apex F1",
    subtitle = "Open-wheel track weapon",
    assetPath = "models/race.glb",
    baseMaxSpeedMs = 56.5f,   // ~203 km/h
    nitroMaxSpeedMs = 83.5f,  // ~301 km/h
    accelMs2 = 34.0f,
    nitroAccelMs2 = 58.0f,
    turnRateRad = 1.95f,
    speedRating = 9,
    nitroRating = 9,
    gripRating = 10,
  ),
  VORTEX_PROTO(
    title = "Vortex Proto",
    subtitle = "Aero twin-turbo prototype",
    assetPath = "models/race_future.glb",
    baseMaxSpeedMs = 58.0f,   // ~209 km/h
    nitroMaxSpeedMs = 86.0f,  // ~310 km/h
    accelMs2 = 33.0f,
    nitroAccelMs2 = 62.0f,
    turnRateRad = 1.82f,
    speedRating = 10,
    nitroRating = 10,
    gripRating = 8,
  ),
  HYPER_GT(
    title = "Hyper GT",
    subtitle = "Balanced endurance coupe",
    assetPath = "models/sedan_sports.glb",
    baseMaxSpeedMs = 54.5f,   // ~196 km/h
    nitroMaxSpeedMs = 80.5f,  // ~290 km/h
    accelMs2 = 36.0f,
    nitroAccelMs2 = 54.0f,
    turnRateRad = 2.05f,
    speedRating = 8,
    nitroRating = 8,
    gripRating = 10,
  ),
}

enum class RacePhase {
  GARAGE,
  COUNTDOWN,
  RACING,
  FINISHED,
}

enum class LapMedal(val label: String) {
  GOLD("GOLD · SUB 19.5s"),
  SILVER("SILVER · SUB 21.0s"),
  BRONZE("FINISHER"),
}

class RaceInputState {
  @Volatile var steerLeft: Boolean = false
  @Volatile var steerRight: Boolean = false
  @Volatile var nitroPressed: Boolean = false
  @Volatile var brakePressed: Boolean = false
  @Volatile var throttlePressed: Boolean = false
  @Volatile var autoAccelerate: Boolean = true
}

data class TrackSample(
  val index: Int,
  val x: Float,
  val y: Float,
  val z: Float,
  val tx: Float,
  val ty: Float,
  val tz: Float,
  val rx: Float,
  val ry: Float,
  val rz: Float,
  val nx: Float,
  val ny: Float,
  val nz: Float,
  val bankAngleRad: Float,
  val sDist: Float,
  val yawRad: Float,
)

data class NitroPad(
  val sDist: Float,
  val x: Float,
  val y: Float,
  val z: Float,
  val yawRad: Float,
)

data class SceneryProp(
  val isTree: Boolean,
  val x: Float,
  val y: Float,
  val z: Float,
  val yawRad: Float,
  val scale: Float,
)

data class MinimapPoint(
  val nx: Float,
  val ny: Float,
)

data class RaceHudSnapshot(
  val phase: RacePhase = RacePhase.GARAGE,
  val selectedCar: CarType = CarType.APEX_F1,
  val countdownSeconds: Int = 3,
  val goBannerVisible: Boolean = false,
  val lapTimeSec: Float = 0f,
  val targetTimeSec: Float = 20.0f,
  val bestLapSec: Float? = null,
  val speedKmh: Int = 0,
  val topSpeedKmh: Int = 0,
  val gear: Int = 1,
  val nitroLevel: Float = 1.0f,
  val nitroActive: Boolean = false,
  val nitroUses: Int = 0,
  val lapProgress: Float = 0f,
  val position: Int = 1,
  val rivalBeat: Boolean = true,
  val isNewBest: Boolean = false,
  val offTrack: Boolean = false,
  val wrongWay: Boolean = false,
  val soundEnabled: Boolean = true,
  val autoAccelerate: Boolean = true,
  val minimapPath: List<MinimapPoint> = emptyList(),
  val playerMinimapX: Float = 0.5f,
  val playerMinimapY: Float = 0.5f,
  val rivalMinimapX: Float = 0.5f,
  val rivalMinimapY: Float = 0.5f,
)
