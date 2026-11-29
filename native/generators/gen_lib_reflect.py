# Libraries that instantiate their own classes by name (Class.forName(...).newInstance()), which a trace
# only records for the files it happened to open: every class gets its constructors registered.
import json, os, re, sys, zipfile
cp = [l.strip() for l in open(sys.argv[1])]
LIBS = {
    'jaudiotagger': 'org/jaudiotagger/',   # tag readers/writers per format (ASF, MP4, FLAC, Ogg...)
    'onnxruntime': 'ai/onnxruntime/',      # its JNI library builds tensors, sessions and exceptions itself
    'org.eclipse.paho': 'org/eclipse/paho/', # MQTT (Together relay): message catalogue loaded by class name
}
JNI = {'onnxruntime'}
out = []
for jar in cp:
    name = os.path.basename(jar)
    for lib, prefix in LIBS.items():
        if not name.startswith(lib): continue
        for n in zipfile.ZipFile(jar).namelist():
            if n.startswith(prefix) and n.endswith('.class') and not re.search(r'\$\d', n):
                entry = {"type": n[:-6].replace('/', '.'), "allDeclaredConstructors": True, "allPublicMethods": True}
                if lib in JNI: entry.update({"allDeclaredFields": True, "allDeclaredMethods": True, "jniAccessible": True})
                out.append(entry)
os.makedirs(sys.argv[2], exist_ok=True)
res = [{"glob": "org/eclipse/paho/client/mqttv3/internal/nls/*.properties"}]
json.dump({"reflection": out, "resources": res}, open(os.path.join(sys.argv[2], 'reachability-metadata.json'), 'w'), indent=1)
print(len(out), 'library classes')
