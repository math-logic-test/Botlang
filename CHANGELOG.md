# Changelog

All notable changes to **Botlang** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.2.0] - 2026-12-13

### Added
- **NBot Language System Engine (`com.example.nbot`):** Pure-Kotlin CPU implementation of Layers 0–5:
  - Layer 0: Subword `TokenizerBot` (8,192 vocab cap, `FreqBot` 4-class frequency routing), 64-dim `EmbeddingBot` with local Hebbian/co-occurrence refinement, and sinusoidal Fourier `PositionalEncoder`.
  - Layer 1: `MultiAspectContext` (4 parallel EMA tracks: Syntactic `0.80`, Semantic `0.90`, Entity `0.95`, Style `0.98` in `R^32` with L2 saturation guard and 50-token decorrelating compression) + `SparseRetrievalStore` (`K=64`, `NoveltyBot`, importance-weighted eviction `0.4*recency + 0.4*usefulness + 0.2*novelty`).
  - Layer 2 & 3: Competitive top-5 bot gating, co-activation gated `PatternGraph` with strict DFS DAG cycle prevention and merge/prune handlers, multi-basis transforms (Linear, Polynomial, Fourier, RBF), fixed `5x32=160 -> 128` zero-padded `IntegrationBot`, and `AmbiguityBot`.
  - Layer 4 & 5: Four core operations (`ingest`, `classify`, `extract`, constrained `generate` with width-3 beam search and `constraint_strength` dial `[0..1]`), `CreatorBot` specialization, pairwise correlation merge (`> 0.95`), dormancy pruning, and 20-metric Meta-Bot vitals.
- **Interactive UI (`ConsoleScreen`, `DashboardScreen`, `SpecsAndLabScreen`):** Live deployment mode switching (`Learning`, `Inference`, `Inspection`), domain presets (`Logs`, `Medical`, `Legal`, `Code`, `General`), local TSV corpus persistence, Canvas Pattern Graph DAG + EMA sparkline visualizations, declarative BotLang spec cards, and quantitative Week 1–7 evaluation runner.
- **Unit Tests (`NBotEngineTest`):** Verified sinusoidal Fourier encodings, importance-weighted eviction survival, strict PatternGraph DAG invariants, L2 context guards, and all 7 Week 1–7 evaluation gates.

## [0.1.0] - 2026-12-13

### Added
- Initialized **Botlang** Android application (`com.aistudio.botlang.kxqmtp`) with Jetpack Compose and Material 3.
- Configured custom adaptive and legacy launcher icons for all screen densities (`mdpi` through `xxxhdpi`).
- Bundled local Google Fonts (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`) and designed the Deep Slate & Electric Cyan `BotlangTheme`.
- Implemented initial `BotlangWorkspaceScreen` displaying live version metadata, license info, author credit, and foundation module status.
- Added GNU GPL v3.0 `LICENSE`, `NOTICE`, `COPYRIGHT.md`, `README.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md`, and issue/PR templates.
- Configured GitHub Actions CI (`android-ci.yml`) and Release (`release.yml`) workflows for automated unit testing, Debug APK builds, and deterministic Release APK signing.
- Added comprehensive keystore setup and versioning guides in `docs/KEYSTORE_SETUP.md` and `docs/VERSIONING.md`.
