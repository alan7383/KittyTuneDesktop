from pathlib import Path
import os
import shutil
import subprocess

repo = Path(__file__).resolve().parents[2]
project = Path(__file__).resolve().parent
target = project / "build/probe-src"
target.mkdir(parents=True, exist_ok=True)
path = "src/main/kotlin/com/alananasss/kittytune/audio/ai/AiDetectionAudioProcessor.kt"
before = subprocess.check_output(["git", "show", "d12139aa75bfa398ed20360247de06064f4cadb3:" + path], cwd=repo, text=True, encoding="utf-8")
(target / "BeforeProcessor.kt").write_text(before.replace("class AiDetectionAudioProcessor(", "class BeforeProcessor("), encoding="utf-8")
shutil.copyfile(repo / path, target / "AiDetectionAudioProcessor.kt")
shutil.copyfile(repo / "src/main/kotlin/com/alananasss/kittytune/audio/AudioProcessor.kt", target / "AudioProcessor.kt")
for name in ("Probe.kt", "FakeManager.kt", "FakePreferences.kt"):
    shutil.copyfile(project / name, target / name)
wrapper = repo / ("gradlew.bat" if os.name == "nt" else "gradlew")
raise SystemExit(subprocess.run([str(wrapper), "-p", str(project), "run", "--max-workers=2",
                                 "--no-configuration-cache", "--console=plain"], cwd=repo).returncode)
