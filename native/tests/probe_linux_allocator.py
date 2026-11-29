import json, re, subprocess, tempfile
from pathlib import Path
repo = Path(__file__).resolve().parents[2]
source = repo/'src/main/kotlin/com/alananasss/kittytune/utils/NativeMemoryManager.kt'
old = subprocess.check_output(['git','show','a7f7bd925d7d38fe9d1311edc7e72f680014279d:'+source.relative_to(repo).as_posix()],cwd=repo,text=True)
rows = []
for name,text in (('before',old),('after',source.read_text())):
    calls = [(int(a),int(b)) for a,b in re.findall(r'libc\?\.mallopt\((-?\d+),\s*(\d+)\)',text)]
    assert len(calls)==3
    settings = '\n'.join(f'if (!mallopt({a},{b})) return 3;' for a,b in calls)
    c = r'''
#include <malloc.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
static void *slots[64];
static volatile unsigned checksum;
static void *volatile warmup;
int main(void) {
SETTINGS
warmup=malloc(32); free(warmup);
malloc_trim(0);
struct mallinfo2 start = mallinfo2();
for (int i=0;i<64;i++) {
 slots[i]=malloc(96*1024); if(!slots[i]) return 4;
 memset(slots[i],17,96*1024);
 checksum += ((unsigned char*)slots[i])[0];
}
struct mallinfo2 allocated=mallinfo2();
for (int i=0;i<63;i++) free(slots[i]);
struct mallinfo2 holes=mallinfo2();
printf("{\"mmap_threshold_id\":%d,\"trim_threshold_id\":%d,\"top_pad_id\":%d,\"new_mapped_regions\":%zu,\"retained_arena_bytes\":%zu,\"retained_mapped_bytes\":%zu}\n",
 M_MMAP_THRESHOLD,M_TRIM_THRESHOLD,M_TOP_PAD,allocated.hblks-start.hblks,holes.arena-start.arena,holes.hblkhd-start.hblkhd);
free(slots[63]);
return 0;
}
'''.replace('SETTINGS',settings)
    with tempfile.TemporaryDirectory() as tmp:
        root=Path(tmp);(root/'probe.c').write_text(c)
        subprocess.run(['cc','-O2',str(root/'probe.c'),'-o',str(root/'probe')],check=True)
        values=[json.loads(subprocess.check_output([str(root/'probe')],text=True)) for _ in range(5)]
    rows.append({'mode':name,'mallopt_calls':calls,'samples':values})
print(json.dumps(rows,indent=2),flush=True)
assert all(x['new_mapped_regions']==0 for x in rows[0]['samples'])
assert all(x['new_mapped_regions']==64 for x in rows[1]['samples'])
assert rows[1]['mallopt_calls']==[[-8,2],[-3,65536],[-1,131072]] or rows[1]['mallopt_calls']==[(-8,2),(-3,65536),(-1,131072)]
out=repo/'native-review-results';out.mkdir(exist_ok=True)
(out/'linux-allocator-probe.json').write_text(json.dumps({'rows':rows,'scope':'Isolated C/glibc probe derived from Kotlin mallopt calls; not an application benchmark.'},indent=2))
print(json.dumps(rows,indent=2))
