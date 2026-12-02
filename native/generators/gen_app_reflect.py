import json, re, sys, zipfile, os
from classinfo import read as read_class
jar, outdir = sys.argv[1], sys.argv[2]
# Shipped beside the executable and opened as files (see BundledFontFile).
SHIPPED_AS_FILES = {'fonts/kittytune_flex.ttf'}
names = []
proxies = []
# The jar is opened once and each class read once: its header feeds the JNA analysis, its bytes the Retrofit check.
with zipfile.ZipFile(jar) as z:
    entries = z.namelist()
    infos = {}
    retrofit = set()
    for n in entries:
        if not n.startswith('com/alananasss/') or not n.endswith('.class'): continue
        data = z.read(n)
        try: infos[n[:-6]] = read_class(data)
        except Exception: pass
        if b'Lretrofit2/http/' in data: retrofit.add(n[:-6].replace('/', '.'))
# JNA implements every library interface with a dynamic proxy (Native.load): find the app's interfaces that
# extend com.sun.jna.Library, directly or through another of them.
def is_jna(cls, seen=()):
    info = infos.get(cls)
    if not info or not info['is_interface']: return False
    for itf in info['interfaces']:
        if itf and (itf.startswith('com/sun/jna/') or (itf not in seen and is_jna(itf, seen + (cls,)))): return True
    return False
def is_jna_callback(cls):
    info = infos.get(cls)
    if not info or info['is_interface']: return False
    return any(itf and itf.startswith('com/sun/jna/') for itf in info['interfaces'])
jna_proxies = sorted(c.replace('/', '.') for c in infos if is_jna(c))
jna_callbacks = {c.replace('/', '.') for c in infos if is_jna_callback(c)}
for n in entries:
    if not n.endswith('.class') or not n.startswith('com/alananasss/'): continue
    cls = n[:-6].replace('/', '.')
    if re.search(r'\$\d', cls) or 'ComposableSingletons' in cls or '$lambda' in cls: continue
    # GraalVM substitutions (@TargetClass) stand for the class they replace, never for themselves: registering
    # one would register its target, and an abstract target (java.awt.Component...) cannot be unsafe-allocated.
    if cls.startswith('com.alananasss.kittytune.nativeimage.'): continue
    if cls in retrofit: proxies.append(cls)
    names.append(cls)
os.makedirs(outdir, exist_ok=True)
def entry_for(c):
    d = {"type": c, "allDeclaredFields": True, "allDeclaredConstructors": True, "unsafeAllocated": True}
    if c in proxies: d["allDeclaredMethods"] = True
    if c in jna_callbacks:
        d.update({"allPublicFields": True, "allDeclaredMethods": True, "allPublicMethods": True})
    return d
meta = {"reflection": [entry_for(c) for c in names] + [{"type": {"proxy": [c]}} for c in proxies + jna_proxies]}
res = sorted(n for n in entries if not n.endswith('.class') and not n.endswith('/') and not n.startswith('META-INF/') and n not in SHIPPED_AS_FILES)
meta["resources"] = [{"glob": r} for r in res]
with open(os.path.join(outdir, 'reachability-metadata.json'), 'w') as out:
    json.dump(meta, out, indent=1)
print(len(names), 'classes', len(res), 'resources', len(proxies), 'retrofit proxies,', len(jna_proxies), 'JNA proxies,', len(jna_callbacks), 'JNA callbacks')
