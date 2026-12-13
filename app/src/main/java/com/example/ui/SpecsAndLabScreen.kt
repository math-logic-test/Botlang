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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.nbot.EvaluationCheckResult
import com.example.nbot.InspectionSnapshot

@Composable
fun SpecsAndLabScreen(
  snapshot: InspectionSnapshot,
  evalResults: List<EvaluationCheckResult>,
  isBusy: Boolean,
  onRunEval: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Quantitative Week 1-7 Evaluation Gates
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
      modifier = Modifier.fillMaxWidth().testTag("eval_suite_card"),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Quantitative Evaluation Gates (Week 1–7)", style = MaterialTheme.typography.titleMedium)
        Text(
          text = "Runs live mathematical checks on embeddings, multi-aspect context, importance-weighted eviction, gating entropy, Pattern Graph DAG, constrained decoding, and lifecycle bounds.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
          onClick = onRunEval,
          enabled = !isBusy,
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_eval_button"),
        ) {
          Icon(Icons.Outlined.Science, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text("Run Evaluation Gates")
        }

        evalResults.forEach { check ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color =
              if (check.passed) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
              else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = if (check.passed) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                contentDescription = if (check.passed) "Passed" else "Failed",
                tint = if (check.passed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(check.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text("${check.metricLabel} · target ${check.thresholdLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              Text(
                text = check.measuredValue,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
    }

    // Declarative BotLang Spec Export
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
      modifier = Modifier.fillMaxWidth().testTag("declarative_specs_card"),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Declarative BotLang Specs (${snapshot.bots.size})", style = MaterialTheme.typography.titleMedium)
        snapshot.bots.take(6).forEach { bot ->
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = bot.specText,
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier.padding(10.dp),
            )
          }
        }
      }
    }

    // System Attribution & License Notice
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Botlang · NBot Language System v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
        Text("Author & Copyright Holder: Tamal Mitra (© 2026)", style = MaterialTheme.typography.bodyMedium)
        Text("License: GNU General Public License v3.0 (GPL-3.0)", style = MaterialTheme.typography.bodyMedium)
        Text(
          text = "CPU-only interpretable language processor (~1.3 MB working memory target). Zero cloud LLM dependency.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
