#!/usr/bin/env python3
"""LabDeck release tag -> versionName / versionCode / asset name (phase8-notes §3.3).

Reference only (box-side). The app's Gradle script and release.yml must agree with this.

  tag            vMAJOR.MINOR.PATCH[-beta.N|-rc.N]
  versionName    tag without the leading "v"
  versionCode    MAJOR*1_000_000 + MINOR*10_000 + PATCH*100 + S
                 S = 10+N for beta.N (N 1..39), 50+N for rc.N (N 1..48), 99 for a final release
  asset          homelabdeck-<versionName>.apk

Usage:  versioncode.py v1.0.0          -> prints JSON
        versioncode.py --self-test
"""
import json, re, sys

TAG_RE = re.compile(r'^v(0|[1-9]\d{0,3})\.(0|[1-9]\d?)\.(0|[1-9]\d?)(?:-(beta|rc)\.([1-9]\d?))?$')
MAX_VERSION_CODE = 2_100_000_000  # developer.android.com/studio/publish/versioning
# Obtainium "Filter links by regex" (apkFilterRegEx). Unanchored at the start so it works on a bare
# asset name or a full download URL; anchored at the end so .sha256/.idsig never match.
OBTAINIUM_APK_REGEX = r'homelabdeck-\d+\.\d+\.\d+(-(beta|rc)\.\d+)?\.apk$'
OBTAINIUM_STABLE_ONLY_REGEX = r'homelabdeck-\d+\.\d+\.\d+\.apk$'

def parse(tag: str) -> dict:
    m = TAG_RE.match(tag)
    if not m:
        raise ValueError(f'bad tag {tag!r}: want vMAJOR.MINOR.PATCH[-beta.N|-rc.N]')
    major, minor, patch = (int(m.group(i)) for i in (1, 2, 3))
    stage, n = m.group(4), m.group(5)
    if stage == 'beta':
        n = int(n)
        if n > 39: raise ValueError('beta.N must be 1..39')
        s = 10 + n
    elif stage == 'rc':
        n = int(n)
        if n > 48: raise ValueError('rc.N must be 1..48')
        s = 50 + n
    else:
        s = 99
    code = major * 1_000_000 + minor * 10_000 + patch * 100 + s
    if code > MAX_VERSION_CODE:
        raise ValueError(f'versionCode {code} exceeds {MAX_VERSION_CODE}')
    name = tag[1:]
    return dict(tag=tag, versionName=name, versionCode=code, prerelease=stage is not None,
                asset=f'homelabdeck-{name}.apk', sha256Asset=f'homelabdeck-{name}.apk.sha256')

def self_test() -> int:
    ok = 0
    order = ['v0.9.0', 'v0.9.1-beta.1', 'v0.9.1-beta.2', 'v0.9.1-rc.1', 'v0.9.1', 'v1.0.0-beta.1',
             'v1.0.0-rc.1', 'v1.0.0-rc.12', 'v1.0.0', 'v1.0.1', 'v1.1.0', 'v1.99.99', 'v2.0.0', 'v2099.99.99']
    codes = [parse(t)['versionCode'] for t in order]
    assert codes == sorted(codes) and len(set(codes)) == len(codes), codes; ok += 1
    assert parse('v1.0.0')['versionCode'] == 1_000_099; ok += 1
    assert parse('v1.2.3-rc.4')['versionCode'] == 1_020_354; ok += 1
    assert parse('v2099.99.99')['versionCode'] <= MAX_VERSION_CODE; ok += 1
    for bad in ['1.0.0', 'v1.0', 'v01.0.0', 'v1.0.0-RC.1', 'v1.0.0-rc.0', 'v1.0.0-alpha.1', 'v1.100.0',
                'v1.0.0-beta.40', 'v1.0.0-rc.49', 'v1.0.0+build', 'v1.0.0 ', 'v2100.0.0']:
        try: parse(bad); raise AssertionError(f'accepted {bad}')
        except ValueError: ok += 1
    rx, stable = re.compile(OBTAINIUM_APK_REGEX), re.compile(OBTAINIUM_STABLE_ONLY_REGEX)
    url = 'https://github.com/OWNER/labdeck-app/releases/download/v1.0.0/homelabdeck-1.0.0.apk'
    for s, want_all, want_stable in [('homelabdeck-1.0.0.apk', 1, 1), (url, 1, 1), ('homelabdeck-1.1.0-rc.2.apk', 1, 0),
                                     ('homelabdeck-1.0.0.apk.sha256', 0, 0), ('homelabdeck-1.0.0.apk.idsig', 0, 0),
                                     ('homelabdeck-debug.apk', 0, 0), ('other-1.0.0.apk', 0, 0)]:
        assert bool(rx.search(s)) == bool(want_all), s; assert bool(stable.search(s)) == bool(want_stable), s; ok += 1
    print(f'self-test: {ok} checks passed'); return 0

if __name__ == '__main__':
    if sys.argv[1:] == ['--self-test']: sys.exit(self_test())
    if len(sys.argv) != 2: print(__doc__); sys.exit(2)
    try: print(json.dumps(parse(sys.argv[1]), indent=2))
    except ValueError as e: print(f'error: {e}', file=sys.stderr); sys.exit(1)
