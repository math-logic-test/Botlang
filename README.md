# Nitro Lap

[![Android CI](https://github.com/math-logic-test/Botlang/actions/workflows/android-ci.yml/badge.svg)](https://github.com/math-logic-test/Botlang/actions/workflows/android-ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20OpenGL%20ES%203.0%20%7C%20Compose-3DDC84.svg)](app/build.gradle.kts)

**Nitro Lap** is a compact, smooth **3rd-person 3D sprint car racing game** for Android created by **Tamal Mitra**, built around a fast **~20-second single-lap circuit** with a twin-plume **Nitro Booster**.

> **Copyright © 2026 Tamal Mitra** — Licensed under the **GNU General Public License v3.0 (GPL-3.0)**.  
> Previous **Botlang (NBot Language System v0.2.0)** code is archived on branch [`botlang-v0.2-archive`](../../tree/botlang-v0.2-archive).

---

## Features (v0.3.1)

- **Upgraded OpenGL ES 3.0 PBR Engine:** Cook-Torrance GGX BRDF, procedural sunset-sky IBL reflections, 2048×2048 4-tap PCF directional shadow mapping, ACES Filmic tone mapping, Poly Haven 1K normal/roughness-mapped asphalt circuit, red/white FIA rumble curbs, 3D concrete safety walls, distant mountain skyline, and textured pine trees.
- **Realistic 3D Supercars & Track Props:** Hierarchical multi-material glTF 2.0 loader (`GlbLoader`) rendering **Corsa 458** (`ferrari_gt.glb`), **Aether GT** (`car_concept.glb`), and **Cobalt 458-R** with steering & spinning wheels, dynamic brake taillights, plus Poly Haven `barrier.glb` and `lamp.glb` trackside props.
- **Twin Nitro Booster & Track Pads:** Hold **NITRO** to fire twin rear exhaust flames, widen the chase camera FOV with radial speed lines, and surge past **300+ km/h**; hit glowing cyan track pads to recharge mid-lap.
- **20-Second Single-Lap Sprint:** Quick `3-2-1-GO` launch against a rival pace car, live `20.00s` target delta, circuit minimap, procedural engine/nitro audio, and persistent personal best lap tracking.
- **Multi-Touch Mobile Controls:** Simultaneous Left/Right steering, Brake, Nitro, and Auto/Manual throttle toggle built with Jetpack Compose `pointerInput`.

---

## Bundled 3D Assets & Textures

- **Cars (`app/src/main/assets/models/`):** `ferrari_gt.glb` (Three.js Ferrari 458 — MIT) & `car_concept.glb` (Khronos Group CarConcept — CC BY 4.0).
- **Trackside Props & PBR Textures (`app/src/main/assets/`):** Poly Haven `concrete_road_barrier` (`barrier.glb`), `street_lamp_01` (`lamp.glb`), `fir_tree_01` bark/twig textures, and 1K `asphalt_track` / `aerial_grass_rock` / `concrete` PBR maps — CC0 1.0.

---

## Building Locally

### Prerequisites
- JDK **21** (Temurin / OpenJDK 21)
- Android SDK (compileSdk 36, minSdk 24, targetSdk 36)

```bash
# Restore the shared project debug keystore if not already present
base64 -d debug.keystore.base64 > debug.keystore

# Run unit tests & build Debug APK
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

For Release APK signing via persistent keystore secrets, see [docs/KEYSTORE_SETUP.md](docs/KEYSTORE_SETUP.md).

---

## Author & License

- **Author:** Tamal Mitra ([@math-logic-test](https://github.com/math-logic-test))
- **License:** [GNU General Public License v3.0 (GPL-3.0)](LICENSE)
- **Attribution:** Required per [NOTICE](NOTICE) and [COPYRIGHT.md](COPYRIGHT.md).
