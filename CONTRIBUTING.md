# Contributing to Nocturne

Thanks for considering a contribution. Nocturne is an Android app (Kotlin, Jetpack Compose) that turns an Android phone into a local SFTP / FTPS / FTP server. It is licensed under the GNU General Public License v3.0 or later (`GPL-3.0-or-later`).

## Reporting bugs and proposing changes

- Open an issue on GitHub: <https://github.com/Emellane/Nocturne/issues>.
- Include the app version (currently `1.0.10`), your Android version and device or emulator, the protocol involved (SFTP, FTPS or FTP) and clear reproduction steps.
- For security vulnerabilities, do **not** open a public issue. Follow [SECURITY.md](SECURITY.md).
- For larger changes or new features, open an issue first so the approach can be agreed before writing code.

## Development setup

Prerequisites (see the [README](README.md#requirements) for details):

- Android Studio Ladybug (2024.2+) or newer
- JDK 17
- Android SDK Platform 35 and Build-Tools 35.0.0+

Build a debug APK:

```bash
./gradlew assembleDebug
```

On Windows PowerShell:

```powershell
.\gradlew.bat assembleDebug
```

Run the JVM unit tests:

```bash
./gradlew testDebugUnitTest
```

The unit tests cover SFTP server integration, brute-force protection, OpenSSH public-key parsing, SAF path normalization and server startup validation (`app/src/test`). `app/src/androidTest` contains instrumented SAF/service checks that need a device or emulator.

Showcase site checks (after editing `site/index.html`):

```bash
python scripts/build_site.py
python scripts/validate_site.py
```

## Pull requests

- Keep each change focused; avoid unrelated refactors, redesigns or dependency upgrades.
- Update `README.md`, `CHANGELOG.md` and `README_COMPILATION.md` when behavior, build steps, scripts or the site workflow changes.
- Edit site copy in `site/index.html`, then regenerate `site/fr.html` with `python scripts/build_site.py` and run `python scripts/validate_site.py`. Do not edit `site/fr.html` by hand.
- Make sure `./gradlew testDebugUnitTest` and the site checks pass locally.
- The Android workflow (`.github/workflows/android.yml`) runs the JVM unit tests, Android lint, builds the debug APK and uploads it as an artifact. Automatic `push`/`pull_request` triggers are commented out while the repository owner's GitHub Actions billing lock is active; start it manually from the Actions tab until billing is resolved.
- Write commit messages in English with an imperative subject line, for example `fix(sftp): reject empty paths`.
- Do not commit `local.properties`, signing keystores, APKs, build outputs, `.env` files or credentials. Keep mockup screenshots regenerated with `python docs/mockups/generate_mockups.py` when the UI changes.

## License

By contributing, you agree that your contributions are licensed under the GNU General Public License v3.0 or later (`GPL-3.0-or-later`), as described in [LICENSE](LICENSE). Source files carry `SPDX-License-Identifier: GPL-3.0-or-later` headers.
