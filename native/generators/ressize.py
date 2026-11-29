import sys
import json, zipfile, os
cp = [l.strip() for l in open(sys.argv[1] if len(sys.argv) > 1 else 'build/native/classpath.txt')]
gset = set()
for f in ['config-trim/reachability-metadata.json', 'config-app/reachability-metadata.json']:
    for r in json.load(open(f)).get('resources', []):
        if isinstance(r, dict) and r.get('glob'): gset.add(r['glob'])
sizes = []
for jar in cp:
    if not jar.endswith('.jar'): continue
    for i in zipfile.ZipFile(jar).infolist():
        if i.filename in gset: sizes.append((i.file_size, i.filename, os.path.basename(jar)[:45]))
sizes.sort(reverse=True)
print('total MB %.1f' % (sum(s for s, _, _ in sizes) / 1048576))
for s, n, j in sizes[:18]: print('%7.2f MB  %s  (%s)' % (s / 1048576, n, j))
