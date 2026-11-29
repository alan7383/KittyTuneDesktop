import json, os, re, sys
prefixes = ('java/awt/', 'sun/awt/', 'sun/java2d/', 'sun/font/', 'com/sun/media/sound/')
# Swing builds its look and feel by reflection: UIManager.getUI calls each component's static createUI,
# and UIDefaults' lazy values construct borders, icons and colours by class name.
reflective = ('javax/swing/plaf/', 'com/sun/java/swing/plaf/', 'sun/swing/', 'javax/swing/border/', 'javax/swing/')
out = []
for line in open('desktop-classes.txt'):
    n = line.strip()
    if n == 'module-info.class': continue
    cls = n[:-6].replace('/', '.')
    if n.startswith(prefixes):
        e = {"type": cls, "allDeclaredFields": True, "allDeclaredConstructors": True, "allDeclaredMethods": True, "jniAccessible": True}
    elif n.startswith(reflective):
        e = {"type": cls, "allDeclaredConstructors": True, "allPublicMethods": True}
    else:
        continue
    out.append(e)
os.makedirs('config-jdk', exist_ok=True)
json.dump({"reflection": out}, open('config-jdk/reachability-metadata.json', 'w'), indent=1)
print(len(out))
