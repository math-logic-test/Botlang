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

data class LabeledSample(
  val text: String,
  val label: String,
)

object SampleCorpora {
  val logSamples: List<LabeledSample> =
    listOf(
      LabeledSample("[2026-12-13 09:14:22] ERROR Disk I/O timeout on /dev/sda1 sector 4096", "error"),
      LabeledSample("[2026-12-13 09:15:01] ERROR Database connection failed timeout after 30s on primary", "error"),
      LabeledSample("[2026-12-13 09:15:44] ERROR Authentication failed for user admin from 192.168.1.45", "error"),
      LabeledSample("[2026-12-13 09:16:10] WARN High memory pressure 88% on worker-node-03", "warning"),
      LabeledSample("[2026-12-13 09:17:02] WARN Retrying upstream API request attempt 2 latency 840ms", "warning"),
      LabeledSample("[2026-12-13 09:18:19] INFO Service scheduler started listening on port 8080", "info"),
      LabeledSample("[2026-12-13 09:19:05] INFO Completed snapshot backup in 412ms size 14MB", "info"),
      LabeledSample("[2026-12-13 09:20:30] DEBUG Cache hit ratio 0.94 for key prefix session_token", "debug"),
    )

  val medicalSamples: List<LabeledSample> =
    listOf(
      LabeledSample("Patient presents with persistent cough 3 weeks duration history of Type 2 diabetes current metformin 500mg", "chronic_care"),
      LabeledSample("Clinical note acute chest pain radiating to left arm elevated troponin urgent cardiology consult", "urgent"),
      LabeledSample("Discharge summary hypertension controlled on lisinopril 10mg daily follow up in 14 days", "discharge"),
      LabeledSample("Lab report fasting glucose 184mg/dL HbA1c 8.1% continue metformin 500mg", "lab_result"),
      LabeledSample("Emergency triage fever 39.2C tachycardia dyspnea suspected pneumonia oxygen saturation 89%", "urgent"),
      LabeledSample("Follow up visit migraine frequency reduced on sumatriptan 50mg as needed", "chronic_care"),
    )

  val legalSamples: List<LabeledSample> =
    listOf(
      LabeledSample("Agreement dated 2026-01-15 between Acme Corp and Beta LLC for $250000 software license", "contract"),
      LabeledSample("Indemnification clause Licensee shall indemnify Licensor against third party claims within 30 days", "indemnity"),
      LabeledSample("Termination notice Either party may terminate upon 60 days written notice for material breach", "termination"),
      LabeledSample("Confidentiality obligation Recipient shall protect proprietary source code for 5 years", "nda"),
    )

  val codeSamples: List<LabeledSample> =
    listOf(
      LabeledSample("fun parseTokens(source: String): List<Token> { val lexer = Lexer(source); return lexer.tokenize() }", "kotlin"),
      LabeledSample("class SparseRetrievalStore(private val capacity: Int = 64) { fun query(vec: FloatArray): List<Entry> }", "kotlin"),
      LabeledSample("import math; def cosine_similarity(a, b): return sum(x*y for x, y in zip(a, b))", "python"),
      LabeledSample("SELECT bot_id, basis, recent_loss FROM bot_registry WHERE status = 'ACTIVE' ORDER BY activation_rate DESC;", "sql"),
    )

  fun samplesFor(domain: DomainType): List<LabeledSample> =
    when (domain) {
      DomainType.LOGS -> logSamples
      DomainType.MEDICAL -> medicalSamples
      DomainType.LEGAL -> legalSamples
      DomainType.CODE -> codeSamples
      DomainType.GENERAL -> logSamples.take(3) + medicalSamples.take(3)
    }

  fun defaultClassesFor(domain: DomainType): List<String> =
    when (domain) {
      DomainType.LOGS -> listOf("error", "warning", "info", "debug")
      DomainType.MEDICAL -> listOf("urgent", "chronic_care", "discharge", "lab_result")
      DomainType.LEGAL -> listOf("contract", "indemnity", "termination", "nda")
      DomainType.CODE -> listOf("kotlin", "python", "sql")
      DomainType.GENERAL -> listOf("error", "warning", "info", "urgent", "chronic_care")
    }

  fun defaultSchemaFor(domain: DomainType): List<ExtractionField> =
    when (domain) {
      DomainType.LOGS ->
        listOf(
          ExtractionField("timestamp", FieldType.STRING),
          ExtractionField("severity", FieldType.STRING),
          ExtractionField("targets", FieldType.LIST_OF_STRINGS),
        )
      DomainType.MEDICAL ->
        listOf(
          ExtractionField("symptoms", FieldType.LIST_OF_STRINGS),
          ExtractionField("duration", FieldType.STRING),
          ExtractionField("conditions", FieldType.LIST_OF_STRINGS),
          ExtractionField("medications", FieldType.MEDICATION_OBJECTS),
        )
      DomainType.LEGAL ->
        listOf(
          ExtractionField("dates", FieldType.LIST_OF_STRINGS),
          ExtractionField("amounts", FieldType.LIST_OF_STRINGS),
          ExtractionField("parties", FieldType.LIST_OF_STRINGS),
        )
      DomainType.CODE ->
        listOf(
          ExtractionField("functions", FieldType.LIST_OF_STRINGS),
          ExtractionField("classes", FieldType.LIST_OF_STRINGS),
          ExtractionField("imports", FieldType.LIST_OF_STRINGS),
        )
      DomainType.GENERAL ->
        listOf(
          ExtractionField("entities", FieldType.LIST_OF_STRINGS),
          ExtractionField("numbers", FieldType.LIST_OF_STRINGS),
        )
    }

  fun defaultPromptFor(domain: DomainType): String =
    when (domain) {
      DomainType.LOGS -> "Log entry for failed database connection timeout"
      DomainType.MEDICAL -> "Clinical summary for diabetes patient on metformin"
      DomainType.LEGAL -> "Standard termination notice clause for breach"
      DomainType.CODE -> "Kotlin function stub for token validation"
      DomainType.GENERAL -> "Structured summary for system event"
    }

  fun defaultFormatFor(domain: DomainType): String =
    when (domain) {
      DomainType.LOGS -> "[{timestamp}] [{severity}] {message}"
      DomainType.MEDICAL -> "SUMMARY | Condition: {condition} | Plan: {medication}"
      DomainType.LEGAL -> "CLAUSE: {party} may {action} within {window}."
      DomainType.CODE -> "fun {name}(input: String): Result"
      DomainType.GENERAL -> "[{tag}] {summary}"
    }
}
