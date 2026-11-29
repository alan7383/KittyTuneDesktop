import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest
import zipfile

REPO = Path(__file__).resolve().parents[2]

class AppMetadataTest(unittest.TestCase):
    def test_models_proxies_and_resources_are_preserved(self):
        javac = Path(os.environ['JAVA_HOME']) / 'bin/javac.exe' if os.name == 'nt' else shutil.which('javac')
        if not javac or not Path(javac).is_file():
            self.skipTest('JDK required')
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            definitions = {
                'com/sun/jna/Library': 'public interface Library {}',
                'retrofit2/http/GET': 'public @interface GET { String value(); }',
                'com/alananasss/fixture/Root': 'public interface Root extends com.sun.jna.Library {}',
                'com/alananasss/fixture/Child': 'public interface Child extends Root {}',
                'com/alananasss/fixture/Api': 'public interface Api { @retrofit2.http.GET("/") String find(); }',
                'com/alananasss/fixture/Model': 'public class Model { public String title; }',
                'com/alananasss/fixture/ComposableSingletonsUi': 'public class ComposableSingletonsUi {}',
                'com/alananasss/fixture/Outer': 'public class Outer { Runnable r = new Runnable() { public void run() {} }; }',
            }
            sources = []
            for name, body in definitions.items():
                source = root / (name + '.java')
                source.parent.mkdir(parents=True, exist_ok=True)
                source.write_text('package ' + name.rsplit('/', 1)[0].replace('/', '.') + ';\n' + body)
                sources.append(str(source))
            classes = root / 'classes'
            subprocess.run([str(javac), '--release', '21', '-d', str(classes), *sources], capture_output=True, check=True)
            jar = root / 'fixture.jar'
            with zipfile.ZipFile(jar, 'w') as archive:
                for item in classes.rglob('*.class'):
                    archive.write(item, item.relative_to(classes).as_posix())
                for name in ('assets/sample.json', 'META-INF/MANIFEST.MF', 'fonts/kittytune_flex.ttf'):
                    archive.writestr(name, 'fixture')
            out = root / 'metadata'
            subprocess.run([sys.executable, str(REPO / 'native/generators/gen_app_reflect.py'), str(jar), str(out)],
                           capture_output=True, check=True)
            metadata = json.loads((out / 'reachability-metadata.json').read_text())
            entries = {entry['type']: entry for entry in metadata['reflection'] if isinstance(entry['type'], str)}
            self.assertEqual(set(entries), {'com.alananasss.fixture.' + name for name in ('Root', 'Child', 'Api', 'Model', 'Outer')})
            self.assertTrue(entries['com.alananasss.fixture.Api']['allDeclaredMethods'])
            self.assertNotIn('allDeclaredMethods', entries['com.alananasss.fixture.Model'])
            proxies = {entry['type']['proxy'][0] for entry in metadata['reflection'] if isinstance(entry['type'], dict)}
            self.assertEqual(proxies, {'com.alananasss.fixture.' + name for name in ('Root', 'Child', 'Api')})
            self.assertEqual(metadata['resources'], [{'glob': 'assets/sample.json'}])

if __name__ == '__main__':
    unittest.main()
