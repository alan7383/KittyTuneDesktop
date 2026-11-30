from pathlib import Path
import os
import shutil
import subprocess

repo = Path(__file__).resolve().parents[2]
project = Path(__file__).resolve().parent
target = project / "build/probe-src"
target.mkdir(parents=True, exist_ok=True)
for name in ("Prefs.kt", "AtomicFiles.kt"):
    shutil.copyfile(repo / "src/main/kotlin/com/alananasss/kittytune/core" / name, target / name)
(target / "AppDirs.kt").write_text('package com.alananasss.kittytune.core\nobject AppDirs { val dataDir = java.nio.file.Files.createTempDirectory("kittytune-pref-probe-").toFile() }\n')
prefs = (repo / "src/main/kotlin/com/alananasss/kittytune/data/local/PlayerPreferences.kt").read_text(encoding="utf-8")
look = "data class FloatingBarLook(" + prefs.split("data class FloatingBarLook(", 1)[1].split("\nenum class AppLanguage", 1)[0]
getter = "    fun getFloatingBarLook()" + prefs.split("    fun getFloatingBarLook()", 1)[1].split("    fun setFloatingBarLook", 1)[0]
if "    fun floatingBarLookFlow()" in prefs:
    getter += "    fun floatingBarLookFlow()" + prefs.split("    fun floatingBarLookFlow()", 1)[1].split("\n\n", 1)[0]
(target / "PlayerPreferences.kt").write_text("package com.alananasss.kittytune.data.local\nimport com.alananasss.kittytune.core.Prefs\nimport kotlinx.coroutines.flow.*\n" + look + "\nclass PlayerPreferences {\n" + getter + "\n}\n",encoding="utf-8")
path = "src/main/kotlin/com/alananasss/kittytune/ui/main/PlayerBar.kt"
baseline = subprocess.check_output(["git", "show", "d12139aa75bfa398ed20360247de06064f4cadb3:" + path], cwd=repo, text=True, encoding="utf-8")
current = (repo / path).read_text(encoding="utf-8")
functions = []
for name, source in (("Baseline", baseline), ("Current", current)):
    function = "private fun rememberFloatingBarLook()" + source.split("fun rememberFloatingBarLook()", 1)[1].split("\n}\n", 1)[0] + "\n}\n"
    functions.append("@Composable\n" + function.replace("rememberFloatingBarLook()", "remember" + name + "Look()", 1))
probe = (project / "Probe.kt").read_text(encoding="utf-8")
(target / "Probe.kt").write_text(probe + "\n" + "\n".join(functions),encoding="utf-8")
wrapper = repo / ("gradlew.bat" if os.name == "nt" else "gradlew")
raise SystemExit(subprocess.run([str(wrapper), "-p", str(project), "run", "--max-workers=2",
                                 "--no-configuration-cache", "--console=plain"], cwd=repo).returncode)
