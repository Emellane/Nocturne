# Nocturne — Android FTP / FTPS / SFTP Server

Nocturne turns an Android phone into a local file server. Built with **Kotlin** and **Jetpack Compose**, it runs:

- **SFTP** via Apache MINA SSHD (password or public-key authentication),
- **explicit FTPS** and **FTP** via Apache FtpServer,
- with storage access through the Android **Storage Access Framework (SAF)** — no root required.

## Highlights

- **Displayed name:** Nocturne
- **Package:** `com.droidserver.pro`
- **Theme:** dark *soft slate* (readable anthracite) with **pastel** accents — mint, periwinkle blue, peach and dusty rose (Material 3)
- **Icon:** mosaic of 136 small 3D cubes in pastel mint and pastel blue on an anthracite background
- **Minimum Android:** Android 14+ (`minSdk = 34`, `targetSdk = 35`)
- **Current version:** **1.0.8** (`versionCode = 9`)

## Features

- One consolidated console: server status pill, live telemetry (bytes received/sent, active connections), start/stop button, per-protocol tiles (SFTP / FTPS / FTP) and an animated ports panel.
- Built-in QR code and copy-ready connection command for quick client setup.
- Storage & transfers page: SAF folder picker, card-based file browser, rename/delete with confirmation, transfer history.
- Security page: password and SSH public-key management, auto-signed TLS certificate controls, brute-force protection and firewall rules.
- Activity log with per-entry severity badges, filtering and a confirmed clear action.
- Foreground service with persistent notification (and a quick-settings tile) so the server keeps running in the background on Android 14+.

## Screenshots

<p align="center">
  <img src="docs/screenshots/overview.png" alt="Nocturne — dark soft-slate server console shown on three phone screens: storage, server dashboard and security" width="100%">
</p>

| Server console | Protocols &amp; automation | Storage &amp; files |
| :---: | :---: | :---: |
| ![Server console](docs/screenshots/01-server.png) | ![Protocols and automation](docs/screenshots/02-protocols.png) | ![Storage and files](docs/screenshots/03-storage.png) |
| *Live status, telemetry and quick client access* | *SFTP, explicit FTPS and FTP tiles, mDNS and idle auto-stop* | *SAF shared folder, file browser and quick actions* |
| **Transfer history** | **Security &amp; access** | **Activity log** |
| ![Transfer history](docs/screenshots/04-transfers.png) | ![Security and access](docs/screenshots/05-security.png) | ![Activity log](docs/screenshots/06-logs.png) |
| *Received and sent files with open, share and delete* | *Encrypted credentials, allowed auth methods and brute-force guard* | *Severity badges, filters and confirmed clear action* |

> **Note:** these images are high-fidelity mockups of the 1.0.8 Jetpack Compose UI, rendered from the self-contained HTML/CSS source in [`docs/mockups/nocturne-mockup.html`](docs/mockups/nocturne-mockup.html). No Android device or emulator was attached when they were produced. Regenerate every PNG with:

```bash
python docs/mockups/generate_mockups.py
```

## Showcase Website

A static, dependency-free bilingual showcase site lives in [`site/`](site/index.html): English in [`site/index.html`](site/index.html), French in [`site/fr.html`](site/fr.html), with a language switcher in the header and mobile menu. Open either file directly in a browser — there is no bundler and no server required (on Windows: `start site\index.html` or `start site\fr.html`).

- **Contents:** hero with a phone fan, highlights, feature cards, screenshot gallery with lightbox, security model, tech stack, download links and FAQ.
- **Files:** `site/index.html` (English markup, the source of truth), `site/fr.html` (French markup, generated), `site/styles.css` (theme + responsive layout), `site/app.js` (navigation, copy-to-clipboard, scroll reveal, lightbox), `site/assets/` (logo, favicon, screenshot copies), `scripts/build_site.py`, `scripts/validate_site.py`, `scripts/publish_pages.py`.
- **Editing copy:** edit `site/index.html` (English), then regenerate the French page and run the static checks:

```bash
python scripts/build_site.py
python scripts/validate_site.py
```

- **French page generation:** [`scripts/build_site.py`](scripts/build_site.py) applies exact, counted translations to `site/index.html` and writes `site/fr.html`. It fails if the English source changed without a matching translation, and `--check` verifies that the committed `site/fr.html` is in sync (run in CI).
- **Static checks:** [`scripts/validate_site.py`](scripts/validate_site.py) verifies markup, ids, local links and anchors, the external-link allowlist, canonical/hreflang/Open Graph/Twitter metadata and the social image dimensions.

### Deploying the website (GitHub Pages)

The showcase site is live at **https://emellane.github.io/Nocturne/** — English at `/`, French at `/fr.html`.

- **Current Pages source:** branch deployment (`build_type: legacy`) from the `gh-pages` branch, which holds the contents of `site/` at its root plus `.nojekyll`. Pushing to `gh-pages` triggers a Pages build and does not use Actions runners.
- **Prepared Actions workflow:** [`.github/workflows/pages.yml`](.github/workflows/pages.yml) runs on pushes to `main` that change `site/`, the site build/validation scripts or the workflow, and on manual `workflow_dispatch`. It checks that `site/fr.html` is in sync and validates the site, bundles `site/` as the downloadable `nocturne-site` artifact, and — when Pages is configured with **Source: GitHub Actions** — uploads the Pages artifact and deploys it; otherwise it skips the deploy job with a notice.

**Updating the live site:** edit `site/index.html` if needed, run `python scripts/build_site.py` and `python scripts/validate_site.py`, commit the changes under `site/` on `main`, then publish the snapshot to `gh-pages`:

```bash
python scripts/publish_pages.py
```

The script refreshes `origin/gh-pages`, snapshots the current contents of `site/` into a single commit and pushes it with a lease; it refuses to publish when `site/` has uncommitted, untracked or ignored files (`--allow-dirty` overrides this explicitly). GitHub Pages rebuilds within a minute or two.

**Known account limitation:** GitHub Actions runners currently refuse to start jobs for this account with the annotation *"The job was not started because your account is locked due to a billing issue."* (Before the repository was made public, runs also ended in `startup_failure` with zero jobs.) Until the billing issue is resolved in **Settings → Billing and plans**, workflow runs cannot upload artifacts or deploy, which is why the live site is served from `gh-pages` instead.

**Switching to Actions-based deployment (optional, once Actions can run):**

1. Resolve the billing issue so Actions jobs can start.
2. Set **Settings → Pages → Build and deployment → Source → GitHub Actions** (or `PUT /repos/Emellane/Nocturne/pages` with `{"build_type":"workflow"}`).
3. Push any change under `site/`, or run **Actions → Deploy showcase site → Run workflow**.

The workflow then deploys `site/` on every push that touches it. The site also stays previewable locally (`start site\index.html`, `start site\fr.html`) and can be served as-is by any static host — there is no bundler and every link is relative.

## Requirements

- **Android Studio Ladybug (2024.2+)** or newer
- **JDK 17** (bundled with Android Studio)
- **Android SDK Platform 35**
- **Android SDK Build-Tools 35.0.0+**

## Build (Debug)

In Android Studio:
1. Open the project folder.
2. Let Gradle sync the dependencies (`sshd-core`, `sshd-sftp`, `ftpserver-core`, `bcprov-jdk18on`, `bcpkix-jdk18on`, EdDSA, Hilt, Jetpack Compose).
3. Choose **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

Command line (Linux / macOS):

```bash
./gradlew assembleDebug
```

Windows PowerShell:

```powershell
.\gradlew.bat assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`:

```bash
cp app/build/outputs/apk/debug/app-debug.apk nocturne-<versionName>-debug.apk
adb install -r nocturne-<versionName>-debug.apk
```

## Versioning

Every application change bumps the version **before** building:

- `versionCode` + 1 and the patch component of `versionName` + 1 (e.g. `1.0.7` → `1.0.8`) in `app/build.gradle.kts`;
- helper script: `python scripts/bump_version.py` (prints the new version and the recommended APK name `nocturne-<versionName>-debug.apk`);
- each APK is delivered as `nocturne-<versionName>-debug.apk`, and the previous version's APK is removed from the shared folder.

Current version: **1.0.8** (`versionCode = 9`).

## Signed Release Build

### Step A — Generate a signing keystore

```bash
keytool -genkeypair -v \
  -keystore nocturne-release.jks \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias nocturne
```

### Step B — Build and sign

```bash
./gradlew assembleRelease

$ANDROID_HOME/build-tools/35.0.0/apksigner sign \
  --ks nocturne-release.jks \
  --ks-key-alias nocturne \
  --out nocturne-release.apk \
  app/build/outputs/apk/release/app-release-unsigned.apk

$ANDROID_HOME/build-tools/35.0.0/apksigner verify nocturne-release.apk
```

## Tests

Run the JVM unit test suite:

```bash
./gradlew testDebugUnitTest
```

### Recommended real-device checks (WinSCP, FileZilla, OpenSSH)

1. **SFTP (OpenSSH):**
   ```bash
   sftp -P 2222 android@<PHONE_LOCAL_IP>
   ```
   Verify `ls`, `mkdir test`, `put file.bin`, `get file.bin`, `rename`, `rm`.
2. **SFTP (public key):** paste your `~/.ssh/id_ed25519.pub` key in the **Security** tab and connect without a password.
3. **FTPS (FileZilla):** protocol *FTP*, encryption *Require explicit FTP over TLS* (or *Implicit* if enabled), port `2121`, accept the app-generated self-signed certificate.
4. **Android 14+ background behavior:** send the app to the background, check the persistent notification, run a large transfer (> 500 MB) and test the **Stop server** action from the notification.

## SFTP Technical Notes for Android

Android does not define `user.home`, `user.name` or `javax.management`. Before `org.apache.sshd.server.ServerBuilder` is loaded, `DroidServerApplication.configureAndroidSshEnvironment()`:

- sets `user.home`, `user.name`, `org.apache.sshd.currentUser`, `OsUtils.setAndroid(true)`, `OsUtils.setCurrentUser("android")` and `PathUtils.setUserHomeFolderResolver(...)`;
- replaces Android's stripped-down BouncyCastle provider with full BouncyCastle + EdDSA;
- provides the `javax.management.ReflectionException` / `MBeanException` stubs referenced by MINA SSHD's `ExceptionUtils`;
- pre-warms `ServerBuilder` so the real root cause surfaces on failure.

## Documentation

- [README_COMPILATION.md](README_COMPILATION.md) — build guide
- [CONTRIBUTING.md](CONTRIBUTING.md) — development setup, tests and pull request guidelines
- [SECURITY.md](SECURITY.md) — private vulnerability reporting and scope
- [docs/AUDIT_UI_UX.md](docs/AUDIT_UI_UX.md) — UI/UX audit and redesign notes
- [docs/AUDIT_PERFORMANCE.md](docs/AUDIT_PERFORMANCE.md) — performance audit, optimizations and release build notes (1.0.8)
- [docs/mockups/nocturne-mockup.html](docs/mockups/nocturne-mockup.html) — high-fidelity UI mockup (source of the screenshots), regenerated with `docs/mockups/generate_mockups.py`
- [site/index.html](site/index.html) — static showcase website (English)
- [site/fr.html](site/fr.html) — static showcase website (French)

## Contributing

Contributions are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md) for prerequisites, build and test commands, and pull request guidelines. Report security issues privately as described in [SECURITY.md](SECURITY.md).

## License

Nocturne is free software licensed under the **GNU General Public License v3.0 or later** (`GPL-3.0-or-later`). You can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version. See [`LICENSE`](LICENSE) for the full text. Source files carry `SPDX-License-Identifier: GPL-3.0-or-later` headers.

## Support

If you find Nocturne useful, you can support its development through [GitHub Sponsors](https://github.com/sponsors/Emellane). The funding link is configured in [`.github/FUNDING.yml`](.github/FUNDING.yml); GitHub displays the Sponsor button once GitHub Sponsors is activated on the [@Emellane](https://github.com/Emellane) account and **Settings → General → Features → Sponsorships** is enabled in this repository.
