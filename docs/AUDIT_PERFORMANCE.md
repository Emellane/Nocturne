# Nocturne — Performance Audit & Optimizations (1.0.10)

_Scope: Nocturne Android application (Kotlin, Jetpack Compose, Hilt, SFTP/FTPS/FTP servers) and its GitHub Pages showcase site._
_Method: static code review, debug APK analysis (`apkanalyzer`), and a full R8 release build attempt (no Android device/emulator available for on-device Macrobenchmark or Perfetto traces)._

## Findings (pre-1.0.8 baseline)

| Area | Observation |
|------|-------------|
| UI recomposition | Every telemetry tick (speeds, active connections, total bytes) replaced the whole `ServerRuntimeState`, recomposing the entire dashboard card (including the QR code canvas and pulsing status dot) and the top-bar status pill. |
| QR code rendering | `QrCodeCanvas` issued up to ~800 `drawRect` calls on every draw pass and re-ran on unrelated state changes; the pulsing dot animated a Compose state read in composition, causing recomposition on every frame. |
| Lists | The Storage screen was a single `Column` + `verticalScroll` rendering every visible file card and transfer card eagerly; the Logs/transfer histories were rebuilt on every event. |
| Telemetry hot paths | `ServerTelemetryRepositoryImpl` copied the entire log/transfer list on each append, emitted on every event, and generated UUIDs (`UUID.randomUUID()`) for every log line and transfer on network threads. |
| SAF / storage | Directory listings forced a full SAF refresh on every access, `SafFtpFile` re-resolved its metadata repeatedly, and `invalidatePathAndParent` scanned all cache keys even for single-file operations. |
| Main-thread I/O | `ServerConfigRepositoryImpl.updateConfig` encrypted and persisted preferences on the caller's thread (often Main), and `StorageRepositoryImpl.persistTreePermission` used `runBlocking`. |
| Release build | `assembleRelease` failed in R8 (missing ErrorProne annotation classes), and the debug APK weighed ~71.7 MB (69.9 MB dex, 20 dex files, ~189k methods) with unused BouncyCastle Picnic resources. |

## Implemented Optimizations (1.0.8)

1. **UI state split & isolated telemetry**
   - `MainUiState.runtime` now exposes `RuntimeUi` (lifecycle status, IP, active protocols, last error) derived with `map` + `distinctUntilChanged`, so per-second telemetry updates no longer invalidate the whole UI state.
   - New `MainViewModel.liveTelemetry: StateFlow<LiveTelemetryUi>` is collected only by the small `TelemetrySection` and `StatusPill` composables.
   - `PulsingStatusDot` reads its animation value inside `drawBehind`, removing per-frame recomposition.
   - `QrCodeCanvas` builds one remembered `Path` keyed on `(matrix, canvasSizePx)` and draws it with a single `drawPath`.

2. **Lazy lists**
   - `StorageAndTransfersScreen` now uses a `LazyColumn` with stable keys (`entry.virtualPath`, `tr.id`), and file/transfer cards are only composed when visible.

3. **R8 release build & APK hygiene**
   - Added the required `-dontwarn com.google.errorprone.annotations.*` rules to `proguard-rules.pro`, allowing the minified/shrunk release build to complete.
   - Excluded unused BouncyCastle Picnic parameter tables (`org/bouncycastle/pqc/crypto/picnic/*.bin.properties`, ~1.2 MB uncompressed).
   - Added a lightweight `app/src/main/baseline-prof.txt` covering cold start (application, main activity, view model, theme).

4. **SAF hierarchical cache & targeted invalidation**
   - `invalidatePathAndParent(..., invalidateDescendants)` only scans cache keys for directory deletes/renames; single-file mutations invalidate their own path and parent.
   - `SafFtpFile` memoizes its resolved metadata (`@Volatile` cache, invalidated on mkdir/delete/move) and caches the target document on write.
   - `listFiles` / `newDirectoryStream` use the cache first (`forceRefresh = false`); the explicit refresh button still passes `forceRefresh = true`.

5. **Telemetry & I/O hot paths**
   - `ServerTelemetryRepositoryImpl` uses bounded ring buffers (500 logs / 200 transfers, O(1) append) and publishes snapshots at most every 200 ms (`PUBLISH_INTERVAL_MS`).
   - Lightweight monotonic IDs (`EventIdGenerator`, base-36 counter) replace `UUID.randomUUID()` for logs and transfers.
   - `ServerConfigRepositoryImpl.updateConfig` performs encrypted persistence on `Dispatchers.IO`.
   - `StorageRepositoryImpl.persistTreePermission` is now `suspend`; the `runBlocking` call was removed.

## Verification (1.0.8)

- Debug build + JVM unit tests: `:app:assembleDebug :app:testDebugUnitTest` → BUILD SUCCESSFUL, 19 tests, 0 failure.
- Debug APK: 70,563,227 bytes (67.29 MB) vs 71,745,844 bytes (68.42 MB) in 1.0.7 (−1.18 MB from Picnic resource exclusion). No device was attached for instrumented tests, Macrobenchmark or Perfetto.
- Release build: `:app:assembleRelease` → BUILD SUCCESSFUL (R8 minification + resource shrinking, mapping generated, no missing class).
  - APK: 10,474,256 bytes (9.99 MB), download size ~4.18 MB, 2 dex files (9.74 MB), ~71.6k dex methods (vs 189,225 methods / 20 dex files in the unminified debug APK).
  - Baseline profile embedded: `assets/dexopt/baseline.prof` + `baseline.profm`.
  - Release APK is unsigned (delivery uses the debug-signed APK).
- Remaining recommendation: run Macrobenchmark startup/scroll benchmarks and Perfetto traces on a physical device when available, and replace the manual baseline profile with a generated one from a device run.

## Follow-up Optimizations (1.0.9)

### Showcase site: responsive WebP screenshots and a single raster logo

- Each of the six 1080×2400 PNG screenshots now has WebP q80 (method 6) variants at 360, 540 and 720 px wide (800/1200/1600 px high); the PNG files remain as `<picture>` fallback. Gallery cards pick a variant through their `srcset`/`sizes`, the lightbox opens the 720 px WebP (`data-shot`), and the hero `<img>` fallback carries `fetchpriority="high"`.
- The logo and favicon are a single 112×112 PNG (`site/assets/logo.png`, 10,257 bytes), generated from the 136-cube icon geometry with Pillow supersampling; `logo.svg` and `favicon.svg` were removed.
- `scripts/validate_site.py` parses every `srcset` candidate and checks that each is a local WebP whose encoded width matches its `w` descriptor (27 candidates on the bilingual site).
- Measured with headless Chrome (CDP, desktop 1440×1000 @1, clear cache) against the live GitHub Pages site on 2026-12-27:
  - Initial load: 7 requests, 132,216 bytes transferred, versus 770,600 bytes before (−82.8 %). The hero picks `01-server-360.webp` (21,896 bytes encoded); `logo.png` is 10,257 bytes encoded instead of the former 62,502-byte SVG-backed icon.
  - Full scroll through the gallery: 13 requests, 351,824 bytes transferred, versus 1,425,677 bytes before (−75.3 %). Gallery cards load their 540 px WebP variants as they enter the viewport.
- Functional checks: `scripts/build_site.py --check` and `scripts/validate_site.py` pass (per page: 113 references, 27 srcset candidates, 47 ids, 4 external links, 3 hreflang alternates); CDP interaction checks pass on local and live EN/FR pages across 8 viewport/DPR combinations (no horizontal overflow, no console errors, no failed requests, lightbox opens `01-server-720.webp`, language toggle and copy buttons work).

### SAF incremental cache and upload close path

- `SafTreeResolver` now maintains cached metadata and parent directory listings incrementally:
  - `createDirectory` / `createOrOpenFileForWrite`: one targeted query on the created document; inserts metadata and appends/replaces the parent listing entry in place. On query failure, invalidates path and parent and falls back to `resolveMeta`.
  - `delete`: evicts the path (and cached descendants for directories) and removes the child from the parent listing without any provider query or parent invalidation.
  - `renameOrMove`: uses the URI/docId returned by `renameDocument`/`moveDocument` and the follow-up rename, queries the renamed document once, patches source and destination metadata and both parent listings in place (with descendant eviction when a directory or cached destination directory is replaced), and removes only the changed child. Same-folder target replacement keeps the backup/restore safety path and refreshes restored target metadata with the fresh URI/docId; failed resolution falls back to targeted invalidation.
  - Portable-copy fallback (cross-provider move) rejects null source/target streams before deleting the source, then patches the destination cache incrementally; a failed copy deletes the partial destination and removes its cache entry.
- Write completions use `refreshMetaAfterWrite` (one targeted document query, then in-place metadata + parent listing patch; invalidation on failure) for FTP/FTPS upload close, SFTP copy, SAF-to-SAF copy and library imports. This removes the full parent-directory relisting that previously followed every uploaded file (O(N²) provider listings for N files in one folder).
- `SafSeekableByteChannel.close()` captures the final channel size before closing and patches size and modification time into the metadata and parent listing without any provider query. It no longer calls `FileChannel.force(true)` (an `fsync` per closed upload), and no longer redundantly closes the `FileInputStream`/`FileOutputStream(FileDescriptor)` wrappers (non-owning on Android; verified against the Android 37 SDK sources). The underlying write/read channels and `ParcelFileDescriptor` are still closed.
- Verification (JVM, no device):
  - `:app:testDebugUnitTest`: 32 tests in 6 suites, 0 failures — includes 13 new tests in `SafCacheIncrementalTest` backed by an in-memory fake `DocumentsProvider` (MockK) that assert exact provider query logs for create file/dir, refresh after write and failure fallback, delete file/dir with descendant eviction, same-folder rename, directory rename, backup/restore on failed rename, cross-folder move with rename, rename resolution failure fallback, and seekable-channel close patching final size with zero provider queries.
  - `:app:lintDebug`: 0 errors, 69 warnings (unchanged pre-existing dependency/target warnings).
  - `:app:assembleDebug` and `:app:assembleRelease`: BUILD SUCCESSFUL. Debug APK 70,579,623 bytes (`versionCode 10`, `versionName 1.0.9`); unsigned R8 release APK 10,474,264 bytes.
- Not verified on a device: no ADB device or emulator was attached, so provider query counts on real DocumentsProviders, wall-clock upload throughput without the per-close `fsync`, instrumented `androidTest`/Macrobenchmark suites and Perfetto traces were not measured; the gains above are established by code paths and fake-provider query logs, not on-device profiling. No signed `1.0.9` release APK was produced because the release keystore is not available locally; the published release and APK remain `1.0.8`.

## Follow-up Optimizations (1.0.10)

### Background cost: CPU-only wake lock and adaptive telemetry loop

- Removed the persistent `WIFI_MODE_FULL_LOW_LATENCY` Wi-Fi lock. Per the Android 37 SDK `WifiManager` sources, this mode is only active while the screen is on and the application is in the foreground, yet it consumes more power; `WIFI_MODE_FULL_HIGH_PERF` is automatically mapped to `LOW_LATENCY` on API 34+. The keep-awake setting now only acquires a `PARTIAL_WAKE_LOCK` (`DroidServerPro::ServerLock`, non-reference-counted, 4-hour safety timeout) through `ServerPerformanceLocks`. The unused `ACCESS_WIFI_STATE` and `CHANGE_WIFI_MULTICAST_STATE` permissions were removed from the manifest (the merged manifest keeps `INTERNET`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `POST_NOTIFICATIONS` and `WAKE_LOCK`). The toggle is relabeled "Maintien actif (CPU)" / "Keep awake (CPU)".
- The 1-second telemetry loop is now adaptive:
  - `TelemetryScheduler.nextDelayMillis(now, busy, lastActivity, idleAutoStopMinutes)` returns 1 s while a session or transfer is active, and 10 s when idle; the idle wait is capped to the remaining idle auto-stop delay (minimum 1 ms) so the server still stops on time.
  - `ServerTelemetryRepositoryImpl` exposes a conflated `Channel<Unit>` wait (`awaitActivitySignal(timeoutMillis)`), signalled by the idle→active transition of pending transfer bytes, by completed transfers and by log entries (session open/close, errors, security events). The loop therefore wakes immediately on connection or transfer activity instead of polling every second.
  - Speeds are derived from the actual elapsed time between samples (`bytes * 1000 / elapsedMillis`) instead of assuming a fixed 1-second tick; the local IP address is still refreshed at most every 10 s.
  - At idle, the loop performs 6 wake-ups per minute instead of 60 (−90 %), and each idle tick does no speed sampling work beyond two atomic swaps.
- Completed transfers no longer update `runtimeState` individually: `recordTransfer` adds the transferred bytes to `pendingTotalBytes` and flushes them through the existing 200 ms `schedulePublish` path (`totalsDirty`), so a burst of transfers produces one `totalBytesTransferred` update per window instead of one per transfer. Zero-byte records skip the totals publish. The transfer history and log snapshot throttling is unchanged.
- `ServerTelemetryRepositoryImpl` gained an internal secondary constructor accepting the publish `CoroutineScope` so the 200 ms coalescing can be tested with virtual time; the public `@Inject` constructor keeps the production scope.
- Showcase site and mockup copy updated to describe adaptive telemetry instead of a low-latency Wi-Fi mode (`site/index.html`, regenerated `site/fr.html`, `scripts/build_site.py`, `docs/mockups/generate_mockups.py`, `docs/mockups/nocturne-mockup.html`).
- Verification (JVM, no device):
  - `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease --no-daemon`: BUILD SUCCESSFUL.
  - 47 JVM tests in 9 suites, 0 failures — 15 new tests: `ServerTelemetryRepositoryImplTest` (7: 200 ms total-bytes batching, transfers arriving mid-window flushed together and next window starts fresh, batched log publishing, elapsed-time speed scaling, idle→active wake-up, log/transfer wake-ups, timeout returning false), `TelemetrySchedulerTest` (4: active cadence, idle cadence, deadline capping, long-duration cap) and `ServerPerformanceLocksTest` (4: idempotent acquire with partial lock + timeout, single release, no release when unheld, null `PowerManager`).
  - `./gradlew lintDebug`: 0 errors, 69 warnings (the first combined run hit a transient Android Lint Kotlin FIR analysis crash on `SafAndServiceInstrumentedTest.kt`; an immediate `lintDebug` rerun and the full combined rerun both succeeded). `./gradlew compileDebugAndroidTestKotlin`: BUILD SUCCESSFUL.
  - Debug APK: 70,579,555 bytes, `versionCode 11`, `versionName 1.0.10` (confirmed with `aapt2 dump badging`), SHA-256 `6882EE20372A4EB41D9403856BE9905E69BF35A1BFAAB1B3AB914D1682A00BC3`. Unsigned R8 release APK: 10,490,588 bytes, SHA-256 `BD63E5341A8E045038A80EDFAE847044E373968D79B926A24A73C2E630BFE6C4`.
  - `scripts/build_site.py --check` and `scripts/validate_site.py` pass after the copy update.
- Not verified on a device: no ADB device or emulator was attached, so actual wake-up counts, battery drain, screen-off long-transfer stability, speed accuracy under delayed ticks, Macrobenchmark and Perfetto traces were not measured; the −90 % idle wake-up reduction is derived from the scheduler code and unit tests, not from on-device profiling. No signed `1.0.10` release APK was produced because the release keystore is not available locally; the published release and downloadable APK remain `1.0.8`.

## Bug-Hunt Hardening (1.0.11)

### SAF data safety, protocol edge cases and lifecycle robustness

- SAF moves (`SafTreeResolver.renameOrMove`): cross-folder moves back up and restore an existing destination when `moveDocument` fails, fall back to a stream copy through a temporary document renamed into place when the provider does not support `moveDocument`, and never delete the destination before the new content is complete.
- SAF imports (`StorageRepositoryImpl`): each imported file is written to a temporary document and renamed into place in its own transaction, so one failed file neither destroys an existing file nor aborts the rest of the batch.
- NIO SAF file system (`SafNioFileSystem`): `copy`/`move` honor `REPLACE_EXISTING` (raising `FileAlreadyExistsException` otherwise), copy directories recursively through a staging directory, reject copying or moving a directory into itself, validate `newByteChannel` modes (create-new, missing file, directory, read-only), delete only a newly created document when opening fails, and fix path/matcher/`relativize` edge cases.
- FTP/FTPS resume (`SafFtpFileSystem`): `REST` writes at a positive offset open a read/write seekable channel positioned at the offset instead of truncating the file; negative offsets are rejected.
- Credentials and brute-force guard: synchronous `commit()` with failure checks, fail-closed PBKDF2 even for wrong usernames or empty passwords, tolerant stored-key JSON parsing, conditional removal of expired lockouts, and passive port-range validation (1024-65535, start <= end, disjoint from enabled control ports).
- Keystore and engines: existing FTPS keystore, password and certificate expiry are validated before reuse, generated host keys and TLS files are written atomically, malformed encrypted blobs are bounds-checked, custom PKCS#12 files are copied atomically and validated before startup, and FTPS/FTP/SFTP counters only decrement for sessions that were counted (cleared on stop).
- Foreground service and UI: start/stop transitions are serialized with a generation guard (duplicate starts ignored, stale jobs cannot publish state or stop newer servers, `performStop` re-checks the generation before `stopForeground`/`stopSelf`, `onDestroy` resets a stale active state to `STOPPED`); username/password are validated before saving, the password field is cleared only after success, character arrays are wiped in `finally`, a fingerprint error no longer blocks IP/SAF initialization, the PKCS#12 picker URI keeps persistable permission, and the dashboard/quick tile treat `STOPPING` as non-restartable.
- Verification (JVM, no device):
  - `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease compileDebugAndroidTestKotlin --no-daemon`: BUILD SUCCESSFUL (12 min 4 s, 122 tasks).
  - 66 JVM tests in 12 suites, 0 failures (up from 47 in 9 suites): 19 new tests in `SafNioFileSystemRegressionTest` (5), `SafFtpResumeTest` (3), `StorageImportRegressionTest` (3), `ValidateServerStartupUseCaseTest` (+4), `BruteForceGuardTest` (+1) and `SafCacheIncrementalTest` (+3 cross-folder move rollback/fallback cases).
  - `./gradlew lintDebug`: 0 errors, 69 warnings (unchanged pre-existing dependency/target warnings).
  - Debug APK: 70,628,707 bytes, `versionCode 12`, `versionName 1.0.11` (confirmed with `aapt2 dump badging`), SHA-256 `DBF47654F9D90EB2A40C2D28C3B6C85022A1C0E9DDD438708429C913C0BB611D`. Unsigned R8 release APK: 10,506,976 bytes, `versionCode 12`, `versionName 1.0.11`, SHA-256 `7CB065F830E67185F88EE53247EAABECDDA2999C1EF0D003E03A269853F026BA`.
  - `compileDebugAndroidTestKotlin` compiles the instrumented test sources; `scripts/build_site.py --check` and `scripts/validate_site.py` pass and the site files are unchanged (the download facts still point to the published `1.0.8` release).
- Not verified on a device: no ADB device or emulator was attached, so instrumented tests (`SafAndServiceInstrumentedTest`), real DocumentsProvider backup/fallback/rename behavior, FTP/FTPS `REST` resume with real clients, on-device SFTP/FTPS/FTP transfers, foreground service start/stop races under the real Android lifecycle, Macrobenchmark and Perfetto traces were not executed. No signed `1.0.11` release APK was produced because the release keystore is not available locally; the published release and downloadable APK remain `1.0.8`.


## Opening Animation (1.0.12)

### "Mosa?que qui s'assemble" splash

- `SplashMosaicSpec` (pure Kotlin, no Android dependency) defines the 136-cube mosaic (68 cubes per arrow on a 20x20 grid, same geometry, deterministic 5-tone palette and arrow palettes as `PixelLogo`) and the full timeline: radial halo fade-in 0-220 ms, diagonal wave reveal from 80 ms (mint up arrow first, blue down arrow staggered by 130 ms, 11 ms per diagonal wave, 220 ms per cube), light pulse climbing the mint arrow and descending the blue arrow at 570-860 ms, "Nocturne" wordmark fade and slide 600-830 ms, final crossfade 870-1060 ms (`TotalDurationMs = 1060`).
- `NocturneSplashOverlay` renders one `Canvas` driven by `withFrameNanos` (about 60 frames, no Compose animation graphs or infinite animations), consumes pointer events on the initial pass while visible, and removes itself via `onFinished` after 1.06 s. The application UI composes behind it at the same time, so startup work is not delayed.
- Launch path: `MainActivity` uses `Theme.DroidServerPro.Splash` (Android 12+ splash with the `#16171B` background and the transparent `splash_icon_blank` vector), restores `Theme.DroidServerPro` in `onCreate`, removes the system splash without an exit animation, and only plays the overlay on a cold start (`savedInstanceState == null`) when system animations are enabled (`Settings.Global.ANIMATOR_DURATION_SCALE > 0`). Configuration changes and the "remove animations" accessibility setting therefore skip the intro.
- Verification (JVM, no device):
  - `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease compileDebugAndroidTestKotlin --no-daemon`: BUILD SUCCESSFUL (clean pass 14 min, then 3 min 23 s incremental after the drawable resize, 122 tasks).
  - 71 JVM tests in 13 suites, 0 failures, 0 skipped (up from 66 in 12 suites): 5 new tests in `SplashMosaicSpecTest` (136 cubes / 68 per arrow / grid bounds, arrow geometry and deterministic tones, diagonal wave delays and arrow stagger ending before exit, pulse direction up/down and timing, halo/title/exit timeline within 900-1100 ms).
  - `./gradlew lintDebug`: 0 errors, 69 warnings (baseline unchanged; the transparent splash vector was resized from 288 dp to 200 dp to avoid the `VectorRaster` warning).
  - Debug APK: 70,678,858 bytes, `versionCode 13`, `versionName 1.0.12` (confirmed with `aapt2 dump badging`), SHA-256 `03DADCE7AFD9D71E34936127B7711DDF3EA649D88BF284DD846D84874F2B2122`. Unsigned R8 release APK: 10,507,636 bytes, `versionCode 13`, `versionName 1.0.12`, SHA-256 `99D5D0C403049BA5886D47ED6ADBF87475219894E4A997BA1ACD58484A1AF202`.
  - `compileDebugAndroidTestKotlin` compiles the instrumented test sources; `scripts/build_site.py --check` and `scripts/validate_site.py` pass and the site files are unchanged (download facts still point to the published `1.0.8` release).
- Not verified on a device: no ADB device or emulator was attached, so the animation was not visually observed, and its real frame pacing, startup latency, hand-off from the Android 12+ system splash, touch blocking and the behavior with system animations disabled or on configuration changes were not measured on hardware; Macrobenchmark/Perfetto and instrumented tests were not executed.

### Signed release (1.0.12)

- `2026-12-29`: fresh unsigned R8 release rebuilt from clean `main` (`ee58f13`, `./gradlew assembleRelease --no-daemon`: BUILD SUCCESSFUL in 54 s), then zipaligned (`zipalign -p 4`) and signed with the existing `Nocturne-signing` keystore (APK Signature Scheme v3; certificate SHA-256 `6c28229614ed15b77cd4711969ae75eac20e1eacacb1fbb1b981df4032bb6939`, same as the `1.0.8` release, so upgrades are compatible).
- Signed APK: `nocturne-1.0.12-release.apk`, 10,525,767 bytes, `versionCode 13`, `versionName 1.0.12`, SHA-256 `4e2c0c3788e73d5a8dbbaec45052cadd704eda113eb2270d62d8ab744299bba6`. `apksigner verify --verbose --print-certs` passes.
- Published as GitHub release `v1.0.12` with the signed APK asset; the showcase site (English/French) and its download links were updated to `1.0.12`. As before, the unsigned `99D5D0C4...` build hash is not reproducible bit-for-bit and is superseded by this signed artifact.
