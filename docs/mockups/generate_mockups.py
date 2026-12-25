#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Emellane
# SPDX-License-Identifier: GPL-3.0-or-later
"""Generate the Nocturne 1.0.8 UI mockup, README screenshots and overview banner.

The mockup is a self-contained HTML/CSS reproduction of the Jetpack Compose UI
(real colours, typography, spacing, French copy and sample states). Chromium /
Chrome (or Edge) is used in headless mode to render the PNG files.
"""
from __future__ import annotations

import argparse
import os
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path


SCRIPT_DIR = Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parents[1]
SCREENSHOT_DIR = REPO_ROOT / "docs" / "screenshots"
MOCKUP_OUTPUT = SCRIPT_DIR / "nocturne-mockup.html"
VERSION = "1.0.8"


# ---------------------------------------------------------------------------
# Icons (24x24 stroke icons, close to the Material icons used by the app)
# ---------------------------------------------------------------------------
ICONS = {
    "dashboard": '<rect x="3" y="3" width="7.5" height="7.5" rx="1.6"/><rect x="13.5" y="3" width="7.5" height="7.5" rx="1.6"/><rect x="13.5" y="13.5" width="7.5" height="7.5" rx="1.6"/><rect x="3" y="13.5" width="7.5" height="7.5" rx="1.6"/>',
    "folder": '<path d="M3 7.5A2.5 2.5 0 0 1 5.5 5h4.2l2 2h6.8A2.5 2.5 0 0 1 21 9.5v8A2.5 2.5 0 0 1 18.5 20h-13A2.5 2.5 0 0 1 3 17.5z"/>',
    "folder_open": '<path d="M3 7.5A2.5 2.5 0 0 1 5.5 5h4.2l2 2h6.8A2.5 2.5 0 0 1 21 9.5V11H3z"/><path d="M3 11h18.2a1 1 0 0 1 .97 1.24l-1.7 6.26A2 2 0 0 1 18.54 20H5.5A2.5 2.5 0 0 1 3 17.5z"/>',
    "new_folder": '<path d="M3 7.5A2.5 2.5 0 0 1 5.5 5h4.2l2 2h6.8A2.5 2.5 0 0 1 21 9.5v8A2.5 2.5 0 0 1 18.5 20h-13A2.5 2.5 0 0 1 3 17.5z"/><path d="M12 11v6M9 14h6"/>',
    "shield": '<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="m9 11.6 2 2 4-4.1"/>',
    "terminal": '<path d="m4 17 6-6-6-6"/><path d="M12 19h8"/>',
    "server": '<rect x="3" y="4" width="18" height="7" rx="2"/><rect x="3" y="13" width="18" height="7" rx="2"/><circle cx="7.2" cy="7.5" r=".9" fill="currentColor" stroke="none"/><circle cx="7.2" cy="16.5" r=".9" fill="currentColor" stroke="none"/>',
    "refresh": '<path d="M21 12a9 9 0 1 1-2.64-6.36L21 8"/><path d="M21 3v5h-5"/>',
    "stop": '<rect x="5.5" y="5.5" width="13" height="13" rx="2.6" fill="currentColor" stroke="none"/>',
    "play": '<path d="M7 4.5v15l13-7.5z" fill="currentColor" stroke="none"/>',
    "warning": '<path d="M10.3 3.6 1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.6a2 2 0 0 0-3.4 0z"/><path d="M12 9v4"/><circle cx="12" cy="17" r=".95" fill="currentColor" stroke="none"/>',
    "copy": '<rect x="9" y="9" width="12" height="12" rx="2"/><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/>',
    "check": '<path d="m20 6-11 11-5-5"/>',
    "check_circle": '<circle cx="12" cy="12" r="9"/><path d="m8.4 12.2 2.5 2.5 4.7-5"/>',
    "bolt": '<path d="M13 2 4.5 13.5H11l-1 8.5 9.5-12H13z"/>',
    "tune": '<path d="M21 6h-8"/><path d="M11 6H3"/><circle cx="13" cy="6" r="2"/><path d="M21 12h-4"/><path d="M13 12H3"/><circle cx="17" cy="12" r="2"/><path d="M21 18h-12"/><path d="M5 18H3"/><circle cx="7" cy="18" r="2"/>',
    "chevron_down": '<path d="m6 9 6 6 6-6"/>',
    "chevron_right": '<path d="m9 18 6-6-6-6"/>',
    "arrow_left": '<path d="M19 12H5"/><path d="m12 19-7-7 7-7"/>',
    "search": '<circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/>',
    "sort": '<path d="M4 6h16"/><path d="M4 12h11"/><path d="M4 18h6"/>',
    "upload": '<path d="M12 16V4"/><path d="m7 9 5-5 5 5"/><path d="M4 16v3a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-3"/>',
    "file": '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6"/>',
    "image": '<rect x="3" y="4" width="18" height="16" rx="2.5"/><circle cx="8.5" cy="9.5" r="1.6"/><path d="m21 15-4.5-4.5L5.5 20"/>',
    "movie": '<rect x="3" y="4" width="18" height="16" rx="2.5"/><path d="M7 4v16M17 4v16M3 9h4M3 15h4M17 9h4M17 15h4"/>',
    "audio": '<path d="M9 18V5l12-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="18" cy="16" r="3"/>',
    "pdf": '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6"/><path d="M8 13h8M8 17h5"/>',
    "archive": '<rect x="3" y="4" width="18" height="4" rx="1"/><path d="M5 8v11a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V8"/><path d="M10 12h4"/>',
    "code": '<path d="m16 18 6-6-6-6"/><path d="m8 6-6 6 6 6"/>',
    "lock": '<rect x="4" y="10" width="16" height="11" rx="2.5"/><path d="M8 10V7a4 4 0 0 1 8 0v3"/><circle cx="12" cy="15.5" r="1.2" fill="currentColor" stroke="none"/>',
    "key": '<circle cx="7.5" cy="15.5" r="3.5"/><path d="m10.2 12.8 9.3-9.3 2.5 2.5-1.8 1.8 2 2-2.7 2.7-2-2-2.4 2.4"/>',
    "eye": '<path d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/>',
    "eye_off": '<path d="M10.6 5.2A10.4 10.4 0 0 1 12 5c6.4 0 10 7 10 7a17.6 17.6 0 0 1-3.2 4.1"/><path d="M6.6 6.6C3.6 8.5 2 12 2 12s3.6 7 10 7a10 10 0 0 0 4.2-.9"/><path d="M9.9 9.9a3 3 0 0 0 4.2 4.2"/><path d="m3 3 18 18"/>',
    "sparkles": '<path d="m12 3 1.8 4.7L18.5 9.5l-4.7 1.8L12 16l-1.8-4.7L5.5 9.5l4.7-1.8z"/><path d="m19 15 .8 2.2L22 18l-2.2.8L19 21l-.8-2.2L16 18l2.2-.8z"/>',
    "trash": '<path d="M3 6h18"/><path d="M8 6V4a1 1 0 0 1 1-1h6a1 1 0 0 1 1 1v2"/><path d="m19 6-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6"/><path d="M10 11v6M14 11v6"/>',
    "share": '<circle cx="18" cy="5" r="3"/><circle cx="6" cy="12" r="3"/><circle cx="18" cy="19" r="3"/><path d="m8.6 13.5 6.8 4M15.4 6.5l-6.8 4"/>',
    "open_new": '<path d="M15 3h6v6"/><path d="M10 14 21 3"/><path d="M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"/>',
    "arrow_down": '<path d="M12 5v14"/><path d="m19 12-7 7-7-7"/>',
    "arrow_up": '<path d="M12 19V5"/><path d="m5 12 7-7 7 7"/>',
    "more": '<circle cx="12" cy="5" r="1.7" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.7" fill="currentColor" stroke="none"/><circle cx="12" cy="19" r="1.7" fill="currentColor" stroke="none"/>',
    "close": '<path d="M18 6 6 18M6 6l12 12"/>',
    "qr": '<rect x="2.2" y="2.2" width="7" height="7" rx="1.2"/><rect x="4.6" y="4.6" width="2.2" height="2.2" rx=".4" fill="currentColor" stroke="none"/><rect x="14.8" y="2.2" width="7" height="7" rx="1.2"/><rect x="17.2" y="4.6" width="2.2" height="2.2" rx=".4" fill="currentColor" stroke="none"/><rect x="2.2" y="14.8" width="7" height="7" rx="1.2"/><rect x="4.6" y="17.2" width="2.2" height="2.2" rx=".4" fill="currentColor" stroke="none"/><rect x="11.2" y="4" width="1.9" height="1.9" fill="currentColor" stroke="none"/><rect x="11.2" y="8.2" width="1.9" height="1.9" fill="currentColor" stroke="none"/><rect x="13.8" y="10.8" width="1.9" height="1.9" fill="currentColor" stroke="none"/><rect x="17" y="11.2" width="1.9" height="1.9" fill="currentColor" stroke="none"/><rect x="20" y="9.4" width="1.9" height="1.9" fill="currentColor" stroke="none"/><rect x="11.5" y="14.2" width="1.9" height="1.9" fill="currentColor" stroke="none"/><rect x="14.4" y="14.4" width="1.9" height="1.9" fill="currentColor" stroke="none"/><rect x="17.4" y="14.2" width="1.9" height="1.9" fill="currentColor" stroke="none"/><rect x="20.2" y="15.2" width="1.9" height="1.9" fill="currentColor" stroke="none"/><rect x="11.2" y="17.8" width="1.9" height="1.9" fill="currentColor" stroke="none"/><rect x="15.2" y="18.2" width="1.9" height="1.9" fill="currentColor" stroke="none"/><rect x="18.4" y="18.4" width="1.9" height="1.9" fill="currentColor" stroke="none"/>',
}

STATUS_WIFI = (
    '<svg width="15" height="15" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">'
    '<path d="M1 9l2 2c4.97-4.97 13.03-4.97 18 0l2-2C16.93 2.93 7.08 2.93 1 9zm8 8l3 3 3-3c-1.65-1.66-4.34-1.66-6 0zm-4-4l2 2c2.76-2.76 7.24-2.76 10 0l2-2C15.14 9.14 8.87 9.14 5 13z"/>'
    "</svg>"
)
STATUS_SIGNAL = (
    '<svg width="16" height="13" viewBox="0 0 18 14" fill="currentColor" aria-hidden="true">'
    '<rect x="0" y="9" width="3" height="5" rx="1"/><rect x="5" y="6.5" width="3" height="7.5" rx="1"/>'
    '<rect x="10" y="4" width="3" height="10" rx="1"/><rect x="15" y="1.5" width="3" height="12.5" rx="1"/>'
    "</svg>"
)
STATUS_BATTERY = (
    '<svg width="24" height="14" viewBox="0 0 24 14" aria-hidden="true">'
    '<rect x="1" y="1.5" width="19" height="11" rx="3" fill="none" stroke="currentColor" stroke-width="1.5"/>'
    '<rect x="3.2" y="3.7" width="13" height="6.6" rx="1.5" fill="currentColor"/>'
    '<rect x="21.2" y="4.6" width="2" height="4.8" rx="1" fill="currentColor"/>'
    "</svg>"
)


def ic(name: str, size: int = 18, cls: str = "") -> str:
    return (
        f'<svg class="ic {cls}" width="{size}" height="{size}" viewBox="0 0 24 24" '
        'fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" '
        f'stroke-linejoin="round" aria-hidden="true">{ICONS[name]}</svg>'
    )


# ---------------------------------------------------------------------------
# PixelLogo (136 cubes on a 20x20 grid, same geometry and colours as Compose)
# ---------------------------------------------------------------------------
def _build_pixel_logo_svg() -> str:
    up: list[tuple[int, int]] = []
    for dr in range(4):
        for dc in range(8):
            if 3 - dr <= dc <= 4 + dr:
                up.append((1 + dc, 1 + dr))
    for r in range(5, 17):
        for dc in range(2, 6):
            up.append((1 + dc, r))

    down: list[tuple[int, int]] = []
    for r in range(3, 15):
        for dc in range(2, 6):
            down.append((11 + dc, r))
    for dr in range(4):
        for dc in range(8):
            if dr <= dc <= 7 - dr:
                down.append((11 + dc, 15 + dr))

    cell = 28.0 / 20.0
    cube = cell * (2.2 / 2.8)
    face = cube * 0.84
    glint = cube * 0.26
    rects: list[str] = []

    def draw(cells, shadow, main, bright, deep, highlight):
        for col, row in cells:
            x, y = col * cell, row * cell
            rects.append(f'<rect x="{x:.2f}" y="{y:.2f}" width="{cube:.3f}" height="{cube:.3f}" fill="{shadow}"/>')
        for col, row in cells:
            x, y = col * cell, row * cell
            variant = (col * 7 + row * 13) % 5
            body = bright if variant == 0 else deep if variant == 1 else main
            rects.append(f'<rect x="{x:.2f}" y="{y:.2f}" width="{face:.3f}" height="{face:.3f}" fill="{body}"/>')
        for col, row in cells:
            x, y = col * cell, row * cell
            rects.append(
                f'<rect x="{x:.2f}" y="{y:.2f}" width="{glint:.3f}" height="{glint:.3f}" '
                f'fill="{highlight}" opacity="0.88"/>'
            )

    draw(up, "#5F8A7B", "#B7E0CC", "#D6F0E3", "#8FBFAC", "#F0FBF5")
    draw(down, "#5A7391", "#B4CDEB", "#D3E3F7", "#8AA9CC", "#EEF5FE")
    return (
        '<svg viewBox="0 0 28 28" aria-hidden="true" style="display:block">'
        + "".join(rects)
        + "</svg>"
    )


PIXEL_LOGO_SVG = _build_pixel_logo_svg()


def pixel_logo(size: int) -> str:
    radius = round(size * 0.25)
    return (
        f'<div class="pixel-logo" style="width:{size}px;height:{size}px;border-radius:{radius}px">'
        f"{PIXEL_LOGO_SVG}</div>"
    )


# ---------------------------------------------------------------------------
# Shared CSS
# ---------------------------------------------------------------------------
BASE_CSS = """
:root{
  --canvas:#16171B; --surface:#1E2026; --recessed:#111216; --elevated:#272A32;
  --border:#3A3F4A; --border-subtle:#2B2F38;
  --sky:#AFC8F2; --sky-soft:#2A3242; --mint:#B3DECB; --mint-soft:#243631;
  --amber:#E9C9A6; --amber-soft:#3A3025; --rose:#EBAEB4; --rose-soft:#3C2A2D;
  --text:#F1F2F5; --text2:#B6BBC6; --muted:#8A909C;
  --canvas-rgb:22,23,27; --surface-rgb:30,32,38; --recessed-rgb:17,18,22; --elevated-rgb:39,42,50;
  --border-rgb:58,63,74; --border-subtle-rgb:43,47,56;
  --sky-rgb:175,200,242; --sky-soft-rgb:42,50,66; --mint-rgb:179,222,203; --mint-soft-rgb:36,54,49;
  --amber-rgb:233,201,166; --amber-soft-rgb:58,48,37; --rose-rgb:235,174,180; --rose-soft-rgb:60,42,45;
  --text-rgb:241,242,245; --text2-rgb:182,187,198; --muted-rgb:138,144,156;
  --sans:"Roboto","Segoe UI Variable Text","Segoe UI",system-ui,-apple-system,sans-serif;
  --mono:"Roboto Mono","Cascadia Mono","Segoe UI Mono",Consolas,monospace;
}
*{box-sizing:border-box}
html,body{margin:0;padding:0}
body{font-family:var(--sans);color:var(--text);background:var(--canvas);-webkit-font-smoothing:antialiased}
.ic{display:block;flex:none}
.mono{font-family:var(--mono)}
.semi{font-weight:600}
.bold{font-weight:700}
.c-text{color:var(--text)} .c-text2{color:var(--text2)} .c-muted{color:var(--muted)}
.c-sky{color:var(--sky)} .c-mint{color:var(--mint)} .c-amber{color:var(--amber)} .c-rose{color:var(--rose)}
.h-med{font-size:24px;line-height:30px;font-weight:700;letter-spacing:-.4px}
.t-large{font-size:18px;line-height:24px;font-weight:600;letter-spacing:-.1px}
.t-med{font-size:16px;line-height:22px;font-weight:600}
.t-small{font-size:14px;line-height:20px;font-weight:600}
.b-large{font-size:15px;line-height:22px;font-weight:400}
.b-med{font-size:14px;line-height:20px;font-weight:400}
.b-small{font-size:12px;line-height:17px;font-weight:400}
.l-large{font-size:13px;line-height:18px;font-weight:600}
.l-med{font-size:12px;line-height:16px;font-weight:500;letter-spacing:.1px}
.l-small{font-size:11px;line-height:14px;font-weight:500;letter-spacing:.3px}
.t{display:block;min-width:0}
.ellipsis{white-space:nowrap;overflow:hidden;text-overflow:ellipsis;min-width:0}
.row{display:flex;min-width:0}
.col{display:flex;flex-direction:column;min-width:0}
.grow{flex:1 1 0%;min-width:0}
.between{justify-content:space-between}
.center{align-items:center}

/* Device screen */
.phone{position:relative;width:360px;height:800px;background:var(--canvas);overflow:hidden;color:var(--text);font-family:var(--sans)}
.statusbar{position:absolute;left:0;right:0;top:0;height:26px;display:flex;align-items:center;justify-content:space-between;padding:0 18px 0 20px;z-index:30;font-size:13px;line-height:16px;font-weight:600;letter-spacing:.2px;color:var(--text)}
.statusbar .sicons{display:flex;align-items:center;gap:5px;opacity:.94}
.topbar{position:absolute;left:0;right:0;top:26px;height:64px;background:var(--canvas);display:flex;align-items:center;justify-content:space-between;padding:0 16px;z-index:20}
.brand{display:flex;align-items:center;gap:12px;min-width:0}
.brand .col{gap:1px}
.brand-title{font-size:19px;line-height:24px;font-weight:700;letter-spacing:-.2px}
.statuspill{display:flex;align-items:center;gap:6px;padding:6px 10px;border-radius:12px;font-family:var(--mono);font-size:11px;line-height:14px;font-weight:600;letter-spacing:.2px;color:var(--mint);background:rgba(var(--mint-rgb),.10);box-shadow:inset 0 0 0 1px rgba(var(--mint-rgb),.30);white-space:nowrap;flex:none}
.statuspill .sdot{width:7px;height:7px;border-radius:50%;background:currentColor;flex:none}
.content{position:absolute;left:0;right:0;top:90px;bottom:106px;overflow:hidden;z-index:5}
.scroll{display:flex;flex-direction:column;gap:12px;padding:12px 16px 0;width:100%}
.bottombar{position:absolute;left:0;right:0;bottom:0;height:106px;background:var(--canvas);z-index:20}
.dock{position:absolute;left:16px;right:16px;bottom:34px;height:66px;border-radius:24px;background:var(--surface);box-shadow:inset 0 0 0 1px var(--border);padding:6px;display:flex;gap:4px}
.tab{flex:1 1 0%;min-width:0;border-radius:18px;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:3px;padding:8px 0;color:var(--muted)}
.tab.on{background:var(--sky-soft);color:var(--sky)}
.tab .lbl{font-family:var(--mono);font-size:11px;line-height:14px;letter-spacing:.3px;font-weight:500;white-space:nowrap}
.tab.on .lbl{font-weight:600}
.gesture{position:absolute;left:50%;bottom:9px;width:108px;height:4px;margin-left:-54px;border-radius:2px;background:rgba(var(--text-rgb),.72);z-index:30}
.pixel-logo{position:relative;flex:none;background:var(--canvas);box-shadow:inset 0 0 0 1px var(--border);display:flex;align-items:center;justify-content:center;overflow:hidden}
.pixel-logo svg{display:block;width:calc(100% - 8px);height:calc(100% - 8px)}

/* Cards & shared components */
.card{display:flex;flex-direction:column;gap:14px;padding:18px;background:var(--surface);border-radius:20px;box-shadow:inset 0 0 0 1px var(--border)}
.seg{display:flex;gap:4px;padding:4px;background:var(--recessed);border-radius:14px;box-shadow:inset 0 0 0 1px var(--border-subtle)}
.seg span{flex:1 1 0%;min-width:0;display:flex;align-items:center;justify-content:center;padding:10px 6px;border-radius:10px;font-size:12px;line-height:17px;font-weight:500;color:var(--text2);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.seg span.on{background:var(--elevated);box-shadow:inset 0 0 0 1px rgba(var(--sky-rgb),.35);color:var(--sky);font-weight:600}
.seg.disabled span.on{color:var(--muted)}
.ibox{display:flex;align-items:center;justify-content:center;flex:none}
.sec-head{display:flex;align-items:center;gap:12px;min-width:0}
.gap2{gap:2px}
.gap4{gap:4px}
.gap6{gap:6px}
.gap8{gap:8px}
.gap10{gap:10px}
.gap12{gap:12px}
.gap14{gap:14px}
.gap16{gap:16px}
.pad-l12{padding-left:12px}

/* Dashboard */
.hero{padding:20px;border-radius:24px;background:linear-gradient(180deg,rgba(var(--mint-rgb),.10) 0%,rgba(var(--mint-rgb),0) 68%),var(--surface);display:flex;flex-direction:column;gap:16px}
.pulse-dot{position:relative;width:16px;height:16px;flex:none;display:block}
.pulse-dot:before{content:"";position:absolute;left:1px;top:1px;width:14px;height:14px;border-radius:50%;background:rgba(var(--mint-rgb),.30)}
.pulse-dot:after{content:"";position:absolute;left:4.5px;top:4.5px;width:7px;height:7px;border-radius:50%;background:var(--mint)}
.ipbox{display:flex;align-items:center;background:var(--recessed);border-radius:14px;box-shadow:inset 0 0 0 1px var(--border);padding:4px 2px 4px 12px;flex:none}
.ipbtn{width:44px;height:44px;display:flex;align-items:center;justify-content:center;color:var(--text2);flex:none}
.tile{flex:1 1 0%;min-width:0;padding:10px;border-radius:14px;background:var(--recessed);box-shadow:inset 0 0 0 1px var(--border-subtle);display:flex;flex-direction:column;gap:4px}
.tile .val{font-family:var(--mono);font-size:13px;line-height:18px;font-weight:600;white-space:nowrap}
.btn{display:flex;align-items:center;justify-content:center;gap:8px;background:var(--sky);color:var(--canvas);border-radius:12px;height:48px;font-size:13px;line-height:18px;font-weight:600;white-space:nowrap}
.btn.rose{height:54px;border-radius:16px;background:var(--rose);color:var(--canvas);font-size:14px;line-height:20px;font-weight:700}
.btn.disabled{background:rgba(var(--text-rgb),.12);color:rgba(var(--text-rgb),.38)}
.qrbtn{height:44px;padding:0 12px;border-radius:12px;background:var(--sky-soft);box-shadow:inset 0 0 0 1px rgba(var(--sky-rgb),.32);display:flex;align-items:center;gap:6px;color:var(--sky);flex:none}
.cmdbox{display:flex;flex-direction:column;gap:4px;padding:12px 14px;border-radius:14px;background:var(--recessed);box-shadow:inset 0 0 0 1px var(--border)}
.ptile{padding:12px 8px 12px 12px;border-radius:16px;background:var(--recessed);min-width:0}
.ptile-row{display:flex;align-items:center;min-width:0}
.portpill{margin-left:8px;padding:2px 6px;border-radius:6px;background:rgba(var(--elevated-rgb),.7);font-family:var(--mono);font-size:11px;line-height:14px;font-weight:500;letter-spacing:.3px;white-space:nowrap;flex:none}
.dot6{width:6px;height:6px;border-radius:50%;flex:none}
.ptile-extra{margin:10px 4px 0 0;padding-top:11px;box-shadow:inset 0 1px 0 var(--border-subtle);display:flex;flex-direction:column;gap:8px;min-width:0}
.ptile-extra .t{width:100%}
.ttile{display:flex;align-items:center;gap:8px;padding:12px 8px 12px 14px;border-radius:16px;background:var(--recessed);min-width:0}
.idlebox{display:flex;flex-direction:column;gap:10px;padding:12px;border-radius:16px;background:var(--recessed);box-shadow:inset 0 0 0 1px var(--border-subtle)}
.tipbox{display:flex;align-items:flex-start;gap:8px;padding:10px 12px;border-radius:12px;background:rgba(var(--amber-rgb),.07);color:var(--amber)}
.tipbox .t{flex:1 1 0%;min-width:0}
.tipbox .ic{margin-top:1px}
.chevbox{width:36px;height:36px;border-radius:12px;background:var(--recessed);display:flex;align-items:center;justify-content:center;color:var(--text2);flex:none}

/* Switch */
.switch{width:52px;height:32px;border-radius:16px;position:relative;flex:none;background:var(--elevated);box-shadow:inset 0 0 0 2px var(--border)}
.switch .thumb{position:absolute;top:4px;left:4px;width:24px;height:24px;border-radius:50%;background:var(--text2)}
.switch.on{background:rgba(var(--accent-rgb),1);box-shadow:inset 0 0 0 2px rgba(var(--accent-rgb),1)}
.switch.on .thumb{top:2px;left:22px;width:28px;height:28px;background:var(--canvas)}
.switch.on.disabled{background:rgba(var(--accent-rgb),.35);box-shadow:inset 0 0 0 2px rgba(var(--accent-rgb),.35)}
.switch.on.disabled .thumb{background:rgba(var(--canvas-rgb),.70)}
.switch.off.disabled{background:rgba(var(--elevated-rgb),.5);box-shadow:inset 0 0 0 2px rgba(var(--border-rgb),.45)}
.switch.off.disabled .thumb{background:var(--muted)}

/* Storage & transfers */
.pill{display:inline-flex;align-items:center;padding:5px 10px;border-radius:20px;font-family:var(--mono);font-size:11px;line-height:14px;font-weight:500;letter-spacing:.3px;white-space:nowrap;background:rgba(var(--mint-rgb),.14);box-shadow:inset 0 0 0 1px rgba(var(--mint-rgb),.35);color:var(--mint);flex:none}
.toolbtn{width:40px;height:40px;border-radius:12px;background:var(--recessed);display:flex;align-items:center;justify-content:center;color:var(--text2);flex:none}
.quickbtn{flex:1 1 0%;min-width:0;height:44px;border-radius:12px;display:flex;align-items:center;justify-content:center;gap:7px;padding:0 6px;white-space:nowrap}
.quickbtn.sky{background:var(--sky-soft);box-shadow:inset 0 0 0 1px rgba(var(--sky-rgb),.30)}
.quickbtn.mint{background:var(--mint-soft);box-shadow:inset 0 0 0 1px rgba(var(--mint-rgb),.30)}
.quickbtn.sky .ic{color:var(--sky)}
.quickbtn.mint .ic{color:var(--mint)}
.field{display:flex;align-items:center;gap:12px;height:56px;padding:0 16px;border-radius:14px;background:var(--recessed);box-shadow:inset 0 0 0 1px var(--border);position:relative;min-width:0}
.field.r12{border-radius:12px}
.field .fic{color:var(--text2);display:flex;flex:none}
.field .fph{flex:1 1 0%;min-width:0;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;font-size:14px;line-height:20px;color:var(--muted)}
.field .flabel{position:absolute;top:-8px;left:12px;padding:0 4px;font-size:12px;line-height:16px;color:var(--text2);background:var(--surface);white-space:nowrap;max-width:calc(100% - 24px);overflow:hidden;text-overflow:ellipsis}
.field .fvalue{flex:1 1 0%;min-width:0;font-size:16px;line-height:24px;color:var(--text);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.field .fvalue.dots{font-family:var(--sans);letter-spacing:2px;font-size:17px;line-height:24px}
.field .fend{display:flex;align-items:center;flex:none;color:var(--text2)}
.field .ficbtn{width:34px;height:40px;display:flex;align-items:center;justify-content:center}
.file-row{display:flex;align-items:center;padding:9px 10px;border-radius:14px;background:var(--surface);box-shadow:inset 0 0 0 1px var(--border-subtle)}
.fbox{width:40px;height:40px;border-radius:12px;display:flex;align-items:center;justify-content:center;flex:none}
.morebtn{width:38px;height:38px;display:flex;align-items:center;justify-content:center;color:var(--text2);flex:none}
.chev{display:flex;color:var(--muted);margin-left:2px;flex:none}
.tcard{display:flex;flex-direction:column;gap:10px;padding:12px;border-radius:16px;background:var(--surface);box-shadow:inset 0 0 0 1px var(--border-subtle)}
.tbtn{flex:1 1 0%;min-width:0;height:40px;border-radius:11px;background:var(--recessed);box-shadow:inset 0 0 0 1px var(--border);display:flex;align-items:center;justify-content:center;gap:6px;padding:0 8px;white-space:nowrap}
.tdel{width:44px;height:40px;border-radius:11px;background:rgba(60,42,45,.55);box-shadow:inset 0 0 0 1px rgba(var(--rose-rgb),.35);display:flex;align-items:center;justify-content:center;color:var(--rose);flex:none}
.textbtn{display:flex;align-items:center;gap:4px;height:40px;padding:0 4px;white-space:nowrap;color:var(--text2)}

/* Security */
.banner{display:flex;align-items:center;gap:8px;padding:10px 12px;border-radius:12px;background:var(--mint-soft);box-shadow:inset 0 0 0 1px rgba(var(--mint-rgb),.35);color:var(--mint)}
.banner .t{flex:1 1 0%;min-width:0;color:var(--text)}
.outbtn{height:48px;border-radius:12px;background:var(--recessed);box-shadow:inset 0 0 0 1px var(--border);display:flex;align-items:center;justify-content:center;gap:6px;white-space:nowrap;padding:0 10px}
.outbtn.sm{height:44px;flex:none}

/* Logs */
.logcard{display:flex;flex-direction:column;gap:6px;padding:10px 12px;border-radius:14px;background:var(--surface);box-shadow:inset 0 0 0 1px var(--border-subtle)}
.logmeta{display:flex;align-items:center;gap:8px;min-width:0}
.metapill{display:inline-flex;align-items:center;gap:5px;padding:3px 7px;border-radius:6px;min-width:0;flex:0 1 auto}
.metapill .mtxt{font-family:var(--mono);font-size:11px;line-height:14px;font-weight:600;letter-spacing:.2px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.logtime{font-family:var(--mono);font-size:11px;line-height:14px;font-weight:500;letter-spacing:.3px;color:var(--muted);white-space:nowrap;flex:none;margin-left:auto}
.logmsg{font-size:14px;line-height:20px;color:var(--text);overflow-wrap:anywhere}
.logs-list{display:flex;flex-direction:column;gap:8px}
"""

SINGLE_CSS = """
html,body{width:360px;height:800px;overflow:hidden;background:var(--canvas)}
"""


# ---------------------------------------------------------------------------
# Reusable HTML components
# ---------------------------------------------------------------------------
def ibox(
    name: str,
    color: str,
    size: int = 36,
    isz: int = 18,
    bg: float = 0.11,
    bd: float | None = 0.22,
) -> str:
    radius = 13 if size >= 40 else 12
    style = (
        f"width:{size}px;height:{size}px;border-radius:{radius}px;color:var(--{color});"
        f"background:rgba(var(--{color}-rgb),{bg});"
    )
    if bd is not None:
        style += f"box-shadow:inset 0 0 0 1px rgba(var(--{color}-rgb),{bd});"
    return f'<div class="ibox" style="{style}">{ic(name, isz)}</div>'


def neutral_ibox(name: str, size: int = 36, isz: int = 18) -> str:
    radius = 12
    return (
        f'<div class="ibox" style="width:{size}px;height:{size}px;border-radius:{radius}px;'
        "color:var(--text2);background:var(--recessed);"
        f'box-shadow:inset 0 0 0 1px var(--border-subtle)">{ic(name, isz)}</div>'
    )


def switch(checked: bool, accent: str, enabled: bool = True) -> str:
    cls = "switch on" if checked else "switch off"
    if not enabled:
        cls += " disabled"
    return (
        f'<div class="{cls}" style="--accent:var(--{accent});--accent-rgb:var(--{accent}-rgb)">'
        '<span class="thumb"></span></div>'
    )


def segmented(options: list[str], selected: int, disabled: bool = False) -> str:
    spans = []
    for i, option in enumerate(options):
        cls = ' class="on"' if i == selected else ""
        spans.append(f"<span{cls}>{option}</span>")
    cls = "seg disabled" if disabled else "seg"
    return f'<div class="{cls}">{"".join(spans)}</div>'


def section_header(icon_name: str, color: str, title: str, subtitle: str) -> str:
    return (
        '<div class="sec-head">'
        + ibox(icon_name, color, 36, 18)
        + '<div class="col grow" style="gap:0">'
        + f'<div class="t t-med c-text ellipsis">{title}</div>'
        + f'<div class="t b-small c-text2 ellipsis">{subtitle}</div>'
        + "</div></div>"
    )


def protocol_tile(
    name: str,
    tag: str,
    port: str,
    accent: str,
    active: bool,
    checked: bool,
    enabled: bool = False,
    warning: bool = False,
    extra: str = "",
) -> str:
    icon_name = "warning" if warning else "shield"
    if checked:
        icon_style = (
            f"width:42px;height:42px;border-radius:13px;color:var(--{accent});"
            f"background:rgba(var(--{accent}-rgb),.14);box-shadow:inset 0 0 0 1px rgba(var(--{accent}-rgb),.30);"
        )
    else:
        icon_style = (
            "width:42px;height:42px;border-radius:13px;color:var(--muted);"
            "background:rgba(var(--elevated-rgb),.55);box-shadow:inset 0 0 0 1px var(--border-subtle);"
        )
    if active:
        border = f"rgba(var(--{accent}-rgb),.55)"
    elif checked:
        border = f"rgba(var(--{accent}-rgb),.28)"
    else:
        border = "var(--border-subtle)"
    port_color = "var(--mint)" if active else "var(--muted)"
    if active:
        tag_style = "color:var(--mint)"
    elif warning:
        tag_style = "color:var(--amber)"
    else:
        tag_style = "color:var(--text2)"
    dot = '<span class="dot6" style="background:var(--mint)"></span>' if active else ""
    tag_text = f"En écoute · {tag}" if active else tag
    name_color = "var(--text)" if checked else "var(--text2)"
    extra_html = ""
    if extra:
        extra_html = f'<div class="ptile-extra">{extra}</div>'
    return (
        f'<div class="ptile" style="box-shadow:inset 0 0 0 1px {border}">'
        '<div class="ptile-row">'
        f'<div class="ibox" style="{icon_style}">{ic(icon_name, 20)}</div>'
        '<div class="col grow" style="gap:3px;padding-left:10px">'
        '<div class="row center" style="gap:0;min-width:0">'
        f'<span class="t t-small" style="color:{name_color}">{name}</span>'
        f'<span class="portpill" style="color:{port_color}">{port}</span>'
        "</div>"
        '<div class="row center" style="gap:6px;min-width:0">'
        f'{dot}<span class="t b-small ellipsis" style="{tag_style}">{tag_text}</span>'
        "</div></div>"
        f"{switch(checked, accent, enabled)}"
        "</div>"
        f"{extra_html}</div>"
    )


def toggle_tile(
    title: str, subtitle: str, checked: bool, accent: str, enabled: bool = True
) -> str:
    border = f"rgba(var(--{accent}-rgb),.30)" if checked else "var(--border-subtle)"
    sub_color = f"rgba(var(--{accent}-rgb),.85)" if checked else "var(--text2)"
    title_color = "var(--text)" if enabled else "var(--text2)"
    return (
        f'<div class="ttile" style="box-shadow:inset 0 0 0 1px {border}">'
        '<div class="col grow" style="gap:2px">'
        f'<div class="t b-med" style="font-weight:500;color:{title_color}">{title}</div>'
        f'<div class="t b-small" style="color:{sub_color}">{subtitle}</div>'
        "</div>"
        f"{switch(checked, accent, enabled)}"
        "</div>"
    )


def telemetry_tile(label: str, value: str, color: str) -> str:
    return (
        '<div class="tile">'
        f'<span class="t l-small mono c-muted ellipsis">{label.upper()}</span>'
        f'<span class="t val c-{color}">{value}</span>'
        "</div>"
    )


# ---------------------------------------------------------------------------
# App shell
# ---------------------------------------------------------------------------
TABS = [
    ("Serveur", "dashboard"),
    ("Stockage", "folder"),
    ("Sécurité", "shield"),
    ("Journaux", "terminal"),
]


def status_bar() -> str:
    return (
        '<div class="statusbar"><span>14:32</span>'
        f'<span class="sicons">{STATUS_WIFI}{STATUS_SIGNAL}{STATUS_BATTERY}</span></div>'
    )


def topbar(page_title: str) -> str:
    return (
        '<div class="topbar">'
        '<div class="brand">'
        f"{pixel_logo(36)}"
        '<div class="col">'
        '<span class="brand-title">Nocturne</span>'
        f'<span class="t l-small mono c-muted">{page_title}</span>'
        "</div></div>"
        '<div class="statuspill"><span class="sdot"></span><span>En ligne · 2</span></div>'
        "</div>"
    )


def bottom_bar(active: int) -> str:
    tabs = []
    for i, (label, icon_name) in enumerate(TABS):
        cls = "tab on" if i == active else "tab"
        tabs.append(
            f'<div class="{cls}">{ic(icon_name, 21)}<span class="lbl">{label}</span></div>'
        )
    return (
        '<div class="bottombar"><div class="dock">'
        + "".join(tabs)
        + '</div></div><div class="gesture"></div>'
    )


def phone_screen(
    inner_html: str,
    active_tab: int,
    page_title: str,
    scroll: int = 0,
    phone_id: str = "",
) -> str:
    id_attr = f' id="{phone_id}"' if phone_id else ""
    return (
        f'<div class="phone"{id_attr}>'
        f"{status_bar()}{topbar(page_title)}"
        f'<div class="content"><div class="scroll" style="transform:translateY(-{scroll}px)">'
        f"{inner_html}</div></div>"
        f"{bottom_bar(active_tab)}</div>"
    )


# ---------------------------------------------------------------------------
# Screen 01 / 02 — Dashboard (running server)
# ---------------------------------------------------------------------------
def dashboard_inner() -> str:
    hero = f"""
<div class="hero" style="box-shadow:inset 0 0 0 1px rgba(var(--mint-rgb),.55)">
  <div class="row" style="justify-content:space-between;align-items:flex-start;gap:8px">
    <div class="col grow" style="gap:2px;padding-right:8px">
      <div class="row center" style="gap:8px">
        <span class="pulse-dot"></span>
        <span class="t l-small mono c-muted">CONSOLE SERVEUR</span>
      </div>
      <div class="t h-med c-mint">En écoute</div>
      <div class="t b-small c-text2">Visible sur 192.168.1.50</div>
    </div>
    <div class="ipbox">
      <div class="col" style="align-items:flex-end;gap:0">
        <span class="t l-small mono c-muted">IP LOCALE</span>
        <span class="t l-med mono semi c-sky">192.168.1.50</span>
      </div>
      <div class="ipbtn">{ic('refresh', 18)}</div>
    </div>
  </div>
  <div class="col" style="gap:16px">
    <div class="row" style="gap:8px">
      {telemetry_tile('Clients', '2', 'mint')}
      {telemetry_tile('Réception', '4,80 Mo/s', 'sky')}
      {telemetry_tile('Envoi', '1,25 Mo/s', 'text')}
    </div>
    <div class="t b-small c-text2">Volume cumulé cette session : 318,42 Mo</div>
  </div>
  <div class="col" style="gap:8px">
    <div class="btn rose">{ic('stop', 22)}<span>Arrêter le serveur</span></div>
    <div class="t b-small c-muted">Le service reste actif en arrière-plan, écran éteint.</div>
  </div>
</div>"""

    quick = f"""
<div class="card">
  <div class="row center" style="gap:10px">
    {ibox('terminal', 'sky')}
    <div class="col grow" style="gap:0">
      <div class="t t-med">Accès client rapide</div>
      <div class="t b-small c-text2 ellipsis">WinSCP · FileZilla · OpenSSH</div>
    </div>
    <div class="qrbtn">{ic('qr', 18)}<span class="t l-small mono semi">QR</span></div>
  </div>
  <div class="cmdbox">
    <div class="row between center">
      <span class="t l-small mono c-muted">COMMANDE DE CONNEXION</span>
      <span class="c-text2">{ic('copy', 18)}</span>
    </div>
    <div class="t b-med mono semi c-sky" style="line-height:20px;overflow-wrap:anywhere">sftp -P 2222 android@192.168.1.50</div>
  </div>
  <div class="t b-small c-text2 ellipsis">Utilisateur : android · Dossier : Nocturne</div>
</div>"""

    ftps_extra = (
        segmented(["Explicite", "Implicite"], 0, disabled=True)
        + '<div class="t b-small c-text2">Explicite : chiffrement après la négociation AUTH TLS (recommandé).</div>'
    )
    protocols = f"""
<div class="card">
  {section_header('server', 'sky', 'Protocoles réseau', 'Arrêtez le serveur pour modifier')}
  <div class="col" style="gap:8px">
    {protocol_tile('SFTP', 'SSHv2 chiffré', 'Port 2222', 'mint', active=True, checked=True, enabled=False)}
    {protocol_tile('FTPS', 'Explicite', 'Port 2121', 'sky', active=True, checked=True, enabled=False, extra=ftps_extra)}
    {protocol_tile('FTP', 'Désactivé par défaut', 'Port 2122', 'amber', active=False, checked=False, enabled=False)}
  </div>
</div>"""

    automation = f"""
<div class="card">
  {section_header('bolt', 'mint', 'Automatisation & performance', 'mDNS · Wi-Fi faible latence · arrêt auto')}
  <div class="col" style="gap:8px">
    {toggle_tile('Découverte mDNS / Bonjour', 'Annonce SFTP/FTPS automatiquement sur le Wi-Fi local', True, 'sky', False)}
    {toggle_tile('Maintien actif (CPU + Wi-Fi)', 'Évite les coupures écran éteint (WakeLock + WifiLock)', True, 'mint', False)}
    <div class="idlebox">
      <div class="col" style="gap:2px">
        <div class="t b-med c-text" style="font-weight:500">Arrêt automatique</div>
        <div class="t b-small c-text2">Sans connexion active, pendant</div>
      </div>
      {segmented(['Jamais', '15 min', '30 min', '60 min'], 2)}
    </div>
    <div class="tipbox">
      {ic('bolt', 16)}
      <div class="t b-small c-text2">Astuce : ajoutez la tuile « Nocturne » dans les Paramètres rapides Android pour démarrer le serveur en 1 geste.</div>
    </div>
  </div>
</div>"""

    ports = f"""
<div class="card">
  <div class="row center">
    {neutral_ibox('tune', 36, 18)}
    <div class="col grow" style="gap:0;padding:0 12px">
      <div class="t t-med ellipsis">Configuration des ports</div>
      <div class="t b-small c-text2 ellipsis">SFTP 2222 · FTPS 2121 · FTP 2122</div>
      <div class="t l-small mono c-muted ellipsis">Plage passive 50000 – 50050</div>
    </div>
    <div class="chevbox">{ic('chevron_down', 20)}</div>
  </div>
</div>"""

    return hero + quick + protocols + automation + ports


# ---------------------------------------------------------------------------
# Screen 03 / 04 — Storage & transfers
# ---------------------------------------------------------------------------
def shared_folder_card() -> str:
    return f"""
<div class="card">
  <div class="row center" style="gap:12px">
    {ibox('folder_open', 'mint', 42, 21, bg=0.14, bd=None)}
    <div class="col grow" style="gap:1px">
      <div class="t t-small">Dossier partagé</div>
      <div class="t b-small mono c-sky ellipsis">Nocturne</div>
    </div>
    <div class="pill">Actif</div>
  </div>
  {segmented(['Lecture & écriture', 'Lecture seule'], 0)}
  <div class="btn disabled" style="height:44px;font-size:13px">{ic('folder_open', 18)}<span>Changer le dossier</span></div>
</div>"""


def file_row(icon_name: str, color: str, name: str, meta: str, is_dir: bool = False) -> str:
    chev = f'<span class="chev">{ic("chevron_right", 20)}</span>' if is_dir else ""
    weight = 600 if is_dir else 500
    return (
        '<div class="file-row">'
        f'<div class="fbox" style="background:rgba(var(--{color}-rgb),.16);color:var(--{color})">{ic(icon_name, 21)}</div>'
        '<div class="col grow pad-l12" style="gap:2px">'
        f'<div class="t b-large ellipsis" style="font-weight:{weight}">{name}</div>'
        f'<div class="t b-small c-text2 ellipsis">{meta}</div>'
        "</div>"
        f"{chev}"
        f'<div class="morebtn">{ic("more", 20)}</div>'
        "</div>"
    )


def storage_inner() -> str:
    files = [
        ("folder", "sky", "Documents", "Dossier · 23/12 09:15:42", True),
        ("folder", "sky", "Photos", "Dossier · 22/12 18:07:10", True),
        ("image", "mint", "photo_vacances.jpg", "2,40 Mo · 23/12 14:32:08", False),
        ("movie", "amber", "nocturne-demo.mp4", "18,70 Mo · 23/12 14:18:51", False),
        ("archive", "amber", "sauvegarde-projet.zip", "12,60 Mo · 22/12 21:45:03", False),
        ("pdf", "rose", "manuel-utilisateur.pdf", "1,84 Mo · 21/12 11:02:34", False),
    ]
    rows = "\n".join(file_row(*entry) for entry in files)
    return (
        shared_folder_card()
        + f"""
{segmented(['Fichiers (6)', 'Transferts (3)'], 0)}
<div class="card">
  <div class="row center">
    <div class="col grow" style="gap:0">
      <div class="t l-small mono c-muted">Emplacement</div>
      <div class="row center" style="gap:4px">
        <span class="c-sky" style="display:flex;width:32px;height:32px;align-items:center;justify-content:center;flex:none">{ic('arrow_left', 20)}</span>
        <span class="t t-small mono c-sky ellipsis">/Download/Nocturne</span>
      </div>
    </div>
    <div class="row" style="gap:6px">
      <div class="toolbtn">{ic('sort', 20)}</div>
      <div class="toolbtn">{ic('refresh', 20)}</div>
    </div>
  </div>
  <div class="row" style="gap:8px">
    <div class="quickbtn sky">{ic('new_folder', 18)}<span class="t l-large c-text" style="font-size:13px">Nouveau dossier</span></div>
    <div class="quickbtn mint">{ic('upload', 18)}<span class="t l-large c-text" style="font-size:13px">Importer</span></div>
  </div>
  <div class="field">
    <span class="fic">{ic('search', 20)}</span>
    <span class="fph">Rechercher dans ce dossier...</span>
  </div>
</div>
{rows}"""
    )


def transfer_card(
    name: str, protocol: str, size: str, path: str, when: str, received: bool
) -> str:
    color = "sky" if received else "mint"
    arrow = "arrow_down" if received else "arrow_up"
    return f"""
<div class="tcard">
  <div class="row center">
    <div class="fbox" style="background:rgba(var(--{color}-rgb),.16);color:var(--{color})">{ic(arrow, 20)}</div>
    <div class="col grow pad-l12" style="gap:2px">
      <div class="t b-large ellipsis" style="font-weight:500">{name}</div>
      <div class="t l-med mono c-{color} ellipsis">{protocol} · {size}</div>
      <div class="t b-small c-text2 ellipsis">{path} · {when}</div>
    </div>
  </div>
  <div class="row" style="gap:8px">
    <div class="tbtn">{ic('open_new', 16, 'c-sky')}<span class="t l-large c-text">Ouvrir</span></div>
    <div class="tbtn">{ic('share', 16, 'c-mint')}<span class="t l-large c-text">Partager</span></div>
    <div class="tdel">{ic('trash', 18)}</div>
  </div>
</div>"""


def transfers_inner() -> str:
    cards = (
        transfer_card(
            "photo_vacances.jpg",
            "SFTP",
            "2,40 Mo",
            "/Download/Nocturne/photo_vacances.jpg",
            "23/12 14:32:08",
            True,
        )
        + transfer_card(
            "rapport-annuel.pdf",
            "FTPS",
            "1,84 Mo",
            "/Download/Nocturne/rapport-annuel.pdf",
            "23/12 14:05:27",
            False,
        )
        + transfer_card(
            "archive-photos.zip",
            "SFTP",
            "12,60 Mo",
            "/Download/Nocturne/archive-photos.zip",
            "22/12 21:45:03",
            True,
        )
    )
    return (
        shared_folder_card()
        + f"""
{segmented(['Fichiers (6)', 'Transferts (3)'], 1)}
<div class="col" style="gap:0;padding:0 2px">
  <div class="t t-med">Fichiers transférés</div>
  <div class="t b-small c-text2">Ouvrir, partager ou supprimer les fichiers reçus et envoyés</div>
</div>
{segmented(['Tous', 'Reçus', 'Envoyés'], 0)}
<div class="row between center" style="padding:0 2px">
  <span class="t l-med mono c-text2">3 transferts</span>
  <div class="textbtn">{ic('trash', 16)}<span class="t l-med mono">Vider l'historique</span></div>
</div>
{cards}"""
    )


# ---------------------------------------------------------------------------
# Screen 05 — Security & access
# ---------------------------------------------------------------------------
def security_inner() -> str:
    return f"""
{segmented(['Accès', 'Clés & TLS', 'Protection'], 0)}
<div class="card">
  {section_header('lock', 'mint', "Identifiants d'accès", 'Hachage PBKDF2-HMAC-SHA256 · Android Keystore')}
  <div class="banner">
    {ic('check_circle', 18)}
    <div class="t b-small">Mot de passe chiffré actif. Saisissez-en un nouveau uniquement pour le changer.</div>
  </div>
  <div class="field r12">
    <span class="flabel">Nom d'utilisateur</span>
    <span class="fvalue">android</span>
  </div>
  <div class="field r12">
    <span class="flabel">Nouveau mot de passe (min. 8 car.)</span>
    <span class="fvalue dots">••••••••••••</span>
    <span class="fend">
      <span class="ficbtn">{ic('copy', 18)}</span>
      <span class="ficbtn">{ic('eye', 18)}</span>
    </span>
  </div>
  <div class="row" style="gap:10px">
    <div class="outbtn grow">{ic('sparkles', 18, 'c-sky')}<span class="t l-large c-text">Générer</span></div>
    <div class="btn grow">{ic('check', 18)}<span>Enregistrer</span></div>
  </div>
</div>
<div class="card">
  {section_header('shield', 'sky', 'Méthodes autorisées', "Contrôle d'accès SFTP / FTPS / FTP")}
  <div class="col" style="gap:8px">
    {toggle_tile('Mot de passe', 'Utilisé par SFTP, FTPS et FTP', True, 'sky', True)}
    {toggle_tile('Clé publique SSH (SFTP)', 'Connexion sans mot de passe via Ed25519 / RSA', True, 'mint', True)}
  </div>
</div>"""


# ---------------------------------------------------------------------------
# Screen 06 — Activity log
# ---------------------------------------------------------------------------
LOGS = [
    ("INFO", "SFTP", "192.168.1.42", "14:32:08", "Nouvelle session SFTP depuis 192.168.1.42 (2 actives)"),
    ("INFO", "FTPS", "192.168.1.24", "14:31:52", "Connexion FTPS ouverte depuis 192.168.1.24 (2 actives)"),
    ("INFO", "SFTP", "192.168.1.42", "14:31:20", "Création/ouverture SFTP : /Download/Nocturne/photo_vacances.jpg"),
    ("SÉCURITÉ", "FTPS", "192.168.1.77", "14:30:41", "IP 192.168.1.77 bloquée pour 300s après 5 échecs (utilisateur='admin')"),
    ("ALERTE", "SFTP", "192.168.1.42", "14:29:15", "Échec déplacement SFTP (/Download/Nocturne/archive-photos.zip) : accès refusé"),
    ("INFO", "FTPS", "192.168.1.24", "14:28:03", "Session authentifiée pour 'android' depuis 192.168.1.24"),
    ("INFO", "SFTP", "192.168.1.42", "14:27:48", "Renommage/déplacement SFTP : /Download/Nocturne/brouillon.txt → /Download/Nocturne/notes.txt"),
    ("INFO", "SFTP", "192.168.1.42", "14:26:30", "Suppression SFTP : /Download/Nocturne/brouillon.txt"),
    ("ALERTE", "SFTP", "192.168.1.42", "14:25:11", "Échec suppression SFTP (/Download/Nocturne/verrouille.txt) : fichier introuvable"),
    ("ERREUR", "FTPS", "192.168.1.24", "14:22:47", "Erreur session FTPS : connexion réinitialisée par le client"),
    ("INFO", "SFTP", "192.168.1.42", "14:20:02", "Session SFTP fermée (192.168.1.42, 1 active)"),
    ("INFO", "FTPS", "192.168.1.24", "14:19:36", "Serveur FTPS (Explicite) démarré sur le port 2121"),
]


def log_card(level: str, protocol: str, ip: str, timestamp: str, message: str) -> str:
    styles = {
        "INFO": ("sky", "var(--sky-soft)"),
        "ALERTE": ("amber", "var(--amber-soft)"),
        "SÉCURITÉ": ("rose", "var(--rose-soft)"),
        "ERREUR": ("rose", "var(--rose-soft)"),
    }
    color, bg = styles[level]
    meta = f"{level} · {protocol} · {ip}"
    return (
        '<div class="logcard"><div class="logmeta">'
        f'<span class="metapill" style="background:{bg};color:var(--{color})">'
        f'<span class="dot6" style="background:var(--{color})"></span>'
        f'<span class="mtxt">{meta}</span></span>'
        f'<span class="logtime">{timestamp}</span></div>'
        f'<div class="logmsg">{message}</div></div>'
    )


def logs_inner() -> str:
    cards = "\n".join(log_card(*entry) for entry in LOGS)
    return f"""
<div class="row center" style="gap:10px">
  {ibox('terminal', 'sky')}
  <div class="col grow" style="gap:0">
    <div class="t t-med ellipsis">Journal d'activité</div>
    <div class="t b-small c-text2 ellipsis">12 entrées affichées</div>
  </div>
  <div class="outbtn sm">{ic('trash', 16, 'c-rose')}<span class="t l-large c-text">Effacer</span></div>
</div>
<div class="field">
  <span class="fic">{ic('search', 20)}</span>
  <span class="fph">Filtrer par IP, protocole ou message...</span>
</div>
{segmented(['Tous', 'Sécurité', 'Alertes', 'Erreurs'], 0)}
<div class="logs-list">
{cards}
</div>"""


# ---------------------------------------------------------------------------
# Screens definition
# ---------------------------------------------------------------------------
SCREEN_DEFS = [
    {
        "slug": "01-server",
        "title": "Server console",
        "desc": "Live status, telemetry and quick client access",
        "tab": 0,
        "page": "Console du serveur",
        "inner": dashboard_inner,
        "scroll": 0,
    },
    {
        "slug": "02-protocols",
        "title": "Protocols & automation",
        "desc": "SFTP / FTPS / FTP tiles, mDNS and idle auto-stop",
        "tab": 0,
        "page": "Console du serveur",
        "inner": dashboard_inner,
        "scroll": 507,
    },
    {
        "slug": "03-storage",
        "title": "Storage & files",
        "desc": "SAF shared folder, file browser and quick actions",
        "tab": 1,
        "page": "Stockage & transferts",
        "inner": storage_inner,
        "scroll": 100,
    },
    {
        "slug": "04-transfers",
        "title": "Transfer history",
        "desc": "Received and sent files with open, share and delete",
        "tab": 1,
        "page": "Stockage & transferts",
        "inner": transfers_inner,
        "scroll": 212,
    },
    {
        "slug": "05-security",
        "title": "Security & access",
        "desc": "Encrypted credentials, auth methods and protection",
        "tab": 2,
        "page": "Sécurité & accès",
        "inner": security_inner,
        "scroll": 0,
    },
    {
        "slug": "06-logs",
        "title": "Activity log",
        "desc": "Severity badges, live filtering and clear action",
        "tab": 3,
        "page": "Journaux & audit",
        "inner": logs_inner,
        "scroll": 0,
    },
]


def single_page(inner_html: str, active_tab: int, page_title: str, scroll: int) -> str:
    phone = phone_screen(inner_html, active_tab, page_title, scroll)
    return (
        '<!doctype html><html lang="fr"><head><meta charset="utf-8">'
        '<meta name="viewport" content="width=360, initial-scale=1">'
        f"<style>{BASE_CSS}{SINGLE_CSS}</style></head><body>{phone}</body></html>"
    )


# ---------------------------------------------------------------------------
# Gallery mockup page (docs/mockups/nocturne-mockup.html)
# ---------------------------------------------------------------------------
GALLERY_CSS = """
body.gallery{min-height:100vh;padding:56px 32px 80px;background:
  radial-gradient(900px 480px at 86% -8%,rgba(var(--sky-rgb),.11),transparent 65%),
  radial-gradient(820px 520px at 4% 106%,rgba(var(--mint-rgb),.07),transparent 62%),
  var(--canvas);}
.gal-head{max-width:1232px;margin:0 auto 48px}
.gal-top{display:flex;align-items:flex-start;justify-content:space-between;gap:28px;flex-wrap:wrap}
.gal-brand{display:flex;align-items:center;gap:20px;min-width:0}
.gal-brand .pixel-logo{box-shadow:inset 0 0 0 1px var(--border),0 18px 40px rgba(0,0,0,.35)}
.gal-kicker{font-family:var(--mono);font-size:12px;line-height:16px;font-weight:600;letter-spacing:1.6px;color:var(--sky);text-transform:uppercase}
.gal-brand h1{margin:6px 0 0;font-size:42px;line-height:46px;font-weight:700;letter-spacing:-1.2px;color:var(--text)}
.gal-brand h1 span{font-weight:400;color:var(--text2);letter-spacing:-.6px}
.gal-lead{margin:10px 0 0;max-width:760px;font-size:15px;line-height:24px;color:var(--text2)}
.gal-lead b{color:var(--text);font-weight:600}
.gal-ver{display:inline-flex;align-items:center;gap:8px;padding:8px 12px;border-radius:12px;font-family:var(--mono);font-size:12px;line-height:16px;font-weight:600;color:var(--mint);background:rgba(var(--mint-rgb),.10);box-shadow:inset 0 0 0 1px rgba(var(--mint-rgb),.30);white-space:nowrap}
.gal-ver .dot{width:7px;height:7px;border-radius:50%;background:currentColor}
.gal-palette{display:flex;flex-wrap:wrap;gap:10px 14px;margin-top:30px}
.swatch{display:flex;align-items:center;gap:8px;padding:6px 10px 6px 6px;border-radius:12px;background:rgba(var(--surface-rgb),.65);box-shadow:inset 0 0 0 1px rgba(var(--border-rgb),.55)}
.swatch i{display:block;width:22px;height:22px;border-radius:7px;box-shadow:inset 0 0 0 1px rgba(var(--text-rgb),.14)}
.swatch span{font-family:var(--mono);font-size:11px;line-height:14px;color:var(--text2);white-space:nowrap}
.swatch span b{color:var(--text);font-weight:600}
.gal-note{margin-top:22px;padding:12px 16px;border-radius:14px;background:rgba(var(--sky-rgb),.06);box-shadow:inset 0 0 0 1px rgba(var(--sky-rgb),.14);font-size:12px;line-height:18px;color:var(--text2)}
.gal-note b{color:var(--text);font-weight:600}
.gal-grid{max-width:1232px;margin:0 auto;display:grid;grid-template-columns:repeat(3,376px);gap:52px 52px;justify-content:center}
.mock{display:flex;flex-direction:column;align-items:stretch;min-width:0}
.mock-head{display:flex;align-items:center;gap:12px;margin:0 2px 16px;min-height:44px}
.mock-num{font-family:var(--mono);font-size:12px;line-height:16px;font-weight:600;letter-spacing:1.2px;color:var(--sky);padding:6px 8px;border-radius:9px;background:var(--sky-soft);box-shadow:inset 0 0 0 1px rgba(var(--sky-rgb),.28);flex:none}
.mock-title{font-size:16px;line-height:22px;font-weight:600;color:var(--text)}
.mock-desc{font-size:12px;line-height:17px;color:var(--text2)}
.device{width:376px;padding:7px;border-radius:40px;background:#0B0C0F;box-shadow:inset 0 0 0 1px rgba(var(--text-rgb),.11),0 26px 54px rgba(0,0,0,.42);box-sizing:content-box}
.device .phone{border-radius:30px}
.gal-foot{max-width:1232px;margin:56px auto 0;display:flex;justify-content:space-between;gap:20px;flex-wrap:wrap;font-family:var(--mono);font-size:11px;line-height:16px;letter-spacing:.3px;color:var(--muted)}
@media (max-width:1280px){.gal-grid{grid-template-columns:repeat(2,376px)}}
@media (max-width:920px){.gal-grid{grid-template-columns:376px}.gal-brand h1{font-size:34px;line-height:38px}}
"""


def gallery_page() -> str:
    palette = [
        ("Canvas", "#16171B"),
        ("Surface", "#1E2026"),
        ("Recessed", "#111216"),
        ("Elevated", "#272A32"),
        ("Border", "#3A3F4A"),
        ("Sky", "#AFC8F2"),
        ("Mint", "#B3DECB"),
        ("Amber", "#E9C9A6"),
        ("Rose", "#EBAEB4"),
        ("Text", "#F1F2F5"),
    ]
    swatches = "".join(
        f'<div class="swatch"><i style="background:{hex_value}"></i><span><b>{name}</b> {hex_value}</span></div>'
        for name, hex_value in palette
    )
    mocks = []
    for index, screen in enumerate(SCREEN_DEFS, start=1):
        phone = phone_screen(screen["inner"](), screen["tab"], screen["page"], screen["scroll"])
        mocks.append(
            f"""
<section class="mock">
  <div class="mock-head">
    <div class="mock-num">{index:02d}</div>
    <div>
      <div class="mock-title">{screen['title']}</div>
      <div class="mock-desc">{screen['desc']}</div>
    </div>
  </div>
  <div class="device">{phone}</div>
</section>"""
        )
    return f"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Nocturne — UI Mockup {VERSION}</title>
<style>{BASE_CSS}{GALLERY_CSS}</style>
</head>
<body class="gallery">
<header class="gal-head">
  <div class="gal-top">
    <div class="gal-brand">
      {pixel_logo(64)}
      <div>
        <div class="gal-kicker">Android · FTP / FTPS / SFTP server</div>
        <h1>Nocturne <span>— UI Mockup</span></h1>
        <p class="gal-lead">High-fidelity mockup of the <b>{VERSION}</b> Jetpack Compose interface: 360 × 800 dp screens, dark soft-slate palette, pastel accents and the real French UI copy. These mockups were rendered to produce the PNG screenshots used in the README.</p>
      </div>
    </div>
    <div class="gal-ver"><span class="dot"></span>v{VERSION} · Material 3</div>
  </div>
  <div class="gal-palette">{swatches}</div>
  <div class="gal-note"><b>Source of truth:</b> every screen below is a self-contained HTML/CSS mockup generated from the real theme (<code>Theme.kt</code>), typography, spacing and screen content of the app. No Android device or emulator was attached for captures; the PNG files in <code>docs/screenshots/</code> are headless-Chrome renders of these mockups. The app UI is in French, as in production.</div>
</header>
<main class="gal-grid">{''.join(mocks)}
</main>
<footer class="gal-foot">
  <span>Nocturne {VERSION} · com.droidserver.pro · minSdk 34 / targetSdk 35</span>
  <span>Generated by docs/mockups/generate_mockups.py</span>
</footer>
</body>
</html>
"""


# ---------------------------------------------------------------------------
# README overview banner (1200 x 630)
# ---------------------------------------------------------------------------
OVERVIEW_CSS = """
html,body{width:1200px;height:630px;overflow:hidden;background:#111216}
.banner{position:relative;width:1200px;height:630px;overflow:hidden;background:
  radial-gradient(620px 440px at 89% 34%,rgba(var(--sky-rgb),.17),transparent 71%),
  radial-gradient(520px 400px at 96% 86%,rgba(var(--mint-rgb),.11),transparent 72%),
  radial-gradient(480px 340px at 4% 102%,rgba(var(--sky-rgb),.07),transparent 70%),
  #121318}
.banner:before{content:"";position:absolute;inset:0;background-image:radial-gradient(rgba(var(--text-rgb),.11) 1px,transparent 1.3px);background-size:26px 26px;opacity:.55;-webkit-mask-image:linear-gradient(105deg,rgba(0,0,0,.9) 0%,rgba(0,0,0,.35) 46%,transparent 72%);mask-image:linear-gradient(105deg,rgba(0,0,0,.9) 0%,rgba(0,0,0,.35) 46%,transparent 72%)}
.banner:after{content:"";position:absolute;left:-120px;top:-180px;width:620px;height:620px;border-radius:50%;background:radial-gradient(closest-side,rgba(var(--sky-rgb),.07),transparent);pointer-events:none}
.b-left{position:absolute;left:64px;top:54px;width:430px;z-index:3}
.b-eyebrow{font-family:var(--mono);font-size:12px;line-height:16px;font-weight:600;letter-spacing:2.2px;color:var(--sky);margin-top:22px}
.b-title{margin:10px 0 0;font-size:88px;line-height:86px;font-weight:700;letter-spacing:-2.8px;color:var(--text)}
.b-tag{margin-top:12px;font-size:25px;line-height:32px;font-weight:600;letter-spacing:-.3px;color:var(--text)}
.b-tag em{font-style:normal;color:var(--mint)}
.b-desc{margin-top:12px;font-size:15px;line-height:24px;color:var(--text2);max-width:404px}
.b-chips{display:flex;gap:8px;margin-top:22px;flex-wrap:wrap}
.b-chip{display:inline-flex;align-items:center;gap:7px;padding:7px 11px;border-radius:10px;font-family:var(--mono);font-size:12px;line-height:16px;font-weight:600;letter-spacing:.2px;white-space:nowrap}
.b-chip.mint{color:var(--mint);background:rgba(var(--mint-rgb),.10);box-shadow:inset 0 0 0 1px rgba(var(--mint-rgb),.30)}
.b-chip.sky{color:var(--sky);background:rgba(var(--sky-rgb),.10);box-shadow:inset 0 0 0 1px rgba(var(--sky-rgb),.30)}
.b-chip.neutral{color:var(--text2);background:rgba(var(--text-rgb),.05);box-shadow:inset 0 0 0 1px rgba(var(--text-rgb),.13)}
.b-feats{display:flex;flex-direction:column;gap:9px;margin-top:24px}
.b-feat{display:flex;align-items:center;gap:9px;font-size:13px;line-height:18px;color:var(--text2)}
.b-feat .ic{color:var(--mint)}
.b-foot{position:absolute;left:64px;bottom:30px;z-index:3;font-family:var(--mono);font-size:11px;line-height:14px;letter-spacing:1px;color:var(--muted);text-transform:uppercase}
.b-right{position:absolute;left:505px;top:0;width:670px;height:630px;z-index:2}
.b-glow{position:absolute;left:70px;top:110px;width:540px;height:460px;border-radius:50%;background:radial-gradient(closest-side,rgba(var(--sky-rgb),.16),rgba(var(--mint-rgb),.04) 58%,transparent);filter:blur(6px)}
.b-device{position:absolute;padding:6px;border-radius:38px;background:#0A0B0E;box-shadow:inset 0 0 0 1px rgba(var(--text-rgb),.14),0 30px 60px rgba(0,0,0,.58),0 4px 14px rgba(0,0,0,.4)}
.b-device img{display:block;width:100%;height:auto;border-radius:32px}
.b-device.side{width:206px;top:84px}
.b-device.side .img{border-radius:32px}
.b-device.side img{border-radius:32px}
.b-device.center{left:213px;top:40px;width:236px;padding:7px;border-radius:42px}
.b-device.center img{border-radius:35px}
.b-device.left{left:0}
.b-device.right{left:458px}
"""


def overview_page(screenshot_paths: dict[str, Path]) -> str:
    def uri(slug: str) -> str:
        return screenshot_paths[slug].resolve().as_uri()

    return f"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<style>{BASE_CSS}{OVERVIEW_CSS}</style>
</head>
<body>
<div class="banner">
  <div class="b-left">
    {pixel_logo(64)}
    <div class="b-eyebrow">ANDROID · FTP / FTPS / SFTP SERVER</div>
    <h1 class="b-title">Nocturne</h1>
    <div class="b-tag">Your phone, a <em>private file server.</em></div>
    <div class="b-desc">A dark, soft-slate console for SFTP, explicit FTPS and FTP — built with Kotlin and Jetpack Compose, powered by the Storage Access Framework. No root required.</div>
    <div class="b-chips">
      <span class="b-chip mint">v{VERSION}</span>
      <span class="b-chip sky">Android 14+</span>
      <span class="b-chip neutral">Kotlin · Compose</span>
    </div>
    <div class="b-feats">
      <div class="b-feat">{ic('check_circle', 16)}<span>SFTP, explicit FTPS and FTP with live telemetry</span></div>
      <div class="b-feat">{ic('check_circle', 16)}<span>QR code and copy-ready connection command</span></div>
      <div class="b-feat">{ic('check_circle', 16)}<span>Encrypted credentials, SSH keys and brute-force guard</span></div>
    </div>
  </div>
  <div class="b-right">
    <div class="b-glow"></div>
    <div class="b-device side left"><img src="{uri('03-storage')}" alt="Nocturne storage and files screen"></div>
    <div class="b-device center"><img src="{uri('01-server')}" alt="Nocturne server console screen"></div>
    <div class="b-device side right"><img src="{uri('05-security')}" alt="Nocturne security and access screen"></div>
  </div>
  <div class="b-foot">Nocturne {VERSION} · com.droidserver.pro · Material 3</div>
</div>
</body>
</html>
"""


# ---------------------------------------------------------------------------
# Rendering
# ---------------------------------------------------------------------------
def find_browser(explicit: str | None) -> Path:
    candidates: list[Path] = []
    if explicit:
        candidates.append(Path(explicit))
    env = os.environ.get("CHROME_PATH") or os.environ.get("BROWSER_PATH")
    if env:
        candidates.append(Path(env))
    if sys.platform == "win32":
        candidates += [
            Path(r"C:\Program Files\Google\Chrome\Application\chrome.exe"),
            Path(r"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe"),
            Path(r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"),
            Path(r"C:\Program Files\Microsoft\Edge\Application\msedge.exe"),
        ]
    elif sys.platform == "darwin":
        candidates += [
            Path("/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"),
            Path("/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge"),
            Path("/Applications/Chromium.app/Contents/MacOS/Chromium"),
        ]
    for name in ("google-chrome", "google-chrome-stable", "chromium", "chromium-browser", "microsoft-edge"):
        found = shutil.which(name)
        if found:
            candidates.append(Path(found))
    for candidate in candidates:
        if candidate.is_file():
            return candidate
    raise SystemExit(
        "No Chrome/Chromium/Edge browser found. Pass --browser <path> or set CHROME_PATH."
    )


def png_dimensions(path: Path) -> tuple[int, int]:
    data = path.read_bytes()[:24]
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError(f"{path} is not a PNG file")
    width = int.from_bytes(data[16:20], "big")
    height = int.from_bytes(data[20:24], "big")
    return width, height


def render(
    browser: Path,
    html_path: Path,
    png_path: Path,
    width: int,
    height: int,
    scale: int,
    profile_dir: Path,
) -> None:
    png_path.parent.mkdir(parents=True, exist_ok=True)
    if png_path.exists():
        png_path.unlink()
    args = [
        str(browser),
        "--headless=new",
        "--disable-gpu",
        "--hide-scrollbars",
        "--no-first-run",
        "--no-default-browser-check",
        "--disable-extensions",
        "--force-color-profile=srgb",
        f"--user-data-dir={profile_dir}",
        f"--window-size={width},{height}",
        f"--force-device-scale-factor={scale}",
        "--virtual-time-budget=1200",
        f"--screenshot={png_path}",
        html_path.resolve().as_uri(),
    ]
    result = subprocess.run(args, capture_output=True, text=True, timeout=120)
    if result.returncode != 0 or not png_path.exists():
        sys.stderr.write(result.stdout[-2000:] + "\n" + result.stderr[-2000:] + "\n")
        raise SystemExit(f"Browser render failed for {html_path.name} (exit {result.returncode})")
    dw, dh = png_dimensions(png_path)
    expected = (width * scale, height * scale)
    if (dw, dh) != expected:
        raise SystemExit(f"Unexpected PNG size for {png_path.name}: {dw}x{dh}, expected {expected[0]}x{expected[1]}")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--browser", help="Path to Chrome/Chromium/Edge executable")
    parser.add_argument("--html-only", action="store_true", help="Only write the gallery HTML, skip PNG rendering")
    parser.add_argument("--skip-overview", action="store_true", help="Skip the 1200x630 overview banner")
    args = parser.parse_args()

    SCRIPT_DIR.mkdir(parents=True, exist_ok=True)
    SCREENSHOT_DIR.mkdir(parents=True, exist_ok=True)

    # 1. Gallery mockup (committed source)
    MOCKUP_OUTPUT.write_text(gallery_page(), encoding="utf-8")
    print(f"wrote {MOCKUP_OUTPUT.relative_to(REPO_ROOT)} ({MOCKUP_OUTPUT.stat().st_size:,} bytes)")
    if args.html_only:
        return

    browser = find_browser(args.browser)
    print(f"browser: {browser}")
    with tempfile.TemporaryDirectory(prefix="nocturne_mockup_", ignore_cleanup_errors=True) as tmp:
        tmp_dir = Path(tmp)
        render_dir = tmp_dir / "pages"
        render_dir.mkdir()
        profile_dir = tmp_dir / "profile"
        profile_dir.mkdir()

        # 2. Per-screen 360x800 mockups rendered at 3x -> 1080x2400 PNG
        for screen in SCREEN_DEFS:
            html = single_page(screen["inner"](), screen["tab"], screen["page"], screen["scroll"])
            html_path = render_dir / f"{screen['slug']}.html"
            html_path.write_text(html, encoding="utf-8")
            png_path = SCREENSHOT_DIR / f"{screen['slug']}.png"
            render(browser, html_path, png_path, 360, 800, 3, profile_dir)
            print(f"rendered {png_path.relative_to(REPO_ROOT)} ({png_path.stat().st_size:,} bytes, 1080x2400)")

        # 3. README overview banner 1200x630
        if not args.skip_overview:
            paths = {screen["slug"]: SCREENSHOT_DIR / f"{screen['slug']}.png" for screen in SCREEN_DEFS}
            overview_html = render_dir / "overview.html"
            overview_html.write_text(overview_page(paths), encoding="utf-8")
            overview_png = SCREENSHOT_DIR / "overview.png"
            render(browser, overview_html, overview_png, 1200, 630, 1, profile_dir)
            print(f"rendered {overview_png.relative_to(REPO_ROOT)} ({overview_png.stat().st_size:,} bytes, 1200x630)")


if __name__ == "__main__":
    main()
