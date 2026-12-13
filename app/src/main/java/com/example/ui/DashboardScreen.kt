/*
 * Botlang — NBot Language System
 * Copyright (C) 2026 Tamal Mitra
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.nbot.BasisType
import com.example.nbot.BotInfo
import com.example.nbot.GraphEdgeInfo
import com.example.nbot.InspectionSnapshot
import com.example.nbot.VitalsHistoryPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun DashboardScreen(
  snapshot: InspectionSnapshot,
  selectedBotId: String?,
  onSelectBot: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Health Alerts if any
    snapshot.healthAlerts.forEach { alert ->
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = alert,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onErrorContainer,
          modifier = Modifier.padding(12.dp),
        )
      }
    }

    // TOP ROW: System Vitals & Rolling Sparklines
    VitalsSection(snapshot = snapshot)

    // CONTEXT TRACKS: 4 Multi-Aspect EMA Registers
    ContextTracksCard(snapshot = snapshot)

    // PATTERN GRAPH DAG VISUALIZATION
    PatternGraphCard(bots = snapshot.bots, edges = snapshot.edges, isDag = snapshot.vitals.isDag)

    // BOT REGISTRY TABLE / CARDS
    BotRegistrySection(
      bots = snapshot.bots,
      selectedBotId = selectedBotId,
      onSelectBot = onSelectBot,
    )

    // SPARSE RETRIEVAL STORE (Sorted by Importance Score — Eviction Order)
    RetrievalStoreSection(snapshot = snapshot)
  }
}

@Composable
private fun VitalsSection(snapshot: InspectionSnapshot) {
  val v = snapshot.vitals
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth().testTag("dashboard_vitals_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("System Vitals (Meta-Bot)", style = MaterialTheme.typography.titleMedium)
        Text(
          text = "${v.tokensProcessed} tok · ~${v.memoryKbEstimate} KB",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VitalMetricTile("Embed Cos", "%.2f".format(v.embedMeanCosine), Modifier.weight(1f))
        VitalMetricTile("Gate Entropy", "%.2f".format(v.gateEntropy), Modifier.weight(1f))
        VitalMetricTile("Recall Hit", "${(v.retrievalHitRate * 100).toInt()}%", Modifier.weight(1f))
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VitalMetricTile("Track Cos", "%.2f".format(v.trackInterCosine), Modifier.weight(1f))
        VitalMetricTile("Bots", "${v.activeBotCount}/${v.totalBotCount}", Modifier.weight(1f))
        VitalMetricTile("Graph DAG", "${v.edgeCount} (${if (v.isDag) "DAG" else "Cycle"})", Modifier.weight(1f))
      }

      if (snapshot.history.size >= 2) {
        Text("Rolling Gate Entropy (cyan) & Recall Hit Rate (mint)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        VitalsSparklineCanvas(history = snapshot.history)
      }
    }
  }
}

@Composable
private fun VitalMetricTile(label: String, value: String, modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
private fun VitalsSparklineCanvas(history: List<VitalsHistoryPoint>) {
  val lineA = MaterialTheme.colorScheme.primary
  val lineB = MaterialTheme.colorScheme.tertiary
  val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)

  Canvas(modifier = Modifier.fillMaxWidth().height(84.dp)) {
    val w = size.width
    val h = size.height
    drawLine(gridColor, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1.dp.toPx())
    val n = history.size
    if (n < 2) return@Canvas

    val pathEntropy = Path()
    val pathHit = Path()
    history.forEachIndexed { idx, pt ->
      val x = idx.toFloat() / (n - 1).toFloat() * w
      val yEnt = h - (pt.gateEntropy / 2.6f).coerceIn(0f, 1f) * (h - 8f) - 4f
      val yHit = h - pt.retrievalHitRate.coerceIn(0f, 1f) * (h - 8f) - 4f
      if (idx == 0) {
        pathEntropy.moveTo(x, yEnt)
        pathHit.moveTo(x, yHit)
      } else {
        pathEntropy.lineTo(x, yEnt)
        pathHit.lineTo(x, yHit)
      }
    }
    drawPath(pathEntropy, color = lineA, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
    drawPath(pathHit, color = lineB, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
  }
}

@Composable
private fun ContextTracksCard(snapshot: InspectionSnapshot) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Multi-Aspect EMA Tracks (4 x R^32)", style = MaterialTheme.typography.titleMedium)
      snapshot.tracks.forEach { tr ->
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${tr.type.label} (α=${tr.alpha})", style = MaterialTheme.typography.labelMedium)
            Text("norm=${"%.2f".format(tr.norm)} · ${tr.saturationLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
          }
          LinearProgressIndicator(
            progress = { (tr.norm / 4.0f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(5.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun PatternGraphCard(bots: List<BotInfo>, edges: List<GraphEdgeInfo>, isDag: Boolean) {
  val linearColor = Color(0xFF22C55E)
  val polyColor = Color(0xFFF59E0B)
  val fourierColor = Color(0xFF22D3EE)
  val rbfColor = Color(0xFFA855F7)
  val edgeColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)

  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth().testTag("pattern_graph_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Pattern Graph DAG", style = MaterialTheme.typography.titleMedium)
        Text(
          text = "${bots.size} nodes · ${edges.size} edges · ${if (isDag) "DAG verified" else "Cycle!"}",
          style = MaterialTheme.typography.labelSmall,
          color = if (isDag) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
        )
      }

      Canvas(modifier = Modifier.fillMaxWidth().height(170.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val rx = (size.width * 0.38f).coerceAtLeast(40f)
        val ry = (size.height * 0.36f).coerceAtLeast(32f)
        val n = bots.size.coerceAtLeast(1)
        val positions = HashMap<String, Offset>()
        bots.forEachIndexed { idx, b ->
          val angle = (2.0 * PI * idx / n) - PI / 2.0
          positions[b.id] = Offset(cx + (rx * cos(angle)).toFloat(), cy + (ry * sin(angle)).toFloat())
        }

        edges.forEach { e ->
          val p1 = positions[e.fromId]
          val p2 = positions[e.toId]
          if (p1 != null && p2 != null) {
            drawLine(
              color = edgeColor,
              start = p1,
              end = p2,
              strokeWidth = (1.5f + e.weight * 4f).dp.toPx(),
            )
          }
        }

        bots.forEach { b ->
          val p = positions[b.id] ?: return@forEach
          val color =
            when (b.basis) {
              BasisType.LINEAR -> linearColor
              BasisType.POLYNOMIAL -> polyColor
              BasisType.FOURIER -> fourierColor
              BasisType.RBF -> rbfColor
            }
          val radius = (7f + b.activationRate * 14f).dp.toPx()
          drawCircle(color = color, radius = radius, center = p)
        }
      }

      Text(
        text = "Nodes: Green=Linear · Amber=Poly · Cyan=Fourier · Violet=RBF",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (edges.isNotEmpty()) {
        edges.take(4).forEach { e ->
          Text(
            text = "${e.fromId} → ${e.toId}  (w=${"%.2f".format(e.weight)}, co=${e.coActivationCount})",
            style = MaterialTheme.typography.labelSmall,
          )
        }
      }
    }
  }
}

@Composable
private fun BotRegistrySection(
  bots: List<BotInfo>,
  selectedBotId: String?,
  onSelectBot: (String) -> Unit,
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth().testTag("bot_registry_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Bot Registry (${bots.size} bots — tap to inspect)", style = MaterialTheme.typography.titleMedium)
      bots.forEach { bot ->
        val selected = bot.id == selectedBotId
        Surface(
          shape = RoundedCornerShape(12.dp),
          color =
            if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
          modifier = Modifier.fillMaxWidth().clickable { onSelectBot(bot.id) },
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(bot.id, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
              Text(
                text = "${bot.basis.label} · ${bot.aspect.label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Text(
              text = "rate=${(bot.activationRate * 100).toInt()}% · loss=${"%.2f".format(bot.recentLoss)} · params=${bot.paramCount} · ${bot.status.label}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (selected) {
              Spacer(Modifier.height(4.dp))
              Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface) {
                Text(
                  text = bot.specText,
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.fillMaxWidth().padding(8.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RetrievalStoreSection(snapshot: InspectionSnapshot) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth().testTag("retrieval_store_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Sparse Retrieval Store (${snapshot.retrievalStore.size}/64)", style = MaterialTheme.typography.titleMedium)
        Text("Importance-Weighted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
      }
      if (snapshot.retrievalStore.isEmpty()) {
        Text(
          text = "Store is empty. Ingest text in Learning mode to capture notable keys.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        snapshot.retrievalStore.take(12).forEach { entry ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(entry.tokenLabel, style = MaterialTheme.typography.labelLarge)
              Text(
                text = "age=${entry.age} · hits=${entry.retrievalCount} · nov=${"%.2f".format(entry.creationScore)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Spacer(Modifier.width(8.dp))
            Box(contentAlignment = Alignment.CenterEnd) {
              Text(
                text = "imp=${"%.2f".format(entry.importanceScore)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary,
              )
            }
          }
        }
      }
    }
  }
}
