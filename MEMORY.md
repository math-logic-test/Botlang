# Botlang / NBot — Persistent Project Memory & Continuity Ledger

- **Project Name:** Botlang (NBot Language System)
- **Owner / Original Author:** Tamal Mitra (`@math-logic-test`)
- **Copyright:** Copyright (C) 2026 Tamal Mitra
- **License:** GNU General Public License v3.0 (`GPL-3.0`) + mandatory `NOTICE` / `COPYRIGHT.md` attribution
- **Repository:** `https://github.com/math-logic-test/Botlang`
- **Current Version:** `0.2.0` (`versionCode = 2`, `versionName = "0.2.0"`)
- **Android Application ID:** `com.aistudio.botlang.kxqmtp` (NEVER change once set)
- **Android Namespace:** `com.example` (keep unchanged)

---

## Evolution History Preserved
1. **Conceptual Origin:** Dynamic self-organizing bot swarm (Creator bots + specialized hardcoded bots + central knowledge log + dissolve/replicate lifecycle).
2. **AML (`unilib.py`):** 3,447-line Python math/ML DSL with DFA Unicode lexer (`⊘, ⊕, ⊗, ∂, ‖`), recursive descent parser, type/shape checker, reverse-mode autodiff `GradientTape`, and probabilistic primitives.
3. **BotLang v1 → v2:** Entropy-based basis selection (`Linear`, `Poly`, `Fourier`, `RBF`), pid-indexed deduplication, unseen-regime tracking, `dissolve()` / `replicate()`, binary CRC32 protocol, native C compilation.
4. **NBot Language System v0.1 → v0.2 → v0.3:** Added 64-dim embeddings, Vaswani Fourier positional encoding, 4-aspect EMA tracks, K=64 sparse retrieval with importance-weighted eviction, competitive top-5 gating, co-activation gated DAG pattern graph, fixed-dim ℝ¹⁶⁰ `IntegrationBot`, constrained decoding with `constraint_strength` dial `[0..1]`, lightweight IntegrationBot-only self-correction, Bot Lifecycle Manager, Meta-Bot 20-metric instrumentation, and 6-endpoint API + Debug Dashboard.
5. **Android Engine (`v0.2.0`):** On-device pure Kotlin implementation of the NBot Language System engine (`com.example.nbot`), local state persistence (`filesDir/nbot_state.json`), Console (Ingest/Classify/Extract/Generate), Inspect Dashboard (Vitals charts, Bot Registry, Pattern Graph DAG canvas, Retrieval Store table), and Spec/Benchmark Lab.

---

## Signing, Governance & Hygiene Invariants
- Never modify `debug.keystore.base64` or `signingConfigs` in `app/build.gradle.kts`.
- CI/Release workflows use persistent GitHub Secrets (`RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`)—never random keys.
- Never commit `.env`, `*.jks`, `*.keystore`, `debug.keystore`, `public/assets/aistudio/`, or any PAT/API token.
