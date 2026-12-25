#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Emellane
# SPDX-License-Identifier: GPL-3.0-or-later
"""Incrémente la version de Nocturne à chaque modification.

Règle : versionCode + 1 et patch de versionName + 1 (ex. 1.0.6 -> 1.0.7).

Usage :
  python scripts/bump_version.py          # incrémente la version
  python scripts/bump_version.py --show   # affiche la version courante sans modifier
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
GRADLE = ROOT / "app" / "build.gradle.kts"

CODE_RE = re.compile(r"(versionCode\s*=\s*)(\d+)")
NAME_RE = re.compile(r'(versionName\s*=\s*")(\d+)\.(\d+)\.(\d+)(")')


def main() -> int:
    text = GRADLE.read_bytes().decode("utf-8")
    code_match = CODE_RE.search(text)
    name_match = NAME_RE.search(text)
    if not code_match or not name_match:
        print("versionCode/versionName introuvables dans app/build.gradle.kts", file=sys.stderr)
        return 1

    code = int(code_match.group(2))
    major, minor, patch = (int(name_match.group(i)) for i in (2, 3, 4))

    if "--show" not in sys.argv[1:]:
        code += 1
        patch += 1
        text = CODE_RE.sub(rf"\g<1>{code}", text, count=1)
        text = NAME_RE.sub(rf"\g<1>{major}.{minor}.{patch}\g<5>", text, count=1)
        GRADLE.write_bytes(text.encode("utf-8"))

    version = f"{major}.{minor}.{patch}"
    print(f"versionCode={code} versionName={version} apk=nocturne-{version}-debug.apk")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
