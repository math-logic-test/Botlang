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

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.nbot.ClassificationResult
import com.example.nbot.DeploymentMode
import com.example.nbot.DomainType
import com.example.nbot.EvaluationCheckResult
import com.example.nbot.ExtractionField
import com.example.nbot.ExtractionResult
import com.example.nbot.FieldType
import com.example.nbot.GenerationResult
import com.example.nbot.IngestResult
import com.example.nbot.InspectionSnapshot
import com.example.nbot.NBotEngine
import com.example.nbot.SampleCorpora
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class WorkspaceTab(val label: String) {
  CONSOLE("Console"),
  DASHBOARD("Inspect"),
  LAB("Specs & Eval"),
}

enum class FunctionMode(val label: String) {
  INGEST("Ingest"),
  CLASSIFY("Classify"),
  EXTRACT("Extract"),
  GENERATE("Generate"),
}

data class NBotUiState(
  val selectedTab: WorkspaceTab = WorkspaceTab.CONSOLE,
  val functionMode: FunctionMode = FunctionMode.CLASSIFY,
  val deploymentMode: DeploymentMode = DeploymentMode.LEARNING,
  val domain: DomainType = DomainType.LOGS,
  val inputText: String = SampleCorpora.logSamples.first().text,
  val ingestLabel: String = "",
  val classesText: String = SampleCorpora.defaultClassesFor(DomainType.LOGS).joinToString(", "),
  val schemaFields: List<ExtractionField> = SampleCorpora.defaultSchemaFor(DomainType.LOGS),
  val newFieldName: String = "",
  val promptText: String = SampleCorpora.defaultPromptFor(DomainType.LOGS),
  val formatTemplate: String = SampleCorpora.defaultFormatFor(DomainType.LOGS),
  val constraintStrength: Float = DomainType.LOGS.defaultConstraintStrength,
  val useAutoStrength: Boolean = true,
  val lastIngest: IngestResult? = null,
  val lastClassify: ClassificationResult? = null,
  val lastExtract: ExtractionResult? = null,
  val lastGenerate: GenerationResult? = null,
  val inspection: InspectionSnapshot,
  val selectedBotId: String? = null,
  val evalResults: List<EvaluationCheckResult> = emptyList(),
  val isBusy: Boolean = false,
  val statusBanner: String? = null,
)

class NBotViewModel(application: Application) : AndroidViewModel(application) {
  private val engine = NBotEngine()
  private val historyFile = File(application.filesDir, "nbot_corpus_log.tsv")

  private val _uiState =
    MutableStateFlow(
      NBotUiState(
        inspection = engine.inspect(),
      )
    )
  val uiState: StateFlow<NBotUiState> = _uiState.asStateFlow()

  init {
    restoreOrSeedOnStartup()
  }

  private fun restoreOrSeedOnStartup() {
    viewModelScope.launch(Dispatchers.Default) {
      if (historyFile.exists() && historyFile.length() > 0L) {
        val lines = historyFile.readLines()
        for (line in lines) {
          val parts = line.split("\t", limit = 3)
          if (parts.size == 3) {
            val dom = runCatching { DomainType.valueOf(parts[0]) }.getOrDefault(DomainType.LOGS)
            val lbl = parts[1].ifBlank { null }
            engine.ingest(parts[2], dom, lbl)
          }
        }
      } else {
        // Bootstrap initial Logs corpus so Classify & Inspect work immediately on first launch
        SampleCorpora.logSamples.forEach { sample ->
          engine.ingest(sample.text, DomainType.LOGS, sample.label)
          appendHistory(DomainType.LOGS, sample.label, sample.text)
        }
      }
      val snap = engine.inspect()
      _uiState.update {
        it.copy(
          inspection = snap,
          selectedBotId = snap.bots.firstOrNull()?.id,
          statusBanner = "NBot ready · ${snap.vitals.tokensProcessed} tokens learned across ${snap.vitals.totalBotCount} bots",
        )
      }
    }
  }

  private fun appendHistory(domain: DomainType, label: String?, text: String) {
    val cleanText = text.replace("\t", " ").replace("\n", " ").trim()
    if (cleanText.isNotEmpty()) {
      historyFile.appendText("${domain.name}\t${label.orEmpty()}\t$cleanText\n")
    }
  }

  fun selectTab(tab: WorkspaceTab) {
    _uiState.update { it.copy(selectedTab = tab, inspection = engine.inspect()) }
  }

  fun selectFunctionMode(mode: FunctionMode) {
    _uiState.update { it.copy(functionMode = mode) }
  }

  fun setDeploymentMode(mode: DeploymentMode) {
    engine.setMode(mode)
    _uiState.update {
      it.copy(
        deploymentMode = mode,
        inspection = engine.inspect(),
        statusBanner = "Switched to ${mode.label} mode",
      )
    }
  }

  fun setDomain(domain: DomainType) {
    engine.setDomain(domain)
    val sample = SampleCorpora.samplesFor(domain).first()
    _uiState.update {
      it.copy(
        domain = domain,
        inputText = sample.text,
        classesText = SampleCorpora.defaultClassesFor(domain).joinToString(", "),
        schemaFields = SampleCorpora.defaultSchemaFor(domain),
        promptText = SampleCorpora.defaultPromptFor(domain),
        formatTemplate = SampleCorpora.defaultFormatFor(domain),
        constraintStrength = domain.defaultConstraintStrength,
        inspection = engine.inspect(),
      )
    }
  }

  fun updateInputText(value: String) {
    _uiState.update { it.copy(inputText = value) }
  }

  fun updateIngestLabel(value: String) {
    _uiState.update { it.copy(ingestLabel = value) }
  }

  fun updateClassesText(value: String) {
    _uiState.update { it.copy(classesText = value) }
  }

  fun updateNewFieldName(value: String) {
    _uiState.update { it.copy(newFieldName = value) }
  }

  fun addSchemaField() {
    val name = _uiState.value.newFieldName.trim()
    if (name.isEmpty()) return
    _uiState.update {
      it.copy(
        schemaFields = it.schemaFields + ExtractionField(name, FieldType.LIST_OF_STRINGS),
        newFieldName = "",
      )
    }
  }

  fun removeSchemaField(name: String) {
    _uiState.update {
      it.copy(schemaFields = it.schemaFields.filterNot { f -> f.name == name })
    }
  }

  fun updatePromptText(value: String) {
    _uiState.update { it.copy(promptText = value) }
  }

  fun updateFormatTemplate(value: String) {
    _uiState.update { it.copy(formatTemplate = value) }
  }

  fun updateConstraintStrength(value: Float) {
    _uiState.update { it.copy(constraintStrength = value.coerceIn(0f, 1f), useAutoStrength = false) }
  }

  fun toggleAutoStrength(auto: Boolean) {
    _uiState.update {
      it.copy(
        useAutoStrength = auto,
        constraintStrength = if (auto) it.domain.defaultConstraintStrength else it.constraintStrength,
      )
    }
  }

  fun selectBot(botId: String?) {
    _uiState.update { it.copy(selectedBotId = if (it.selectedBotId == botId) null else botId) }
  }

  fun loadSampleCorpus() {
    val curDomain = _uiState.value.domain
    _uiState.update { it.copy(isBusy = true) }
    viewModelScope.launch(Dispatchers.Default) {
      var totalTokens = 0
      var totalSpawned = 0
      var lastRes: IngestResult? = null
      val prevMode = engine.mode
      if (prevMode != DeploymentMode.LEARNING) engine.setMode(DeploymentMode.LEARNING)
      SampleCorpora.samplesFor(curDomain).forEach { sample ->
        val res = engine.ingest(sample.text, curDomain, sample.label)
        appendHistory(curDomain, sample.label, sample.text)
        totalTokens += res.tokensProcessed
        totalSpawned += res.newBotsCreated
        lastRes = res
      }
      if (prevMode != DeploymentMode.LEARNING) engine.setMode(prevMode)
      val snap = engine.inspect()
      _uiState.update {
        it.copy(
          isBusy = false,
          lastIngest = lastRes,
          inspection = snap,
          statusBanner = "Ingested ${curDomain.label} corpus: $totalTokens tokens, +$totalSpawned specialist bots",
        )
      }
    }
  }

  fun executePrimaryAction() {
    val state = _uiState.value
    when (state.functionMode) {
      FunctionMode.INGEST -> runIngest()
      FunctionMode.CLASSIFY -> runClassify()
      FunctionMode.EXTRACT -> runExtract()
      FunctionMode.GENERATE -> runGenerate()
    }
  }

  private fun runIngest() {
    val state = _uiState.value
    if (state.inputText.isBlank()) return
    _uiState.update { it.copy(isBusy = true) }
    viewModelScope.launch(Dispatchers.Default) {
      val label = state.ingestLabel.trim().ifEmpty { null }
      val res = engine.ingest(state.inputText, state.domain, label)
      appendHistory(state.domain, label, state.inputText)
      val snap = engine.inspect()
      _uiState.update {
        it.copy(
          isBusy = false,
          lastIngest = res,
          inspection = snap,
          statusBanner = "Ingested ${res.tokensProcessed} tokens (+${res.newBotsCreated} bots, +${res.storeEntriesAdded} store, +${res.graphEdgesAdded} edges)",
        )
      }
    }
  }

  private fun runClassify() {
    val state = _uiState.value
    val classes = state.classesText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    if (state.inputText.isBlank() || classes.isEmpty()) return
    _uiState.update { it.copy(isBusy = true) }
    viewModelScope.launch(Dispatchers.Default) {
      val res = engine.classify(state.inputText, classes)
      val snap = engine.inspect()
      _uiState.update {
        it.copy(
          isBusy = false,
          lastClassify = res,
          inspection = snap,
          statusBanner = "Classified as '${res.prediction}' (${(res.confidence * 100).toInt()}%) in ${"%.2f".format(res.processingTimeMs)}ms",
        )
      }
    }
  }

  private fun runExtract() {
    val state = _uiState.value
    if (state.inputText.isBlank() || state.schemaFields.isEmpty()) return
    _uiState.update { it.copy(isBusy = true) }
    viewModelScope.launch(Dispatchers.Default) {
      val res = engine.extract(state.inputText, state.schemaFields)
      val snap = engine.inspect()
      _uiState.update {
        it.copy(
          isBusy = false,
          lastExtract = res,
          inspection = snap,
          statusBanner = "Extracted ${res.fields.count { f -> f.values.isNotEmpty() }}/${res.fields.size} fields in ${"%.2f".format(res.processingTimeMs)}ms",
        )
      }
    }
  }

  private fun runGenerate() {
    val state = _uiState.value
    if (state.promptText.isBlank()) return
    _uiState.update { it.copy(isBusy = true) }
    viewModelScope.launch(Dispatchers.Default) {
      val override = if (state.useAutoStrength) null else state.constraintStrength
      val res = engine.generate(state.promptText, state.formatTemplate, 140, override)
      val snap = engine.inspect()
      _uiState.update {
        it.copy(
          isBusy = false,
          lastGenerate = res,
          constraintStrength = res.appliedStrength,
          inspection = snap,
          statusBanner = "Generated ${res.tokensGenerated} tokens · ${res.constraintViolations} violations · strength ${"%.2f".format(res.appliedStrength)}",
        )
      }
    }
  }

  fun resetSystem() {
    _uiState.update { it.copy(isBusy = true) }
    viewModelScope.launch(Dispatchers.Default) {
      engine.reset()
      if (historyFile.exists()) historyFile.delete()
      val snap = engine.inspect()
      _uiState.update {
        it.copy(
          isBusy = false,
          lastIngest = null,
          lastClassify = null,
          lastExtract = null,
          lastGenerate = null,
          evalResults = emptyList(),
          inspection = snap,
          statusBanner = "Engine reset to clean starter state (${snap.bots.size} base bots)",
        )
      }
    }
  }

  fun runEvaluationSuite() {
    _uiState.update { it.copy(isBusy = true) }
    viewModelScope.launch(Dispatchers.Default) {
      val checks = engine.runEvaluationSuite()
      val passed = checks.count { it.passed }
      _uiState.update {
        it.copy(
          isBusy = false,
          evalResults = checks,
          statusBanner = "Evaluation suite: $passed/${checks.size} weekly gates passed",
        )
      }
    }
  }
}
