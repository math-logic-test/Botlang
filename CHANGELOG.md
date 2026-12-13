# Changelog

All notable changes to **Botlang** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.3.1] - 2026-12-13

### Added
- **Upgraded OpenGL ES 3.0 PBR + Shadow Pipeline:**
  - 2048×2048 directional sun shadow map (`GL_DEPTH_COMPONENT24` FBO) with 4-tap PCF soft shadows cast by cars, overhead start gantry, 3D concrete barriers, lamps, and pine trees (`RaceGlRenderer`, `RaceShaders`).
  - Cook-Torrance GGX PBR shader with procedural sunset-sky IBL reflections, Fresnel clearcoat sheen, ACES Filmic tone mapping, sRGB gamma encoding, and derivative TBN normal/roughness mapping across asphalt, grass, concrete, and car materials.
  - Distant sunset mountain horizon ring, 3D extruded concrete safety walls, and textured trackside pine trees (`pine_bark.jpg` + `pine_twig.png` alpha-cutout whorls).
- **Realistic 3D PBR Assets & Hierarchical Loader (`GlbLoader`):**
  - Full glTF 2.0 scene-graph traversal (`T * R * S` and matrix node transforms), multi-material PBR texture/factor binding, wheel pivot subtree steering & rolling, and 16/32-bit element buffers.
  - Upgraded 3-car garage lineup: **Corsa 458** (`ferrari_gt.glb`), **Aether GT** (`car_concept.glb`), and **Cobalt 458-R** (Electric Cobalt metallic paint override), plus Poly Haven trackside `barrier.glb` and `lamp.glb`.

### Fixed
- Fixed inverted triangle winding in `buildTrackRoadMesh` and `buildTrackCurbMesh` (`TrackMeshBuilder`) that previously caused back-face culling to hide the asphalt surface and curbs.

## [0.3.0] - 2026-12-13

### Added
- **Nitro Lap 3D Racing Engine (`com.example.racing`):**
  - OpenGL ES 3.0 renderer (`RaceGlRenderer`) with golden-hour sunset sky dome, tangent-space normal-mapped asphalt circuit, FIA red/white rumble curbs, concrete safety walls, checkered start/finish gantry, animated glowing Nitro Boost pads, grounded car contact shadows, and additive twin nitro exhaust plumes.
  - Pure-Kotlin glTF 2.0 binary loader (`GlbLoader`) loading real CC0 `.glb` car models (`race.glb`, `race_future.glb`, `sedan_sports.glb`) and roadside props (`tree_large.glb`, `cone.glb`) with spinning wheels and responsive front-wheel steering.
  - Tuned ~1,180m Catmull-Rom sprint circuit (`RaceTrack`) + 60Hz arcade-sim physics (`RacePhysics`) targeting a fast **~20-second single lap** alongside a rival pace car and speed-reactive procedural `AudioTrack` engine/nitro synth (`RaceAudio`).
  - Full-bleed multi-touch motorsport HUD (`RaceHudOverlay`) with Garage car selector, 3-2-1-GO starting lights, circuit minimap, simultaneous Left/Right/Brake/Nitro thumb pads, peripheral Nitro speed lines, and medal podium summary with `SharedPreferences` best-lap persistence.
- **Asset Attribution:** Added CC0 1.0 asset credits for Kenney Car Kit and Poly Haven 1K PBR textures in `NOTICE`.
- **Unit Tests (`RacePhysicsTest`):** Verified closed track bounds, nitro speed/FOV boost physics, and ~20s sprint lap completion.

### Changed
- Archived previous **Botlang v0.2.0** codebase on branch `botlang-v0.2-archive` and repurposed `main` for **Nitro Lap**.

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
