import base64
import hashlib
import io
import json
import os
from pathlib import Path
import plistlib
import sys
import subprocess
import tempfile
import unittest
from unittest.mock import patch, Mock

sys.path.insert(0, str(Path(__file__).parents[1]))
import auto_update as updater
import publish_update
import refresh


class AutomaticUpdateTest(unittest.TestCase):
    def fixtures(self, root):
        examples = {
            'nixpkgs': 'version = "1.0.0";\nx86_64-linux = {\n arch = "x86_64";\n hash = "sha256-old";\n};\naarch64-linux = {\n arch = "aarch64";\n hash = "sha256-old";\n};\n',
            'snap': "version: '1.0.0'\ngrade: devel\namd64) checksum="+'0'*64+" ;;\narm64) checksum="+'0'*64+" ;;\nsource: https://github.com/alan7383/KittyTuneDesktop/releases/download/v1.0.0/app.deb\n",
            'appstream': '<component><screenshots><image>https://example.test/v1.0.0/image.png</image></screenshots>\n<releases>\n<release version="1.0.0" date="2020-01-01"/>\n</releases></component>',
        }
        for package, text in examples.items():
            path = root / updater.PATHS[package]
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text)
        return {root/updater.PATHS[p]: text for p, text in examples.items()}

    def assets(self):
        names = updater.required_assets({'nixpkgs', 'snap'}, '2.0.0')
        return {name: {'sha256': hashlib.sha256(name.encode()).hexdigest()} for name in names}

    def test_multiarchitecture_updates_and_release_history_are_idempotent(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            original = self.fixtures(root)
            release = {'tag_name': 'v2.0.0', 'published_at': '2026-12-05T12:00:00Z'}
            assets = self.assets()
            updates = updater.plan(root, release, assets, updater.versions(root))
            self.assertEqual(3, len(updates))
            xml = updates[root/updater.PATHS['appstream']]
            self.assertIn('version="2.0.0" date="2026-12-05"', xml)
            self.assertIn('version="1.0.0" date="2020-01-01"', xml)
            self.assertIn('https://example.test/v1.0.0/image.png', xml)
            digest = assets['KittyTune-2.0.0-aarch64.AppImage']['sha256']
            self.assertIn('sha256-'+base64.b64encode(bytes.fromhex(digest)).decode(),
                          updates[root/updater.PATHS['nixpkgs']])
            self.assertIn('grade: devel', updates[root/updater.PATHS['snap']])
            self.assertEqual(original, {p: p.read_text() for p in original})
            refresh.apply(updates)
            self.assertEqual({'nixpkgs':'2.0.0','snap':'2.0.0','appstream':'2.0.0'}, updater.versions(root))
            self.assertEqual({}, updater.plan(root, release, assets, updater.versions(root)))

    def test_downgrades_leave_every_definition_untouched(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            original = self.fixtures(root)
            with self.assertRaisesRegex(ValueError, 'downgrade'):
                updater.plan(root, {'tag_name':'v0.9.0'}, {}, updater.versions(root))
            self.assertEqual(original, {p: p.read_text() for p in original})

    def test_partial_installations_only_require_their_assets(self):
        self.assertEqual(set(), updater.required_assets({'appstream'}, '2.0.0'))
        self.assertEqual({'KittyTune-2.0.0-Windows-Portable-x64.zip'},
                         updater.required_assets({'scoop'}, '2.0.0'))
        self.assertEqual(8, len(updater.required_assets(set(updater.PATHS)|{'winget'}, '2.0.0')))

    def test_current_version_never_downloads_assets(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            path = root/updater.PATHS['scoop']
            path.parent.mkdir(parents=True)
            path.write_text('{"version":"2.0.0"}')
            release = root/'release.json'
            release.write_text('{"tag_name":"v2.0.0"}')
            report = root/'report.json'
            args = ['auto_update.py','--root',str(root),'--assets-dir',str(root/'assets'),
                    '--release-json',str(release),'--report',str(report)]
            with patch.object(sys, 'argv', args), patch.object(refresh, 'checked_assets') as download:
                updater.main()
                download.assert_not_called()
            self.assertEqual('current', json.loads(report.read_text())['status'])

    def test_metadata_token_is_not_attached_to_other_hosts(self):
        requests = []
        def response(request, **kwargs):
            requests.append(request)
            return io.BytesIO(b'{}')
        with patch.dict(os.environ, {'GITHUB_TOKEN':'fixture-token'}), \
             patch.object(refresh.urllib.request, 'urlopen', side_effect=response):
            refresh.get_json('https://api.github.com/repos/alan7383/KittyTuneDesktop/releases')
            refresh.get_json('https://example.test/public.json')
        self.assertEqual('Bearer fixture-token', requests[0].get_header('Authorization'))
        self.assertIsNone(requests[1].get_header('Authorization'))

    def test_new_mac_os_requirement_stops_before_writing(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            path = root/updater.PATHS['homebrew']
            path.parent.mkdir(parents=True)
            path.write_text('depends_on macos: :monterey\n')
            info = plistlib.dumps({'CFBundleIdentifier':'com.alananasss.kittytune',
                                  'CFBundleShortVersionString':'2.0.0',
                                  'LSMinimumSystemVersion':'13.0'})
            def command(args):
                return (b'Path = Volume/KittyTune.app/Contents/Info.plist\n'
                        if args[1]=='l' else info)
            assets = {f'KittyTune-2.0.0-{a}.dmg': {'path':Path(a+'.dmg')} for a in ('arm64','x64')}
            with patch.object(updater, 'command', side_effect=command):
                with self.assertRaisesRegex(ValueError, 'minimum macOS'):
                    updater.validate_payloads(root, {'homebrew'}, '2.0.0', assets, sevenzip='fixture-7zip')
            self.assertEqual('depends_on macos: :monterey\n', path.read_text())


class PublishUpdateTest(unittest.TestCase):
    report = {'status':'update','tag':'v2.0.0','changed_files':['packaging/scoop/bucket/kittytune.json'],
              'release_url':refresh.BASE+'/releases/tag/v2.0.0'}

    def test_fork_cannot_publish_automatic_pr(self):
        with patch.dict(os.environ, {'GITHUB_REPOSITORY':'ilgiova237/KittyTuneDesktop'}), \
             patch.object(publish_update, 'run') as command:
            with self.assertRaisesRegex(ValueError, 'restricted'):
                publish_update.publish(Path('.'), self.report)
            command.assert_not_called()

    def test_existing_pr_prevents_all_git_mutations(self):
        response = Mock(stdout='[{"html_url":"https://github.com/alan7383/KittyTuneDesktop/pull/42"}]')
        with patch.dict(os.environ, {'GITHUB_REPOSITORY':refresh.REPO}), \
             patch.object(publish_update, 'run', return_value=response) as command:
            publish_update.publish(Path('.'), self.report)
        self.assertEqual(1, command.call_count)
        self.assertEqual('gh', command.call_args.args[0][0])

    def test_unrelated_staged_files_are_never_committed(self):
        with tempfile.TemporaryDirectory() as directory:
            calls = []
            def command(args, cwd, check=True):
                calls.append(args)
                return Mock(stdout='[]' if args[0]=='gh' else
                            'https://github.com/alan7383/KittyTuneDesktop' if args[1:4]==['remote','get-url','origin'] else
                            'packaging/scoop/bucket/kittytune.json\nunrelated.txt\n' if args[1:3]==['diff','--cached'] else '')
            with patch.dict(os.environ, {'GITHUB_REPOSITORY':refresh.REPO}), \
                 patch.object(publish_update, 'run', side_effect=command):
                with self.assertRaisesRegex(ValueError, 'Staged files differ'):
                    publish_update.publish(Path(directory), self.report)
            self.assertFalse(any('push' in c or 'commit' in c for c in calls))

    def test_original_repo_name_cannot_disguise_a_fork_origin(self):
        calls=[]
        def command(args,cwd,check=True):
            calls.append(args)
            return Mock(stdout='[]' if args[0]=='gh' else 'https://github.com/ilgiova237/KittyTuneDesktop.git')
        with patch.dict(os.environ,{'GITHUB_REPOSITORY':refresh.REPO}), \
             patch.object(publish_update,'run',side_effect=command):
            with self.assertRaisesRegex(ValueError,'Origin is not'):
                publish_update.publish(Path('.'),self.report)
        self.assertFalse(any('add' in c or 'push' in c or 'commit' in c for c in calls))

    def test_real_git_branch_and_commit_with_mocked_github_transport(self):
        with tempfile.TemporaryDirectory() as directory:
            folder=Path(directory);remote=folder/'origin.git';root=folder/'checkout'
            subprocess.run(['git','init','--bare',str(remote)],check=True,capture_output=True)
            subprocess.run(['git','init','-b','master',str(root)],check=True,capture_output=True)
            for key,value in [('user.name','Local fixture'),('user.email','fixture@example.invalid')]:
                subprocess.run(['git','config',key,value],cwd=root,check=True)
            path=root/self.report['changed_files'][0];path.parent.mkdir(parents=True)
            path.write_text('old metadata')
            subprocess.run(['git','add','.'],cwd=root,check=True)
            subprocess.run(['git','commit','-m','Local fixture only'],cwd=root,check=True,capture_output=True)
            subprocess.run(['git','remote','add','origin',str(remote)],cwd=root,check=True)
            subprocess.run(['git','push','origin','master'],cwd=root,check=True,capture_output=True)
            path.write_text('verified new metadata')
            real_run=publish_update.run;github=[]
            def command(args,cwd,check=True):
                if args[:4]==['git','remote','get-url','origin']:
                    return Mock(stdout='https://github.com/alan7383/KittyTuneDesktop.git')
                if args[0]=='gh':
                    github.append(args)
                    if args[1]=='api':return Mock(stdout='[]')
                    self.assertIn('--draft',args)
                    body=Path(args[args.index('--body-file')+1]).read_text()
                    self.assertIn(self.report['changed_files'][0],body)
                    self.assertIn('SHA-256',body)
                    return Mock(stdout='https://github.com/alan7383/KittyTuneDesktop/pull/42')
                return real_run(args,cwd,check)
            with patch.dict(os.environ,{'GITHUB_REPOSITORY':refresh.REPO,'PACKAGE_UPDATE_BASE':'master'}), \
                 patch.object(publish_update,'run',side_effect=command):
                publish_update.publish(root,self.report)
            author=subprocess.check_output(['git','--git-dir',str(remote),'log','-1','--format=%an',
                                            'refs/heads/automation/packages-v2.0.0'],text=True).strip()
            self.assertEqual('github-actions[bot]',author)
            self.assertEqual(2,len(github))
            master=subprocess.check_output(['git','--git-dir',str(remote),'show',
                                            'master:'+self.report['changed_files'][0]],text=True)
            self.assertEqual('old metadata',master)


if __name__ == '__main__':
    unittest.main()
