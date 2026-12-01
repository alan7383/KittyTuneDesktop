"""Exercise the distribution task with a multi-platform SQLite JAR fixture."""
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile


ROOT = Path(__file__).resolve().parents[2]


def main():
    source = (ROOT / "build.gradle.kts").read_text(encoding="utf-8")
    extractor = "abstract class ExtractExternalNativesTask" + source.split(
        "abstract class ExtractExternalNativesTask", 1)[1].split("\nval prepareLinuxExternalNatives", 1)[0]
    sqlite_args = "fun sqliteNativeImageBuildArgs" + source.split(
        "fun sqliteNativeImageBuildArgs", 1)[1].split("\nabstract class StripForeignNativesTask", 1)[0]
    resource_filter = "fun shouldKeepGraalvmResource" + source.split(
        "fun shouldKeepGraalvmResource", 1)[1].split("\n        fun stripJarEntries", 1)[0]
    with tempfile.TemporaryDirectory(prefix="kittytune sqlite packaging ") as directory:
        project = Path(directory)
        (project / "settings.gradle.kts").write_text('rootProject.name = "sqlite-packaging-test"\n')
        entries = {
            "org/sqlite/native/Linux/x86_64/libsqlitejdbc.so": b"linux-x64",
            "org/sqlite/native/Linux/aarch64/libsqlitejdbc.so": b"linux-arm64",
            "org/sqlite/native/Linux-Musl/x86_64/libsqlitejdbc.so": b"musl",
            "org/sqlite/native/Mac/x86_64/libsqlitejdbc.dylib": b"mac-x64",
            "org/sqlite/native/Mac/aarch64/libsqlitejdbc.dylib": b"mac-arm64",
            "org/sqlite/native/Windows/x86_64/sqlitejdbc.dll": b"windows",
        }
        if os.environ.get("KITTYTUNE_SQLITE_JAR"):
            with zipfile.ZipFile(os.environ["KITTYTUNE_SQLITE_JAR"]) as jar:
                entries = {item.filename: jar.read(item) for item in jar.infolist()
                           if item.filename.startswith("org/sqlite/native/") and not item.is_dir()}
        with zipfile.ZipFile(project / "sqlite-fixture.jar", "w") as jar:
            for name, content in entries.items():
                jar.writestr(name, content)
            jar.writestr("org/sqlite/SQLiteJDBCLoader.class", b"class fixture")
        build = """import java.io.File
import java.util.zip.ZipFile
""" + extractor + "\n" + sqlite_args + "\n" + resource_filter + """
val cases = listOf(
    Triple("LinuxX64", "linux", "amd64"),
    Triple("LinuxArm64", "linux", "aarch64"),
    Triple("MacX64", "macos", "x86_64"),
    Triple("MacArm64", "macos", "arm64"),
)
val extractors = cases.map { (name, platform, arch) ->
    tasks.register<ExtractExternalNativesTask>("extract$name") {
        runtimeJars.from(files("sqlite-fixture.jar"))
        targetPlatform.set(platform)
        osArch.set(arch)
        outputDir.set(layout.buildDirectory.dir(name))
    }
}
tasks.register("verifySqlitePackaging") {
    dependsOn(extractors)
    doLast {
        val failures = mutableListOf<String>()
        for ((name, platform, arch) in cases) {
            val extension = if (platform == "linux") "so" else "dylib"
            val sqliteOs = if (platform == "linux") "Linux" else "Mac"
            val sqliteArch = if (arch == "aarch64" || arch == "arm64") "aarch64" else "x86_64"
            val expected = ZipFile(file("sqlite-fixture.jar")).use { jar ->
                jar.getInputStream(jar.getEntry("org/sqlite/native/$sqliteOs/$sqliteArch/libsqlitejdbc.$extension")).use { it.readBytes() }
            }
            val output = layout.buildDirectory.dir(name).get().asFile
            val library = File(output, "libsqlitejdbc.$extension")
            if (!library.isFile || !library.readBytes().contentEquals(expected) || output.listFiles()!!.size != 1) {
                failures += "$name must contain only its own SQLite library"
            }
        }
        val jar = ZipFile(file("sqlite-fixture.jar"))
        jar.use {
            for (entry in it.entries()) {
                if (!entry.name.startsWith("org/sqlite/native/")) continue
                if (!shouldKeepGraalvmResource(entry.name, true, false)) {
                    failures += "Linux strips the build-time SQLite resource ${entry.name}"
                }
                if (!shouldKeepGraalvmResource(entry.name, false, true)) {
                    failures += "macOS strips the build-time SQLite resource ${entry.name}"
                }
                check(shouldKeepGraalvmResource(entry.name, false, false)) {
                    "Windows packaging changed for ${entry.name}"
                }
            }
        }
        check(shouldKeepGraalvmResource("org/sqlite/SQLiteJDBCLoader.class", true, false))
        check(shouldKeepGraalvmResource("icons/kittytune.png", false, true))
        System.getenv("KITTYTUNE_SQLITE_PROBE_DIR")?.let { destination ->
            val probe = File(destination).apply { mkdirs() }
            File(probe, "native-image-args.txt").writeText(
                sqliteNativeImageBuildArgs(File(probe, "export")).joinToString("\\n"))
        }
        check(failures.isEmpty()) { failures.joinToString("\\n") }
        println("PASS: four target libraries, build-time SQLite resources, Windows and app resources preserved")
    }
}
"""
        (project / "build.gradle.kts").write_text(build, encoding="utf-8")
        env = os.environ.copy()
        if os.name != "nt":
            tools = project / "tools"
            tools.mkdir()
            # Extraction is under test here; platform linker tools are tested by the real package build.
            for tool, exit_code in (("patchelf", 0), ("otool", 1)):
                path = tools / tool
                path.write_text(f"#!/bin/sh\nexit {exit_code}\n")
                path.chmod(0o755)
            env["PATH"] = str(tools) + os.pathsep + env.get("PATH", "")
        wrapper = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
        result = subprocess.run([str(wrapper), "-p", str(project), "verifySqlitePackaging",
                                 "--console=plain", "--max-workers=2", "--no-configuration-cache"],
                                cwd=ROOT, env=env, timeout=300)
        return result.returncode


if __name__ == "__main__":
    raise SystemExit(main())
