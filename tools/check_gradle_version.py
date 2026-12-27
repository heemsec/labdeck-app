#!/usr/bin/env python3
"""Fail when the Gradle version regex is looser than tools/versioncode.py."""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
GRADLE = (ROOT / "app" / "build.gradle.kts").read_text()
MATCH = re.search(r'releaseVersionCode\(name: String\).*?Regex\("""(.+?)"""\)', GRADLE, re.S)
if not MATCH:
    print("Could not find the Gradle version regex", file=sys.stderr)
    sys.exit(1)
GRADLE_RE = re.compile(MATCH.group(1))

sys.path.insert(0, str(ROOT / "tools"))
import versioncode  # noqa: E402

CASES = [
    "1.0.0",
    "1.2.3-beta.1",
    "1.2.3-rc.4",
    "0.9.0",
    "01.0.0",
    "1.0.0-beta.0",
    "1.0.0-beta.40",
    "1.0.0-rc.0",
    "1.0.0-rc.49",
    "1.100.0",
]


def gradle_accepts(name: str) -> bool:
    match = GRADLE_RE.fullmatch(name)
    if not match:
        return False
    stage, raw = match.group(4), match.group(5)
    if stage == "beta":
        return 1 <= int(raw) <= 39
    if stage == "rc":
        return 1 <= int(raw) <= 48
    return True


def main() -> int:
    failed = 0
    for name in CASES:
        py_ok = True
        try:
            versioncode.parse("v" + name)
        except ValueError:
            py_ok = False
        g_ok = gradle_accepts(name)
        if py_ok != g_ok:
            print(f"{name}: versioncode.py={py_ok} gradle={g_ok}", file=sys.stderr)
            failed += 1
    if failed:
        return 1
    print("Gradle version regex matches tools/versioncode.py")
    return 0


if __name__ == "__main__":
    sys.exit(main())
