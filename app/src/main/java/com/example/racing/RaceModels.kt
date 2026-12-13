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
  val paintOverride: FloatArray?,
  val exhaustZ: Float,
  val baseMaxSpeedMs: Float,
  val nitroMaxSpeedMs: Float,
  val accelMs2: Float,
  val nitroAccelMs2: Float,
  val turnRateRad: Float,
  val speedRating: Int,
  val nitroRating: Int,
  val gripRating: Int,
) {
  CORSA_F458(
    title = "Corsa 458",
    subtitle = "Rosso Corsa twin-exhaust V8",
    assetPath = "models/ferrari_gt.glb",
    paintOverride = null,
    exhaustZ = -2.26f,
    baseMaxSpeedMs = 57.5f,   // ~207 km/h
    nitroMaxSpeedMs = 85.0f,  // ~306 km/h
    accelMs2 = 35.0f,
    nitroAccelMs2 = 60.0f,
    turnRateRad = 1.98f,
    speedRating = 9,
    nitroRating = 9,
    gripRating = 10,
  ),
  AETHER_CONCEPT(
    title = "Aether GT",
    subtitle = "Carbon-aero gullwing prototype",
    assetPath = "models/car_concept.glb",
    paintOverride = null,
    exhaustZ = -1.96f,
    baseMaxSpeedMs = 58.5f,   // ~211 km/h
    nitroMaxSpeedMs = 87.0f,  // ~313 km/h
    accelMs2 = 34.0f,
    nitroAccelMs2 = 63.0f,
    turnRateRad = 1.85f,
    speedRating = 10,
    nitroRating = 10,
    gripRating = 8,
  ),
  COBALT_GT(
    title = "Cobalt 458-R",
    subtitle = "Electric Cobalt endurance spec",
    assetPath = "models/ferrari_gt.glb",
    paintOverride = floatArrayOf(0.03f, 0.24f, 0.88f),
    exhaustZ = -2.26f,
    baseMaxSpeedMs = 55.5f,   // ~200 km/h
    nitroMaxSpeedMs = 82.5f,  // ~297 km/h
    accelMs2 = 36.5f,
    nitroAccelMs2 = 56.5f,
    turnRateRad = 2.08f,
    speedRating = 8,
    nitroRating = 9,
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

enum class PropKind {
  PINE_TREE,
  BARRIER,
  LAMP,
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
  val kind: PropKind,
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
  val selectedCar: CarType = CarType.CORSA_F458,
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
