# Changelog

All notable changes to Nocturne are documented in this file. The project uses `MAJOR.MINOR.PATCH` version names with an integer `versionCode` that increments on every application revision. Only `1.0.8` currently has a published GitHub release with a signed APK; `1.0.9` to `1.0.12` are in the repository (the release signing key is not available locally, so no signed APK has been produced for them); earlier entries are reconstructed from the repository history.

## [Unreleased]

## [1.0.12] - 2026-12-29

### Added

- Opening animation "Mosaïque qui s'assemble" on cold start: the transparent Android 12+ system splash on the `#16171B` canvas hands over seamlessly to a Compose overlay that fades in a soft radial halo, reveals the 136 cubes of the mint up arrow and periwinkle down arrow in diagonal waves (left arrow first, then right), sends a single light pulse up the mint arrow and down the blue arrow, fades in the "Nocturne" wordmark, and crossfades into the real UI in about 1.06 s.
- The overlay blocks touches while visible, is skipped on configuration changes and when system animations are disabled (`animator_duration_scale = 0`), and is driven by a pure Kotlin timeline (`SplashMosaicSpec`) covered by JVM tests.

### Changed

- `MainActivity` now launches with the `Theme.DroidServerPro.Splash` window theme, restores `Theme.DroidServerPro` in `onCreate` and removes the system splash without an exit animation so the Compose mosaic starts on the same dark canvas.
- Regression tests for the splash geometry, diagonal wave delays, pulse direction and animation timeline (71 tests across 13 suites, up from 66 across 12).

## [1.0.11] - 2026-12-28

### Fixed

- SAF data safety: cross-folder moves now back up and restore an existing destination when `moveDocument` fails, fall back to a stream copy through a temporary file (renamed atomically) when the provider does not support `moveDocument`, and never delete an existing destination before the new content is complete.
- SAF imports: each imported file is written to a temporary document and renamed into place in its own transaction, so a failed import neither destroys an existing file nor aborts the rest of the batch.
- NIO SAF file system: `copy`/`move` honor `REPLACE_EXISTING` (raising `FileAlreadyExistsException` otherwise), copy directories recursively through a staging directory, and reject copying/moving a directory into itself.
- `newByteChannel` enforces `CREATE_NEW`, missing-file, directory and read-only checks, deletes a newly created document if opening the descriptor fails, and never removes an existing file on failure.
- FTP/FTPS `REST` resume: writing at a positive offset now opens a read/write seekable channel positioned at the offset instead of truncating the file; negative offsets are rejected.
- Credentials: username/password writes use synchronous `commit()` with failure checks, PBKDF2 runs even for a wrong username or empty password (reducing timing differences), malformed stored hashes fail closed, and one corrupted authorized-key entry no longer hides the others.
- Keystore/crypto: existing FTPS keystore, password and certificate expiry are validated before reuse, generated host keys and TLS files are written atomically, host-key regeneration persists the new key before swapping the cache, and malformed encrypted blobs are bounds-checked.
- Custom PKCS#12: imported atomically to a temporary file and validated (empty password, private key with certificate, non-expired certificate) with an explicit startup error instead of silently falling back to the generated keystore.
- Session counters: FTPS, FTP and SFTP only decrement counters for sessions that were actually counted, so rejected/blocked sessions no longer drift the active-connection total; counters are cleared on stop.
- Foreground service lifecycle: start/stop transitions are serialized with a generation guard so duplicate starts are ignored, stale start/stop jobs cannot publish state or stop newer servers, and `onDestroy` resets a stale `STARTING`/`RUNNING`/`STOPPING` state to `STOPPED`.
- Startup validation: FTP/FTPS passive port range must be within 1024-65535, ordered (start <= end) and disjoint from enabled control ports.
- Brute-force guard: expired lockout state is removed conditionally so a concurrent failed attempt is not discarded.
- UI/credentials: username and password are validated before writing, the password field is cleared only after a successful save, character arrays are wiped in `finally`, a host-key fingerprint error no longer blocks IP/SAF initialization, the PKCS#12 picker URI requests a persistable permission, and the dashboard/quick tile treat `STOPPING` as non-restartable.

### Added

- Regression JVM tests for cross-folder SAF move rollback/fallback, transactional imports, NIO copy/move/channel/path/matcher behavior, FTP resume at offset, passive port validation and lockout expiry reset (66 tests across 12 suites, up from 47 across 9).

## [1.0.10] - 2026-12-28

### Changed

- Background cost: the foreground service no longer acquires a `WIFI_MODE_FULL_LOW_LATENCY` Wi-Fi lock. The optional keep-awake setting now only holds a `PARTIAL_WAKE_LOCK` (4-hour safety timeout) while the servers run; its label reads "Maintien actif (CPU)" / "Keep awake (CPU)". The unused `ACCESS_WIFI_STATE` and `CHANGE_WIFI_MULTICAST_STATE` permissions were removed.
- Adaptive telemetry loop: refreshes every second while a session or transfer is active, backs off to one wake-up every 10 s when idle, never overshoots the idle auto-stop deadline, and wakes immediately on activity signals (active bytes, completed transfer or log entry). Transfer speeds are computed from the actual elapsed time between samples.
- Completed transfers no longer emit `runtimeState` individually: `totalBytesTransferred` is accumulated and published with the existing 200 ms snapshot window.
- Showcase site and mockup copy no longer mention a low-latency Wi-Fi mode; the feature card now describes adaptive telemetry and idle auto-stop.

### Added

- JVM tests for telemetry batching, elapsed-time speed scaling, activity wake-ups and timeouts, the adaptive loop scheduler, and the wake-lock helper.

## [1.0.9] - 2026-12-27

### Added

- Bilingual static showcase site (`site/index.html` and generated `site/fr.html`) with build, validation and `gh-pages` publishing scripts.
- Documentation: `CONTRIBUTING.md`, `SECURITY.md`, and website/release notes in `README.md`.
- GNU GPL v3.0 or later license (`LICENSE`), `SPDX` headers on source files, and GitHub private vulnerability reporting.
- Android CI workflow (`.github/workflows/android.yml`) that runs `testDebugUnitTest`, `lintDebug`, builds `assembleDebug` and uploads the debug APK as an artifact; automatic `push`/`pull_request` triggers are commented out while GitHub Actions billing is blocked.
- JVM test suite `SafCacheIncrementalTest` (13 tests) exercising the SAF cache with an in-memory fake `DocumentsProvider`.

### Changed

- Hardened the GitHub Pages workflow (pinned action commits, per-job least-privilege permissions, French page parity check, site validation, no silent errors) and `scripts/publish_pages.py` (dirty worktree refusal, safe push with lease).
- Hardened showcase site metadata (absolute canonical, hreflang, Open Graph and Twitter URLs) and lightbox click/DOM handling.
- Showcase website now serves six screenshots as responsive WebP variants (360/540/720 px wide, PNG kept as fallback) and uses a single 112×112 raster `logo.png` for the logo and favicon; `site/validate_site.py` checks every `srcset` candidate (local WebP, encoded width matches its descriptor). Measured live in headless Chrome: initial desktop transfer 132,216 B (7 requests) and full-scroll transfer 351,824 B (13 requests), versus 770,600 B and 1,425,677 B before.
- SAF cache is now maintained incrementally: create, delete, rename/move and cross-folder move patch the affected document metadata and parent directory listings in place after a single targeted provider query (or none for delete), instead of invalidating parent listings and forcing O(N²) provider relisting during batch uploads. Failed queries and unresolved renames fall back to targeted invalidation.
- Write completions refresh metadata with one targeted document query (`refreshMetaAfterWrite`) instead of invalidating the parent directory (FTP/FTPS uploads, SFTP copy, SAF copy and library imports); seekable-channel close patches final size and modification time locally from the channel.
- Removed the per-upload `fsync` (`FileChannel.force(true)`) on seekable-channel close, and stopped redundantly closing the non-owning `FileInputStream`/`FileOutputStream(FileDescriptor)` wrappers.
- SAF portable-copy fallback now rejects null source/target streams before deleting the source, and cleans or refreshes the destination cache entry according to the outcome.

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
