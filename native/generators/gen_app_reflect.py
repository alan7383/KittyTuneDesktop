# App classes that actually need reflection (Gson DTOs, Retrofit/JNA/D-Bus types, Serializable,
# @Serializable, and explicit reflective hooks), filtered cleanly for target OS.
import json, os, re, struct, sys, zipfile
from classinfo import read as read_class

jar, outdir = sys.argv[1], sys.argv[2]
target_os = sys.argv[3].lower() if len(sys.argv) > 3 else 'all'
is_linux = target_os in ('all', 'linux')
# Shipped beside the executable and opened as files (see BundledFontFile).
SHIPPED_AS_FILES = {'fonts/kittytune_flex.ttf'}

NON_DTO_SUFFIXES = (
    'Kt', 'ViewModel', 'Repository', 'Manager', 'Service', 'Client', 'Screen',
    'Prefs', 'Dao', 'Database', 'Provider', 'Engine', 'Handler', 'Launcher',
    'Tab', 'Dialog', 'Content', 'Activity', 'Renderer', 'Tracker', 'Scanner',
    'Processor', 'Controller', 'Coordinator', 'Decoder', 'Playback', 'Stream',
)


def parse_signatures_and_cp(data):
    pos = 10
    count = struct.unpack('>H', data[8:10])[0]
    utf8, cp_classes = {}, {}
    i = 1
    while i < count:
        tag = data[pos]
        if tag == 1:
            n = struct.unpack('>H', data[pos + 1:pos + 3])[0]
            utf8[i] = data[pos + 3:pos + 3 + n].decode('utf-8', 'replace')
            pos += 3 + n
        elif tag in (7, 16, 19, 20):
            if tag == 7:
                cp_classes[i] = struct.unpack('>H', data[pos + 1:pos + 3])[0]
            pos += 3
        elif tag == 8:
            pos += 3
        elif tag == 15:
            pos += 4
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            pos += 5
        elif tag in (5, 6):
            pos += 9
            i += 1
        else:
            return None
        i += 1
    pos += 6
    if_count = struct.unpack('>H', data[pos:pos + 2])[0]
    pos += 2 + 2 * if_count

    def attrs(p):
        ac = struct.unpack('>H', data[p:p + 2])[0]
        p += 2
        sigs = []
        for _ in range(ac):
            aname_idx, alen = struct.unpack('>HI', data[p:p + 6])
            if utf8.get(aname_idx) == 'Signature':
                sigs.append(utf8.get(struct.unpack('>H', data[p + 6:p + 8])[0], ''))
            p += 6 + alen
        return p, sigs

    fc = struct.unpack('>H', data[pos:pos + 2])[0]
    pos += 2
    field_sigs = []
    for _ in range(fc):
        _, _, f_desc = struct.unpack('>HHH', data[pos:pos + 6])
        field_sigs.append(utf8.get(f_desc, ''))
        pos, fs = attrs(pos + 6)
        field_sigs.extend(fs)

    mc = struct.unpack('>H', data[pos:pos + 2])[0]
    pos += 2
    method_sigs = []
    for _ in range(mc):
        _, _, m_desc = struct.unpack('>HHH', data[pos:pos + 6])
        method_sigs.append(utf8.get(m_desc, ''))
        pos, ms = attrs(pos + 6)
        method_sigs.extend(ms)

    _, class_sigs = attrs(pos)
    return {
        'utf8': set(utf8.values()),
        'cp_classes': {utf8.get(idx, '') for idx in cp_classes.values()},
        'field_sigs': field_sigs,
        'method_sigs': method_sigs,
        'class_sigs': class_sigs,
    }


def is_ignored(cls):
    if (
        re.search(r'\$\d', cls)
        or 'ComposableSingletons' in cls
        or '$lambda' in cls
        or '$WhenMappings' in cls
        or '$$inlined$' in cls
        or cls.startswith('com.alananasss.kittytune.nativeimage.')
        or bool(re.match(r'^com\.alananasss\.kittytune\.R(?:\$|$)', cls))
    ):
        return True
    if not is_linux and (
        cls.startswith('org.freedesktop.dbus.')
        or cls.startswith('com.alananasss.kittytune.data.MprisService')
    ):
        return True
    return False


with zipfile.ZipFile(jar) as z:
    entries = z.namelist()
    infos = {}
    parsed = {}
    retrofit = set()
    for n in entries:
        if not n.startswith('com/alananasss/') or not n.endswith('.class'):
            continue
        data = z.read(n)
        key = n[:-6]
        try:
            infos[key] = read_class(data)
        except Exception:
            pass
        p = parse_signatures_and_cp(data)
        if p:
            parsed[key] = p
        if b'Lretrofit2/http/' in data:
            retrofit.add(key.replace('/', '.'))


def is_jna(cls, seen=()):
    info = infos.get(cls)
    if not info or not info['is_interface']:
        return False
    for itf in info['interfaces']:
        if itf and (itf.startswith('com/sun/jna/') or (itf not in seen and is_jna(itf, seen + (cls,)))):
            return True
    return False


def is_jna_callback(cls):
    info = infos.get(cls)
    if not info or info['is_interface']:
        return False
    return any(itf and itf.startswith('com/sun/jna/') for itf in info['interfaces'])


jna_proxies = sorted(c.replace('/', '.') for c in infos if is_jna(c))
jna_callbacks = {c.replace('/', '.') for c in infos if is_jna_callback(c)}

roots = set()
for key, info in infos.items():
    p = parsed.get(key)
    if not p:
        continue
    u = p['utf8']
    sup = info['super'] or ''
    ifaces = info['interfaces']
    if (
        any(x.startswith('Lcom/google/gson/annotations/') for x in u)
        or sup in ('com/google/gson/TypeAdapter', 'com/google/gson/reflect/TypeToken')
        or any(itf in ('com/google/gson/TypeAdapterFactory', 'com/google/gson/JsonDeserializer', 'com/google/gson/JsonSerializer') for itf in ifaces)
    ):
        roots.add(key)
        for s in p['class_sigs']:
            for m in re.findall(r'L(com/alananasss/[^;<]+)', s):
                roots.add(m)
    if key.replace('/', '.') in retrofit:
        roots.add(key)
        for s in p['method_sigs'] + p['class_sigs']:
            for m in re.findall(r'L(com/alananasss/[^;<]+)', s):
                roots.add(m)
    if (
        any('kotlinx/serialization' in x for x in u)
        or 'java/io/Serializable' in ifaces
        or any('org/freedesktop/dbus/' in x for x in u)
    ):
        roots.add(key)
    if 'com/google/gson/Gson' in p['cp_classes']:
        pkg = key.rsplit('/', 1)[0]
        for rc in p['cp_classes']:
            if rc.startswith(pkg + '/') or rc.startswith(key + '$'):
                base = rc.rsplit('$', 1)[-1]
                if not any(rc.endswith(sfx) for sfx in NON_DTO_SUFFIXES) and not base.endswith(NON_DTO_SUFFIXES):
                    roots.add(rc)

# Explicit runtime reflection targets (PeakLimiter reflects is*Enabled methods on AudioEffectsState).
METHOD_REFLECT = {'com.alananasss.kittytune.ui.player.AudioEffectsState'}
for c in METHOD_REFLECT | set(retrofit) | set(jna_proxies) | jna_callbacks:
    roots.add(c.replace('.', '/'))

trace_win = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'config', 'trace-windows', 'reachability-metadata.json')
if os.path.isfile(trace_win):
    with open(trace_win) as f:
        for e in json.load(f).get('reflection', []):
            t = e.get('type')
            if isinstance(t, str) and t.startswith('com.alananasss.'):
                roots.add(t.replace('.', '/'))

subclasses = {}
for key, info in infos.items():
    sup = info['super'] or ''
    if sup.startswith('com/alananasss/'):
        subclasses.setdefault(sup, []).append(key)

closure = {r for r in roots if r in infos}
queue = list(closure)
while queue:
    cur = queue.pop()
    info = infos.get(cur)
    p = parsed.get(cur)
    if not info:
        continue
    refs = []
    if info['super'] and info['super'].startswith('com/alananasss/'):
        refs.append(info['super'])
    refs.extend(subclasses.get(cur, []))
    for itf in info['interfaces']:
        if itf and itf.startswith('com/alananasss/'):
            refs.append(itf)
    if p:
        for s in p['field_sigs'] + p['class_sigs']:
            refs.extend(re.findall(r'L(com/alananasss/[^;<]+)', s))
    for r in refs:
        if r in infos and r not in closure:
            closure.add(r)
            queue.append(r)

names = sorted(c.replace('/', '.') for c in closure if not is_ignored(c.replace('/', '.')))
proxies = sorted(retrofit)

os.makedirs(outdir, exist_ok=True)


def entry_for(c):
    d = {
        'type': c,
        'allDeclaredFields': True,
        'allDeclaredConstructors': True,
        'unsafeAllocated': True,
    }
    if c in METHOD_REFLECT or c in proxies or (infos.get(c.replace('.', '/'), {}).get('access', 0) & 0x4000):
        d['allPublicMethods'] = True
    if c in proxies:
        d['allDeclaredMethods'] = True
    if c in jna_callbacks:
        d.update({'allPublicFields': True, 'allDeclaredMethods': True, 'allPublicMethods': True})
    return d


active_jna_proxies = [p for p in jna_proxies if not is_ignored(p)]
proxy_entries = [{'type': {'proxy': [c]}} for c in proxies + active_jna_proxies]
meta = {'reflection': [entry_for(c) for c in names] + proxy_entries}
res = sorted(
    n for n in entries
    if not n.endswith('.class') and not n.endswith('/') and not n.startswith('META-INF/')
    and n not in SHIPPED_AS_FILES
    and (is_linux or not n.startswith('org/freedesktop/dbus/'))
)
meta['resources'] = [{'glob': r} for r in res]
with open(os.path.join(outdir, 'reachability-metadata.json'), 'w') as out:
    json.dump(meta, out, indent=1)
print(len(names), 'classes', len(res), 'resources', len(proxies), 'retrofit proxies,', len(active_jna_proxies), 'JNA proxies,', len(jna_callbacks), 'JNA callbacks')
