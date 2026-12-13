# Changelog

All notable changes to **Botlang** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.1.0] - 2026-12-13

### Added
- Initialized **Botlang** Android application (`com.aistudio.botlang.kxqmtp`) with Jetpack Compose and Material 3.
- Configured custom adaptive and legacy launcher icons for all screen densities (`mdpi` through `xxxhdpi`).
- Bundled local Google Fonts (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`) and designed the Deep Slate & Electric Cyan `BotlangTheme`.
- Implemented initial `BotlangWorkspaceScreen` displaying live version metadata, license info, author credit, and foundation module status.
- Added GNU GPL v3.0 `LICENSE`, `NOTICE`, `COPYRIGHT.md`, `README.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md`, and issue/PR templates.
- Configured GitHub Actions CI (`android-ci.yml`) and Release (`release.yml`) workflows for automated unit testing, Debug APK builds, and deterministic Release APK signing.
- Added comprehensive keystore setup and versioning guides in `docs/KEYSTORE_SETUP.md` and `docs/VERSIONING.md`.
