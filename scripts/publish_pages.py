#!/usr/bin/env python3
"""Publish the static showcase site to the gh-pages branch (GitHub Pages branch source).

Snapshots the current contents of site/ into a single commit on gh-pages using git
plumbing and pushes it to origin. GitHub Pages then rebuilds
https://emellane.github.io/Nocturne/ from that branch. Requires Python 3 and git.
"""

from __future__ import annotations

import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SITE = ROOT / "site"
REMOTE = "origin"
BRANCH = "gh-pages"
LIVE_URL = "https://emellane.github.io/Nocturne/"


def git(*args: str) -> bytes:
    result = subprocess.run(["git", *args], cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if result.returncode != 0:
        sys.stderr.write(result.stderr.decode("utf-8", errors="replace"))
        raise SystemExit(result.returncode)
    return result.stdout


def build_tree(directory: Path) -> str:
    entries = []
    for child in sorted(directory.iterdir(), key=lambda p: p.name):
        if child.name == ".git":
            continue
        if child.is_dir():
            entries.append(f"040000 tree {build_tree(child)}\t{child.name}")
        else:
            blob = git("hash-object", "-w", str(child)).decode().strip()
            entries.append(f"100644 blob {blob}\t{child.name}")
    payload = ("\n".join(entries) + "\n").encode("utf-8")
    result = subprocess.run(
        ["git", "mktree"], cwd=ROOT, input=payload, stdout=subprocess.PIPE, stderr=subprocess.PIPE
    )
    if result.returncode != 0:
        sys.stderr.write(result.stderr.decode("utf-8", errors="replace"))
        raise SystemExit(result.returncode)
    return result.stdout.decode().strip()


def main() -> int:
    if not (SITE / "index.html").is_file() or not (SITE / "fr.html").is_file():
        sys.exit("site/index.html or site/fr.html is missing")

    tree = build_tree(SITE)

    parent = None
    fetched = subprocess.run(
        ["git", "fetch", REMOTE, f"{BRANCH}:refs/remotes/{REMOTE}/{BRANCH}"],
        cwd=ROOT,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
    )
    if fetched.returncode == 0:
        parent = git("rev-parse", f"{REMOTE}/{BRANCH}").decode().strip()
        remote_tree = git("rev-parse", f"{parent}^{{tree}}").decode().strip()
        if remote_tree == tree:
            print(f"{BRANCH} is already up to date with site/ ({parent[:7]}). Live site: {LIVE_URL}")
            return 0

    args = ["commit-tree", tree]
    if parent:
        args += ["-p", parent]
    args += ["-m", "deploy: publish showcase site"]
    commit = git(*args).decode().strip()

    git("push", REMOTE, f"{commit}:refs/heads/{BRANCH}")
    print(f"Published site/ to {REMOTE}/{BRANCH} at {commit[:7]}.")
    print(f"GitHub Pages will rebuild shortly: {LIVE_URL}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
