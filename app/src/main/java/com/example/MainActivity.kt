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

import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.racing.CarType
import com.example.racing.RaceAudio
import com.example.racing.RaceGlRenderer
import com.example.racing.RaceHudSnapshot
import com.example.racing.RaceInputState
import com.example.racing.RacePhase
import com.example.racing.RacePhysics
import com.example.racing.RaceTrack
import com.example.ui.RaceHudOverlay
import com.example.ui.theme.BotlangTheme

class MainActivity : ComponentActivity() {
  private val track by lazy { RaceTrack() }
  private val physics by lazy { RacePhysics(track) }
  private val input = RaceInputState()
  private val audio = RaceAudio()

  private var glView: GLSurfaceView? = null
  private var hudState by mutableStateOf(RaceHudSnapshot())

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val prefs = getSharedPreferences("nitro_lap_prefs", Context.MODE_PRIVATE)
    val savedBest = prefs.getFloat("best_lap_sec", -1f)
    if (savedBest > 0f) {
      physics.bestLapSec = savedBest
    }
    hudState = physics.snapshot(audio.soundEnabled, input.autoAccelerate)

    setContent {
      BotlangTheme(darkTheme = true) {
        val currentHud = hudState
        BackHandler(enabled = currentHud.phase != RacePhase.GARAGE) {
          glView?.queueEvent {
            physics.returnToGarage()
            hudState = physics.snapshot(audio.soundEnabled, input.autoAccelerate)
          }
        }

        Box(modifier = Modifier.fillMaxSize()) {
          AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
              GLSurfaceView(ctx).apply {
                setEGLContextClientVersion(3)
                preserveEGLContextOnPause = true
                setRenderer(
                  RaceGlRenderer(
                    context = ctx,
                    physics = physics,
                    input = input,
                    audio = audio,
                    onHudUpdate = { snap ->
                      if (snap.isNewBest && snap.bestLapSec != null) {
                        prefs.edit().putFloat("best_lap_sec", snap.bestLapSec).apply()
                      }
                      runOnUiThread { hudState = snap }
                    },
                  )
                )
                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                glView = this
              }
            },
          )

          RaceHudOverlay(
            hud = currentHud,
            onSelectCar = { car: CarType ->
              glView?.queueEvent {
                physics.selectCar(car)
                val snap = physics.snapshot(audio.soundEnabled, input.autoAccelerate)
                runOnUiThread { hudState = snap }
              }
            },
            onStartRace = {
              glView?.queueEvent {
                physics.startRaceCountdown()
                val snap = physics.snapshot(audio.soundEnabled, input.autoAccelerate)
                runOnUiThread { hudState = snap }
              }
            },
            onReturnToGarage = {
              glView?.queueEvent {
                physics.returnToGarage()
                val snap = physics.snapshot(audio.soundEnabled, input.autoAccelerate)
                runOnUiThread { hudState = snap }
              }
            },
            onToggleSound = {
              audio.soundEnabled = !audio.soundEnabled
              hudState = hudState.copy(soundEnabled = audio.soundEnabled)
            },
            onToggleAutoGas = {
              input.autoAccelerate = !input.autoAccelerate
              hudState = hudState.copy(autoAccelerate = input.autoAccelerate)
            },
            onSteerLeft = { pressed -> input.steerLeft = pressed },
            onSteerRight = { pressed -> input.steerRight = pressed },
            onNitro = { pressed -> input.nitroPressed = pressed },
            onBrake = { pressed -> input.brakePressed = pressed },
            onThrottle = { pressed -> input.throttlePressed = pressed },
          )
        }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    glView?.onResume()
    audio.start()
  }

  override fun onPause() {
    audio.stop()
    glView?.onPause()
    super.onPause()
  }
}
