package com.alananasss.kittytune.data

import com.alananasss.kittytune.data.network.GithubRelease
import java.io.File

/**
 * The move from the JVM build (1.x) to the native one (2.x, built on Nucleus).
 *
 * 1.9 is the bridge. Every 1.x updater installs it the usual way, and it is the only 1.x version that knows
 * how to install a 2.x package and clean up after the JVM build. Installed directly, a 2.x package defeated
 * the 1.8 updater: it checked the installation through the JVM launcher's `app\KittyTune.cfg`, which a native
 * build does not have, so it reported a failure, did not relaunch, and put back shortcuts to the removed
 * executable.
 *
 * The JVM build leaves things behind that the native build never uses, and the package managers do not
 * remove them because the app created them at run time: the libraries JavaCPP and Skiko unpacked into the
 * user's home folder, and on Windows the old installation folder. [leftovers] lists them, and the platform
 * installers remove them once the new version is in place.
 */
object NativeMigration {

    /** The first version of the native line. */
    const val NATIVE_MAJOR = 2

    /** Whether [version] ("v2.0.0", "2.0.1") belongs to the native line. */
    fun isNativeVersion(version: String): Boolean = majorOf(version)?.let { it >= NATIVE_MAJOR } == true

    /** Whether this running build is still the JVM one, i.e. the one that has to migrate. */
    fun isRunningJvmBuild(currentVersion: String): Boolean = !isNativeVersion(currentVersion)

    private fun majorOf(version: String): Int? =
        version.trim().removePrefix("v").removePrefix("V").substringBefore('.').toIntOrNull()

    /**
     * The release to offer: the highest stable version newer than [currentVersion] that has files to install.
     * Drafts and pre-releases are never offered.
     */
    fun pickNewestRelease(
        releases: List<GithubRelease>,
        currentVersion: String,
        isNewer: (current: String, remote: String) -> Boolean,
    ): GithubRelease? = releases
        .filter { !it.draft && !it.prerelease && !it.assets.isNullOrEmpty() && it.versionName.isNotBlank() }
        .filter { isNewer(currentVersion, it.versionName.removePrefix("v")) }
        .fold(null as GithubRelease?) { best, release ->
            if (best == null || isNewer(best.versionName.removePrefix("v"), release.versionName.removePrefix("v"))) release else best
        }

    /** A JavaCPP platform jar, the kind that unpacks native libraries into the cache. */
    private val NATIVE_JAR = Regex("-(linux|windows|macosx)-(x86_64|x86|arm64)(-[0-9a-f]+)?\\.jar$")

    /** Something the JVM build left behind: [path] is removed, or only pruned while empty. */
    data class Leftover(val path: File, val onlyIfEmpty: Boolean = false)

    /**
     * What the JVM build left in the user's folders, for this installation only.
     *
     * `~/.javacpp/cache` and `~/.skiko` are shared with every other JavaCPP or Compose application on the
     * machine, so only the entries unpacked from this build's own jars are listed, then the folders themselves
     * if nothing else is left in them.
     */
    fun leftovers(
        home: File = File(System.getProperty("user.home")),
        classPath: String = System.getProperty("java.class.path").orEmpty(),
        javacppCacheDir: File? = System.getProperty("org.bytedeco.javacpp.cachedir")?.let(::File),
        skikoHash: String? = ownSkikoHash(),
    ): List<Leftover> {
        val result = mutableListOf<Leftover>()

        val javacppRoot = File(home, ".javacpp")
        val javacppCache = javacppCacheDir ?: File(javacppRoot, "cache")
        val jars = classPath.split(File.pathSeparatorChar)
            .filter { it.endsWith(".jar", ignoreCase = true) }
            .map { File(it).name }
            .toSet()
        // JavaCPP unpacks each jar into cache/<jar name>, and newer versions into cache/<jar name>-<hash>.jar.
        javacppCache.listFiles()
            ?.filter { entry ->
                jars.any { jar ->
                    val base = jar.removeSuffix(".jar")
                    entry.name == jar || (entry.name.startsWith("$base-") && entry.name.endsWith(".jar"))
                }
            }
            ?.sortedBy { it.name }
            ?.forEach { result += Leftover(it) }
        // The folders the platform jars (ffmpeg-…-linux-x86_64-….jar) unpack into, even before they exist: the list is
        // written at start-up, before JavaCPP has unpacked anything, so a single run of a fresh install listed none.
        jars.filter { NATIVE_JAR.containsMatchIn(it) }
            .map { File(javacppCache, it) }
            .filter { candidate -> result.none { it.path == candidate } }
            .sortedBy { it.name }
            .forEach { result += Leftover(it) }
        result += Leftover(javacppCache, onlyIfEmpty = true)
        if (javacppCacheDir == null) result += Leftover(javacppRoot, onlyIfEmpty = true)

        // Skiko unpacks its library into ~/.skiko/skiko-<os>-<arch>-<sha256 of the library>.
        val skikoRoot = File(home, ".skiko")
        if (!skikoHash.isNullOrBlank()) {
            skikoRoot.listFiles()
                ?.filter { it.name.startsWith("skiko-") && it.name.endsWith("-$skikoHash") }
                ?.forEach { result += Leftover(it) }
        }
        result += Leftover(skikoRoot, onlyIfEmpty = true)

        return result
    }

    /** The hash Skiko names its unpacked folder after, read from the `.sha256` file in this build's Skiko jar. */
    private fun ownSkikoHash(): String? {
        val os = System.getProperty("os.name", "").lowercase()
        val arch = if (System.getProperty("os.arch", "").lowercase().let { it.contains("aarch64") || it.contains("arm") }) "arm64" else "x64"
        val name = when {
            os.contains("win") -> "skiko-windows-$arch.dll"
            os.contains("mac") -> "libskiko-macos-$arch.dylib"
            else -> "libskiko-linux-$arch.so"
        }
        return runCatching {
            NativeMigration::class.java.getResourceAsStream("/$name.sha256")?.use { it.readBytes().decodeToString().trim() }
        }.getOrNull()?.takeIf { it.matches(Regex("[0-9a-fA-F]{64}")) }
    }

    /**
     * Writes [leftovers] for the installer scripts, one per line: `rm <path>` or `prune <path>`.
     * Paths are absolute and never contain a line break, so the scripts read them back line by line.
     */
    fun writeLeftoverList(target: File, leftovers: List<Leftover> = leftovers()): File {
        target.writeText(
            leftovers.filter { '\n' !in it.path.path && '\r' !in it.path.path }
                .joinToString("\n", postfix = "\n") { (if (it.onlyIfEmpty) "prune " else "rm ") + it.path.absolutePath },
            Charsets.UTF_8,
        )
        return target
    }

    /**
     * Where the JVM build leaves its [leftovers] for the native build, which removes them on its first start and
     * deletes the file. This covers every way of getting to 2.x, including the ones this updater does not run:
     * an AUR helper, or an installer downloaded by hand.
     */
    val handoffFile: File get() = File(com.alananasss.kittytune.core.AppDirs.dataDir, "jvm-leftovers.txt")

    fun recordLeftoversForNativeBuild() {
        runCatching { writeLeftoverList(handoffFile) }
            .onFailure { com.alananasss.kittytune.utils.Logger.w("NativeMigration", "Could not record leftovers: ${it.message}") }
    }

    /**
     * The pacman package that owns this installation when it is not upstream's own `kitty-tune`, such as the AUR's
     * `kitty-tune-bin`, else null. Its maintainer wants it updated through an AUR helper: it conflicts with
     * `kitty-tune` on purpose so that the in-app updater cannot replace it, and the migration screen says so
     * instead of offering an install that would fail.
     */
    val foreignArchPackage: String? by lazy {
        runCatching {
            if (!System.getProperty("os.name", "").lowercase().contains("linux") || !File("/usr/bin/pacman").exists()) {
                return@runCatching null
            }
            val launcher = listOfNotNull(System.getProperty("jpackage.app.path"), "/opt/kitty-tune/bin/KittyTune")
                .map(::File).firstOrNull { it.exists() } ?: return@runCatching null
            val process = ProcessBuilder("pacman", "-Qqo", launcher.absolutePath).redirectErrorStream(true).start()
            val owner = process.inputStream.bufferedReader().readText().trim().lineSequence().firstOrNull().orEmpty()
            owner.takeIf { process.waitFor() == 0 && it.isNotBlank() && it != "kitty-tune" && !it.contains(' ') }
        }.getOrNull()
    }

    /**
     * Installs the native .deb (`$1`) as root, then removes the JVM package.
     *
     * The native .deb is built by electron-builder, which names it `kittytune` and installs it under /opt/KittyTune:
     * dpkg sees a different package rather than an upgrade of `kitty-tune`, and would leave the JVM build installed
     * beside it. apt resolves the new package's dependencies, which `dpkg -i` does not. The old package is only
     * removed when the new one has another name, so a native package named `kitty-tune` is never removed by this.
     */
    const val DEB_MIGRATION_SCRIPT = """set -e
new=${'$'}(dpkg-deb -f "${'$'}1" Package)
if command -v apt-get >/dev/null 2>&1; then
    DEBIAN_FRONTEND=noninteractive apt-get install -y "${'$'}1"
else
    dpkg -i "${'$'}1"
fi
if [ "${'$'}new" != kitty-tune ] && dpkg-query -W -f='${'$'}{Status}' kitty-tune 2>/dev/null | grep -q 'ok installed'; then
    dpkg -P kitty-tune
fi
"""

    /** The same for the native .rpm (`$1`), installed with the system's package manager (`$2`). */
    const val RPM_MIGRATION_SCRIPT = """set -e
new=${'$'}(rpm -qp --qf '%{NAME}' "${'$'}1")
case "${'$'}2" in
    zypper) zypper --non-interactive install --allow-unsigned-rpm "${'$'}1" ;;
    *) "${'$'}2" install -y "${'$'}1" ;;
esac
if [ "${'$'}new" != kitty-tune ] && rpm -q kitty-tune >/dev/null 2>&1; then
    rpm -e kitty-tune
fi
"""

    /** Removes [leftovers] from this process, where nothing in them is still loaded (Linux, after the install). */
    fun removeNow(leftovers: List<Leftover> = leftovers()) {
        for (leftover in leftovers) {
            runCatching {
                val file = leftover.path
                if (leftover.onlyIfEmpty) {
                    if (file.isDirectory && file.list()?.isEmpty() == true) file.delete()
                } else {
                    file.deleteRecursively()
                }
            }.onFailure { com.alananasss.kittytune.utils.Logger.w("NativeMigration", "Could not remove ${leftover.path}: ${it.message}") }
        }
    }
}
