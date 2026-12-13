# Nitro Lap

[![Android CI](https://github.com/math-logic-test/Botlang/actions/workflows/android-ci.yml/badge.svg)](https://github.com/math-logic-test/Botlang/actions/workflows/android-ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20OpenGL%20ES%203.0%20%7C%20Compose-3DDC84.svg)](app/build.gradle.kts)

**Nitro Lap** is a compact, smooth **3rd-person 3D sprint car racing game** for Android created by **Tamal Mitra**, built around a fast **~20-second single-lap circuit** with a twin-plume **Nitro Booster**.

> **Copyright © 2026 Tamal Mitra** — Licensed under the **GNU General Public License v3.0 (GPL-3.0)**.  
> Previous **Botlang (NBot Language System v0.2.0)** code is archived on branch [`botlang-v0.2-archive`](../../tree/botlang-v0.2-archive).

---

## Features (v0.3.0)

- **3rd-Person 3D OpenGL ES 3.0 Engine:** Sunset sky dome, Poly Haven 1K normal-mapped asphalt circuit, red/white FIA rumble curbs, concrete safety walls, checkered start/finish gantry, grounded contact shadows, and CC0 3D `.glb` race cars with spinning & steering wheels.
- **Twin Nitro Booster & Track Pads:** Hold **NITRO** to fire twin rear exhaust flames, widen the chase camera FOV with radial speed lines, and surge past **290+ km/h**; hit glowing cyan track pads to recharge mid-lap.
- **20-Second Single-Lap Sprint:** Quick `3-2-1-GO` launch against a rival pace car, live `20.00s` target delta, circuit minimap, 3 selectable cars (**Apex F1**, **Vortex Proto**, **Hyper GT**), procedural engine/nitro audio, and persistent personal best lap tracking.
- **Multi-Touch Mobile Controls:** Simultaneous Left/Right steering, Brake, Nitro, and Auto/Manual throttle toggle built with Jetpack Compose `pointerInput`.

---

## Bundled CC0 Assets

- **3D Models (`app/src/main/assets/models/`):** Kenney Car Kit & City Kit (`race.glb`, `race_future.glb`, `sedan_sports.glb`, `wheel_racing.glb`, `cone.glb`, `tree_large.glb`) — CC0 1.0.
- **1K PBR Textures (`app/src/main/assets/textures/`):** Poly Haven (`asphalt_track`, `aerial_grass_rock`, `concrete`) — CC0 1.0.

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
