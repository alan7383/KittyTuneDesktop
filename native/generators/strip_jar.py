# Copies a jar without the entries shipped beside the native executable.
import sys, zipfile
src, dst, drop = sys.argv[1], sys.argv[2], set(sys.argv[3:])
with zipfile.ZipFile(src) as zin, zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED) as zout:
    for item in zin.infolist():
        if item.filename not in drop: zout.writestr(item, zin.read(item.filename))
