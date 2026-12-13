# Versioning & Release Policy

Botlang follows **Semantic Versioning 2.0.0** (`MAJOR.MINOR.PATCH`).

## Version Sources of Truth

Keep these three places synchronized for every release:
1. `VERSION` — Plain version string (e.g., `0.1.0`)
2. `app/build.gradle.kts` — `versionCode` (monotonically increasing integer) and `versionName` (e.g., `"0.1.0"`)
3. `CHANGELOG.md` — Dated release notes moved from `[Unreleased]` to `[X.Y.Z]`

## When to Bump Versions

- **PATCH (`0.1.0` → `0.1.1`)**: Bug fixes, UI polish, documentation, or dependency patches.
- **MINOR (`0.1.0` → `0.2.0`)**: New user-facing features, Botlang language/runtime capabilities, or non-breaking enhancements.
- **MAJOR (`0.x.y` → `1.0.0`)**: Stable public milestone or breaking changes to syntax/architecture.

Always increment `versionCode` by `1` whenever releasing a new APK build so Android devices allow seamless in-place upgrades.

## Creating a Release

```bash
# 1. Ensure main is clean and VERSION / app/build.gradle.kts / CHANGELOG.md match
git tag -a v0.1.0 -m "Release Botlang v0.1.0"
git push origin v0.1.0
```

Pushing a `v*` tag automatically runs `.github/workflows/release.yml` to build, sign, checksum, and publish both Debug and Release APKs.
