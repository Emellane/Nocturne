#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Emellane
# SPDX-License-Identifier: GPL-3.0-or-later
"""Publish the static showcase site to the gh-pages branch (GitHub Pages branch source).

Snapshots the current contents of site/ into a single commit on gh-pages using git
plumbing and pushes it to origin with a lease. GitHub Pages then rebuilds
https://emellane.github.io/Nocturne/ from that branch. Requires Python 3 and git.

The script refuses to publish when site/ contains uncommitted, untracked or ignored
files (including editor and OS clutter); pass --allow-dirty to override explicitly.
"""

from __future__ import annotations

import argparse
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SITE = ROOT / "site"
REMOTE = "origin"
BRANCH = "gh-pages"
LIVE_URL = "https://emellane.github.io/Nocturne/"


def run_git(*args: str, check: bool = True) -> subprocess.CompletedProcess[bytes]:
    result = subprocess.run(["git", *args], cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if check and result.returncode != 0:
        if result.stderr:
            sys.stderr.write(result.stderr.decode("utf-8", errors="replace"))
        raise SystemExit(result.returncode)
    return result


def git(*args: str) -> bytes:
    return run_git(*args).stdout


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


def dirty_entries() -> list[str]:
    """Uncommitted, untracked and ignored entries under site/."""
    output = run_git("status", "--porcelain", "--ignored", "--", "site").stdout
    return [line for line in output.decode("utf-8", errors="replace").splitlines() if line]


def remote_branch_exists() -> bool:
    result = run_git("ls-remote", "--exit-code", "--heads", REMOTE, BRANCH, check=False)
    if result.returncode == 0:
        return True
    if result.returncode == 2:
        return False
    if result.stderr:
        sys.stderr.write(result.stderr.decode("utf-8", errors="replace"))
    sys.exit(f"Could not query {REMOTE} for {BRANCH} (git ls-remote exited with {result.returncode}).")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--allow-dirty",
        action="store_true",
        help="publish the working tree of site/ even if it has uncommitted, untracked or ignored files",
    )
    args = parser.parse_args()

    if not (SITE / "index.html").is_file() or not (SITE / "fr.html").is_file():
        sys.exit("site/index.html or site/fr.html is missing")

    dirty = dirty_entries()
    if dirty and not args.allow_dirty:
        sys.stderr.write("site/ has uncommitted, untracked or ignored files; commit or clean them first:\n")
        for line in dirty:
            sys.stderr.write(f"  {line}\n")
        sys.stderr.write("Re-run with --allow-dirty to publish the working tree as-is.\n")
        return 1

    tree = build_tree(SITE)

    parent = None
    if remote_branch_exists():
        fetched = run_git(
            "fetch", REMOTE, f"+refs/heads/{BRANCH}:refs/remotes/{REMOTE}/{BRANCH}", check=False
        )
        if fetched.returncode != 0:
            if fetched.stderr:
                sys.stderr.write(fetched.stderr.decode("utf-8", errors="replace"))
            return fetched.returncode
        parent = git("rev-parse", f"{REMOTE}/{BRANCH}^{{commit}}").decode().strip()
        remote_tree = git("rev-parse", f"{parent}^{{tree}}").decode().strip()
        if remote_tree == tree:
            print(f"{BRANCH} is already up to date with site/ ({parent[:7]}). Live site: {LIVE_URL}")
            return 0

    commit_args = ["commit-tree", tree]
    if parent:
        commit_args += ["-p", parent]
    commit_args += ["-m", "deploy: publish showcase site"]
    commit = git(*commit_args).decode().strip()

    # Lease the remote branch at the commit we fetched (or require that it does not
    # exist yet) so a concurrent update is rejected instead of silently overwritten.
    lease = f"--force-with-lease=refs/heads/{BRANCH}:{parent or ''}"
    pushed = run_git("push", lease, REMOTE, f"{commit}:refs/heads/{BRANCH}", check=False)
    if pushed.returncode != 0:
        if pushed.stderr:
            sys.stderr.write(pushed.stderr.decode("utf-8", errors="replace"))
        return pushed.returncode

    print(f"Published site/ to {REMOTE}/{BRANCH} at {commit[:7]}.")
    print(f"GitHub Pages will rebuild shortly: {LIVE_URL}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
