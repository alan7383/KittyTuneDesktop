#!/usr/bin/env python3
"""Deterministic package maintenance. Python/OS tools only; no model or AI service."""
import argparse
import base64
import datetime
import json
import os
from pathlib import Path
import plistlib
import re
import shutil
import struct
import subprocess
import urllib.parse
import xml.etree.ElementTree as ET
import zipfile

import refresh

PATHS = {
    'scoop': 'packaging/scoop/bucket/kittytune.json',
    'chocolatey': 'packaging/chocolatey/kittytune.nuspec',
    'homebrew': 'packaging/homebrew/Casks/kittytune.rb',
    'pacstall': 'packaging/pacstall/kittytune-deb.pacscript',
    'nixpkgs': 'packaging/nixpkgs/pkgs/by-name/ki/kittytune-bin/package.nix',
    'snap': 'packaging/snap/snapcraft.yaml',
    'appstream': 'packaging/appstream/io.github.alan7383.KittyTuneDesktop.metainfo.xml',
}
WINGET = 'packaging/winget/manifests/k/KittyTune/KittyTune'
VERSION = re.compile(r'\d+\.\d+\.\d+\Z')


def version_key(value):
    if not VERSION.fullmatch(value):
        raise ValueError('Unsupported package version: ' + value)
    return tuple(map(int, value.split('.')))


def one(text, pattern):
    matches = re.findall(pattern, text, re.MULTILINE)
    if len(matches) != 1:
        raise ValueError('Expected exactly one version field: ' + pattern)
    return matches[0]


def versions(root):
    result = {}
    directory = root / WINGET
    if directory.is_dir():
        existing = [p.name for p in directory.iterdir() if p.is_dir() and VERSION.fullmatch(p.name)]
        if not existing:
            raise ValueError('WinGet directory has no versioned manifest set')
        result['winget'] = max(existing, key=version_key)
    for package, relative in PATHS.items():
        path = root / relative
        if not path.is_file():
            continue
        text = path.read_text()
        if package == 'scoop':
            value = json.loads(text)['version']
        elif package == 'appstream':
            releases = ET.fromstring(text).findall('./releases/release')
            value = max((r.attrib['version'] for r in releases), key=version_key)
        else:
            patterns = {
                'chocolatey': r'<version>([^<]+)</version>',
                'homebrew': r'^\s*version "([^"]+)"$',
                'pacstall': r'^pkgver="([^"]+)"$',
                'nixpkgs': r'^\s*version = "([^"]+)";$',
                'snap': r"^version: '([^']+)'$",
            }
            value = one(text, patterns[package])
        version_key(value)
        result[package] = value
    return result


def required_assets(packages, version):
    names = set()
    if packages & {'winget', 'chocolatey'}:
        names.add(f'KittyTune-{version}-x64.msi')
    if 'scoop' in packages:
        names.add(f'KittyTune-{version}-Windows-Portable-x64.zip')
    if 'homebrew' in packages:
        names.update(f'KittyTune-{version}-{a}.dmg' for a in ('arm64', 'x64'))
    if packages & {'pacstall', 'snap'}:
        names.update(f'kitty-tune_{version}_{a}.deb' for a in ('amd64', 'arm64'))
    if 'nixpkgs' in packages:
        names.update(f'KittyTune-{version}-{a}.AppImage' for a in ('x86_64', 'aarch64'))
    return names


def command(args):
    return subprocess.check_output(list(map(str, args)), timeout=120)


def validate_payloads(root, packages, version, assets, sevenzip=None):
    if 'scoop' in packages:
        file = assets[f'KittyTune-{version}-Windows-Portable-x64.zip']['path']
        with zipfile.ZipFile(file) as archive:
            info = archive.getinfo('KittyTune/version.txt')
            if info.file_size > 128 or archive.read(info).decode().strip() != version:
                raise ValueError('Portable ZIP version/layout changed')
            with archive.open('KittyTune/KittyTune.exe') as executable:
                header = executable.read(4096)
            if header[:2] != b'MZ' or len(header) < 64:
                raise ValueError('Portable ZIP has no Windows executable')
            offset = struct.unpack('<I', header[60:64])[0]
            if (header[offset:offset+4] != b'PE\0\0'
                    or header[offset+4:offset+6] != b'\x64\x86'):
                raise ValueError('Portable executable architecture changed')
    if packages & {'pacstall', 'snap'}:
        names = set()
        for arch in ('amd64', 'arm64'):
            file = assets[f'kitty-tune_{version}_{arch}.deb']['path']
            output = command(['dpkg-deb', '-f', file, 'Package', 'Version', 'Architecture']).decode()
            fields = dict(line.split(': ', 1) for line in output.splitlines())
            if fields['Version'] != version or fields['Architecture'] != arch:
                raise ValueError('Debian version/architecture changed unexpectedly')
            if fields['Package'] not in ('kitty-tune', 'kittytune'):
                raise ValueError('Debian package identity changed')
            names.add(fields['Package'])
            if 'snap' in packages:
                listing = command(['dpkg-deb', '--contents', file]).decode()
                if not any(line.endswith('./opt/KittyTune/KittyTune') for line in listing.splitlines()):
                    raise ValueError('Snap payload path changed; review its launcher')
        if len(names) != 1:
            raise ValueError('Debian identities differ by architecture')
    if 'nixpkgs' in packages:
        for arch, machine in (('x86_64', 62), ('aarch64', 183)):
            with assets[f'KittyTune-{version}-{arch}.AppImage']['path'].open('rb') as file:
                header = file.read(20)
            if (header[:6] != b'\x7fELF\x02\x01' or len(header) < 20
                    or struct.unpack('<H', header[18:20])[0] != machine):
                raise ValueError('AppImage architecture mismatch: ' + arch)
    if 'homebrew' in packages:
        sevenzip = sevenzip or shutil.which('7zz') or shutil.which('7z')
        if not sevenzip:
            raise FileNotFoundError('Install full 7-Zip (7zz or 7z) to inspect DMG metadata')
        cask = (root / PATHS['homebrew']).read_text()
        minimums = {'monterey': (12, 0), 'ventura': (13, 0), 'sonoma': (14, 0),
                    'sequoia': (15, 0), 'tahoe': (26, 0)}
        declared = one(cask, r'^\s*depends_on macos: :([a-z]+)$')
        if declared not in minimums:
            raise ValueError('Unknown cask OS requirement; review manually')
        for arch in ('arm64', 'x64'):
            file = assets[f'KittyTune-{version}-{arch}.dmg']['path']
            listing = command([sevenzip, 'l', '-slt', file]).decode()
            members = [line[7:] for line in listing.splitlines() if line.startswith('Path = ')]
            plist = [p for p in members if re.fullmatch(r'(?:[^/]+/)?KittyTune\.app/Contents/Info\.plist', p)]
            if len(plist) != 1:
                raise ValueError('Unexpected DMG app layout')
            info = plistlib.loads(command([sevenzip, 'e', '-so', file, plist[0]]))
            if (info.get('CFBundleIdentifier') != 'com.alananasss.kittytune'
                    or info.get('CFBundleShortVersionString') != version):
                raise ValueError('DMG app identity or version changed')
            actual = tuple(map(int, info['LSMinimumSystemVersion'].split('.')))
            actual = (actual + (0, 0))[:2]
            if actual > minimums[declared]:
                raise ValueError('DMG minimum macOS increased; review cask requirements')


def plan(root, release, assets, current, properties=None):
    version = release['tag_name'][1:]
    packages = set(current)
    for old in current.values():
        if version_key(old) > version_key(version):
            raise ValueError('Refusing to downgrade package definitions')
    base = packages & {'winget', 'scoop', 'chocolatey', 'homebrew', 'pacstall'}
    updates = refresh.plan(root, release, assets, properties) if base else {}
    if 'nixpkgs' in packages:
        path = root / PATHS['nixpkgs']
        text = refresh.replace_one(path.read_text(), r'(\bversion = ")[^"]+(";)', lambda m: m[1]+version+m[2])
        for system, arch in (('x86_64-linux', 'x86_64'), ('aarch64-linux', 'aarch64')):
            digest = assets[f'KittyTune-{version}-{arch}.AppImage']['sha256']
            sri = 'sha256-' + base64.b64encode(bytes.fromhex(digest)).decode()
            pattern = rf'({system} = \{{\s*arch = "{arch}";\s*hash = ")[^"]+(";)'
            text = refresh.replace_one(text, pattern, lambda m: m[1]+sri+m[2])
        updates[path] = text
    if 'snap' in packages:
        path = root / PATHS['snap']
        text = path.read_text().replace(current['snap'], version)
        for arch in ('amd64', 'arm64'):
            digest = assets[f'kitty-tune_{version}_{arch}.deb']['sha256']
            text = refresh.replace_one(text, rf'({arch}\) checksum=)[a-fA-F0-9]+', lambda m: m[1]+digest)
        updates[path] = text
    if 'appstream' in packages:
        path = root / PATHS['appstream']
        text = path.read_text()
        if version not in [r.attrib['version'] for r in ET.fromstring(text).findall('./releases/release')]:
            date = datetime.datetime.fromisoformat(release['published_at'].replace('Z', '+00:00')).date()
            entry = (f'    <release version="{version}" date="{date}">\n'
                     f'      <url type="details">{refresh.BASE}/releases/tag/v{version}</url>\n'
                     '    </release>\n')
            text = refresh.replace_one(text, r'(<releases>\s*\n)', lambda m: m[1]+entry)
            ET.fromstring(text)
            updates[path] = text
    changed = {}
    for path, text in updates.items():
        path.resolve().relative_to(root.resolve())
        if not path.exists() or path.read_text() != text:
            changed[path] = text
    return changed


def existing_proposal(repository, tag):
    if repository != refresh.REPO:
        raise ValueError('Automatic PR lookup is restricted to the original project')
    head = repository.split('/')[0] + ':automation/packages-' + tag
    url = f'https://api.github.com/repos/{repository}/pulls?' + urllib.parse.urlencode({'state': 'all', 'head': head})
    return refresh.get_json(url)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=Path(__file__).resolve().parents[2])
    parser.add_argument('--assets-dir', type=Path, required=True)
    parser.add_argument('--report', type=Path, required=True)
    parser.add_argument('--release-json', type=Path)
    parser.add_argument('--tag')
    parser.add_argument('--download', action='store_true')
    parser.add_argument('--write', action='store_true')
    parser.add_argument('--check-proposals', action='store_true')
    parser.add_argument('--publish', action='store_true')
    parser.add_argument('--msiinfo', default='msiinfo')
    parser.add_argument('--sevenzip', help='7-Zip executable; automatically detects 7zz or 7z')
    args = parser.parse_args()
    if args.tag and not refresh.TAG.fullmatch(args.tag):
        parser.error('Invalid stable release tag')
    root = args.root.resolve()
    release = (json.loads(args.release_json.read_text()) if args.release_json else
               refresh.get_json(f'https://api.github.com/repos/{refresh.REPO}/releases/tags/{args.tag}') if args.tag else
               refresh.stable_release(refresh.get_json(f'https://api.github.com/repos/{refresh.REPO}/releases?per_page=100')))
    tag = release.get('tag_name', '')
    if not refresh.TAG.fullmatch(tag) or release.get('draft') or release.get('prerelease'):
        raise ValueError('Only a published stable semantic release is supported')
    version = tag[1:]
    current = versions(root)
    if any(version_key(v) > version_key(version) for v in current.values()):
        raise ValueError('Refusing to downgrade package definitions')
    report = {'tag': tag, 'release_url': f'{refresh.BASE}/releases/tag/{tag}',
              'current_versions': current, 'changed_files': [], 'verified_assets': [],
              'status': 'current' if current else 'no-definitions',
              'coverage': 'Versioned definitions only; AM/AppMan and AppImageHub use upstream discovery. '
                          'Flathub and account-based store publication remain human-controlled.'}
    needed = any(v != version for v in current.values())
    if needed and args.check_proposals:
        proposals = existing_proposal(os.environ.get('GITHUB_REPOSITORY', ''), tag)
        if proposals:
            needed = False
            report.update(status='proposal-exists', proposal_url=proposals[0]['html_url'])
    if needed:
        assets = refresh.checked_assets(release, required_assets(set(current), version), args.assets_dir, args.download)
        properties = (refresh.msi_properties(assets[f'KittyTune-{version}-x64.msi']['path'], args.msiinfo)
                      if set(current) & {'winget', 'chocolatey'} else None)
        validate_payloads(root, set(current), version, assets, args.sevenzip)
        updates = plan(root, release, assets, current, properties)
        report.update(status='update' if updates else 'current',
                      changed_files=[str(p.relative_to(root)) for p in sorted(updates)],
                      verified_assets=[{'name': n, 'sha256': a['sha256'], 'size': a['size']} for n, a in sorted(assets.items())])
        if args.write:
            refresh.apply(updates)
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text(json.dumps(report, indent=2)+'\n')
    print(json.dumps(report, indent=2))
    if args.publish:
        if not args.write:
            parser.error('--publish requires --write')
        import publish_update
        publish_update.publish(root, report)


if __name__ == '__main__':
    main()
