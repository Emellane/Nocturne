# Changelog

All notable changes to Nocturne are documented in this file. The project uses `MAJOR.MINOR.PATCH` version names with an integer `versionCode` that increments on every application revision. Only `1.0.8` currently has a published GitHub release; earlier entries are reconstructed from the repository history.

## [Unreleased]

### Added

- Bilingual static showcase site (`site/index.html` and generated `site/fr.html`) with build, validation and `gh-pages` publishing scripts.
- Documentation: `CONTRIBUTING.md`, `SECURITY.md`, and website/release notes in `README.md`.
- GNU GPL v3.0 or later license (`LICENSE`), `SPDX` headers on source files, and GitHub private vulnerability reporting.
- Android CI workflow (`.github/workflows/android.yml`) that runs `testDebugUnitTest`, `lintDebug`, builds `assembleDebug` and uploads the debug APK as an artifact; automatic `push`/`pull_request` triggers are commented out while GitHub Actions billing is blocked.

### Changed

- Hardened the GitHub Pages workflow (pinned action commits, per-job least-privilege permissions, French page parity check, site validation, no silent errors) and `scripts/publish_pages.py` (dirty worktree refusal, safe push with lease).
- Hardened showcase site metadata (absolute canonical, hreflang, Open Graph and Twitter URLs) and lightbox click/DOM handling.

No functional application changes since `1.0.8`.

## [1.0.8] - 2026-12-23

### Added

- Lightweight cold-start baseline profile.
- `docs/AUDIT_PERFORMANCE.md` performance audit and release build notes.

### Changed

- Isolated live telemetry from stable UI state so 1 Hz updates no longer invalidate `MainUiState`; telemetry is collected only by the status pill and telemetry section.
- Converted the Storage & Transfers screen to a `LazyColumn` with stable keys.
- SAF: targeted cache invalidation, memoized `SafFtpFile` metadata invalidated on mkdir/delete/move, and cache-first listings.
- Telemetry: bounded ring buffers (500 logs / 200 transfers), throttled snapshot publishing (200 ms), and lightweight base-36 event IDs instead of UUIDs.
- Moved encrypted configuration persistence to `Dispatchers.IO` and made `persistTreePermission` suspending.
- R8 release build: added missing ErrorProne `-dontwarn` rules and excluded unused BouncyCastle Picnic parameter tables from packaging.

## [1.0.7] - 2026-12-23

### Removed

- Unused imports and the unused `getRootDocument` method.

## [1.0.6] - 2026-12-23

### Added

- Continuous versioning policy and `scripts/bump_version.py` helper; version bumped to `1.0.6` (`versionCode 7`).

## [1.0.0] - 2026-12-23

### Added

- Initial release: Android FTP / FTPS / SFTP server with Storage Access Framework (SAF) storage, Jetpack Compose UI, SSH key and password authentication, brute-force protection, QR connection code, foreground service and quick-settings tile.
