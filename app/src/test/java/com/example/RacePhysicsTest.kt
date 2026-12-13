/*
 * Nitro Lap — 3D Sprint Racing Game
 * Copyright (C) 2026 Tamal Mitra
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.example

import com.example.racing.CarType
import com.example.racing.PropKind
import com.example.racing.RaceInputState
import com.example.racing.RacePhase
import com.example.racing.RacePhysics
import com.example.racing.RaceTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.sin

class RacePhysicsTest {

  @Test
  fun track_isClosedSprintCircuitWithSafePropPlacement() {
    val track = RaceTrack()
    assertTrue("Expected track length around 1180m, was ${track.totalLength}", track.totalLength in 1150f..1210f)
    assertEquals(4, track.nitroPads.size)
    assertTrue(track.props.isNotEmpty())

    // Ensure no scenery tree sits inside the drivable road or walls
    for (prop in track.props.filter { it.kind == PropKind.PINE_TREE }) {
      val proj = track.projectPosition(prop.x, prop.z)
      assertTrue(
        "Tree prop too close to track center: ${kotlin.math.abs(proj.lateralOffset)}",
        kotlin.math.abs(proj.lateralOffset) > RaceTrack.WALL_HALF_WIDTH + 2.5f,
      )
    }
  }

  @Test
  fun nitroBoost_raisesSpeedAndFovAboveBaseTopSpeed() {
    val track = RaceTrack()
    val physics = RacePhysics(track)
    physics.selectCar(CarType.CORSA_F458)
    physics.startRaceCountdown()

    val input = RaceInputState()
    // Advance past 2.7s countdown
    repeat(180) {
      physics.step(1f / 60f, input)
    }
    assertEquals(RacePhase.RACING, physics.phase)

    fun steerAlongTrack() {
      val proj = track.projectPosition(physics.carX, physics.carZ)
      val lookahead = track.sampleAtDistance(proj.sample.sDist + 16f)
      val targetYaw = atan2(lookahead.x - physics.carX, lookahead.z - physics.carZ)
      var err = targetYaw - physics.carYaw
      while (err > PI.toFloat()) err -= (2.0 * PI).toFloat()
      while (err < -PI.toFloat()) err += (2.0 * PI).toFloat()
      input.steerLeft = err > 0.04f
      input.steerRight = err < -0.04f
    }

    // Accelerate without nitro first
    repeat(150) {
      steerAlongTrack()
      physics.step(1f / 60f, input)
    }
    val normalSpeed = physics.forwardSpeedMs
    val normalFov = physics.camFovDeg
    assertTrue("Car should accelerate above 45 m/s normally, was $normalSpeed", normalSpeed > 45f)

    // Engage Nitro Booster while staying on track
    input.nitroPressed = true
    repeat(90) {
      steerAlongTrack()
      physics.step(1f / 60f, input)
    }
    assertTrue("Nitro should boost speed past base top speed, was ${physics.forwardSpeedMs}", physics.forwardSpeedMs > normalSpeed + 10f)
    assertTrue("Nitro should widen chase camera FOV, was ${physics.camFovDeg}", physics.camFovDeg > normalFov + 3f)
    assertTrue("Nitro tank should drain while boosting", physics.nitroLevel < 0.95f)
    assertTrue(physics.nitroUses >= 1)
  }

  @Test
  fun fullSingleLap_completesAroundTwentySecondsTarget() {
    val track = RaceTrack()
    val physics = RacePhysics(track)
    physics.selectCar(CarType.AETHER_CONCEPT)
    physics.startRaceCountdown()

    val input = RaceInputState()
    var steps = 0
    val dt = 1f / 60f
    // Driver steers smoothly toward lookahead point 18m down the track and fires nitro on straights
    while (physics.phase != RacePhase.FINISHED && steps < 60 * 35) {
      if (physics.phase == RacePhase.RACING) {
        val proj = track.projectPosition(physics.carX, physics.carZ)
        val lookahead = track.sampleAtDistance(proj.sample.sDist + 18f)
        val dx = lookahead.x - physics.carX
        val dz = lookahead.z - physics.carZ
        val targetYaw = atan2(dx, dz)
        var err = targetYaw - physics.carYaw
        while (err > PI.toFloat()) err -= (2.0 * PI).toFloat()
        while (err < -PI.toFloat()) err += (2.0 * PI).toFloat()

        input.steerLeft = err > 0.04f
        input.steerRight = err < -0.04f
        input.nitroPressed = kotlin.math.abs(err) < 0.14f && physics.nitroLevel > 0.12f
        input.brakePressed = kotlin.math.abs(err) > 0.45f && physics.forwardSpeedMs > 46f
      }
      physics.step(dt, input)
      steps++
    }

    assertEquals("Simulated driver should complete the single lap cleanly", RacePhase.FINISHED, physics.phase)
    assertTrue(
      "Expected ~20s sprint lap (15s..25s), measured ${physics.lapTimeSec}s",
      physics.lapTimeSec in 15.0f..25.0f,
    )
    assertNotNull(physics.bestLapSec)
    assertTrue(physics.isNewBest)
    assertFalse(physics.wrongWay)
  }
}
