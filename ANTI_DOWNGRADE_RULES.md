# Anti-Downgrade Rules

Every future AI or human contributor modifying **Botlang** MUST verify before pushing:
1. No feature listed in `FEATURE_LEDGER.json` with `"status": "implemented"` has been removed, stubbed, or replaced with mock/placeholder behavior.
2. `LICENSE` remains GNU GPL v3.0; `NOTICE`, `COPYRIGHT.md`, and source file headers retain `Copyright (C) 2026 Tamal Mitra`.
3. `app/build.gradle.kts` preserves `applicationId = "com.aistudio.botlang.kxqmtp"`, `namespace = "com.example"`, and untouched `signingConfigs` / `buildTypes` signing assignments.
4. `VERSION`, `CHANGELOG.md`, and `app/build.gradle.kts` (`versionCode`, `versionName`) stay synchronized.
5. CI/CD workflows never use random keystores and always build both Debug and Release APKs when signing secrets are configured.
6. NBot mathematical invariants stay intact: importance-weighted retrieval eviction, co-activation gated DAG pattern graph, fixed 5x32 IntegrationBot zero-padded input, `constraint_strength` dial `[0..1]`, and 3 deployment modes.
