# Contributing to Botlang

Thank you for your interest in contributing to **Botlang**!

By contributing to this repository, you agree that your contributions will be licensed under the **GNU General Public License v3.0 (GPL-3.0)** and that original project attribution to **Tamal Mitra** will be preserved in `NOTICE` and `COPYRIGHT.md`.

## Development Workflow

1. **Fork & Branch:** Create a feature or fix branch from `main` (e.g. `feat/parser-lexer` or `fix/ui-insets`).
2. **Code Standards:**
   - Follow Kotlin & Jetpack Compose Material 3 conventions.
   - Include copyright header on new Kotlin source files:
     ```kotlin
     /*
      * Botlang — Structured Bot Scripting & Automation
      * Copyright (C) 2026 Tamal Mitra
      *
      * This program is free software: you can redistribute it and/or modify
      * it under the terms of the GNU General Public License as published by
      * the Free Software Foundation, either version 3 of the License, or
      * (at your option) any later version.
      */
     ```
   - Never commit `.env`, `*.jks`, `*.keystore`, or API tokens.
3. **Verify Locally:**
   ```bash
   ./gradlew :app:testDebugUnitTest :app:assembleDebug
   ```
4. **Update Changelog:** Add an entry under `## [Unreleased]` in `CHANGELOG.md`.
5. **Open a Pull Request:** Fill out the pull request template clearly and link any related issue.
