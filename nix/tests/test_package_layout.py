import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[2]


class PackageLayoutTest(unittest.TestCase):
    def install(self, native, legacy=False, shared_icon=True):
        with tempfile.TemporaryDirectory(prefix="kittytune layout ") as directory:
            root = Path(directory)
            app = root / "source/opt/kitty-tune"
            app.mkdir(parents=True)
            for name in (["KittyTune"] if native else []) + (["bin/KittyTune"] if legacy else []):
                launcher = app / name
                launcher.parent.mkdir(exist_ok=True)
                launcher.write_bytes(b'#!/bin/sh\nprintf "launched:%s\\n" "$1"\n')
                launcher.chmod(0o755)
            icon = root / "source/usr/share/icons/hicolor/256x256/apps/kittytune.png" if shared_icon else app / "lib/KittyTune.png"
            icon.parent.mkdir(parents=True, exist_ok=True)
            icon.write_bytes(b"fixture icon")
            shutil.copyfile(ROOT / "nix/audio-env.sh", root / "audio-env.sh")

            package = (ROOT / "nix/package.nix").read_text(encoding="utf-8")
            phase = package.split("installPhase = ''\n", 1)[1].split("\n  '';", 1)[0]
            phase = re.sub(r"\$\{lib.optionalString.*?''\}", "", phase)
            phase = phase.replace("${./audio-env.sh}", '"$PWD/audio-env.sh"')
            phase = re.sub(r"\$\{lib.makeBinPath .*?\}", "/fixture/bin", phase)
            phase = phase.replace("${lib.makeLibraryPath runtimeLibs}", "/fixture/lib")
            for name in ("alsa-plugins", "curl", "gtk3", "gtk3.name"):
                phase = phase.replace("${" + name + "}", "/fixture")
            self.assertNotIn("${", phase)
            script = root / "install.sh"
            prelude = """set -eu
cd "$1"
out="$PWD/result"
XDG_DATA_DIRS=""
runHook() { :; }
substitute() { cp "$1" "$2"; }
makeWrapper() {
    test -x "$1"
    printf '#!/bin/bash\\nexec %q "$@"\\n' "$1" > "$2"
    chmod +x "$2"
}
"""
            check = '\n"$out/bin/kitty-tune" "track with spaces.flac"\ncmp "' + icon.relative_to(root).as_posix() + '" "$out/share/pixmaps/kittytune.png"\n'
            script.write_bytes((prelude + phase + check).encode())
            shell = os.environ.get("KITTYTUNE_TEST_BASH") or shutil.which("bash")
            self.assertIsNotNone(shell, "Install bash to run packaging tests")
            return subprocess.run([shell, str(script), root.as_posix()], capture_output=True, text=True, timeout=15)

    def test_native_release(self):
        result = self.install(native=True)
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("launched:track with spaces.flac", result.stdout)

    def test_current_jpackage_release(self):
        result = self.install(native=False, legacy=True, shared_icon=False)
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("launched:track with spaces.flac", result.stdout)

    def test_missing_launcher_fails_install(self):
        self.assertNotEqual(0, self.install(native=False).returncode)


if __name__ == "__main__":
    unittest.main()
