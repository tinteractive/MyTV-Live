# SPDX-License-Identifier: GPL-3.0-only
"""Prepares, and with --publish publishes, a release of MyTV Live (maintainer only).

    python tools/release.py             # dist/MyTV-Live.apk, dist/update.json and dist/notes.md
    python tools/release.py --publish   # the same, then a GitHub release "v<version>" with the APK and update.json

Before running: set appVersion (<year>.<month>.<build>: two digits for the month, the build counted from 0 in every
month, so 2027.01.0, 2027.01.1, …, 2027.02.0) in android/app/build.gradle.kts, add that version at the top
of tools/releases.json (notes per tag: new / improved / fixed / security, each in every app language) and to
CHANGELOG.md, and build the signed release APK
(gradlew :app:testDebugUnitTest :app:lintRelease :app:detekt :app:assembleRelease, with the signing key).

Every release has one APK with a fixed name: .../releases/latest/download/MyTV-Live.apk is always the newest (the
install instructions use it). The TV reads update.json from the newest release and downloads the APK from that
release's own folder. dist/ also keeps a copy with the version in its name.
"""
import hashlib, json, os, re, shutil, subprocess, sys

LANGUAGES = ('en', 'nl', 'de', 'fr', 'es', 'it', 'pt')
APK = 'MyTV-Live.apk'
MAX_APK_BYTES = 8 * 1024 * 1024

here = os.path.dirname(os.path.abspath(__file__))
root = os.path.normpath(os.path.join(here, '..'))
repo = os.environ.get('MTL_UPDATE_REPO', 'tinteractive/MyTV-Live')
gradle = open(os.path.join(root, 'android', 'app', 'build.gradle.kts'), encoding='utf-8').read()
version = re.search(r'val appVersion = "(\d{4}\.\d{1,2}\.\d{1,4})"', gradle).group(1)
y, m, b = (int(x) for x in version.split('.'))
code = y * 1_000_000 + m * 10_000 + b

history = json.load(open(os.path.join(here, 'releases.json'), encoding='utf-8'))
current = history[0]
if current['version'] != version:
    sys.exit(f'tools/releases.json must start with {version}')
# The month in two digits; the first build of a month is 0, the next one follows the last.
if not re.fullmatch(r'\d{4}\.\d{2}\.\d{1,4}', version):
    sys.exit(f'{version}: write the month in two digits (2027.01.0)')
if len(history) > 1:
    py, pm, pb = (int(x) for x in history[1]['version'].split('.'))
    expected = pb + 1 if (py, pm) == (y, m) else 0
    if (y, m) < (py, pm) or b != expected:
        sys.exit(f'{version} does not follow {history[1]["version"]}: the build should be {expected}')
TAGS = {'new': 'New', 'improved': 'Improved', 'fixed': 'Fixed', 'security': 'Security'}
# The newest version's notes in every language; older ones may predate a language (the app then shows English).
problems = [(r['version'], n.get('en', '?')[:30]) for r in history for n in r['notes']
            if n.get('tag') not in TAGS or not n.get('en') or (r is current and any(not n.get(lang) for lang in LANGUAGES))]
if problems or not current['notes']:
    sys.exit(f'notes without a known tag or missing a language: {problems[:3]}')

apk_in = os.path.join(root, 'android', 'app', 'build', 'outputs', 'apk', 'release', 'app-release.apk')
if not os.path.isfile(apk_in):
    sys.exit('no signed release APK: build it first (gradlew :app:assembleRelease with the signing key)')
newest_source = max(os.path.getmtime(os.path.join(d, f)) for d, _, fs in os.walk(os.path.join(root, 'android', 'app', 'src')) for f in fs)
if newest_source > os.path.getmtime(apk_in):
    sys.exit('the release APK is older than the source: build it again')

dist = os.path.join(root, 'dist')
os.makedirs(dist, exist_ok=True)
apk_out = os.path.join(dist, APK)
shutil.copyfile(apk_in, apk_out)
shutil.copyfile(apk_in, os.path.join(dist, f'mytvlive-{version}.apk'))      # local archive only
data = open(apk_out, 'rb').read()
if len(data) > MAX_APK_BYTES:
    sys.exit(f'APK over budget: {len(data):,} bytes')
# "releases": every version with its notes; the app shows the ones newer than what is installed. "notes": this
# version's notes as plain text per language, for the versions of the app from before "releases" (up to 2026.12.2).
plain = {lang: '\n'.join(n.get(lang) or n['en'] for n in current['notes']) for lang in LANGUAGES}
manifest = {'version': version, 'code': code, 'apk': APK, 'size': len(data), 'sha256': hashlib.sha256(data).hexdigest(),
            'notes': plain, 'releases': history}
json.dump(manifest, open(os.path.join(dist, 'update.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
# The release text on GitHub is always English.
notes = [f"MyTV Live {version} ({current.get('date', '')})", '']
for tag, head in TAGS.items():
    items = [n['en'] for n in current['notes'] if n['tag'] == tag]
    if items:
        notes += [f'### {head}'] + [f'- {i}' for i in items] + ['']
notes += ['Install: see docs/INSTALL.md in the repository. The TV app checks `update.json` of the latest release '
          '(only when you ask, or weekly if switched on).']
open(os.path.join(dist, 'notes.md'), 'w', encoding='utf-8').write('\n'.join(notes))
print(f'dist/{APK}  ({len(data):,} bytes)\ndist/update.json  version {version}, code {code}')

if '--publish' in sys.argv[1:]:
    if subprocess.run(['gh', 'release', 'view', f'v{version}', '--repo', repo], capture_output=True).returncode == 0:
        sys.exit(f'v{version} already exists on {repo}: raise appVersion first')
    subprocess.run(['gh', 'release', 'create', f'v{version}', apk_out, os.path.join(dist, 'update.json'), '--repo', repo,
                    '--title', f'MyTV Live {version}', '--notes-file', os.path.join(dist, 'notes.md')], check=True)
    print(f'Published v{version} to https://github.com/{repo}/releases')
