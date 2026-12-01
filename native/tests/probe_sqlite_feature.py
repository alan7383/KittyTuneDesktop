"""Exercise the real SQLite native-image feature and external-library runtime."""
import argparse
import os
from pathlib import Path
import re
import shutil
import subprocess
import urllib.request

ROOT = Path(__file__).resolve().parents[2]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--native", action="store_true")
    options = parser.parse_args()
    output = ROOT / "build" / "sqlite-feature-probe"
    output.mkdir(parents=True, exist_ok=True)
    version = re.search(r'org.xerial:sqlite-jdbc:([^"]+)', (ROOT / "build.gradle.kts").read_text(encoding="utf-8"))[1]

    def artifact(group, name, version):
        target = output / f"{name}-{version}.jar"
        if not target.is_file():
            url = f"https://repo.maven.apache.org/maven2/{group.replace('.', '/')}/{name}/{version}/{target.name}"
            urllib.request.urlretrieve(url, target)
        return target

    sqlite = Path(os.environ["KITTYTUNE_SQLITE_JAR"]) if os.environ.get("KITTYTUNE_SQLITE_JAR") else artifact("org.xerial", "sqlite-jdbc", version)
    sdk = artifact("org.graalvm.sdk", "nativeimage", "25.0.1")
    word = artifact("org.graalvm.sdk", "word", "25.0.1")
    logging = artifact("org.slf4j", "slf4j-api", "2.0.17")
    env = dict(os.environ, KITTYTUNE_SQLITE_JAR=str(sqlite), KITTYTUNE_SQLITE_PROBE_DIR=str(output))
    subprocess.run([os.sys.executable, str(ROOT / "native/tests/test_sqlite_packaging.py")], env=env, check=True)
    flags = (output / "native-image-args.txt").read_text(encoding="utf-8").splitlines()
    export = Path(next(flag.split("=", 1)[1] for flag in flags if flag.startswith("-Dorg.sqlite.lib.exportPath=")))
    temporary = output / "tmp"
    temporary.mkdir(exist_ok=True)
    host_source = output / "SqliteFeatureProbe.java"
    host_source.write_text("""public class SqliteFeatureProbe {
    public static void main(String[] args) throws Exception {
        System.setProperty("org.sqlite.lib.exportPath", args[0]);
        Class<?> feature = Class.forName("org.sqlite.nativeimage.SqliteJdbcFeature");
        var method = feature.getDeclaredMethod("handleLibraryResources");
        method.setAccessible(true);
        method.invoke(feature.getConstructor().newInstance());
        String resource = org.sqlite.util.LibraryLoaderUtil.getNativeLibResourcePath()
            + "/" + org.sqlite.util.LibraryLoaderUtil.getNativeLibName();
        java.nio.file.Files.writeString(java.nio.file.Path.of(args[1]), resource);
    }
}
""", encoding="utf-8")
    runtime_source = output / "SqliteRuntimeProbe.java"
    runtime_source.write_text("""public class SqliteRuntimeProbe {
    public static void main(String[] args) throws Exception {
        System.setProperty("org.sqlite.lib.path", args[0]);
        Class.forName("org.sqlite.JDBC");
        try (var db = java.sql.DriverManager.getConnection("jdbc:sqlite::memory:");
             var statement = db.createStatement()) {
            statement.execute("create table probe(value integer)");
            statement.execute("insert into probe values(42)");
            try (var row = statement.executeQuery("select value from probe")) {
                if (!row.next() || row.getInt(1) != 42) throw new AssertionError("SQLite round trip failed");
            }
        }
        if (args.length > 1 && org.sqlite.SQLiteJDBCLoader.class.getResource(args[1]) != null)
            throw new AssertionError("Native image still embeds SQLite");
        try (var files = java.nio.file.Files.list(java.nio.file.Path.of(System.getProperty("java.io.tmpdir")))) {
            if (files.anyMatch(p -> p.getFileName().toString().startsWith("sqlite-")))
                throw new AssertionError("SQLite extracted a runtime temporary library");
        }
        System.out.println("PASS: external SQLite database round trip; no temporary library");
    }
}
""", encoding="utf-8")
    runtime_classpath = os.pathsep.join(map(str, [output, sqlite, logging]))
    classpath = os.pathsep.join(map(str, [output, sqlite, sdk, word, logging]))
    subprocess.run(["javac", "-cp", classpath, "-d", str(output), str(host_source), str(runtime_source)], check=True)
    subprocess.run(["java", "-cp", classpath, "SqliteFeatureProbe", str(export), str(output / "resource.txt")], check=True)
    subprocess.run(["java", f"-Djava.io.tmpdir={temporary}", "-cp", classpath, "SqliteRuntimeProbe", str(export)], check=True)
    if options.native:
        compiler = shutil.which("native-image.cmd" if os.name == "nt" else "native-image")
        if not compiler:
            raise RuntimeError("native-image is required for --native")
        executable = output / ("sqlite-probe.exe" if os.name == "nt" else "sqlite-probe")
        subprocess.run([compiler, "--no-fallback", "-Ob", "--parallelism=2", "-J-Xmx2g",
                        *flags, "-cp", runtime_classpath, "-o", str(executable), "SqliteRuntimeProbe"], check=True)
        resource = (output / "resource.txt").read_text(encoding="utf-8")
        subprocess.run([str(executable), f"-Djava.io.tmpdir={temporary}", str(export), resource], check=True)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
