#!/usr/bin/env python3
"""Assemble a disposable metadata fixture from the tested packaging branches."""
import argparse
from pathlib import Path
import re
import subprocess
import sys

sys.path.insert(0, str(Path(__file__).parents[1]))
import auto_update


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    root = args.output.resolve()
    if root.exists() and any(root.iterdir()):
        raise ValueError('Fixture output must be empty')
    root.mkdir(parents=True, exist_ok=True)
    sources = {package: [path] for package, path in auto_update.PATHS.items()}
    sources['chocolatey'] += ['packaging/chocolatey/tools/chocolateyinstall.ps1',
                              'packaging/chocolatey/tools/chocolateyuninstall.ps1']
    sources['winget'] = [auto_update.WINGET+'/2.0.0/KittyTune.KittyTune'+suffix+'.yaml'
                         for suffix in ('', '.installer', '.locale.en-US')]
    for package, paths in sources.items():
        for relative in paths:
            data = subprocess.check_output(['git', 'show', 'refs/remotes/origin/packaging/'+package+':'+relative], text=True)
            path = root/relative
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(data)
    # Deliberately older metadata in a LOCAL fixture, never a published commit.
    # Its purpose is to exercise a complete verified 1.9-to-2.0 refresh.
    current = auto_update.versions(root)
    for package, version in current.items():
        if package == 'winget':
            for path in (root/auto_update.WINGET/'2.0.0').glob('*.yaml'):
                target = path.parent.parent/'1.9.0'/path.name
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_text(path.read_text().replace('2.0.0', '1.9.0'))
                path.unlink()
            (root/auto_update.WINGET/'2.0.0').rmdir()
        else:
            path = root/auto_update.PATHS[package]
            text = path.read_text().replace(version, '1.9.0')
            if package == 'appstream':
                text = re.sub(r'<releases>.*?</releases>',
                              '<releases>\n    <release version="1.9.0" date="2026-12-01"/>\n  </releases>',
                              text, flags=re.DOTALL)
            path.write_text(text)
    assert set(auto_update.versions(root)) == set(auto_update.PATHS)|{'winget'}
    print('Prepared eight-format local integration fixture:', root)


if __name__ == '__main__':
    main()
