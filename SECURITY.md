# Security Policy

## Supported versions

| Version | Supported |
| --- | --- |
| 1.0.x (current: 1.0.10) | Yes |
| Older versions | No |

## Reporting a vulnerability

Please do **not** report security vulnerabilities in public issues, discussions or pull requests.

Report them privately through GitHub's private vulnerability reporting:

1. Open the repository's **Security** tab: <https://github.com/Emellane/Nocturne/security>.
2. Click **Report a vulnerability** (direct link: <https://github.com/Emellane/Nocturne/security/advisories/new>).

Include as much of the following as possible:

- affected app version, Android version and device or emulator;
- protocol and configuration involved (SFTP, explicit FTPS or FTP; password or public-key authentication; Wi-Fi/LAN topology);
- reproduction steps or a proof of concept;
- impact and any suggested fix.

This is a volunteer-maintained project: reports are reviewed on a best-effort basis. Please allow time for a fix and release before publicly disclosing the issue, and coordinate disclosure through the advisory.

## Scope

Nocturne runs local SFTP, explicit FTPS and FTP servers on Android 14+ with storage access through the Storage Access Framework (SAF). In scope:

- authentication, public-key parsing or brute-force protection bypasses in app code;
- path traversal or unintended file access outside the selected SAF tree;
- credential, SSH key or TLS certificate handling in app code;
- command or argument injection in repository scripts and the GitHub Pages workflow.

Out of scope:

- issues that only affect unsupported Android versions or old releases;
- attacks that require a rooted or compromised device, a compromised client, or physical access to an unlocked device;
- automated scanner reports without a demonstrated impact;
- documented limitations of plain FTP (unencrypted transport) and self-signed FTPS certificates.
