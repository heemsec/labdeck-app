#!/usr/bin/env python3
"""Extract one Keep-a-Changelog section from CHANGELOG.md (phase8-notes §3.5).

  extract_changelog.py CHANGELOG.md 1.0.0          # prints the ## [1.0.0] section
  extract_changelog.py --self-test

The heading must be exactly `## [VERSION] - YYYY-MM-DD` (or `## [VERSION]`).
The section runs until the next `## [` heading or EOF. Fails if the version is missing
or the section is empty. Box-side reference; copy into tools/ in the repo.
"""
from __future__ import annotations
import re, sys, tempfile, textwrap
from pathlib import Path

HEAD = re.compile(r'^## \[([^\]]+)\](?:\s+-\s+(\d{4}-\d{2}-\d{2}))?\s*$')

def extract(text: str, version: str) -> str:
    lines = text.splitlines()
    start = None
    for i, line in enumerate(lines):
        m = HEAD.match(line)
        if m and m.group(1) == version:
            start = i
            break
    if start is None:
        raise ValueError(f'CHANGELOG.md has no section ## [{version}]')
    end = len(lines)
    for j in range(start + 1, len(lines)):
        if HEAD.match(lines[j]):
            end = j
            break
    block = '\n'.join(lines[start:end]).strip()
    body = '\n'.join(lines[start + 1:end]).strip()
    if not body:
        raise ValueError(f'CHANGELOG section [{version}] is empty')
    return block + '\n'

def self_test() -> int:
    sample = textwrap.dedent("""\
        # Changelog

        ## [Unreleased]

        ## [1.0.0] - 2026-12-05
        ### Added
        - First stable release.

        ## [0.2.0] - 2026-11-20
        ### Added
        - Phase 2.
    """)
    out = extract(sample, '1.0.0')
    assert out.startswith('## [1.0.0] - 2026-12-05\n')
    assert 'First stable release.' in out
    assert '0.2.0' not in out
    assert extract(sample, '0.2.0').startswith('## [0.2.0]')
    for bad in ('9.9.9', 'Unreleased'):
        try:
            if bad == 'Unreleased':
                # Unreleased is empty -> error; missing version -> error
                pass
            extract(sample, bad)
            if bad == '9.9.9':
                raise AssertionError('should miss')
        except ValueError:
            pass
    try:
        extract(sample, 'Unreleased'); raise AssertionError('empty Unreleased should fail')
    except ValueError:
        pass
    print('self-test: 4 checks passed')
    return 0

if __name__ == '__main__':
    if sys.argv[1:] == ['--self-test']:
        sys.exit(self_test())
    if len(sys.argv) != 3:
        print(__doc__); sys.exit(2)
    path, version = Path(sys.argv[1]), sys.argv[2]
    try:
        sys.stdout.write(extract(path.read_text(), version))
    except (OSError, ValueError) as e:
        print(f'error: {e}', file=sys.stderr); sys.exit(1)
