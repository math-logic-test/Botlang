# Botlang

[![Android CI](https://github.com/math-logic-test/Botlang/actions/workflows/android-ci.yml/badge.svg)](https://github.com/math-logic-test/Botlang/actions/workflows/android-ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20Jetpack%20Compose-3DDC84.svg)](app/build.gradle.kts)

**Botlang** is a modular Android application and structured bot scripting companion created by **Tamal Mitra**.

> **Copyright © 2026 Tamal Mitra** — Licensed under the **GNU General Public License v3.0 (GPL-3.0)**.  
> Any redistribution or derivative work must preserve author credit and distribute source code under GPL-3.0. See [LICENSE](LICENSE), [NOTICE](NOTICE), and [COPYRIGHT.md](COPYRIGHT.md).

---

## Features & Foundation (v0.1.0)

- **Modern Android Architecture:** Built with Kotlin, Jetpack Compose, Material Design 3, edge-to-edge rendering (`enableEdgeToEdge`), and bundled typography (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`).
- **Custom Adaptive Branding:** Dedicated Botlang adaptive & multi-density raster launcher icons (`mdpi` to `xxxhdpi`).
- **Deterministic Release Signing:** Uses a single persistent upload keystore (never ephemeral random keys) so every release APK remains upgrade-compatible.
- **Automated GitHub Actions CI/CD:** Runs unit tests and compiles both **Debug** and **Release** APKs automatically, with tagged GitHub Releases and SHA-256 checksums.

---

## Repository Structure

```text
Botlang/
├── .github/
│   ├── workflows/
│   │   ├── android-ci.yml       # Build, test, and Debug/Release APK artifacts on push/PR
│   │   └── release.yml          # Tagged release workflow publishing signed APKs + checksums
│   ├── ISSUE_TEMPLATE/          # Bug report and feature request forms
│   ├── PULL_REQUEST_TEMPLATE.md
│   └── CODEOWNERS
├── app/
│   ├── build.gradle.kts         # App configuration, dependencies, signingConfigs
│   └── src/                     # Kotlin/Compose source, tests, and Android resources
├── docs/
│   ├── KEYSTORE_SETUP.md        # First-time persistent signing keystore guide
│   └── VERSIONING.md            # Semantic versioning & release tag workflow
├── CHANGELOG.md
├── CODE_OF_CONDUCT.md
├── CONTRIBUTING.md
├── COPYRIGHT.md
├── LICENSE                      # GNU General Public License v3.0
├── NOTICE                       # Required copyright & attribution notice
├── SECURITY.md
└── VERSION                      # Current semantic version (0.1.0)
```

---

## Building Locally

### Prerequisites
- JDK **21** (Temurin / OpenJDK 21)
- Android SDK (compileSdk 36, minSdk 24, targetSdk 36)

### Debug APK
```bash
# Restore the shared project debug keystore if not already present
base64 -d debug.keystore.base64 > debug.keystore

# Run unit tests & build Debug APK
./gradlew :app:testDebugUnitTest :app:assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`

### Release APK (Signed with Your Persistent Keystore)
Never use random keys for release builds. Follow **[docs/KEYSTORE_SETUP.md](docs/KEYSTORE_SETUP.md)** once to create `my-upload-key.jks`, then run:
```bash
export KEYSTORE_PATH=/absolute/path/to/my-upload-key.jks
export STORE_PASSWORD="your-store-password"
export KEY_PASSWORD="your-key-password"

./gradlew :app:assembleRelease
```
Output: `app/build/outputs/apk/release/app-release.apk`

---

## First-Time GitHub Setup (Keystore Secrets)

To let GitHub Actions build **signed Release APKs** using your same persistent key:
1. Generate `my-upload-key.jks` once (see [docs/KEYSTORE_SETUP.md](docs/KEYSTORE_SETUP.md)).
2. Add these 3 secrets in **GitHub → Settings → Secrets and variables → Actions**:
   - `RELEASE_KEYSTORE_BASE64`
   - `STORE_PASSWORD`
   - `KEY_PASSWORD`
3. Trigger the **Android CI** workflow or push a version tag such as `v0.1.0` to publish both Debug and Release APKs!

---

## Versioning & Releases

Botlang follows **Semantic Versioning** (`MAJOR.MINOR.PATCH`). See [docs/VERSIONING.md](docs/VERSIONING.md) and [CHANGELOG.md](CHANGELOG.md).

---

## Author & License

- **Author:** Tamal Mitra ([@math-logic-test](https://github.com/math-logic-test))
- **License:** [GNU General Public License v3.0 (GPL-3.0)](LICENSE)
- **Attribution:** Required on all copies and derivative works per [NOTICE](NOTICE) and [COPYRIGHT.md](COPYRIGHT.md).
