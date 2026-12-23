# Nocturne — Performance Audit & Optimizations (1.0.8)

_Scope: Nocturne Android application (Kotlin, Jetpack Compose, Hilt, SFTP/FTPS/FTP servers)._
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

## Implemented Optimizations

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

## Verification

- Debug build + JVM unit tests: `:app:assembleDebug :app:testDebugUnitTest` → BUILD SUCCESSFUL, 19 tests, 0 failure.
- Debug APK: 70,563,227 bytes (67.29 MB) vs 71,745,844 bytes (68.42 MB) in 1.0.7 (−1.18 MB from Picnic resource exclusion). No device was attached for instrumented tests, Macrobenchmark or Perfetto.
- Release build: `:app:assembleRelease` → BUILD SUCCESSFUL (R8 minification + resource shrinking, mapping generated, no missing class).
  - APK: 10,474,256 bytes (9.99 MB), download size ~4.18 MB, 2 dex files (9.74 MB), ~71.6k dex methods (vs 189,225 methods / 20 dex files in the unminified debug APK).
  - Baseline profile embedded: `assets/dexopt/baseline.prof` + `baseline.profm`.
  - Release APK is unsigned (delivery uses the debug-signed APK).
- Remaining recommendation: run Macrobenchmark startup/scroll benchmarks and Perfetto traces on a physical device when available, and replace the manual baseline profile with a generated one from a device run.
