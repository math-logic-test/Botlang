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

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure-Kotlin procedural AudioTrack synth for engine RPM purr, nitro jet boost, countdown beeps, and lap finish chime.
 */
class RaceAudio {
  @Volatile var soundEnabled: Boolean = true
  @Volatile private var running: Boolean = false
  @Volatile private var targetRpmNorm: Float = 0f
  @Volatile private var targetNitro: Boolean = false
  @Volatile private var engineActive: Boolean = false
  @Volatile private var beepFreqHz: Float = 0f
  @Volatile private var beepTimerSec: Float = 0f

  private var workerThread: Thread? = null

  fun start() {
    if (running) return
    running = true
    workerThread =
      thread(isDaemon = true, name = "NitroLapAudio") {
        val sampleRate = 22050
        val bufSamples = 1024
        val minBuf =
          AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
          )
        val track =
          runCatching {
            AudioTrack.Builder()
              .setAudioAttributes(
                AudioAttributes.Builder()
                  .setUsage(AudioAttributes.USAGE_GAME)
                  .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                  .build()
              )
              .setAudioFormat(
                AudioFormat.Builder()
                  .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                  .setSampleRate(sampleRate)
                  .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                  .build()
              )
              .setTransferMode(AudioTrack.MODE_STREAM)
              .setBufferSizeInBytes(maxOf(minBuf, bufSamples * 4))
              .build()
          }.getOrNull() ?: return@thread

        val pcm = ShortArray(bufSamples)
        var phase1 = 0.0
        var phase2 = 0.0
        var beepPhase = 0.0
        var noiseSeed = 1337
        var smoothRpm = 0f

        runCatching { track.play() }

        while (running) {
          smoothRpm += (targetRpmNorm - smoothRpm) * 0.12f
          val baseFreq = 68.0 + smoothRpm * 165.0 + (if (targetNitro) 52.0 else 0.0)
          val invRate = 2.0 * PI / sampleRate

          for (i in 0 until bufSamples) {
            var mix = 0.0
            if (soundEnabled && engineActive) {
              phase1 += baseFreq * invRate
              phase2 += (baseFreq * 1.98) * invRate
              if (phase1 > 2.0 * PI) phase1 -= 2.0 * PI
              if (phase2 > 2.0 * PI) phase2 -= 2.0 * PI

              val engineWave = 0.65 * sin(phase1) + 0.35 * sin(phase2)
              mix += engineWave * (0.14 + 0.18 * smoothRpm)

              if (targetNitro) {
                noiseSeed = noiseSeed * 1103515245 + 12345
                val white = ((noiseSeed ushr 16) and 0x7FFF) / 16384.0 - 1.0
                mix += white * 0.14
              }
            }

            if (soundEnabled && beepTimerSec > 0f) {
              beepPhase += beepFreqHz * invRate
              if (beepPhase > 2.0 * PI) beepPhase -= 2.0 * PI
              mix += sin(beepPhase) * 0.25
              beepTimerSec -= 1f / sampleRate
            }

            pcm[i] = (mix.coerceIn(-0.9, 0.9) * 32767.0).toInt().toShort()
          }
          runCatching { track.write(pcm, 0, bufSamples) }
        }

        runCatching {
          track.stop()
          track.release()
        }
      }
  }

  fun stop() {
    running = false
    workerThread = null
  }

  fun updateEngine(rpmNorm: Float, nitroActive: Boolean, active: Boolean) {
    targetRpmNorm = rpmNorm
    targetNitro = nitroActive
    engineActive = active
  }

  fun playCountdownTone(finalGo: Boolean) {
    beepFreqHz = if (finalGo) 987.77f else 523.25f
    beepTimerSec = if (finalGo) 0.28f else 0.13f
  }

  fun playPadPickup() {
    beepFreqHz = 880f
    beepTimerSec = 0.14f
  }

  fun playFinishChime() {
    beepFreqHz = 1046.5f
    beepTimerSec = 0.35f
  }
}
