"""Checks a release bundle before it goes to Google Play: signed with the upload key, and the version it should be.

    python scripts/check-bundle.py androidApp/build/outputs/bundle/release/androidApp-release.aab

Prints SIGNER OK <sha1> and VERSION OK <code> <name>, or what differs (exit 1). Reads only the bundle's public
certificate and manifest: no passwords are involved.
"""
import os
import re
import shutil
import subprocess
import sys
import zipfile

# The upload key (docs/play-release.md) and the version this release should carry (androidApp/build.gradle.kts).
UPLOAD_SHA1 = '79:D1:0B:F4:54:3A:F2:91:87:19:B2:D0:A8:68:5A:05:12:BF:DB:E1'
VERSION_CODE = '4'
VERSION_NAME = '2.1'


def jdk_tool(name: str) -> str:
    """A JDK tool: on the PATH, else next to the java that runs (its java.home)."""
    found = shutil.which(name)
    if found:
        return found
    java = shutil.which('java')
    if java:
        settings = subprocess.run([java, '-XshowSettings:properties', '-version'], capture_output=True, text=True).stderr
        home = re.search(r'java\.home = (.+)', settings)
        if home:
            exe = os.path.join(home.group(1).strip(), 'bin', name + ('.exe' if os.name == 'nt' else ''))
            if os.path.exists(exe):
                return exe
    sys.exit(f'{name} not found: install a JDK or put it on the PATH')


def manifest_value(manifest: bytes, attribute: bytes) -> str | None:
    """An attribute's value in the bundle's manifest (protobuf: the name, then field 3, the value as text)."""
    at = manifest.find(attribute)
    if at < 0:
        return None
    rest = manifest[at + len(attribute):]
    if not rest or rest[0] != 0x1A:
        return None
    return rest[2:2 + rest[1]].decode('utf-8')


def main() -> int:
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    bundle = sys.argv[1]
    ok = True

    verified = subprocess.run([jdk_tool('jarsigner'), '-verify', bundle], capture_output=True, text=True).stdout
    cert = subprocess.run([jdk_tool('keytool'), '-printcert', '-jarfile', bundle], capture_output=True, text=True).stdout
    sha1 = re.search(r'SHA1:\s*([0-9A-F:]+)', cert)
    if 'jar verified' not in verified or not sha1:
        print('SIGNER FAILED: not signed, or the signature does not verify')
        ok = False
    elif sha1.group(1) != UPLOAD_SHA1:
        print(f'SIGNER FAILED: signed with {sha1.group(1)}, not the upload key {UPLOAD_SHA1}')
        ok = False
    else:
        print(f'SIGNER OK {sha1.group(1)}')

    manifest = zipfile.ZipFile(bundle).read('base/manifest/AndroidManifest.xml')
    code = manifest_value(manifest, b'versionCode')
    name = manifest_value(manifest, b'versionName')
    if (code, name) != (VERSION_CODE, VERSION_NAME):
        print(f'VERSION FAILED: {code} {name}, expected {VERSION_CODE} {VERSION_NAME}')
        ok = False
    else:
        print(f'VERSION OK {code} {name}')
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
