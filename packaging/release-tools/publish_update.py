#!/usr/bin/env python3
"""Open one ordinary, bot-authored update PR in the original app repository."""
import json
import os
from pathlib import Path
import subprocess
import tempfile

import refresh


def run(args, cwd, check=True):
    result = subprocess.run(args, cwd=cwd, check=False, text=True, capture_output=True, timeout=120)
    if check and result.returncode:
        raise RuntimeError(result.stderr.strip() or 'Command failed: '+args[0])
    return result


def publish(root, report):
    if report['status'] != 'update' or not report['changed_files']:
        return
    repository = os.environ.get('GITHUB_REPOSITORY', '')
    if repository != refresh.REPO:
        raise ValueError('Publishing update PRs is restricted to ' + refresh.REPO)
    if not refresh.TAG.fullmatch(report['tag']):
        raise ValueError('Invalid update tag')
    branch = 'automation/packages-' + report['tag']
    owner = repository.split('/')[0]
    query = ['gh', 'api', '--method', 'GET', 'repos/'+repository+'/pulls',
             '-f', 'state=all', '-f', 'head='+owner+':'+branch]
    existing = json.loads(run(query, root).stdout)
    if existing:
        print('Update PR already exists:', existing[0]['html_url'])
        return
    origin = run(['git', 'remote', 'get-url', 'origin'], root).stdout.strip().removesuffix('.git')
    if origin not in ('https://github.com/'+repository, 'git@github.com:'+repository,
                      'ssh://git@github.com/'+repository):
        raise ValueError('Origin is not the original application repository')
    base = os.environ.get('PACKAGE_UPDATE_BASE', 'master')
    run(['git', 'check-ref-format', '--branch', base], root)
    head = run(['git', 'rev-parse', 'HEAD'], root).stdout.strip()
    base_head = run(['git', 'rev-parse', '--verify', 'refs/remotes/origin/'+base], root).stdout.strip()
    if head != base_head:
        raise ValueError('Publish from the checked-out default branch, not an unmerged feature branch')
    paths = report['changed_files']
    for relative in paths:
        path = Path(relative)
        if path.is_absolute() or '..' in path.parts or not relative.startswith('packaging/'):
            raise ValueError('Refusing to stage an unexpected path: ' + relative)
        (root/path).resolve().relative_to(root.resolve())
    # Stage only the exact validated outputs, never incidental workspace changes.
    run(['git', 'add', '--', *paths], root)
    staged = set(run(['git', 'diff', '--cached', '--name-only'], root).stdout.splitlines())
    if staged != set(paths):
        raise ValueError('Staged files differ from the verified update report')
    tree = run(['git', 'write-tree'], root).stdout.strip()
    remote = run(['git', 'ls-remote', '--heads', 'origin', 'refs/heads/'+branch], root).stdout.strip()
    if remote:
        run(['git', 'fetch', 'origin', 'refs/heads/'+branch], root)
        remote_tree = run(['git', 'rev-parse', 'FETCH_HEAD^{tree}'], root).stdout.strip()
        if remote_tree != tree:
            raise ValueError('Existing update branch differs; leaving it untouched for human review')
    else:
        run(['git', '-c', 'user.name=github-actions[bot]',
             '-c', 'user.email=41898282+github-actions[bot]@users.noreply.github.com',
             'commit', '-m', 'chore(packaging): update to '+report['tag']], root)
        # No force push. A concurrently created branch fails safely.
        run(['git', 'push', 'origin', 'HEAD:refs/heads/'+branch], root)
    body = ('Update versioned package definitions for '+report['release_url']+'.\n\n'
            'This PR was produced by the deterministic Python package updater; it uses no LLM services.\n\n'
            'Validation: upstream asset URL, upload-state, size and SHA-256 checks; '
            'MSI identity/scope; Debian architecture/identity; AppImage architecture and DMG metadata where applicable.\n\n'
            'Changed files:\n'+''.join('- '+p+'\n' for p in paths)+
            '\nTarget-platform installation/audio/OAuth checks still require review for the new binaries. '
            'No external catalog publication or merge is performed. CI triggered by GITHUB_TOKEN may require approval.\n')
    with tempfile.NamedTemporaryFile(mode='w', suffix='.md', delete=False) as file:
        file.write(body)
        name = file.name
    try:
        result = run(['gh', 'pr', 'create', '--repo', repository, '--base', base,
                      '--head', branch, '--title', 'Update package definitions to '+report['tag'],
                      '--body-file', name, '--draft'], root)
        print(result.stdout.strip())
    finally:
        Path(name).unlink(missing_ok=True)
