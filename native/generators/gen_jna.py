# Everything JNA reaches by reflection, across every jar (the app's own interfaces and jna-platform's):
#  - library interfaces (extend com.sun.jna.Library): implemented with java.lang.reflect.Proxy by Native.load
#  - Structure subclasses: fields read and written by reflection, instances created by reflection
#  - Callback implementations: the callback method is looked up by reflection
#  - NativeMapped types (WinDef.BOOL, HWND, DWORD, every IntegerType/PointerType): JNA creates a default
#    instance through the no-arg constructor to convert arguments and return values
import json, os, sys, zipfile
from classinfo import read as read_class
cp = [l.strip() for l in open(sys.argv[1])]
infos = {}
for jar in cp:
    if not jar.endswith('.jar'): continue
    z = zipfile.ZipFile(jar)
    for n in z.namelist():
        if not n.endswith('.class') or n.startswith('META-INF/'): continue
        data = z.read(n)
        if b'com/sun/jna/' not in data and not n.startswith('com/sun/jna/'): continue
        try: infos[n[:-6]] = read_class(data)
        except Exception: pass

def ancestors(cls, seen=None):
    """Every superclass and interface of cls, transitively (cls itself included)."""
    seen = set() if seen is None else seen
    if cls in seen: return seen
    seen.add(cls)
    info = infos.get(cls)
    if info:
        for parent in [info['super']] + info['interfaces']:
            if parent: ancestors(parent, seen)
    return seen

out, counts = [], {'proxy': 0, 'structure': 0, 'callback': 0, 'mapped': 0}
for cls, info in infos.items():
    up = ancestors(cls)
    name = cls.replace('/', '.')
    if info['is_interface'] and 'com/sun/jna/Library' in up and cls != 'com/sun/jna/Library':
        out.append({"type": {"proxy": [name]}}); counts['proxy'] += 1
        out.append({"type": name, "allPublicMethods": True}); continue
    if 'com/sun/jna/Structure' in up:
        out.append({"type": name, "allDeclaredFields": True, "allPublicFields": True, "allDeclaredConstructors": True,
                    "allPublicMethods": True, "unsafeAllocated": True}); counts['structure'] += 1; continue
    if 'com/sun/jna/NativeMapped' in up or 'com/sun/jna/ByReference' in up:
        out.append({"type": name, "allDeclaredConstructors": True, "allPublicConstructors": True, "allPublicMethods": True}); counts['mapped'] += 1; continue
    if 'com/sun/jna/Callback' in up:
        out.append({"type": name, "allDeclaredMethods": True, "allPublicMethods": True, "allDeclaredConstructors": True}); counts['callback'] += 1
os.makedirs(sys.argv[2], exist_ok=True)
json.dump({"reflection": out}, open(os.path.join(sys.argv[2], 'reachability-metadata.json'), 'w'), indent=1)
print(counts)
