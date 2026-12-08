#!/usr/bin/env python3
"""Prepare reviewed package updates from a stable release and verified installer bytes."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import urllib.request
import urllib.parse

REPO = 'alan7383/KittyTuneDesktop'
BASE = f'https://github.com/{REPO}'
TAG = re.compile(r'v(\d+)\.(\d+)\.(\d+)\Z')
GUID = re.compile(r'\{[0-9A-Fa-f]{8}(?:-[0-9A-Fa-f]{4}){3}-[0-9A-Fa-f]{12}\}\Z')

def stable_release(releases):
    candidates = [r for r in releases if TAG.fullmatch(r.get('tag_name', '')) and not r.get('draft') and not r.get('prerelease')]
    if not candidates:
        raise ValueError('No stable semantic release found')
    return max(candidates, key=lambda r: tuple(map(int, TAG.fullmatch(r['tag_name']).groups())))

def get_json(url):
    headers = {'User-Agent': 'KittyTune-packaging', 'Accept': 'application/vnd.github+json'}
    if urllib.parse.urlsplit(url).hostname == 'api.github.com' and os.environ.get('GITHUB_TOKEN'):
        headers['Authorization'] = 'Bearer ' + os.environ['GITHUB_TOKEN']
    request = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(request, timeout=60) as response:
        return json.load(response)

def replace_one(text, pattern, replacement):
    updated, count = re.subn(pattern, replacement, text, flags=re.MULTILINE)
    if count != 1:
        raise ValueError(f'Expected exactly one field matching {pattern!r}, found {count}')
    return updated

def checked_assets(release, names, directory, download=False):
    if not TAG.fullmatch(release.get('tag_name', '')) or release.get('draft') or release.get('prerelease'):
        raise ValueError('Only a published stable vMAJOR.MINOR.PATCH release is supported')
    result = {}
    for name in sorted(names):
        matches = [a for a in release['assets'] if a.get('name') == name]
        if len(matches) != 1:
            raise ValueError(f'Expected one asset: {name}')
        asset = matches[0]
        expected_url = f"{BASE}/releases/download/{release['tag_name']}/{name}"
        digest = asset.get('digest', '')
        if asset.get('state') != 'uploaded' or asset.get('browser_download_url') != expected_url or not re.fullmatch(r'sha256:[0-9a-fA-F]{64}', digest):
            raise ValueError(f'Invalid asset metadata: {name}')
        path = directory / name
        if not path.is_file() and download:
            directory.mkdir(parents=True, exist_ok=True)
            with tempfile.NamedTemporaryFile(dir=directory, delete=False) as handle:
                temporary = Path(handle.name)
                try:
                    with urllib.request.urlopen(expected_url, timeout=120) as response:
                        while chunk := response.read(1024 * 1024):
                            handle.write(chunk)
                    handle.close()
                    verify_bytes(temporary, asset)
                    os.replace(temporary, path)
                finally:
                    temporary.unlink(missing_ok=True)
        verify_bytes(path, asset)
        result[name] = {**asset, 'sha256': digest[7:].lower(), 'path': path}
    return result

def verify_bytes(path, asset):
    digest = hashlib.sha256()
    with path.open('rb') as handle:
        while chunk := handle.read(1024 * 1024):
            digest.update(chunk)
    if digest.hexdigest() != asset['digest'][7:].lower() or path.stat().st_size != asset['size']:
        raise ValueError(f'Asset size or SHA-256 mismatch: {asset["name"]}')

def msi_properties(path, program='msiinfo'):
    output = subprocess.check_output([program, 'export', str(path), 'Property'], text=True)
    properties = dict(line.split('\t', 1) for line in output.splitlines()[3:] if '\t' in line)
    for name in ('ProductCode', 'UpgradeCode'):
        if not GUID.fullmatch(properties.get(name, '')):
            raise ValueError(f'Invalid MSI {name}')
    if properties.get('Manufacturer') != 'KittyTune' or properties.get('ProductName') != 'KittyTune' or not (properties.get('ALLUSERS') in (None, '') or (properties.get('ALLUSERS') == '2' and properties.get('MSIINSTALLPERUSER') == '1')):
        raise ValueError('Installer identity or scope changed; review before updating manifests')
    return properties

def plan(root, release, assets, properties=None):
    """Return all new contents before writing any file; validation failures leave the tree untouched."""
    version = release['tag_name'][1:]
    def asset(name): return assets[name]
    updates = {}
    def write(path, text): updates[path] = text
    def reversion(text, old):
        if tuple(map(int, old.split('.'))) > tuple(map(int, version.split('.'))):
            raise ValueError(f'Refusing downgrade from {old} to {version}')
        return text.replace(old, version)
    w = root / 'packaging/winget/manifests/k/KittyTune/KittyTune'
    if w.is_dir():
        versions = [p for p in w.iterdir() if p.is_dir() and re.fullmatch(r'\d+\.\d+\.\d+', p.name)]
        previous = max(versions, key=lambda p: tuple(map(int, p.name.split('.'))))
        if properties is None or tuple(map(int, properties['ProductVersion'].split('.'))) not in (tuple(map(int, version.split('.'))), (*map(int, version.split('.')), 0)):
            raise ValueError('MSI ProductVersion does not match the release')
        for path in previous.glob('*.yaml'):
            text = reversion(path.read_text(), previous.name)
            if path.name.endswith('.installer.yaml'):
                text = replace_one(text, r'^(\s*DisplayVersion: )[^\n]+$', lambda m:m[1]+properties['ProductVersion'])
                text = replace_one(text, r'^(\s*InstallerSha256: )[0-9A-Fa-f]+$', rf'\g<1>{asset(f"KittyTune-{version}-x64.msi")["sha256"].upper()}')
                text, count = re.subn(r"(ProductCode: )'\{[^']+\}'", lambda m: m[1]+"'"+properties['ProductCode']+"'", text)
                if count != 2: raise ValueError('Unexpected WinGet ProductCode fields')
                text = replace_one(text, r"^(\s*UpgradeCode: )'[^']+'$", lambda m: m[1]+"'"+properties['UpgradeCode']+"'")
            write(w/version/path.name, text)
    path = root/'packaging/scoop/bucket/kittytune.json'
    if path.exists():
        data = json.loads(path.read_text()); old = data['version']; reversion('', old)
        data['version'] = version
        data['checkver'] = {
            'url': f'https://api.github.com/repos/{REPO}/releases?per_page=100',
            'script': [
                '$releases = $page | ConvertFrom-Json',
                "$release = $releases | Where-Object { !$_.draft -and !$_.prerelease -and $_.tag_name -match '^v[0-9]+\\.[0-9]+\\.[0-9]+$' } | Sort-Object { [version]($_.tag_name.Substring(1)) } -Descending | Select-Object -First 1",
                "if (!$release) { throw 'No stable KittyTune release found' }",
                '$release.tag_name.Substring(1)',
            ],
            'regex': '([0-9]+\\.[0-9]+\\.[0-9]+)',
        }
        a = asset(f'KittyTune-{version}-Windows-Portable-x64.zip')
        data['architecture']['64bit'].update(url=a['browser_download_url'], hash=a['sha256'])
        if isinstance(data.get('license'), dict): data['license']['url'] = reversion(data['license']['url'], old)
        write(path, json.dumps(data, indent=4)+'\n')
    path = root/'packaging/chocolatey/kittytune.nuspec'
    if path.exists():
        old = re.search(r'<version>([^<]+)</version>', path.read_text())[1]
        write(path, reversion(path.read_text(), old))
        script = path.parent/'tools/chocolateyinstall.ps1'
        text = reversion(script.read_text(), old)
        text = replace_one(text, r"^(\s*checksum64\s*=\s*)'[0-9a-fA-F]+'$", lambda m:m[1]+"'"+asset(f'KittyTune-{version}-x64.msi')['sha256']+"'")
        if properties is None or tuple(map(int, properties['ProductVersion'].split('.'))) not in (tuple(map(int, version.split('.'))), (*map(int, version.split('.')), 0)): raise ValueError('MSI ProductVersion mismatch')
        write(script, text)
        uninstall = path.parent/'tools/chocolateyuninstall.ps1'
        # Uninstall-ChocolateyPackage supplies /x for MSI packages. Normalize
        # legacy scripts too, so refreshes cannot produce a duplicate switch.
        text = replace_one(uninstall.read_text(), r"(-SilentArgs ')(?:/x\s+)?\{[0-9A-Fa-f-]+\}", lambda m:m[1]+properties['ProductCode'])
        write(uninstall, text)
    path = root/'packaging/homebrew/Casks/kittytune.rb'
    if path.exists():
        old = re.search(r'version "([^"]+)"', path.read_text())[1]
        text = reversion(path.read_text(), old)
        for field, arch in [('sha256 arm', 'arm64'), ('intel', 'x64')]:
            text = replace_one(text, rf'({field}:\s*)"[0-9a-fA-F]+"', lambda m:m[1]+'"'+asset(f'KittyTune-{version}-{arch}.dmg')['sha256']+'"')
        write(path, text)
    path = root/'packaging/pacstall/kittytune-deb.pacscript'
    if path.exists():
        old = re.search(r'pkgver="([^"]+)"', path.read_text())[1]; text = reversion(path.read_text(), old)
        for arch in ['amd64', 'arm64']:
            text = replace_one(text, rf"^(sha256sums_{arch}=\(')[^']+('\))$", lambda m:m[1]+asset(f'kitty-tune_{version}_{arch}.deb')['sha256']+m[2])
        package_names = set()
        for arch in ['amd64', 'arm64']:
            fields = dict(line.split(': ', 1) for line in subprocess.check_output(['dpkg-deb', '-f', str(asset(f'kitty-tune_{version}_{arch}.deb')['path']), 'Package', 'Version', 'Architecture'], text=True).splitlines())
            actual = fields['Package']
            if fields['Version'] != version or fields['Architecture'] != arch: raise ValueError('Debian version or architecture mismatch')
            if actual not in ('kitty-tune', 'kittytune'): raise ValueError('Debian package identity changed unexpectedly')
            package_names.add(actual)
        if len(package_names) != 1: raise ValueError('Debian package names differ by architecture')
        actual = package_names.pop()
        text = replace_one(text, r'^gives="[^"]+"$', f'gives="{actual}"')
        text = replace_one(text, r'^breaks=\([^\n]*\)$', 'breaks=("kitty-tune" "kittytune")')
        write(path, text)
    if not updates:
        raise ValueError('No supported package definitions found; merge the packaging branches first')
    return updates

def apply(updates):
    for path, text in updates.items():
        path.parent.mkdir(parents=True, exist_ok=True)
        with tempfile.NamedTemporaryFile(mode='w', encoding='utf-8', dir=path.parent, delete=False) as handle:
            temporary = Path(handle.name)
            try:
                handle.write(text); handle.close(); os.replace(temporary, path)
            finally:
                temporary.unlink(missing_ok=True)

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=Path(__file__).resolve().parents[2])
    parser.add_argument('--release-json', type=Path)
    parser.add_argument('--tag')
    parser.add_argument('--assets-dir', type=Path, required=True)
    parser.add_argument('--download', action='store_true')
    parser.add_argument('--msiinfo', default='msiinfo')
    parser.add_argument('--write', action='store_true', help='Apply the prepared changes; otherwise show a dry run')
    args = parser.parse_args()
    if args.tag and not TAG.fullmatch(args.tag): parser.error('Invalid tag')
    if args.release_json:
        release = json.loads(args.release_json.read_text())
    elif args.tag:
        release = get_json(f'https://api.github.com/repos/{REPO}/releases/tags/{args.tag}')
    else:
        release = stable_release(get_json(f'https://api.github.com/repos/{REPO}/releases?per_page=100'))
    v = release['tag_name'][1:]
    names = {f'KittyTune-{v}-x64.msi', f'KittyTune-{v}-Windows-Portable-x64.zip', f'KittyTune-{v}-arm64.dmg', f'KittyTune-{v}-x64.dmg', f'kitty-tune_{v}_amd64.deb', f'kitty-tune_{v}_arm64.deb'}
    assets = checked_assets(release, names, args.assets_dir, args.download)
    properties = msi_properties(assets[f'KittyTune-{v}-x64.msi']['path'], args.msiinfo)
    updates = plan(args.root.resolve(), release, assets, properties)
    for path in sorted(updates): print(path.relative_to(args.root.resolve()))
    if args.write: apply(updates)
    print(('Updated' if args.write else 'Dry run: would update'), len(updates), 'files for', release['tag_name'])

if __name__ == '__main__': main()
