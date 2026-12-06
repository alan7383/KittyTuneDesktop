import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
import hashlib

spec=importlib.util.spec_from_file_location('refresh', Path(__file__).parents[1]/'refresh.py')
m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)

class RefreshTest(unittest.TestCase):
    def test_selects_highest_stable_not_latest_or_first(self):
        releases=[dict(tag_name='v1.9.0'),dict(tag_name='v3.0.0',prerelease=True),dict(tag_name='v2.0.0'),dict(tag_name='v9.0.0',draft=True)]
        self.assertEqual('v2.0.0',m.stable_release(releases)['tag_name'])
    def test_rejects_duplicate_wrong_origin_and_corrupt_assets(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/'app.zip';p.write_bytes(b'correct')
            a=dict(name='app.zip',state='uploaded',size=7,digest='sha256:'+hashlib.sha256(b'correct').hexdigest(),browser_download_url=m.BASE+'/releases/download/v2.0.0/app.zip')
            r=dict(tag_name='v2.0.0',assets=[a]);self.assertIn('app.zip',m.checked_assets(r,{'app.zip'},Path(d)))
            for assets in [[a,a],[dict(a,browser_download_url='https://example.com/app.zip')]]:
                with self.assertRaises(ValueError):m.checked_assets(dict(r,assets=assets),{'app.zip'},Path(d))
            p.write_bytes(b'corrupt')
            with self.assertRaises(ValueError):m.checked_assets(r,{'app.zip'},Path(d))
    def test_downgrade_and_late_error_do_not_write(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d);p=root/'packaging/scoop/bucket/kittytune.json';p.parent.mkdir(parents=True)
            original=json.dumps(dict(version='3.0.0'));p.write_text(original)
            with self.assertRaises(ValueError):m.plan(root,dict(tag_name='v2.0.0'),{})
            self.assertEqual(original,p.read_text())
            p.write_text(json.dumps(dict(version='1.0.0',architecture={'64bit':{}})))
            with self.assertRaises(KeyError):m.plan(root,dict(tag_name='v2.0.0'),{})
            self.assertEqual('1.0.0',json.loads(p.read_text())['version'])
    def test_scoop_keeps_autoupdate_template_and_updates_license(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d);p=root/'packaging/scoop/bucket/kittytune.json';p.parent.mkdir(parents=True)
            p.write_text(json.dumps(dict(version='1.0.0',architecture={'64bit':{}},license={'url':'release/v1.0.0/LICENSE'},autoupdate={'url':'v$version/app.zip'})))
            a=dict(browser_download_url='v2.0.0/app.zip',sha256='a'*64)
            updates=m.plan(root,dict(tag_name='v2.0.0'),{'KittyTune-2.0.0-Windows-Portable-x64.zip':a})
            data=json.loads(updates[p]);self.assertEqual('v$version/app.zip',data['autoupdate']['url']);self.assertEqual('release/v2.0.0/LICENSE',data['license']['url'])
            self.assertEqual('1.0.0',json.loads(p.read_text())['version'])

if __name__=='__main__':unittest.main()
