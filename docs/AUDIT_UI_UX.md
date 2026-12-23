# Nocturne — UI/UX Audit & Visual Redesign

_Scope: Nocturne Android application (Jetpack Compose, Material 3), 4 tabs (Server, Storage, Security, Logs) + app chrome._
_Method: full code review of screens and shared components (no emulator/device available for screenshots)._

## 5 Strengths

1. **Centralized, readable "soft slate" palette**: tokens in `Theme.kt` (anthracite + pastel periwinkle blue, mint, peach, dusty rose accents), main text `#F1F2F5` on `#16171B` (contrast > 15:1), secondary text surfaces AA-compliant.
2. **Storage screen already redesigned**: one entity = one card, hierarchy name → metadata → actions, tinted buttons, dedicated selection bar: this is the reference model for the rest.
3. **Server console immediately understandable**: colored status + pulsing dot, 3-tile telemetry, full-width Start/Stop button, persistent status pill in the top bar.
4. **Security by design made visible**: explicit warning before unencrypted FTP, deletion confirmations in Storage, setup checklist that guides users to Storage/Security.
5. **Healthy technical foundation**: edge-to-edge handled properly (system bar insets), Material 3 + extended icons, no external dependencies, shared components and theme.

## 10 Ranked Issues (Impact / Effort)

| # | Issue | Impact | Effort | Resolution |
|---|----------|--------|--------|------------|
| 1 | **Server — dense Protocols & Automation cards**: heterogeneous settings stacked and separated only by thin dividers, poor scannability | High | Medium | Replaced with dedicated tiles (one per protocol / setting), FTPS selector integrated into its tile |
| 2 | **Server — telemetry unreadable at 360 dp**: icon + "RECEIVING" do not fit in ~70 dp, truncated text | Medium | Low | Icons removed, shorter labels, larger values (`labelLarge` monospace) |
| 3 | **Server — unclear status**: "Started" + subtitle "Listening on IP" redundant with the IP chip | Low | Low | Explicit status titles: Listening / Starting… / Stopping… / Error |
| 4 | **Server — quick access**: QR target ~32 dp, copyable command without a label or clear affordance | Medium | Low | 44 dp QR button, clickable 2-line "Connection command" box + copy icon |
| 5 | **Server — port summary truncated** on one line, 10 dp shape fields, non-animated chevron | Low | Low | 3-line summary (ports + passive range), animated chevron, 12 dp fields, section labels |
| 6 | **Logs — list in a single inset block** with dividers, inconsistent with Storage cards; 12 sp message | Medium | Low | One card per entry, 14 sp message, tinted level badge + timestamp |
| 7 | **Logs — history cleared with a single icon, no confirmation** (irreversible action) | High | Low | Labeled "Clear" button + confirmation dialog (dusty rose) |
| 8 | **Logs — screen title duplicated** with the top bar subtitle | Low | Low | "Activity log" header + filtered / total counter |
| 9 | **Security — ambiguous labels or buttons at risk of overflow** ("Self-signed", "Import .pub", "Unblock IPs"); keys shown as plain lines | Medium | Low | Full-width "Revert to self-signed certificate", 10 dp padding on paired buttons, keys in 14 dp cards |
| 10 | **Touch targets < 44 dp** (IP refresh 32 dp, 38 dp actions) and `ProEmptyState` not centered | Medium | Low | 44–54 dp targets (refresh 44, key 44, buttons 48–54), centered empty state |

## 5 Concrete Recommendations (Prioritized)

1. **Generalize the "one entity = one card" vocabulary**: settings tiles (`ProToggleTile`), list cards, inset boxes — applied to Server, Security, and Logs.
2. **Protect every destructive action** with a labeled button and a confirmation dialog (Logs: done; Storage: already in place).
3. **Maintain an ergonomics floor**: touch targets ≥ 44 dp, content ≥ 12 sp; reserve `labelSmall` (11 sp monospace) for eyebrows, badges, and metadata.
4. **Continue hunting redundancies**: top bar / screen titles, truncated subtitles, intrusive helper text.
5. **Validate on a real 360 dp device** (screenshots of the 4 tabs + TalkBack) — still to be done because no emulator is available.

## Modified Files

- `presentation/components/ProComponents.kt`: added `ProToggleTile` (reusable settings tile) and `proOutlinedButtonColors()`; centered `ProEmptyState`.
- `presentation/screens/DashboardScreen.kt`: listening console, readable telemetry, guided checklist, reworked quick access, protocols and automation in tiles, ports in animated accordion.
- `presentation/screens/SecurityScreen.kt`: authentication methods in tiles, SSH keys in cards, explicit TLS actions, highlighted anti-brute-force rule, 48 dp buttons.
- `presentation/screens/LogsScreen.kt`: compact header, confirmed deletion, logs in readable cards.
- `presentation/MainActivity.kt`: "Online" status pill without the useless "· 0".

_No feature, key, route, or callback signature was modified._
