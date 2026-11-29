# Missing native-image registrations reported in Warn mode since the last rebuild marker, deduplicated.
# Resources are kept only if they exist in some jar (a probe for a file that does not exist is harmless)
# and are not native libraries shipped beside the executable on purpose.
import re, sys, zipfile
log = open(sys.argv[1], encoding='utf-8', errors='replace').read().splitlines()
start = max([i for i, l in enumerate(log) if '===== REBUILD' in l] or [0])
log = log[start:]
cp = [l.strip() for l in open(sys.argv[2] if len(sys.argv) > 2 else 'build/native/classpath.txt')]
existing = set()
for j in cp:
    if j.endswith('.jar'): existing.update(zipfile.ZipFile(j).namelist())
NATIVE = re.compile(r'\.(dll|so|dylib|exe|jnilib)$|^META-INF/native-image/|\.sha256$', re.I)
found = {}
for i, line in enumerate(log):
    m = re.search(r'(Missing\w*RegistrationError): (.*)', line)
    if not m: continue
    kind, msg = m.group(1), m.group(2)
    key = None
    r = re.search(r"resource (?:from module '[^']*' )?at path '([^']+)'", msg)
    if r:
        path = r.group(1).lstrip('/')
        if NATIVE.search(path) or path not in existing: continue
        key = ('resource', path)
    else:
        what = re.sub(r'To allow this operation.*', '', msg).strip()
        key = (kind.replace('Missing', '').replace('RegistrationError', ''), what[:200])
    if key in found: found[key]['count'] += 1; continue
    ctx = [l.strip() for l in log[i + 1:i + 40] if l.strip().startswith('at ') and 'com.oracle.svm' not in l and 'java.base' not in l][:4]
    found[key] = {'count': 1, 'ctx': ctx}
print(len(found), 'distinct missing registrations')
for (kind, what), v in sorted(found.items()):
    print(f'[{kind}] x{v["count"]} {what}')
    for c in v['ctx']: print('      ', c[:170])
