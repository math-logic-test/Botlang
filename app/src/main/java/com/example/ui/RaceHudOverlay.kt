/*
 * Nitro Lap — 3D Sprint Racing Game
 * Copyright (C) 2026 Tamal Mitra
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.racing.CarType
import com.example.racing.LapMedal
import com.example.racing.MinimapPoint
import com.example.racing.RaceHudSnapshot
import com.example.racing.RacePhase
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val NitroCyan = Color(0xFF22D3EE)
private val NitroAmber = Color(0xFFF59E0B)
private val BrakeRed = Color(0xFFEF4444)
private val ApexEmerald = Color(0xFF10B981)
private val HudGlass = Color(0xBF0B1221)
private val HudGlassLight = Color(0x99162033)

@Composable
fun RaceHudOverlay(
  hud: RaceHudSnapshot,
  onSelectCar: (CarType) -> Unit,
  onStartRace: () -> Unit,
  onReturnToGarage: () -> Unit,
  onToggleSound: () -> Unit,
  onToggleAutoGas: () -> Unit,
  onSteerLeft: (Boolean) -> Unit,
  onSteerRight: (Boolean) -> Unit,
  onNitro: (Boolean) -> Unit,
  onBrake: (Boolean) -> Unit,
  onThrottle: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize()) {
    // Peripheral radial speed-lines overlay during active Nitro Boost
    if (hud.nitroActive && hud.phase == RacePhase.RACING) {
      NitroSpeedLinesOverlay(modifier = Modifier.fillMaxSize())
    }

    Box(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
      when (hud.phase) {
        RacePhase.GARAGE -> {
          GarageOverlay(
            hud = hud,
            onSelectCar = onSelectCar,
            onStartRace = onStartRace,
            onToggleSound = onToggleSound,
          )
        }
        RacePhase.COUNTDOWN, RacePhase.RACING -> {
          ActiveRaceHud(
            hud = hud,
            onToggleSound = onToggleSound,
            onToggleAutoGas = onToggleAutoGas,
            onRestart = onStartRace,
            onReturnToGarage = onReturnToGarage,
            onSteerLeft = onSteerLeft,
            onSteerRight = onSteerRight,
            onNitro = onNitro,
            onBrake = onBrake,
            onThrottle = onThrottle,
          )
        }
        RacePhase.FINISHED -> {
          FinishLapOverlay(
            hud = hud,
            onRaceAgain = onStartRace,
            onGarage = onReturnToGarage,
          )
        }
      }
    }
  }
}

@Composable
private fun GarageOverlay(
  hud: RaceHudSnapshot,
  onSelectCar: (CarType) -> Unit,
  onStartRace: () -> Unit,
  onToggleSound: () -> Unit,
) {
  Box(modifier = Modifier.fillMaxSize()) {
    // Top Header Bar
    Row(
      modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = HudGlass,
        border = BorderStroke(1.dp, NitroCyan.copy(alpha = 0.4f)),
      ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
          Text(
            text = "NITRO LAP",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = stringResource(R.string.game_tagline),
            style = MaterialTheme.typography.labelSmall,
            color = NitroCyan,
          )
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = HudGlass,
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        ) {
          Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.End) {
            Text("BEST LAP", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
            Text(
              text = hud.bestLapSec?.let { formatSec(it) } ?: "--.--s",
              style = MaterialTheme.typography.titleMedium,
              color = ApexEmerald,
              fontWeight = FontWeight.Bold,
            )
          }
        }
        Surface(
          shape = CircleShape,
          color = HudGlass,
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        ) {
          IconButton(
            onClick = onToggleSound,
            modifier = Modifier.size(48.dp).testTag("sound_toggle_button"),
          ) {
            Icon(
              imageVector = if (hud.soundEnabled) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff,
              contentDescription = stringResource(R.string.hud_sound_toggle),
              tint = Color.White,
            )
          }
        }
      }
    }

    // Bottom Car Picker & Start Dock (keeps center 3D orbiting car unobstructed)
    Card(
      shape = RoundedCornerShape(22.dp),
      colors = CardDefaults.cardColors(containerColor = HudGlass),
      border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 560.dp)
        .align(Alignment.BottomCenter)
        .testTag("garage_card"),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          CarType.entries.forEach { car ->
            val selected = car == hud.selectedCar
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = if (selected) NitroCyan.copy(alpha = 0.20f) else HudGlassLight,
              border = BorderStroke(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) NitroCyan else Color.White.copy(alpha = 0.14f),
              ),
              modifier = Modifier
                .weight(1f)
                .height(54.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { onSelectCar(car) }
                .testTag("car_pick_${car.name.lowercase()}"),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                  text = car.title,
                  style = MaterialTheme.typography.labelLarge,
                  color = if (selected) NitroCyan else Color.White,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                )
                Text(
                  text = "${(car.nitroMaxSpeedMs * 3.6f).toInt()} km/h",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color(0xFF94A3B8),
                )
              }
            }
          }
        }

        val spec = hud.selectedCar
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          StatMeter("SPEED", spec.speedRating / 10f, NitroCyan, Modifier.weight(1f))
          StatMeter("NITRO", spec.nitroRating / 10f, NitroAmber, Modifier.weight(1f))
          StatMeter("GRIP", spec.gripRating / 10f, ApexEmerald, Modifier.weight(1f))
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${spec.subtitle} · 1 Lap · Target 20.00s",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFCBD5E1),
          )
          Text(
            text = stringResource(R.string.author_credit),
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF64748B),
          )
        }

        Button(
          onClick = onStartRace,
          colors = ButtonDefaults.buttonColors(containerColor = NitroCyan, contentColor = Color(0xFF06131F)),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().height(52.dp).testTag("start_race_button"),
        ) {
          Icon(Icons.Filled.PlayArrow, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.btn_race_now),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

@Composable
private fun StatMeter(label: String, fraction: Float, color: Color, modifier: Modifier = Modifier) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
    LinearProgressIndicator(
      progress = { fraction.coerceIn(0f, 1f) },
      color = color,
      trackColor = Color.White.copy(alpha = 0.12f),
      modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
    )
  }
}

@Composable
private fun ActiveRaceHud(
  hud: RaceHudSnapshot,
  onToggleSound: () -> Unit,
  onToggleAutoGas: () -> Unit,
  onRestart: () -> Unit,
  onReturnToGarage: () -> Unit,
  onSteerLeft: (Boolean) -> Unit,
  onSteerRight: (Boolean) -> Unit,
  onNitro: (Boolean) -> Unit,
  onBrake: (Boolean) -> Unit,
  onThrottle: (Boolean) -> Unit,
) {
  Box(modifier = Modifier.fillMaxSize()) {
    // Top Telemetry Row
    Row(
      modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      // Lap Timer + Target 20s Delta + Lap Progress
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = HudGlass,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
      ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = formatSec(hud.lapTimeSec),
              style = MaterialTheme.typography.headlineMedium,
              color = Color.White,
              fontWeight = FontWeight.Bold,
            )
            val remaining = (hud.targetTimeSec - hud.lapTimeSec)
            Text(
              text = if (remaining >= 0f) "PAR ${formatSec(remaining)}" else "+${formatSec(-remaining)}",
              style = MaterialTheme.typography.labelMedium,
              color = if (remaining >= 0f) ApexEmerald else NitroAmber,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "P${hud.position}/2",
              style = MaterialTheme.typography.labelLarge,
              color = if (hud.position == 1) ApexEmerald else NitroAmber,
              fontWeight = FontWeight.Bold,
            )
            LinearProgressIndicator(
              progress = { hud.lapProgress },
              color = NitroCyan,
              trackColor = Color.White.copy(alpha = 0.15f),
              modifier = Modifier.width(88.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
            )
            Text("${(hud.lapProgress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
          }
        }
      }

      // Top-Right: Minimap + Quick Actions
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
        if (hud.minimapPath.isNotEmpty()) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = HudGlass,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
          ) {
            CircuitMinimap(
              points = hud.minimapPath,
              playerX = hud.playerMinimapX,
              playerY = hud.playerMinimapY,
              rivalX = hud.rivalMinimapX,
              rivalY = hud.rivalMinimapY,
              modifier = Modifier.size(64.dp).padding(6.dp),
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HudSmallButton(
              onClick = onRestart,
              contentDescription = "Restart Lap",
              testTag = "restart_button",
            ) {
              Icon(Icons.Filled.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            HudSmallButton(
              onClick = onReturnToGarage,
              contentDescription = stringResource(R.string.btn_garage),
              testTag = "garage_button",
            ) {
              Icon(Icons.Outlined.DirectionsCar, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HudSmallButton(
              onClick = onToggleSound,
              contentDescription = stringResource(R.string.hud_sound_toggle),
              testTag = "race_sound_button",
            ) {
              Icon(
                if (hud.soundEnabled) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
              )
            }
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (hud.autoAccelerate) ApexEmerald.copy(alpha = 0.25f) else HudGlass,
              border = BorderStroke(1.dp, if (hud.autoAccelerate) ApexEmerald else Color.White.copy(alpha = 0.18f)),
              modifier = Modifier
                .height(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleAutoGas)
                .testTag("auto_gas_toggle"),
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(
                  text = if (hud.autoAccelerate) "AUTO" else "MANUAL",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }
      }
    }

    // Center Countdown / GO! / Wrong-Way Alerts
    Column(
      modifier = Modifier.align(Alignment.Center).padding(bottom = 90.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      AnimatedVisibility(visible = hud.phase == RacePhase.COUNTDOWN, enter = fadeIn(), exit = fadeOut()) {
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = HudGlass,
          border = BorderStroke(2.dp, NitroAmber),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              for (light in 3 downTo 1) {
                val lit = hud.countdownSeconds <= light
                Box(
                  modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(if (lit) BrakeRed else Color(0xFF334155)),
                )
              }
            }
            Spacer(Modifier.height(6.dp))
            Text(
              text = "${hud.countdownSeconds}",
              fontSize = 52.sp,
              fontWeight = FontWeight.Bold,
              color = Color.White,
            )
          }
        }
      }

      AnimatedVisibility(visible = hud.goBannerVisible, enter = fadeIn(), exit = fadeOut()) {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = ApexEmerald.copy(alpha = 0.90f),
        ) {
          Text(
            text = "GO!! NITRO READY",
            style = MaterialTheme.typography.headlineMedium,
            color = Color(0xFF042F1E),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
          )
        }
      }

      if (hud.wrongWay) {
        Surface(shape = RoundedCornerShape(12.dp), color = BrakeRed.copy(alpha = 0.9f)) {
          Text(
            text = "WRONG WAY",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
          )
        }
      }
    }

    // Bottom Driving Controls + Speedometer / Nitro Gauge
    Row(
      modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Bottom,
    ) {
      // Left Thumb Steering Pads (Multi-touch enabled)
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
        MultiTouchPad(
          onPressChange = onSteerLeft,
          activeColor = NitroCyan,
          modifier = Modifier.size(68.dp).testTag("steer_left_pad"),
        ) { pressed ->
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = stringResource(R.string.hud_steer_left),
            tint = if (pressed) Color(0xFF06131F) else Color.White,
            modifier = Modifier.size(38.dp),
          )
        }
        MultiTouchPad(
          onPressChange = onSteerRight,
          activeColor = NitroCyan,
          modifier = Modifier.size(68.dp).testTag("steer_right_pad"),
        ) { pressed ->
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = stringResource(R.string.hud_steer_right),
            tint = if (pressed) Color(0xFF06131F) else Color.White,
            modifier = Modifier.size(38.dp),
          )
        }
      }

      // Center Speedometer & Nitro Tank
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = HudGlass,
        border = BorderStroke(1.dp, if (hud.nitroActive) NitroCyan else Color.White.copy(alpha = 0.16f)),
        modifier = Modifier.padding(horizontal = 6.dp),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "${hud.speedKmh}",
              fontSize = 26.sp,
              fontWeight = FontWeight.Bold,
              color = if (hud.nitroActive) NitroCyan else Color.White,
            )
            Text("KM/H", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
            Spacer(Modifier.width(4.dp))
            Text("G${hud.gear}", style = MaterialTheme.typography.labelMedium, color = NitroAmber, fontWeight = FontWeight.Bold)
          }
          LinearProgressIndicator(
            progress = { hud.nitroLevel },
            color = if (hud.nitroActive) NitroAmber else NitroCyan,
            trackColor = Color.White.copy(alpha = 0.15f),
            modifier = Modifier.width(106.dp).height(7.dp).clip(RoundedCornerShape(4.dp)),
          )
          Text(
            text = if (hud.nitroActive) "BOOSTING!" else "NITRO ${(hud.nitroLevel * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = if (hud.nitroActive) NitroAmber else Color(0xFF94A3B8),
          )
        }
      }

      // Right Thumb Pedals: Brake + optional Gas + Nitro Booster
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        MultiTouchPad(
          onPressChange = onBrake,
          activeColor = BrakeRed,
          modifier = Modifier.size(width = 58.dp, height = 66.dp).testTag("brake_pad"),
        ) { pressed ->
          Text(
            text = stringResource(R.string.hud_brake),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (pressed) Color.White else Color(0xFFFCA5A5),
          )
        }

        if (!hud.autoAccelerate) {
          MultiTouchPad(
            onPressChange = onThrottle,
            activeColor = ApexEmerald,
            modifier = Modifier.size(width = 58.dp, height = 66.dp).testTag("gas_pad"),
          ) { pressed ->
            Text(
              text = "GAS",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = if (pressed) Color(0xFF042F1E) else ApexEmerald,
            )
          }
        }

        MultiTouchPad(
          onPressChange = onNitro,
          activeColor = NitroAmber,
          idleColor = if (hud.nitroLevel > 0.1f) Color(0xCC0E3A53) else HudGlass,
          borderColor = if (hud.nitroActive) NitroAmber else NitroCyan,
          modifier = Modifier.size(76.dp).testTag("nitro_pad"),
        ) { pressed ->
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = Icons.Filled.Bolt,
              contentDescription = stringResource(R.string.hud_nitro),
              tint = if (pressed || hud.nitroActive) Color(0xFF1A0F00) else NitroCyan,
              modifier = Modifier.size(28.dp),
            )
            Text(
              text = stringResource(R.string.hud_nitro),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = if (pressed || hud.nitroActive) Color(0xFF1A0F00) else Color.White,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun FinishLapOverlay(
  hud: RaceHudSnapshot,
  onRaceAgain: () -> Unit,
  onGarage: () -> Unit,
) {
  val medal =
    when {
      hud.lapTimeSec < 19.5f -> LapMedal.GOLD
      hud.lapTimeSec < 21.0f -> LapMedal.SILVER
      else -> LapMedal.BRONZE
    }
  val medalColor =
    when (medal) {
      LapMedal.GOLD -> Color(0xFFFBBF24)
      LapMedal.SILVER -> Color(0xFFE2E8F0)
      LapMedal.BRONZE -> Color(0xFFFB923C)
    }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Card(
      shape = RoundedCornerShape(24.dp),
      colors = CardDefaults.cardColors(containerColor = HudGlass),
      border = BorderStroke(1.5.dp, medalColor.copy(alpha = 0.7f)),
      modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp).testTag("finish_card"),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Filled.Flag, contentDescription = null, tint = medalColor)
          Text(medal.label, style = MaterialTheme.typography.titleMedium, color = medalColor, fontWeight = FontWeight.Bold)
        }

        Text(
          text = formatSec(hud.lapTimeSec),
          style = MaterialTheme.typography.displaySmall,
          fontSize = 44.sp,
          color = Color.White,
          fontWeight = FontWeight.Bold,
        )

        if (hud.isNewBest) {
          Surface(shape = RoundedCornerShape(12.dp), color = ApexEmerald.copy(alpha = 0.25f)) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = ApexEmerald, modifier = Modifier.size(16.dp))
              Text("NEW PERSONAL BEST", style = MaterialTheme.typography.labelMedium, color = ApexEmerald, fontWeight = FontWeight.Bold)
            }
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          FinishStatBox("TOP SPEED", "${hud.topSpeedKmh} km/h", NitroCyan, Modifier.weight(1f))
          FinishStatBox("POSITION", if (hud.rivalBeat) "1st / 2" else "2nd / 2", if (hud.rivalBeat) ApexEmerald else NitroAmber, Modifier.weight(1f))
          FinishStatBox("NITRO", "${hud.nitroUses}x", NitroAmber, Modifier.weight(1f))
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedButton(
            onClick = onGarage,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).height(50.dp).testTag("finish_garage_button"),
          ) {
            Text(stringResource(R.string.btn_garage), color = Color.White)
          }
          Button(
            onClick = onRaceAgain,
            colors = ButtonDefaults.buttonColors(containerColor = NitroCyan, contentColor = Color(0xFF06131F)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1.4f).height(50.dp).testTag("race_again_button"),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.btn_race_again), fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

@Composable
private fun FinishStatBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = HudGlassLight,
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
      Text(value, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
private fun MultiTouchPad(
  onPressChange: (Boolean) -> Unit,
  activeColor: Color,
  idleColor: Color = HudGlass,
  borderColor: Color = Color.White.copy(alpha = 0.22f),
  modifier: Modifier = Modifier,
  content: @Composable (Boolean) -> Unit,
) {
  var pressed by remember { mutableStateOf(false) }
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .clip(RoundedCornerShape(18.dp))
      .background(if (pressed) activeColor else idleColor)
      .border(1.5.dp, if (pressed) activeColor else borderColor, RoundedCornerShape(18.dp))
      .pointerInput(Unit) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false)
          pressed = true
          onPressChange(true)
          try {
            waitForUpOrCancellation()
          } finally {
            pressed = false
            onPressChange(false)
          }
        }
      },
  ) {
    content(pressed)
  }
}

@Composable
private fun HudSmallButton(
  onClick: () -> Unit,
  contentDescription: String,
  testTag: String,
  content: @Composable () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = HudGlass,
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
    modifier = Modifier
      .size(38.dp)
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .testTag(testTag),
  ) {
    Box(contentAlignment = Alignment.Center) {
      content()
    }
  }
}

@Composable
private fun CircuitMinimap(
  points: List<MinimapPoint>,
  playerX: Float,
  playerY: Float,
  rivalX: Float,
  rivalY: Float,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    if (points.size < 2) return@Canvas
    val path = Path()
    points.forEachIndexed { idx, p ->
      val px = p.nx * size.width
      val py = p.ny * size.height
      if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(path, color = Color(0xFF94A3B8), style = Stroke(width = 3.5f, cap = StrokeCap.Round))
    drawCircle(color = NitroAmber, radius = 4.5f, center = Offset(rivalX * size.width, rivalY * size.height))
    drawCircle(color = NitroCyan, radius = 5.5f, center = Offset(playerX * size.width, playerY * size.height))
  }
}

@Composable
private fun NitroSpeedLinesOverlay(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.45f
    val maxR = size.maxDimension * 0.72f
    val innerR = size.minDimension * 0.36f
    val rays = 24
    val brush = Brush.radialGradient(
      colors = listOf(Color.Transparent, NitroCyan.copy(alpha = 0.18f)),
      center = Offset(cx, cy),
      radius = maxR,
    )
    drawRect(brush = brush)
    for (i in 0 until rays) {
      val angle = (i * (360f / rays)) * (Math.PI / 180.0)
      val x0 = cx + cos(angle).toFloat() * innerR
      val y0 = cy + sin(angle).toFloat() * innerR
      val x1 = cx + cos(angle).toFloat() * maxR
      val y1 = cy + sin(angle).toFloat() * maxR
      drawLine(
        color = if (i % 2 == 0) NitroCyan.copy(alpha = 0.35f) else NitroAmber.copy(alpha = 0.25f),
        start = Offset(x0, y0),
        end = Offset(x1, y1),
        strokeWidth = 2.5f,
      )
    }
  }
}

private fun formatSec(sec: Float): String = String.format(Locale.US, "%.2fs", sec.coerceAtLeast(0f))
