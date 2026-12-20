# SPDX-License-Identifier: GPL-3.0-only
"""Adds the aapt2 checksums of all three operating systems to android/gradle/verification-metadata.xml.

Gradle downloads aapt2 only for the operating system it runs on, so --write-verification-metadata writes one of the
three. This fills in the other two for every aapt2 version in the file, from Google's Maven repository, after checking
each download against the SHA-1 published next to it. Run it after writing the checksums again.

    python tools/aapt2_checksums.py [path-to-verification-metadata.xml]
"""
import hashlib, os, re, sys, urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PATH = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, 'android', 'gradle', 'verification-metadata.xml')
MAVEN = 'https://dl.google.com/android/maven2/com/android/tools/build/aapt2'
SYSTEMS = ('linux', 'osx', 'windows')

COMPONENT = re.compile(r'( *)<component group="com\.android\.tools\.build" name="aapt2" version="([^"]+)">\n'
                       r'(.*?)\n\1</component>', re.S)
ARTIFACT = re.compile(r'( *)<artifact name="([^"]+)">\n.*?\n\1</artifact>', re.S)


def fetch(url):
    with urllib.request.urlopen(url, timeout=120) as response:
        return response.read()


def artifact(name, sha256, indent):
    return (f'{indent}<artifact name="{name}">\n'
            f'{indent}   <sha256 value="{sha256}" origin="dl.google.com, sha1 checked"/>\n'
            f'{indent}</artifact>')


def complete(match):
    indent, version, body = match.group(1), match.group(2), match.group(3)
    artifacts = {m.group(2): m.group(0) for m in ARTIFACT.finditer(body)}
    added = False
    for system in SYSTEMS:
        name = f'aapt2-{version}-{system}.jar'
        if name in artifacts:
            continue
        data = fetch(f'{MAVEN}/{version}/{name}')
        sha1 = fetch(f'{MAVEN}/{version}/{name}.sha1').decode('ascii').split()[0].strip()
        if hashlib.sha1(data).hexdigest() != sha1:
            sys.exit(f'{name}: SHA-1 does not match the one Google publishes')
        artifacts[name] = artifact(name, hashlib.sha256(data).hexdigest(), indent + '   ')
        print(f'added {name}')
        added = True
    if not added:
        return match.group(0)
    # Gradle keeps the artifacts of a component sorted by name.
    lines = '\n'.join(artifacts[name] for name in sorted(artifacts))
    return f'{indent}<component group="com.android.tools.build" name="aapt2" version="{version}">\n{lines}\n{indent}</component>'


with open(PATH, encoding='utf-8', newline='') as f:
    text = f.read()
newline = '\r\n' if '\r\n' in text else '\n'
updated = COMPONENT.sub(complete, text.replace('\r\n', '\n')).replace('\n', newline)
if updated != text:
    with open(PATH, 'w', encoding='utf-8', newline='') as f:
        f.write(updated)
else:
    print('aapt2: all operating systems present')
