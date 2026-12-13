/*
 * Botlang — NBot Language System
 * Copyright (C) 2026 Tamal Mitra
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.example.nbot

enum class DeploymentMode(val label: String, val description: String) {
  LEARNING("Learning", "Ingests text, refines embeddings, spawns/merges/prunes bots & updates graph"),
  INFERENCE("Inference", "Freezes bot registry and graph for fast CPU classification & extraction"),
  INSPECTION("Inspection", "Frozen inference with full per-token gate, track, and retrieval traces"),
}

enum class DomainType(val label: String, val defaultConstraintStrength: Float) {
  LOGS("Logs", 0.90f),
  MEDICAL("Medical", 0.80f),
  LEGAL("Legal", 0.85f),
  CODE("Code", 0.95f),
  GENERAL("General", 0.50f),
}

enum class BasisType(val label: String) {
  LINEAR("Linear"),
  POLYNOMIAL("Poly"),
  FOURIER("Fourier"),
  RBF("RBF"),
}

enum class FrequencyBucket(val label: String, val preferredBasis: BasisType) {
  HIGH("HIGH", BasisType.LINEAR),
  MID("MID", BasisType.POLYNOMIAL),
  LOW("LOW", BasisType.FOURIER),
  RARE("RARE", BasisType.RBF),
}

enum class ContextTrackType(val label: String, val alpha: Float) {
  SYNTACTIC("Syntactic", 0.80f),
  SEMANTIC("Semantic", 0.90f),
  ENTITY("Entity", 0.95f),
  STYLE("Style", 0.98f),
}

enum class BotStatus(val label: String) {
  ACTIVE("Active"),
  DORMANT("Dormant"),
}

enum class FieldType(val label: String) {
  STRING("string"),
  LIST_OF_STRINGS("list_of_strings"),
  MEDICATION_OBJECTS("medications"),
  NUMBER("number"),
}

data class ExtractionField(
  val name: String,
  val type: FieldType,
)

data class BotInfo(
  val id: String,
  val name: String,
  val basis: BasisType,
  val aspect: ContextTrackType,
  val paramCount: Int,
  val activationRate: Float,
  val recentLoss: Float,
  val lastActivatedToken: Long,
  val status: BotStatus,
  val depth: Int,
  val incomingEdges: List<String>,
  val specText: String,
)

data class GraphEdgeInfo(
  val fromId: String,
  val toId: String,
  val weight: Float,
  val coActivationCount: Int,
)

data class RetrievalEntryInfo(
  val id: String,
  val tokenLabel: String,
  val keySnippet: String,
  val age: Int,
  val retrievalCount: Int,
  val creationScore: Float,
  val importanceScore: Float,
)

data class ContextTrackStatus(
  val type: ContextTrackType,
  val alpha: Float,
  val norm: Float,
  val saturationLabel: String,
  val previewValues: List<Float>,
)

data class SystemVitals(
  val embedMeanCosine: Float,
  val gateEntropy: Float,
  val retrievalHitRate: Float,
  val trackInterCosine: Float,
  val activeBotCount: Int,
  val totalBotCount: Int,
  val edgeCount: Int,
  val isDag: Boolean,
  val tokensProcessed: Long,
  val memoryKbEstimate: Int,
)

data class VitalsHistoryPoint(
  val step: Long,
  val embedMeanCosine: Float,
  val gateEntropy: Float,
  val retrievalHitRate: Float,
  val trackInterCosine: Float,
  val activeBotCount: Int,
)

data class TokenTrace(
  val tokenIndex: Long,
  val tokenText: String,
  val subwords: List<String>,
  val freqBucket: FrequencyBucket,
  val activeBotIds: List<String>,
  val gateScores: Map<String, Float>,
  val retrievedKeys: List<String>,
  val integrationNorm: Float,
  val ambiguityScore: Float,
)

data class IngestResult(
  val tokensProcessed: Int,
  val newBotsCreated: Int,
  val botsMerged: Int,
  val botsPruned: Int,
  val storeEntriesAdded: Int,
  val graphEdgesAdded: Int,
  val vitals: SystemVitals,
  val traces: List<TokenTrace>,
  val processingTimeMs: Float,
)

data class ClassificationResult(
  val prediction: String,
  val confidence: Float,
  val allScores: Map<String, Float>,
  val responsibleBots: List<String>,
  val gateScores: Map<String, Float>,
  val processingTimeMs: Float,
  val traces: List<TokenTrace>,
)

data class SourceSpan(
  val startChar: Int,
  val endChar: Int,
  val text: String,
)

data class ExtractedFieldValue(
  val fieldName: String,
  val values: List<String>,
  val confidence: Float,
  val spans: List<SourceSpan>,
)

data class ExtractionResult(
  val fields: List<ExtractedFieldValue>,
  val responsibleBots: List<String>,
  val processingTimeMs: Float,
  val traces: List<TokenTrace>,
)

data class GenerationResult(
  val generatedText: String,
  val constraintViolations: Int,
  val suggestedStrength: Float,
  val appliedStrength: Float,
  val beamCandidates: List<String>,
  val responsibleBots: List<String>,
  val tokensGenerated: Int,
  val selfCorrectionChecks: Int,
  val processingTimeMs: Float,
  val traces: List<TokenTrace>,
)

data class EvaluationCheckResult(
  val id: String,
  val name: String,
  val metricLabel: String,
  val thresholdLabel: String,
  val measuredValue: String,
  val passed: Boolean,
)

data class InspectionSnapshot(
  val mode: DeploymentMode,
  val domain: DomainType,
  val bots: List<BotInfo>,
  val edges: List<GraphEdgeInfo>,
  val retrievalStore: List<RetrievalEntryInfo>,
  val tracks: List<ContextTrackStatus>,
  val vitals: SystemVitals,
  val history: List<VitalsHistoryPoint>,
  val lastTraces: List<TokenTrace>,
  val healthAlerts: List<String>,
)
