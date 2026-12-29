#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Emellane
# SPDX-License-Identifier: GPL-3.0-or-later
"""Static checks for the showcase site (site/index.html and site/fr.html).

Standard library only. Verifies well-formed markup, unique ids, local links and
anchors, responsive image srcset candidates (existing WebP files whose encoded
width matches each `w` descriptor), the external-link allowlist, language
metadata (lang, canonical, hreflang, Open Graph/Twitter URLs) and that the social
image exists with the advertised PNG dimensions. Exits non-zero and lists every
problem found.
"""

from __future__ import annotations

import re
import struct
import sys
from html.parser import HTMLParser
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SITE = ROOT / "site"
BASE = "https://emellane.github.io/Nocturne/"
SHARE_IMAGE = BASE + "assets/screenshots/overview.png"
SHARE_IMAGE_PATH = SITE / "assets" / "screenshots" / "overview.png"

PAGES = {
    "index.html": {
        "lang": "en",
        "url": BASE,
        "canonical": BASE,
        "og_locale": "en_US",
        "og_locale_alternate": "fr_FR",
        "current_switcher_target": "index.html",
    },
    "fr.html": {
        "lang": "fr",
        "url": BASE + "fr.html",
        "canonical": BASE + "fr.html",
        "og_locale": "fr_FR",
        "og_locale_alternate": "en_US",
        "current_switcher_target": "fr.html",
    },
}
HREFLANG = {"en": BASE, "fr": BASE + "fr.html", "x-default": BASE}
EXPECTED_EXTERNAL = {
    "https://github.com/Emellane/Nocturne",
    "https://github.com/Emellane/Nocturne#screenshots",
    "https://github.com/Emellane/Nocturne/releases/download/v1.0.12/nocturne-1.0.12-release.apk",
    "https://github.com/Emellane/Nocturne/releases/tag/v1.0.12",
}
VOID = {
    "area", "base", "br", "col", "embed", "hr", "img", "input",
    "link", "meta", "param", "source", "track", "wbr", "use",
}
SCHEME = re.compile(r"^[a-zA-Z][a-zA-Z0-9+.-]*:")


class Collector(HTMLParser):
    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.lang: str | None = None
        self.ids: list[str] = []
        self.refs: list[tuple[str, str, str]] = []
        self.srcset: list[tuple[str, str, str, str]] = []
        self.meta: dict[str, str] = {}
        self.alternates: list[tuple[str | None, str | None]] = []
        self.canonical: list[str] = []
        self.current_links: list[str] = []
        self.stack: list[str] = []
        self.errors: list[str] = []

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        a = {key: (value or "") for key, value in attrs}
        if tag == "html":
            self.lang = a.get("lang")
        if a.get("id"):
            self.ids.append(a["id"])
        rels = a.get("rel", "").split() if tag == "link" else []
        # canonical and hreflang links are absolute by design and checked separately.
        if not (tag == "link" and ({"canonical", "alternate"} & set(rels))):
            for key in ("src", "href", "data-shot"):
                if a.get(key):
                    self.refs.append((tag, key, a[key]))
        if a.get("srcset"):
            for candidate in a["srcset"].split(","):
                parts = candidate.strip().split()
                if not parts:
                    continue
                url = parts[0]
                descriptor = parts[1] if len(parts) > 1 else ""
                self.srcset.append((tag, a.get("type", ""), url, descriptor))
                self.refs.append((tag, "srcset", url))
        if tag == "meta":
            key = a.get("property") or a.get("name")
            if key:
                self.meta[key] = a.get("content", "")
        if tag == "link":
            if "canonical" in rels:
                self.canonical.append(a.get("href", ""))
            if "alternate" in rels and a.get("hreflang"):
                self.alternates.append((a.get("hreflang"), a.get("href")))
        if tag == "a" and a.get("aria-current") == "page":
            self.current_links.append(a.get("href", ""))
        if tag not in VOID:
            self.stack.append(tag)

    def handle_startendtag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        self.handle_starttag(tag, attrs)
        if tag not in VOID and self.stack and self.stack[-1] == tag:
            self.stack.pop()

    def handle_endtag(self, tag: str) -> None:
        if tag in VOID:
            return
        if not self.stack:
            self.errors.append(f"unexpected </{tag}>")
            return
        if self.stack[-1] == tag:
            self.stack.pop()
            return
        self.errors.append(f"mismatch: expected </{self.stack[-1]}>, got </{tag}>")
        if tag in self.stack:
            while self.stack and self.stack[-1] != tag:
                self.stack.pop()
            if self.stack:
                self.stack.pop()

    def error(self, message: str) -> None:
        self.errors.append(message)


def png_size(path: Path) -> tuple[int, int] | None:
    try:
        data = path.read_bytes()[:24]
    except OSError:
        return None
    if len(data) < 24 or data[:8] != b"\x89PNG\r\n\x1a\n":
        return None
    return struct.unpack(">II", data[16:24])


def webp_size(path: Path) -> tuple[int, int] | None:
    try:
        with path.open("rb") as handle:
            data = handle.read(30)
    except OSError:
        return None
    if len(data) < 30 or data[:4] != b"RIFF" or data[8:12] != b"WEBP":
        return None
    fourcc = data[12:16]
    if fourcc == b"VP8X":
        return 1 + int.from_bytes(data[24:27], "little"), 1 + int.from_bytes(data[27:30], "little")
    if fourcc == b"VP8 " and data[23:26] == b"\x9d\x01\x2a":
        width, height = struct.unpack("<HH", data[26:30])
        return width & 0x3FFF, height & 0x3FFF
    if fourcc == b"VP8L" and data[20] == 0x2F:
        bits = int.from_bytes(data[21:25], "little")
        return (bits & 0x3FFF) + 1, ((bits >> 14) & 0x3FFF) + 1
    return None


def check_page(name: str, spec: dict[str, str], share_size: tuple[int, int]) -> list[str]:
    problems: list[str] = []
    html = (SITE / name).read_text(encoding="utf-8")
    parser = Collector()
    parser.feed(html)
    parser.close()

    if parser.errors:
        problems.append(f"HTML parse errors: {parser.errors}")
    if parser.stack:
        problems.append(f"unclosed tags: {parser.stack}")
    if parser.lang != spec["lang"]:
        problems.append(f"<html lang> is {parser.lang!r}, expected {spec['lang']!r}")

    duplicates = sorted({value for value in parser.ids if parser.ids.count(value) > 1})
    if duplicates:
        problems.append(f"duplicate ids: {duplicates}")

    ids = set(parser.ids)
    missing_local: list[str] = []
    missing_anchors: set[str] = set()
    external: set[str] = set()
    for _tag, _attr, value in parser.refs:
        if value.startswith("#"):
            if len(value) > 1 and value[1:] not in ids:
                missing_anchors.add(value)
            continue
        if value.startswith("//") or SCHEME.match(value):
            if value.startswith(("http://", "https://")):
                external.add(value)
            continue
        local = value.split("#", 1)[0].split("?", 1)[0]
        if local and not (SITE / local).resolve().is_file():
            missing_local.append(value)
    if missing_local:
        problems.append(f"missing local files: {sorted(set(missing_local))}")
    if missing_anchors:
        problems.append(f"missing anchors: {sorted(missing_anchors)}")

    srcset_problems: list[str] = []
    for tag, mime, url, descriptor in parser.srcset:
        local = url.split("#", 1)[0].split("?", 1)[0]
        if not local or SCHEME.match(local) or local.startswith("//"):
            srcset_problems.append(f"non-local srcset candidate {url!r}")
            continue
        candidate = SITE / local
        if not candidate.is_file():
            continue  # already reported in missing_local
        if tag == "source" and mime and mime != "image/webp":
            continue
        if not descriptor.endswith("w") or not descriptor[:-1].isdigit():
            srcset_problems.append(f"srcset candidate {url!r} has no width descriptor ({descriptor!r})")
            continue
        expected_width = int(descriptor[:-1])
        actual = webp_size(candidate)
        if actual is None:
            srcset_problems.append(f"srcset candidate {url!r} is not a readable WebP image")
        elif actual[0] != expected_width:
            srcset_problems.append(
                f"srcset candidate {url!r} is {actual[0]}px wide, descriptor says {expected_width}w"
            )
    if srcset_problems:
        problems.append(f"invalid srcset: {srcset_problems}")
    unexpected_external = sorted(external - EXPECTED_EXTERNAL)
    missing_external = sorted(EXPECTED_EXTERNAL - external)
    if unexpected_external:
        problems.append(f"unexpected external links: {unexpected_external}")
    if missing_external:
        problems.append(f"missing expected external links: {missing_external}")

    if parser.canonical != [spec["canonical"]]:
        problems.append(f"canonical is {parser.canonical}, expected [{spec['canonical']}]")
    if len(parser.alternates) != len(HREFLANG) or dict(parser.alternates) != HREFLANG:
        problems.append(f"hreflang alternates are {parser.alternates}, expected {HREFLANG}")

    current = set(parser.current_links)
    if current != {spec["current_switcher_target"]}:
        problems.append(
            f"language switcher aria-current targets {sorted(current)}, "
            f"expected {spec['current_switcher_target']!r}"
        )

    meta = parser.meta
    expected_meta = {
        "og:url": spec["url"],
        "og:type": "website",
        "og:site_name": "Nocturne",
        "og:locale": spec["og_locale"],
        "og:locale:alternate": spec["og_locale_alternate"],
        "og:image": SHARE_IMAGE,
        "og:image:type": "image/png",
        "og:image:width": str(share_size[0]),
        "og:image:height": str(share_size[1]),
        "twitter:card": "summary_large_image",
        "twitter:image": SHARE_IMAGE,
    }
    for key, expected in expected_meta.items():
        if meta.get(key) != expected:
            problems.append(f"{key} is {meta.get(key)!r}, expected {expected!r}")
    if not meta.get("og:image:alt", "").strip():
        problems.append("og:image:alt is missing or empty")
    if not meta.get("twitter:image:alt", "").strip():
        problems.append("twitter:image:alt is missing or empty")

    print(
        f"{name}: {len(parser.refs)} refs ({len(parser.srcset)} srcset candidates), {len(parser.ids)} ids, "
        f"{len(external)} external links, {len(parser.alternates)} hreflang alternates"
    )
    return problems


def main() -> int:
    share_size = png_size(SHARE_IMAGE_PATH)
    if share_size is None:
        print(f"FAIL: {SHARE_IMAGE_PATH.relative_to(ROOT)} is not a readable PNG", file=sys.stderr)
        return 1

    failures = 0
    for name, spec in PAGES.items():
        problems = check_page(name, spec, share_size)
        for problem in problems:
            print(f"  FAIL {name}: {problem}", file=sys.stderr)
        failures += len(problems)

    if failures:
        print(f"{failures} problem(s) found.", file=sys.stderr)
        return 1
    print("Showcase site checks passed.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
