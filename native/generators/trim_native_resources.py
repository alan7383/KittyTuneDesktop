# Moves native libraries out of the image: they are written next to the executable instead of being
# embedded as byte[] in the image heap (which Windows charges as private memory).
import json, os, shutil, sys, zipfile
cp = [l.strip() for l in open(sys.argv[1])]
src, dst, outdir = sys.argv[2], sys.argv[3], sys.argv[4]
d = json.load(open(os.path.join(src, 'reachability-metadata.json')))
keep, moved = [], []
for r in d.get('resources', []):
    g = r.get('glob') if isinstance(r, dict) else None
    if g and g.lower().endswith(('.dll', '.so', '.dylib', '.exe')) and '/' in g and not g.startswith('native/'):
        moved.append(g)
    elif g in ('fonts/kittytune_flex.ttf',):
        pass  # shipped as a file, see BundledFontFile
    else:
        keep.append(r)
d['resources'] = keep
os.makedirs(dst, exist_ok=True)
json.dump(d, open(os.path.join(dst, 'reachability-metadata.json'), 'w'), indent=1)
want = set(moved)
for jar in cp:
    if not jar.endswith('.jar'): continue
    z = zipfile.ZipFile(jar)
    for n in z.namelist():
        if n in want:
            with z.open(n) as f, open(os.path.join(outdir, os.path.basename(n)), 'wb') as o: shutil.copyfileobj(f, o)
print(len(moved), 'native libraries moved next to the executable')
