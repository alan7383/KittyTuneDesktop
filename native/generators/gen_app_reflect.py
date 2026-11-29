import json, os, re, sys, zipfile
from classinfo import read as read_class
jar, outdir = sys.argv[1:3]
shipped_as_files = {'fonts/kittytune_flex.ttf'}
with zipfile.ZipFile(jar) as archive:
    entries = archive.namelist()
    infos = {}
    retrofit = set()
    for name in entries:
        if not name.startswith('com/alananasss/') or not name.endswith('.class'):
            continue
        data = archive.read(name)
        try:
            infos[name[:-6]] = read_class(data)
        except Exception:
            pass
        if b'Lretrofit2/http/' in data:
            retrofit.add(name[:-6].replace('/', '.'))

    def is_jna(cls, seen=()):
        info = infos.get(cls)
        if not info or not info['is_interface']:
            return False
        return any(parent and (parent.startswith('com/sun/jna/') or
                   (parent not in seen and is_jna(parent, seen + (cls,))))
                   for parent in info['interfaces'])

    jna_proxies = sorted(c.replace('/', '.') for c in infos if is_jna(c))
    names = []
    proxies = []
    for name in entries:
        if not name.endswith('.class') or not name.startswith('com/alananasss/'):
            continue
        cls = name[:-6].replace('/', '.')
        if re.search(r'\$\d', cls) or 'ComposableSingletons' in cls or '$lambda' in cls:
            continue
        names.append(cls)
        if cls in retrofit:
            proxies.append(cls)
    resources = sorted(n for n in entries if not n.endswith(('.class', '/')) and
                       not n.startswith('META-INF/') and n not in shipped_as_files)
metadata = {'reflection': [
    dict({'type': c, 'allDeclaredFields': True, 'allDeclaredConstructors': True,
          'unsafeAllocated': True}, **({'allDeclaredMethods': True} if c in proxies else {}))
    for c in names
] + [{'type': {'proxy': [c]}} for c in proxies + jna_proxies],
    'resources': [{'glob': resource} for resource in resources]}
os.makedirs(outdir, exist_ok=True)
with open(os.path.join(outdir, 'reachability-metadata.json'), 'w') as output:
    json.dump(metadata, output, indent=1)
print(len(names), 'classes', len(resources), 'resources', len(proxies), 'retrofit proxies,', len(jna_proxies), 'JNA proxies')
