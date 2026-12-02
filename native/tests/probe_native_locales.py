import json
import os
import re
import shutil
import subprocess
import time
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
BASELINE = "92384c80b41869886e2c3e6139dd4ae23bc25a86"
TAGS = ["it-IT", "ja-JP", "ar-EG", "zh-CN", "en-US", "fr-FR",
        "de-DE", "hu-HU", "pt-BR", "ru-RU", "tr-TR", "vi-VN"]
SOURCE = """import java.text.*;
import java.util.*;
public class LocaleProbe {
    public static void main(String[] args) {
        Locale locale = Locale.forLanguageTag(args[0]);
        String value = DateFormatSymbols.getInstance(locale).getMonths()[0]
            + "|" + DecimalFormatSymbols.getInstance(locale).getDecimalSeparator();
        System.out.println(value.codePoints().mapToObj(Integer::toHexString)
            .collect(java.util.stream.Collectors.joining("-")));
    }
}
"""


def values(command):
    return {tag: subprocess.check_output([*command, tag], text=True,
                                        encoding="utf-8").strip() for tag in TAGS}


def locale_option(build_script):
    options = re.findall(r'"(-H:(?:IncludeLocales=[^"]+|\+IncludeAllLocales))"', build_script)
    if len(options) != 1:
        raise AssertionError(f"Expected one locale option, got {options}")
    return options[0]


def main():
    compiler = shutil.which("native-image.cmd" if os.name == "nt" else "native-image")
    if compiler is None:
        raise RuntimeError("native-image must be on PATH")
    suffix = ".exe" if os.name == "nt" else ""
    root = REPO / "build/native-locale-probe"
    root.mkdir(parents=True, exist_ok=True)
    source = root / "LocaleProbe.java"
    source.write_text(SOURCE, encoding="utf-8")
    subprocess.run(["javac", "-encoding", "UTF-8", "-d", str(root), str(source)], check=True)
    expected = values(["java", "-cp", str(root), "LocaleProbe"])
    original = subprocess.check_output(["git", "show", BASELINE + ":build.gradle.kts"],
                                       cwd=REPO, text=True, encoding="utf-8")
    current = (REPO / "build.gradle.kts").read_text(encoding="utf-8")
    result = {"baseline": BASELINE, "expected": expected, "modes": {}}
    for mode, build_script in (("before", original), ("after", current)):
        option = locale_option(build_script)
        if mode == "after" and option == "-H:+IncludeAllLocales":
            raise AssertionError("Use a bounded locale list, not IncludeAllLocales")
        executable = root / (mode + suffix)
        started = time.perf_counter()
        subprocess.run([compiler, "-J-Xmx3g", "--parallelism=2", "--no-fallback",
                        option, "-cp", str(root), "-o", str(root / mode), "LocaleProbe"], check=True)
        elapsed = time.perf_counter() - started
        actual = values([str(executable)])
        result["modes"][mode] = {
            "option": option, "build_seconds": elapsed,
            "binary_bytes": executable.stat().st_size, "actual": actual,
            "mismatches": [tag for tag in TAGS if actual[tag] != expected[tag]],
        }
        (root / "result.json").write_text(json.dumps(result, indent=2), encoding="utf-8")
    print(json.dumps(result, indent=2))
    assert result["modes"]["before"]["mismatches"], "baseline did not reproduce the missing locales"
    assert not result["modes"]["after"]["mismatches"], "native formatting differs from the JVM"


if __name__ == "__main__":
    main()
