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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Dataset
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.nbot.DeploymentMode
import com.example.nbot.DomainType
import com.example.nbot.TokenTrace

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConsoleScreen(
  state: NBotUiState,
  onSelectMode: (DeploymentMode) -> Unit,
  onSelectDomain: (DomainType) -> Unit,
  onSelectFunction: (FunctionMode) -> Unit,
  onInputChange: (String) -> Unit,
  onLabelChange: (String) -> Unit,
  onClassesChange: (String) -> Unit,
  onNewFieldChange: (String) -> Unit,
  onAddField: () -> Unit,
  onRemoveField: (String) -> Unit,
  onPromptChange: (String) -> Unit,
  onTemplateChange: (String) -> Unit,
  onStrengthChange: (Float) -> Unit,
  onToggleAutoStrength: (Boolean) -> Unit,
  onLoadCorpus: () -> Unit,
  onReset: () -> Unit,
  onExecute: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Deployment Mode & Quick Actions
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Deployment Mode",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DeploymentMode.entries.forEach { m ->
            FilterChip(
              selected = state.deploymentMode == m,
              onClick = { onSelectMode(m) },
              label = { Text(m.label) },
              modifier = Modifier.testTag("mode_chip_${m.name.lowercase()}"),
            )
          }
        }
        Text(
          text = state.deploymentMode.description,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Text(
          text = "Target Domain",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DomainType.entries.forEach { d ->
            FilterChip(
              selected = state.domain == d,
              onClick = { onSelectDomain(d) },
              label = { Text(d.label) },
              modifier = Modifier.testTag("domain_chip_${d.name.lowercase()}"),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onLoadCorpus,
            enabled = !state.isBusy,
            modifier = Modifier.weight(1f).testTag("load_corpus_button"),
          ) {
            Icon(Icons.Outlined.Dataset, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Load ${state.domain.label}")
          }
          OutlinedButton(
            onClick = onReset,
            enabled = !state.isBusy,
            modifier = Modifier.testTag("reset_engine_button"),
          ) {
            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Reset")
          }
        }
      }
    }

    // Function Selector + Inputs
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FunctionMode.entries.forEach { fn ->
            FilterChip(
              selected = state.functionMode == fn,
              onClick = { onSelectFunction(fn) },
              label = { Text(fn.label) },
              modifier = Modifier.testTag("fn_tab_${fn.name.lowercase()}"),
            )
          }
        }

        if (state.functionMode != FunctionMode.GENERATE) {
          OutlinedTextField(
            value = state.inputText,
            onValueChange = onInputChange,
            label = { Text("Input Text") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth().testTag("console_input_text"),
          )
        }

        when (state.functionMode) {
          FunctionMode.INGEST -> {
            OutlinedTextField(
              value = state.ingestLabel,
              onValueChange = onLabelChange,
              label = { Text("Optional Class Label (for supervised prototype)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("ingest_label_input"),
            )
          }
          FunctionMode.CLASSIFY -> {
            OutlinedTextField(
              value = state.classesText,
              onValueChange = onClassesChange,
              label = { Text("Candidate Classes (comma-separated)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("classify_classes_input"),
            )
          }
          FunctionMode.EXTRACT -> {
            Text(
              text = "Extraction Schema Fields",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              state.schemaFields.forEach { field ->
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                  ) {
                    Text(
                      text = "${field.name}: ${field.type.label}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    IconButton(
                      onClick = { onRemoveField(field.name) },
                      modifier = Modifier.size(28.dp),
                    ) {
                      Icon(Icons.Outlined.Close, contentDescription = "Remove ${field.name}", modifier = Modifier.size(14.dp))
                    }
                  }
                }
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = state.newFieldName,
                onValueChange = onNewFieldChange,
                label = { Text("Add field name") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("new_schema_field_input"),
              )
              OutlinedButton(
                onClick = onAddField,
                modifier = Modifier.testTag("add_schema_field_button"),
              ) {
                Icon(Icons.Outlined.Add, contentDescription = "Add field")
              }
            }
          }
          FunctionMode.GENERATE -> {
            OutlinedTextField(
              value = state.promptText,
              onValueChange = onPromptChange,
              label = { Text("Structured Prompt") },
              minLines = 2,
              modifier = Modifier.fillMaxWidth().testTag("generate_prompt_input"),
            )
            OutlinedTextField(
              value = state.formatTemplate,
              onValueChange = onTemplateChange,
              label = { Text("Constraint Format Template") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("generate_template_input"),
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column {
                Text(
                  text = "Constraint Strength Dial: ${"%.2f".format(state.constraintStrength)}",
                  style = MaterialTheme.typography.labelLarge,
                )
                Text(
                  text = if (state.useAutoStrength) "Auto-suggested by StyleBot" else "Manual override",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Auto", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.width(6.dp))
                Switch(
                  checked = state.useAutoStrength,
                  onCheckedChange = onToggleAutoStrength,
                  modifier = Modifier.testTag("auto_strength_switch"),
                )
              }
            }
            Slider(
              value = state.constraintStrength,
              onValueChange = onStrengthChange,
              valueRange = 0f..1f,
              modifier = Modifier.fillMaxWidth().testTag("constraint_strength_slider"),
            )
          }
        }

        Button(
          onClick = onExecute,
          enabled = !state.isBusy,
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("execute_action_button"),
        ) {
          Icon(
            imageVector = if (state.functionMode == FunctionMode.GENERATE) Icons.Outlined.AutoFixHigh else Icons.Outlined.PlayArrow,
            contentDescription = null,
          )
          Spacer(Modifier.width(8.dp))
          Text("Run ${state.functionMode.label}")
        }
      }
    }

    // Output & Responsible Bots Traceability
    OutputResultsCard(state = state)
  }
}

@Composable
private fun OutputResultsCard(state: NBotUiState) {
  when (state.functionMode) {
    FunctionMode.INGEST -> {
      val res = state.lastIngest ?: return
      ResultContainer(title = "Ingestion Diagnostics (${"%.2f".format(res.processingTimeMs)} ms)") {
        Text(
          text = "Tokens: ${res.tokensProcessed} · New Bots: +${res.newBotsCreated} · Merged: ${res.botsMerged} · Pruned: ${res.botsPruned} · Store +${res.storeEntriesAdded} · Edges +${res.graphEdgesAdded}",
          style = MaterialTheme.typography.bodyMedium,
        )
        TraceChipsSection(res.traces)
      }
    }
    FunctionMode.CLASSIFY -> {
      val res = state.lastClassify ?: return
      ResultContainer(title = "Classification Output (${"%.2f".format(res.processingTimeMs)} ms)") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = res.prediction,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
          ) {
            Text(
              text = "${(res.confidence * 100).toInt()}% confidence",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }
        res.allScores.entries.sortedByDescending { it.value }.forEach { (cls, prob) ->
          Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(cls, style = MaterialTheme.typography.labelMedium)
              Text("${(prob * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            }
            LinearProgressIndicator(
              progress = { prob.coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(6.dp),
            )
          }
        }
        ResponsibleBotsRow(res.responsibleBots, res.gateScores)
        TraceChipsSection(res.traces)
      }
    }
    FunctionMode.EXTRACT -> {
      val res = state.lastExtract ?: return
      ResultContainer(title = "Structured Extraction (${"%.2f".format(res.processingTimeMs)} ms)") {
        res.fields.forEach { field ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(field.fieldName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text("${(field.confidence * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
              }
              Text(
                text = if (field.values.isEmpty()) "No matches found" else field.values.joinToString(", "),
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          }
        }
        ResponsibleBotsRow(res.responsibleBots, emptyMap())
        TraceChipsSection(res.traces)
      }
    }
    FunctionMode.GENERATE -> {
      val res = state.lastGenerate ?: return
      ResultContainer(title = "Constrained Generation (${"%.2f".format(res.processingTimeMs)} ms)") {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = res.generatedText,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(12.dp),
          )
        }
        Text(
          text = "Violations: ${res.constraintViolations} · Strength: ${"%.2f".format(res.appliedStrength)} (suggested ${"%.2f".format(res.suggestedStrength)}) · Self-checks: ${res.selfCorrectionChecks}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("Beam Search (width=3):", style = MaterialTheme.typography.labelMedium)
        res.beamCandidates.forEachIndexed { idx, cand ->
          Text(
            text = "${idx + 1}. $cand",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        ResponsibleBotsRow(res.responsibleBots, emptyMap())
      }
    }
  }
}

@Composable
private fun ResultContainer(title: String, content: @Composable () -> Unit) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth().testTag("console_output_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
      content()
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResponsibleBotsRow(bots: List<String>, gateScores: Map<String, Float>) {
  if (bots.isEmpty()) return
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text("Responsible Bots (Traceability)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      bots.forEach { botId ->
        val gate = gateScores[botId]
        val text = if (gate != null) "$botId (${"%.2f".format(gate)})" else botId
        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
          Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun TraceChipsSection(traces: List<TokenTrace>) {
  if (traces.isEmpty()) return
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      text = "Per-Token Trace (first ${minOf(traces.size, 8)} tokens)",
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      traces.take(8).forEach { tr ->
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        ) {
          Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(tr.tokenText, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text("Freq: ${tr.freqBucket.label}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text("Bots: ${tr.activeBotIds.take(2).joinToString(", ")}", style = MaterialTheme.typography.labelSmall)
            if (tr.retrievedKeys.isNotEmpty()) {
              Text("Recall: ${tr.retrievedKeys.joinToString(",")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
          }
        }
      }
    }
  }
}
