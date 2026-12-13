# Botlang — Persistent Project Memory & Continuity Ledger

- **Project Name:** Botlang
- **Owner / Original Author:** Tamal Mitra (`@math-logic-test`)
- **Copyright:** Copyright (C) 2026 Tamal Mitra
- **License:** GNU General Public License v3.0 (`GPL-3.0`) + mandatory `NOTICE` / `COPYRIGHT.md` attribution
- **Repository:** `https://github.com/math-logic-test/Botlang`
- **Current Version:** `0.1.0` (`versionCode = 1`, `versionName = "0.1.0"`)
- **Android Application ID:** `com.aistudio.botlang.kxqmtp` (NEVER change once set)
- **Android Namespace:** `com.example` (keep unchanged for `R` class stability)

---

## 1. Architecture & Tech Stack Invariants

| Component | Current Specification | Non-Downgrade Rule |
| --- | --- | --- |
| Language & UI | Kotlin + Jetpack Compose (Material 3) | Keep 100% Compose; no XML layout regressions |
| Min / Target / Compile SDK | `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36.1` | Do not lower `targetSdk` or break AGP 9.1.1 / Gradle 9.3.1 / JDK 21 compatibility |
| Edge-to-Edge & Insets | `enableEdgeToEdge()`, `WindowInsets.safeDrawing` | Must remain on all screens |
| Typography | Bundled static TTFs in `app/src/main/res/font/`: `space_grotesk.ttf`, `plus_jakarta_sans.ttf`, `jetbrains_mono.ttf` | Do not revert to system default fonts or `ui-text-google-fonts` |
| Theme Palette | `BotlangTheme` (`Color.kt`, `Theme.kt`) Deep Slate & Electric Cyan (Light + Dark) | Preserve semantic `MaterialTheme.colorScheme` tokens |
| Adaptive Launcher Icon | Custom geometric Botlang `>_` emblem (`ic_launcher_foreground.xml`, `ic_launcher_background.xml`) + 5-density PNG & circular round PNG (`mdpi`–`xxxhdpi`) | Never restore default green Android launcher icon or `.webp` templates |
| Accessibility & Testing | `Modifier.testTag(...)` on primary elements, string resources in `strings.xml`, non-null `contentDescription` | Keep `ExampleUnitTest` and `ExampleRobolectricTest` aligned with `app_name = "Botlang"` |

---

## 2. Signing & Keystore Invariants

- **Debug Keystore:** `debug.keystore.base64` at repo root decodes to `debug.keystore` (`storepass: android`, `alias: androiddebugkey`). Never modify `debug.keystore.base64`.
- **Release Keystore:** `app/build.gradle.kts` `signingConfigs.release` reads `KEYSTORE_PATH` (default `${rootDir}/my-upload-key.jks`), `STORE_PASSWORD`, `KEY_PASSWORD`, and `keyAlias = "upload"`.
- **Anti-Random-Key Rule:** CI and Releases MUST NEVER generate random ephemeral release keystores. Always require persistent GitHub Secrets (`RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`).
- **Build Gradle Preservation:** Never alter `signingConfigs` or `buildTypes` signing assignments in `app/build.gradle.kts`.

---

## 3. GitHub Workflows & Repository Governance

- `.github/workflows/android-ci.yml`: Runs on `push`/`pull_request` to `main` and `workflow_dispatch`; executes `:app:testDebugUnitTest`, `:app:assembleDebug`, and (when release secrets are set) `:app:assembleRelease`, uploading APK artifacts.
- `.github/workflows/release.yml`: Runs on `v*` tags and `workflow_dispatch`; builds both Debug and Release APKs, generates `SHA256SUMS.txt`, and publishes a GitHub Release.
- Governance files: `LICENSE` (GPL-3.0), `NOTICE`, `COPYRIGHT.md`, `README.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md`, `CHANGELOG.md`, `VERSION`, `docs/KEYSTORE_SETUP.md`, `docs/VERSIONING.md`, `.github/CODEOWNERS`, issue/PR templates.

---

## 4. Secret & Hygiene Invariants

- Never commit `.env`, `*.jks`, `*.keystore`, `debug.keystore`, `public/assets/aistudio/`, or any PAT/API token.
- Note on visibility: Because `math-logic-test/Botlang` is a public repository and the project PAT is scoped to repository `Contents/Workflows/Pages/Actions`, this `project-memory` orphan branch is separated from `main` for workspace cleanliness, but any branch on a public GitHub repo remains publicly readable. For truly private notes, mirror into a private repository.
