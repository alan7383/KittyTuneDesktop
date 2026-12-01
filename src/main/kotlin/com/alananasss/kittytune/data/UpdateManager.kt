package com.alananasss.kittytune.data

import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.core.NamedPrefs
import com.alananasss.kittytune.data.network.GithubAsset
import com.alananasss.kittytune.data.network.GithubClient
import com.alananasss.kittytune.data.network.GithubRelease
import com.alananasss.kittytune.utils.AppUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.awt.Desktop
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

enum class UpdateStatus {
    IDLE, CHECKING, AVAILABLE, DOWNLOADING, PAUSED, WAITING_FOR_AUTH, INSTALLING, MULTIPLE_INSTANCES, READY_TO_INSTALL, ERROR, NO_UPDATE, AUTH_FAILED
}

/**
 * Desktop port of the Android UpdateManager.
 * In-app update flow:
 * 1. Download asset with KittyTune progress UI (DOWNLOADING)
 * 2. Silent background installation with KittyTune UI progress (INSTALLING)
 * 3. App restart button (READY_TO_INSTALL -> restartApp)
 */
object UpdateManager {
    // One supervised scope instead of three GlobalScope.launch calls: a GlobalScope job that fails
    // or outlives shutdown is unstructured work the app can neither cancel nor see, and an
    // exception in one launch must not take the others down with it.
    private val installScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _status = MutableStateFlow(UpdateStatus.IDLE)
    val status = _status.asStateFlow()

    private val _isDialogVisible = MutableStateFlow(false)
    val isDialogVisible = _isDialogVisible.asStateFlow()

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress = _downloadProgress.asStateFlow()

    private val _downloadSize = MutableStateFlow(0L)
    val downloadSize = _downloadSize.asStateFlow()

    /**
     * True once the release found is a native 2.x one while this is the JVM build: the move is presented by
     * its own screen (ui/migration) instead of the update dialog, and installed by [NativeMigration]'s rules.
     */
    private val _migrationAvailable = MutableStateFlow(false)
    val migrationAvailable = _migrationAvailable.asStateFlow()

    /** "Later" on the migration screen: hidden for this run, until the person checks for updates by hand. */
    private val _migrationPostponed = MutableStateFlow(false)
    val migrationPostponed = _migrationPostponed.asStateFlow()

    fun postponeMigration() {
        _migrationPostponed.value = true
    }

    /** Whether the release being installed is the move to the native build. */
    val isMigrating: Boolean
        get() = _migrationAvailable.value ||
            (releaseInfo?.let { NativeMigration.isNativeVersion(it.versionName) } == true &&
                NativeMigration.isRunningJvmBuild(AppUtils.getAppVersion()))

    var releaseInfo: GithubRelease? = null
    var downloadedInstallerFile: File? = null
    private var currentInstallProcess: Process? = null
    private var authFailedFile: File? = null


    private const val KEY_LAST_CHECK = "last_check_time"
    /** Set while a native release is waiting, so every start-up asks again instead of waiting for the cooldown. */
    private const val KEY_MIGRATION_PENDING = "native_migration_pending"
    private val prefs = NamedPrefs("update_cache")

    fun isAutoUpdateEnabled(): Boolean = com.alananasss.kittytune.data.local.PlayerPreferences().getAutoUpdateEnabled()

    fun setAutoUpdateEnabled(enabled: Boolean) {
        com.alananasss.kittytune.data.local.PlayerPreferences().setAutoUpdateEnabled(enabled)
    }

    /**
     * Checks if KittyTune is running inside a Nix / NixOS environment.
     * On NixOS or when installed via Nix, binaries are stored in the immutable /nix/store
     * and updates must be performed declaratively (e.g. `nix flake update`),
     * so background pacman/dpkg/rpm invocations are skipped.
     */
    fun isRunningOnNix(): Boolean {
        val javaHome = System.getProperty("java.home", "")
        val appPath = System.getProperty("jpackage.app.path", "")
        val inNixStore = javaHome.contains("/nix/store") || appPath.contains("/nix/store")
        val hasNixOs = File("/etc/NIXOS").exists() || File("/run/current-system/nixos-version").exists()
        return inNixStore || hasNixOs
    }

    fun testLocalInstall(installerFile: File? = null) {
        val downloadsDir = File(System.getProperty("user.home"), "Downloads")
        val updateDir = File(System.getProperty("java.io.tmpdir"), "KittyTuneUpdates")
        val isWin = System.getProperty("os.name", "").lowercase().contains("win")
        val validExts = if (isWin) listOf(".msi") else listOf(".deb", ".rpm", ".pkg.tar.zst", ".dmg", ".appimage")
        val file = installerFile
            // Check update temp dir for valid update file
            ?: updateDir.listFiles()
                ?.filter { f -> (f.name.startsWith("update_") || f.name.startsWith("KittyTune", ignoreCase = true) || f.name.startsWith("kitty-tune", ignoreCase = true)) && validExts.any { f.name.endsWith(it, ignoreCase = true) } }
                ?.maxByOrNull { it.lastModified() }
            // Check cache dir for valid update file
            ?: AppDirs.cacheDir.listFiles()
                ?.filter { f -> (f.name.startsWith("update_") || f.name.startsWith("KittyTune", ignoreCase = true) || f.name.startsWith("kitty-tune", ignoreCase = true)) && validExts.any { f.name.endsWith(it, ignoreCase = true) } }
                ?.maxByOrNull { it.lastModified() }
            // Check Downloads folder for valid KittyTune installer
            ?: downloadsDir.listFiles()
                ?.filter { f -> (f.name.startsWith("KittyTune", ignoreCase = true) || f.name.startsWith("kitty-tune", ignoreCase = true)) && validExts.any { f.name.endsWith(it, ignoreCase = true) } }
                ?.maxByOrNull { it.lastModified() }
            ?: return
        downloadedInstallerFile = file
        _status.value = UpdateStatus.INSTALLING
        _isDialogVisible.value = true
        installScope.launch {
            performBackgroundInstall(file)
        }
    }

    fun showDialog() {
        _isDialogVisible.value = true
    }

    fun hideDialog() {
        _isDialogVisible.value = false
    }

    fun pauseDownload() {
        if (_status.value == UpdateStatus.DOWNLOADING) {
            _status.value = UpdateStatus.PAUSED
        }
    }

    fun getOtherKittyTuneProcesses(): List<ProcessHandle> {
        return try {
            ProcessHandle.allProcesses().use { stream ->
                val handles = stream.toList()
                val snapshots = handles.map { handle ->
                    val info = handle.info()
                    AppProcessInfo(
                        handle.pid(), handle.parent().map { it.pid() }.orElse(null),
                        info.command().orElse(""), info.commandLine().orElse(""),
                    )
                }
                val ids = otherKittyTuneProcessIds(ProcessHandle.current().pid(), snapshots)
                handles.filter { it.pid() in ids }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun killOtherKittyTuneProcesses() {
        try {
            val others = getOtherKittyTuneProcesses()
            others.forEach { handle ->
                runCatching { handle.destroyForcibly() }
            }
            others.forEach { handle ->
                runCatching { handle.onExit().get(5, java.util.concurrent.TimeUnit.SECONDS) }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun killInstancesAndContinue() {
        downloadedInstallerFile?.let { file ->
            _status.value = UpdateStatus.INSTALLING
            installScope.launch {
                killOtherKittyTuneProcesses()
                performBackgroundInstall(file)
            }
        }
    }

    fun retryInstall() {
        val file = authFailedFile ?: downloadedInstallerFile ?: return
        authFailedFile = null
        _status.value = UpdateStatus.WAITING_FOR_AUTH
        installScope.launch {
            performBackgroundInstall(file)
        }
    }

    suspend fun checkOnStartup() {
        // Tells the native build what to clean up, whichever way it ends up installed (see NativeMigration).
        withContext(Dispatchers.IO) { NativeMigration.recordLeftoversForNativeBuild() }
        // The move to the native build is asked about even with automatic updates off: it is a one-time
        // prompt the person answers, never an install done behind their back.
        checkForUpdate(isManual = false, migrationOnly = !isAutoUpdateEnabled())
    }

    private val client: OkHttpClient
        get() = com.alananasss.kittytune.data.network.ProxyManager.getOkHttpClient()
    private const val AUTO_CHECK_COOLDOWN_MS = 15 * 60 * 1000L

    suspend fun checkForUpdate(isManual: Boolean = false, migrationOnly: Boolean = false) {
        val migrationPending = runCatching { prefs.getBoolean(KEY_MIGRATION_PENDING, false) }.getOrDefault(false)
        if (!isManual && !migrationPending && testFeedUrl == null) {
            val lastCheck = prefs.getLong(KEY_LAST_CHECK, 0L)
            val now = System.currentTimeMillis()
            if (now - lastCheck < AUTO_CHECK_COOLDOWN_MS) {
                return
            }
        }

        _status.value = UpdateStatus.CHECKING

        try {
            val currentVersion = AppUtils.getAppVersion().replace("v", "")
            // The highest stable release, not GitHub's "latest" flag: that flag stays on the 1.9 bridge while
            // the native line ships, so that 1.8 and older (which only read /latest) never install 2.x directly.
            val release = if (testFeedUrl != null) {
                NativeMigration.pickNewestRelease(fetchTestFeed(testFeedUrl), currentVersion, ::isNewerVersion) ?: GithubRelease()
            } else {
                runCatching {
                    NativeMigration.pickNewestRelease(GithubClient.api.getReleases(), currentVersion, ::isNewerVersion)
                }.getOrNull() ?: GithubClient.api.getLatestRelease()
            }

            val remoteVersion = release.versionName.replace("v", "")
            val newer = isNewerVersion(currentVersion, remoteVersion)
            val migration = newer && NativeMigration.isNativeVersion(remoteVersion) &&
                NativeMigration.isRunningJvmBuild(currentVersion)
            runCatching { prefs.putBoolean(KEY_MIGRATION_PENDING, migration) }

            if (migrationOnly && !migration) {
                _status.value = UpdateStatus.IDLE
            } else if (migration) {
                releaseInfo = release
                _status.value = UpdateStatus.AVAILABLE
                _isDialogVisible.value = false
                _migrationAvailable.value = true
                // A check asked for by hand ("Check for updates") brings the screen back after "Later": it used
                // to stay hidden, and since the move never opens the regular dialog, the check showed nothing.
                if (isManual) _migrationPostponed.value = false
            } else if (newer) {
                releaseInfo = release
                _status.value = UpdateStatus.AVAILABLE
                _isDialogVisible.value = true
            } else {
                _status.value = if (isManual) UpdateStatus.NO_UPDATE else UpdateStatus.IDLE
                if (isManual) {
                    com.alananasss.kittytune.core.Toaster.show(
                        com.alananasss.kittytune.core.str("update_no_update_toast")
                    )
                }
            }
            // Committed after the release list actually came back: written before the request as
            // it was, a network failure still consumed the 15-minute window, and start-ups behind
            // a flaky proxy could skip update checks indefinitely.
            if (!isManual) {
                try { prefs.putLong(KEY_LAST_CHECK, System.currentTimeMillis()) } catch (_: Exception) {}
            }
        } catch (e: Exception) {
            e.printStackTrace()
            _status.value = if (isManual) UpdateStatus.ERROR else UpdateStatus.IDLE
            if (isManual) {
                com.alananasss.kittytune.core.Toaster.show(
                    com.alananasss.kittytune.core.str("update_check_error_toast")
                )
            }
        }
    }

    fun findMatchingAsset(): GithubAsset? {
        val assets = releaseInfo?.assets ?: return null
        val osName = System.getProperty("os.name", "").lowercase()
        val osArch = System.getProperty("os.arch", "").lowercase()
        val isArm = osArch.contains("arm") || osArch.contains("aarch64")

        return when {
            osName.contains("win") -> {
                assets.find { it.name.endsWith(".msi", ignoreCase = true) }
            }
            osName.contains("mac") -> {
                // one DMG per architecture (an Apple Silicon build does not open on an Intel Mac)
                val dmgs = assets.filter { it.name.endsWith(".dmg", ignoreCase = true) }
                dmgs.find { it.name.contains(if (isArm) "-arm64" else "-x64", ignoreCase = true) }
                    ?: dmgs.firstOrNull { !it.name.contains("-arm64", ignoreCase = true) && !it.name.contains("-x64", ignoreCase = true) }
            }
            osName.contains("nux") || osName.contains("nix") -> {
                val osRelease = runCatching {
                    val releaseFile = File("/etc/os-release").takeIf { it.isFile } ?: File("/usr/lib/os-release")
                    releaseFile.readText()
                }.getOrDefault("")
                val family = linuxPackageFamily(
                    osRelease,
                    File("/etc/arch-release").exists() || File("/etc/pacman.conf").exists(),
                    File("/etc/debian_version").exists(),
                    File("/etc/redhat-release").exists() || File("/etc/fedora-release").exists(),
                )
                selectLinuxUpdateAsset(assets, osArch, family)
            }
            else -> assets.firstOrNull()
        }
    }

    suspend fun downloadUpdate() {
        if (isRunningOnNix()) {
            val url = releaseInfo?.releaseUrl ?: "https://github.com/alan7383/KittyTuneDesktop/releases"
            com.alananasss.kittytune.core.openUrl(url)
            return
        }

        val asset = findMatchingAsset()

        if (asset == null) {
            _status.value = UpdateStatus.ERROR
            return
        }

        val isResuming = _status.value == UpdateStatus.PAUSED
        _status.value = UpdateStatus.DOWNLOADING

        withContext(Dispatchers.IO) {
            try {
                val updateDir = File(System.getProperty("java.io.tmpdir"), "KittyTuneUpdates").apply { mkdirs() }
                // Use the exact asset name. Windows Installer (MSI) validates the package name against
                // its registered database during repair/upgrades; an 'update_' prefix causes Error 1316/1603.
                var file = File(updateDir, asset.name)

                var existingLength = 0L
                if (isResuming && file.exists()) {
                    existingLength = file.length()
                } else {
                    cleanupOldUpdateCache()
                    if (file.exists()) {
                        val deleted = runCatching { file.delete() }.getOrDefault(false)
                        if (!deleted) {
                            file = File(updateDir, "${System.currentTimeMillis()}_${asset.name}")
                        }
                    }
                }

                val downloadClient = client.newBuilder()
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .build()

                val requestBuilder = Request.Builder()
                    .url(asset.browserDownloadUrl)
                    .header("User-Agent", "KittyTuneDesktop")

                if (existingLength > 0) {
                    requestBuilder.header("Range", "bytes=$existingLength-")
                }

                val response = downloadClient.newCall(requestBuilder.build()).execute()

                if (!response.isSuccessful && response.code != 206) {
                    throw Exception("HTTP Error ${response.code}")
                }

                // A server or proxy that ignores the Range header answers 200 with the FULL body,
                // not 206 with the tail. Appending that body to the already-downloaded head built
                // an installer with every byte twice — corrupted, and it installed as such (the
                // audit's "reprise update HTTP 200 sur Range = installateur corrompu"). A 200 on a
                // resume means no resume support: drop the partial file and start over.
                if (existingLength > 0 && response.code != 206) {
                    existingLength = 0L
                    runCatching { file.delete() }
                }

                val body = response.body
                val contentLength = body.contentLength()
                val totalSize = if (existingLength > 0) {
                    existingLength + (if (contentLength > 0) contentLength else 0L)
                } else {
                    if (contentLength > 0) contentLength else asset.size
                }

                _downloadSize.value = totalSize

                try {
                    body.byteStream().use { input ->
                        FileOutputStream(file, existingLength > 0).use { output ->
                            val buffer = ByteArray(8 * 1024)
                            var bytesCopied = existingLength
                            var read: Int
                            while (input.read(buffer).also { read = it } >= 0) {
                                if (_status.value == UpdateStatus.PAUSED) {
                                    return@withContext
                                }
                                if (_status.value != UpdateStatus.DOWNLOADING) {
                                    output.close()
                                    runCatching { file.delete() }
                                    return@withContext
                                }
                                output.write(buffer, 0, read)
                                bytesCopied += read
                                if (totalSize > 0) {
                                    _downloadProgress.value = bytesCopied.toFloat() / totalSize.toFloat()
                                }
                            }
                            output.flush()
                        }
                    }
                } catch (e: java.io.FileNotFoundException) {
                    val fallbackFile = File(File(System.getProperty("java.io.tmpdir"), "KittyTuneUpdates"), "${System.currentTimeMillis()}_${asset.name}")
                    body.byteStream().use { input ->
                        FileOutputStream(fallbackFile, false).use { output ->
                            val buffer = ByteArray(8 * 1024)
                            var bytesCopied = 0L
                            var read: Int
                            while (input.read(buffer).also { read = it } >= 0) {
                                if (_status.value == UpdateStatus.PAUSED || _status.value != UpdateStatus.DOWNLOADING) {
                                    output.close()
                                    runCatching { fallbackFile.delete() }
                                    return@withContext
                                }
                                output.write(buffer, 0, read)
                                bytesCopied += read
                                if (totalSize > 0) {
                                    _downloadProgress.value = bytesCopied.toFloat() / totalSize.toFloat()
                                }
                            }
                            output.flush()
                        }
                    }
                    file = fallbackFile
                }

                if (_status.value == UpdateStatus.PAUSED) {
                    return@withContext
                }

                if (_status.value != UpdateStatus.DOWNLOADING) {
                    file.delete()
                    return@withContext
                }

                downloadedInstallerFile = file

                // Step 2: Perform background installation within KittyTune UI
                _status.value = UpdateStatus.INSTALLING
                performBackgroundInstall(file)
            } catch (e: Exception) {
                e.printStackTrace()
                _status.value = UpdateStatus.ERROR
            } finally {
                _downloadSize.value = 0L
            }
        }
    }

    private fun performBackgroundInstall(file: File) {
        try {
            if (getOtherKittyTuneProcesses().isNotEmpty()) {
                _status.value = UpdateStatus.MULTIPLE_INSTANCES
                return
            }

            val osName = System.getProperty("os.name", "").lowercase()

            // On Windows, running executables and DLLs cannot be overwritten in place.
            // When download completes, we mark READY_TO_INSTALL so the user can choose when to restart.
            // When user clicks "Restart to update" (restartApp()), the detached PowerShell helper script
            // is executed right as the process exits, installing without file lock errors.
            if (osName.contains("win")) {
                downloadedInstallerFile = file
                _status.value = UpdateStatus.READY_TO_INSTALL
                return
            }

            if (osName.contains("mac")) {
                require(file.isFile && file.extension.equals("dmg", ignoreCase = true))
                _status.value = UpdateStatus.READY_TO_INSTALL
                return
            }

            val args = when {
                osName.contains("nux") || osName.contains("nix") -> {
                    when {
                        file.name.endsWith(".pkg.tar.zst", ignoreCase = true) -> {
                            // Up to 2.0 the Arch packages were archived by the CI user, so pacman installed
                            // /opt/kitty-tune owned by uid 1001, and pacman never changes the owner of a directory
                            // that already exists. Handing the folder back to root repairs those installations.
                            arrayOf(
                                "pkexec", "/bin/sh", "-c",
                                "pacman -U --noconfirm \"$1\" && if [ -d /opt/kitty-tune ]; then chown -R root:root /opt/kitty-tune; fi",
                                "kittytune-update", file.absolutePath,
                            )
                        }
                        file.name.endsWith(".deb", ignoreCase = true) && isMigrating -> {
                            arrayOf("pkexec", "/bin/sh", "-c", NativeMigration.DEB_MIGRATION_SCRIPT, "kittytune-migrate", file.absolutePath)
                        }
                        file.name.endsWith(".deb", ignoreCase = true) -> {
                            arrayOf("pkexec", "dpkg", "-i", file.absolutePath)
                        }
                        file.name.endsWith(".rpm", ignoreCase = true) -> {
                            val rpmManager = when {
                                File("/usr/bin/dnf").exists() -> "dnf"
                                File("/usr/bin/zypper").exists() -> "zypper"
                                File("/usr/bin/yum").exists() -> "yum"
                                else -> "dnf"
                            }
                            if (isMigrating) {
                                arrayOf("pkexec", "/bin/sh", "-c", NativeMigration.RPM_MIGRATION_SCRIPT, "kittytune-migrate", file.absolutePath, rpmManager)
                            } else {
                                arrayOf("pkexec", rpmManager, "install", "-y", file.absolutePath)
                            }
                        }
                        file.name.endsWith(".AppImage", ignoreCase = true) -> {
                            file.setExecutable(true, false)
                            var launch = file
                            if (isMigrating) {
                                // The native AppImage takes the old one's place, so launchers and menu entries
                                // pointing at it open 2.x from now on instead of the JVM build again.
                                replaceRunningAppImage(file)?.let { launch = it }
                                NativeMigration.removeNow()
                            }
                            // Started once this process is gone: launched right away, the new AppImage found this
                            // one still holding the single-instance lock, handed itself over to it and quit, and
                            // nothing was left running once this one exited.
                            ProcessBuilder(
                                "/bin/sh", "-c",
                                "while kill -0 \"$1\" 2>/dev/null; do sleep 0.2; done; exec \"$2\"",
                                "kittytune-relaunch", ProcessHandle.current().pid().toString(), launch.absolutePath,
                            ).redirectOutput(File("/dev/null")).redirectError(File("/dev/null")).start()
                            _status.value = UpdateStatus.READY_TO_INSTALL
                            kotlin.system.exitProcess(0)
                        }
                        else -> emptyArray()
                    }
                }
                else -> emptyArray()
            }

            if (args.isNotEmpty()) {
                val needsAuth = args.firstOrNull() == "pkexec"
                if (needsAuth) _status.value = UpdateStatus.WAITING_FOR_AUTH
                val process = ProcessBuilder(*args)
                    .redirectErrorStream(true)
                    .start()
                currentInstallProcess = process

                try {
                    val result = awaitInstallerResult(process, needsAuth) {
                        if (_status.value == UpdateStatus.WAITING_FOR_AUTH || !needsAuth) {
                            _status.value = UpdateStatus.INSTALLING
                        }
                    }
                    if (result == UpdateStatus.AUTH_FAILED) {
                        authFailedFile = file
                    }
                    _status.value = result
                } finally {
                    currentInstallProcess = null
                }
                return
            }
            _status.value = UpdateStatus.READY_TO_INSTALL
        } catch (e: Exception) {
            e.printStackTrace()
            _status.value = UpdateStatus.ERROR
        }
    }

    internal fun resolveKittyTuneExe(): File? {
        val jpackagePath = System.getProperty("jpackage.app-path") ?: System.getProperty("jpackage.app.path")
        if (jpackagePath != null) {
            val path = File(jpackagePath)
            val launcher = if (path.isDirectory) File(path, "KittyTune.exe") else path
            return launcher.takeIf { it.isAbsolute && it.isFile && it.name.equals("KittyTune.exe", ignoreCase = true) }
        }
        val possibleExePaths = mutableListOf<File>()
        possibleExePaths.addAll(listOfNotNull(
            File(System.getenv("LOCALAPPDATA") ?: "", "KittyTune/KittyTune.exe"),
            File(System.getenv("LOCALAPPDATA") ?: "", "Programs/KittyTune/KittyTune.exe"),
            File(System.getProperty("user.dir") ?: "", "KittyTune.exe"),
            File(System.getenv("ProgramFiles") ?: "", "KittyTune/KittyTune.exe")
        ))
        return possibleExePaths.firstOrNull { it.exists() && it.isFile }
    }

    internal fun buildWindowsUpdaterScript(
        targetPid: Long,
        installerFile: File,
        kittyExe: File?,
        logFile: File,
        msiLogFile: File,
    ): String {
        val escapedInstaller = installerFile.absolutePath.replace("'", "''")
        val escapedTargetExe = (kittyExe?.absolutePath ?: "").replace("'", "''")
        val escapedLog = logFile.absolutePath.replace("'", "''")
        val escapedMsiLog = msiLogFile.absolutePath.replace("'", "''")
        val isMsi = installerFile.name.endsWith(".msi", ignoreCase = true)
        val expectedVersion = releaseInfo?.versionName.orEmpty().replace("'", "''")
        val support = requireNotNull(javaClass.getResourceAsStream("/updater/windows-install-support.ps1")).use {
            it.bufferedReader(Charsets.UTF_8).readText()
        }

        val installCmd = if (isMsi) {
            """
            Log "Executing msiexec..."
            ${'$'}p = Start-Process -FilePath 'msiexec.exe' -ArgumentList @('/i', '"$escapedInstaller"', '/qn', 'REINSTALLMODE=amus', ('INSTALLDIR="{0}"' -f ${'$'}installDir), '/norestart', 'MSIINSTALLPERUSER=1', 'ALLUSERS=2', 'REBOOT=ReallySuppress', '/l*v', '"$escapedMsiLog"') -Wait -PassThru -WindowStyle Hidden
            Log "msiexec silent install finished with exit code ${'$'}(${'$'}p.ExitCode)"

            # Fallback 1: If exit code 1638 (same version already installed), retry with REINSTALL=ALL
            if (${'$'}p.ExitCode -eq 1638) {
                Log "Detected exit code 1638 (same version). Retrying silent reinstall..."
                ${'$'}p = Start-Process -FilePath 'msiexec.exe' -ArgumentList @('/i', '"$escapedInstaller"', 'REINSTALL=ALL', '/qn', 'REINSTALLMODE=amus', ('INSTALLDIR="{0}"' -f ${'$'}installDir), '/norestart', 'MSIINSTALLPERUSER=1', 'ALLUSERS=2', 'REBOOT=ReallySuppress', '/l*v', '"$escapedMsiLog"') -Wait -PassThru -WindowStyle Hidden
                Log "msiexec silent reinstall finished with exit code ${'$'}(${'$'}p.ExitCode)"
            }

            # Fallback 2: If silent install failed (e.g. 1603 due to UAC elevation required), retry with basic UI (/qb)
            if (${'$'}p.ExitCode -notin @(0, 3010, 1641)) {
                Log "Silent install failed (${'$'}(${'$'}p.ExitCode)). Retrying with basic UI (/qb)..."
                ${'$'}p = Start-Process -FilePath 'msiexec.exe' -ArgumentList @('/i', '"$escapedInstaller"', '/qb', 'REINSTALLMODE=amus', ('INSTALLDIR="{0}"' -f ${'$'}installDir), '/norestart', 'MSIINSTALLPERUSER=1', 'ALLUSERS=2', 'REBOOT=ReallySuppress', '/l*v', '"$escapedMsiLog"') -Wait -PassThru
                Log "msiexec basic UI install finished with exit code ${'$'}(${'$'}p.ExitCode)"
                if (${'$'}p.ExitCode -eq 1638) {
                    Log "Retrying basic UI install with REINSTALL=ALL..."
                    ${'$'}p = Start-Process -FilePath 'msiexec.exe' -ArgumentList @('/i', '"$escapedInstaller"', 'REINSTALL=ALL', '/qb', 'REINSTALLMODE=amus', ('INSTALLDIR="{0}"' -f ${'$'}installDir), '/norestart', 'MSIINSTALLPERUSER=1', 'ALLUSERS=2', 'REBOOT=ReallySuppress', '/l*v', '"$escapedMsiLog"') -Wait -PassThru
                    Log "msiexec basic UI reinstall finished with exit code ${'$'}(${'$'}p.ExitCode)"
                }
            }

            # Fallback 3: Full interactive wizard if basic UI still failed
            if (${'$'}p.ExitCode -notin @(0, 3010, 1641)) {
                Log "Basic UI install failed (${'$'}(${'$'}p.ExitCode)). Retrying with interactive installer..."
                ${'$'}p = Start-Process -FilePath 'msiexec.exe' -ArgumentList @('/i', '"$escapedInstaller"', '/norestart', 'REINSTALLMODE=amus', ('INSTALLDIR="{0}"' -f ${'$'}installDir), 'MSIINSTALLPERUSER=1', 'ALLUSERS=2', 'REBOOT=ReallySuppress', '/l*v', '"$escapedMsiLog"') -Wait -PassThru
                Log "msiexec interactive install finished with exit code ${'$'}(${'$'}p.ExitCode)"
            }
            """.trimIndent()
        } else {
            """
            Log "Executing setup executable..."
            ${'$'}p = Start-Process -FilePath '$escapedInstaller' -ArgumentList @('/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART', '/SP-') -Wait -PassThru -WindowStyle Hidden
            Log "Setup finished with exit code ${'$'}(${'$'}p.ExitCode)"
            if (${'$'}p.ExitCode -notin @(0, 3010, 1641)) {
                Log "Silent setup failed (${'$'}(${'$'}p.ExitCode)). Retrying with interactive installer..."
                ${'$'}p = Start-Process -FilePath '$escapedInstaller' -Wait -PassThru
                Log "Interactive setup finished with exit code ${'$'}(${'$'}p.ExitCode)"
            }
            """.trimIndent()
        }

        return """
            # KittyTune Windows Auto-Updater Script
            ${'$'}ErrorActionPreference = 'Stop'
            $support
            ${'$'}exePath = '$escapedTargetExe'
            ${'$'}logFile = '$escapedLog'
            function Log(${'$'}msg) {
                ${'$'}ts = Get-Date -Format "yyyy-MM-dd HH:mm:ss"
                "[${'$'}ts] ${'$'}msg" | Out-File -LiteralPath ${'$'}logFile -Append -Encoding utf8
            }

            Log "Starting updater for PID $targetPid"
            try {
                if (![IO.File]::Exists(${'$'}exePath)) { throw 'Cannot determine the running KittyTune installation.' }
                ${'$'}installDir = [IO.Path]::GetDirectoryName(${'$'}exePath)
                ${'$'}expectedVersion = '$expectedVersion'
                if (![string]::IsNullOrWhiteSpace(${'$'}expectedVersion)) {
                    ${'$'}expectedKey = Get-KittyTuneVersionKey ${'$'}expectedVersion
                } else {
                    ${'$'}expectedVersion = Get-KittyTuneMsiVersion '$escapedInstaller'
                    ${'$'}expectedKey = Get-KittyTuneVersionKey ${'$'}expectedVersion
                }
                ${if (isMsi) "Assert-KittyTuneMsiTarget '$escapedInstaller' ${'$'}installDir" else ""}
            } catch {
                Log "Cannot start update: ${'$'}(${'$'}_.Exception.Message)"
                throw
            }
            ${'$'}targetPid = $targetPid
            try {
                ${'$'}proc = Get-Process -Id ${'$'}targetPid -ErrorAction Stop
                Log "Waiting for process ${'$'}targetPid to exit..."
                ${'$'}null = ${'$'}proc.WaitForExit(30000)
            } catch {
                Log "Process ${'$'}targetPid is not running or already exited."
            }

            Log "Stopping processes for ${'$'}exePath..."
            ${'$'}bridgePath = [IO.Path]::GetFullPath((Join-Path ${'$'}installDir '${WindowsSmtcService.LEGACY_BRIDGE_PATH}'))
            ${'$'}procs = Get-Process -Name "KittyTune", "WindowsSmtcBridge" -ErrorAction SilentlyContinue | Where-Object {
                try {
                    ${'$'}processPath = [IO.Path]::GetFullPath(${'$'}_.Path)
                    ${'$'}processPath.Equals(${'$'}exePath,[StringComparison]::OrdinalIgnoreCase) -or
                        ${'$'}processPath.Equals(${'$'}bridgePath,[StringComparison]::OrdinalIgnoreCase)
                }
                catch { ${'$'}false }
            }
            if (${'$'}procs) {
                ${'$'}procs | Stop-Process -Force -ErrorAction SilentlyContinue
                ${'$'}procs | ForEach-Object {
                    try { ${'$'}null = ${'$'}_.WaitForExit(10000) } catch {}
                }
            }
            Start-Sleep -Seconds 2

            ${'$'}shortcuts = @(Save-KittyTuneShortcuts -Executable ${'$'}exePath)
            ${'$'}installed = ${'$'}false
            try {
                $installCmd
                if (${'$'}p.ExitCode -notin @(0, 3010, 1641)) { throw "Installer failed with exit code ${'$'}(${'$'}p.ExitCode)." }
                if (${'$'}p.ExitCode -in @(3010, 1641)) { Log 'Update installed; Windows restart is required before relaunch.'; return }
                ${'$'}actualVersion = Get-KittyTuneVersion ${'$'}exePath
                if ((Get-KittyTuneVersionKey ${'$'}actualVersion) -ne ${'$'}expectedKey) {
                    throw "Expected version ${'$'}expectedVersion at ${'$'}exePath, found ${'$'}actualVersion."
                }
                try {
                    [IO.File]::WriteAllText((Join-Path ${'$'}installDir 'version.txt'), ${'$'}actualVersion + [Environment]::NewLine)
                } catch { Log "Could not refresh version.txt: ${'$'}(${'$'}_.Exception.Message)" }
                ${'$'}installed = ${'$'}true
            } catch {
                Log "Update failed: ${'$'}(${'$'}_.Exception.Message)"
                throw
            } finally { Restore-KittyTuneShortcuts -Snapshot ${'$'}shortcuts }
            if (${'$'}installed) {
                Log "Relaunching verified version ${'$'}actualVersion from ${'$'}exePath"
                Start-Process -FilePath ${'$'}exePath
            }
            Log "Updater script finished."
        """.trimIndent()
    }

    /** Restart the application after in-app installation. */
    fun restartApp() {
        var launched = false
        try {
            val osName = System.getProperty("os.name", "").lowercase()
            when {
                osName.contains("win") && isMigrating && downloadedInstallerFile?.exists() == true -> {
                    if (!startWindowsMigration(requireNotNull(downloadedInstallerFile))) {
                        _status.value = UpdateStatus.ERROR
                        return
                    }
                    launched = true
                }
                osName.contains("win") -> {
                    val installer = downloadedInstallerFile
                    if (installer != null && installer.exists()) {
                        val currentPid = runCatching { ProcessHandle.current().pid() }.getOrDefault(0L)
                        val targetExe = resolveKittyTuneExe()
                        if (targetExe == null) {
                            _status.value = UpdateStatus.ERROR
                            return
                        }
                        val tmpDir = File(System.getProperty("java.io.tmpdir"), "KittyTuneUpdates")
                        tmpDir.mkdirs()
                        val scriptFile = File(tmpDir, "update_install_${System.currentTimeMillis()}.ps1")
                        val logFile = File(tmpDir, "kittytune_updater.log")
                        val msiLogFile = File(tmpDir, "kittytune_msi.log")
                        val scriptContent = buildWindowsUpdaterScript(
                            targetPid = currentPid,
                            installerFile = installer,
                            kittyExe = targetExe,
                            logFile = logFile,
                            msiLogFile = msiLogFile
                        )
                        scriptFile.writeBytes(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + scriptContent.toByteArray(Charsets.UTF_8))

                        ProcessBuilder(
                            "powershell.exe",
                            "-NonInteractive",
                            "-WindowStyle", "Hidden",
                            "-ExecutionPolicy", "Bypass",
                            "-File", scriptFile.absolutePath
                        ).start()
                        launched = true
                    } else {
                        val existingExe = resolveKittyTuneExe()
                        if (existingExe != null) {
                            val escapedPath = existingExe.absolutePath.replace("'", "''")
                            ProcessBuilder(
                                "powershell.exe",
                                "-NonInteractive",
                                "-WindowStyle", "Hidden",
                                "-Command", "Start-Sleep -Seconds 1; Start-Process -FilePath '$escapedPath'"
                            ).start()
                            launched = true
                        }
                    }
                }
                osName.contains("nux") || osName.contains("nix") -> {
                    val jpackagePath = System.getProperty("jpackage.app.path")
                    val possibleBinPaths = mutableListOf<File>()
                    if (isMigrating) {
                        // The native Arch package puts the executable at the root of /opt/kitty-tune, the native
                        // .deb and .rpm (built by electron-builder) under /opt/KittyTune.
                        possibleBinPaths.add(File("/opt/kitty-tune/KittyTune"))
                        possibleBinPaths.add(File("/opt/KittyTune/KittyTune"))
                        NativeMigration.removeNow()
                        // Installed by now: the package would otherwise sit in the temporary folder until a reboot.
                        downloadedInstallerFile?.takeIf { !it.name.endsWith(".AppImage", ignoreCase = true) }?.delete()
                    }
                    jpackagePath?.let { p ->
                        val f = File(p)
                        if (f.isFile) possibleBinPaths.add(f)
                        else if (f.isDirectory) {
                            listOf("bin/KittyTune", "bin/kitty-tune").forEach { sub ->
                                File(f, sub).let { if (it.exists()) possibleBinPaths.add(it) }
                            }
                        }
                    }
                    possibleBinPaths.addAll(listOfNotNull(
                        File("/opt/kitty-tune/bin/KittyTune"),
                        File("/opt/kitty-tune/bin/kitty-tune"),
                        File("/opt/KittyTune/bin/KittyTune"),
                        File("/opt/KittyTune/bin/kittytune"),
                        File("/usr/bin/KittyTune"),
                        File("/usr/bin/kittytune"),
                        File("/usr/bin/kitty-tune"),
                        File("/usr/local/bin/KittyTune"),
                        File("/usr/local/bin/kittytune"),
                        File("/usr/local/bin/kitty-tune")
                    ))
                    val existingBin = possibleBinPaths.firstOrNull { it.exists() && it.isFile }
                    if (existingBin != null) {
                        val devNull = File("/dev/null")
                        val args = mutableListOf<String>()
                        when {
                            File("/usr/bin/systemd-run").exists() -> args.addAll(listOf(
                                "systemd-run", 
                                "--user", 
                                "--setenv=DISPLAY=${System.getenv("DISPLAY") ?: ":0"}",
                                "--setenv=WAYLAND_DISPLAY=${System.getenv("WAYLAND_DISPLAY") ?: ""}",
                                "--setenv=XDG_RUNTIME_DIR=${System.getenv("XDG_RUNTIME_DIR") ?: ""}",
                                existingBin.absolutePath
                            ))
                            File("/usr/bin/gtk-launch").exists() -> args.addAll(listOf("gtk-launch", "kitty-tune"))
                            File("/usr/bin/dex").exists() -> args.addAll(listOf("dex", "/usr/share/applications/kitty-tune.desktop"))
                            else -> args.add(existingBin.absolutePath)
                        }

                        try {
                            ProcessBuilder(args)
                                .directory(File("/"))
                                .redirectOutput(devNull)
                                .redirectError(devNull)
                                .start()
                        } catch (e: Exception) {
                            val cmdStr = args.joinToString(" ") { if (it.contains(" ")) "\"$it\"" else it }
                            NativeCLibrary.INSTANCE?.system("$cmdStr >/dev/null 2>&1 &")
                        }
                        
                        try {
                            ProcessBuilder("kill", "-9", ProcessHandle.current().pid().toString()).start()
                        } catch (e: Exception) {
                            NativeCLibrary.INSTANCE?.system("kill -9 ${ProcessHandle.current().pid()}")
                        }
                        Thread.sleep(1000)
                    }
                }
                osName.contains("mac") -> {
                    if (!_status.compareAndSet(UpdateStatus.READY_TO_INSTALL, UpdateStatus.INSTALLING)) return
                    try {
                        if (!startMacUpdate()) {
                            _status.value = UpdateStatus.READY_TO_INSTALL
                            return
                        }
                        launched = true
                    } catch (e: Exception) {
                        e.printStackTrace()
                        _status.value = UpdateStatus.ERROR
                        return
                    }
                }
            }
            if (!launched) {
                relaunchJavaDevMode()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            relaunchJavaDevMode()
        }
        if (launched) {
            Thread.sleep(500)
        }
        if (System.getProperty("os.name", "").lowercase().let { it.contains("nux") || it.contains("nix") }) {
            try {
                ProcessBuilder("kill", "-9", ProcessHandle.current().pid().toString()).start()
            } catch (e: Exception) {
                NativeCLibrary.INSTANCE?.system("kill -9 ${ProcessHandle.current().pid()}")
            }
            Thread.sleep(1000)
        } else {
            kotlin.system.exitProcess(0)
        }
    }

    private fun startMacUpdate(): Boolean {
        val dmg = requireNotNull(downloadedInstallerFile).canonicalFile
        require(dmg.isFile && dmg.extension.equals("dmg", ignoreCase = true))
        val bundle = sequenceOf(System.getProperty("jpackage.app-path"), System.getProperty("java.home"))
            .filterNotNull()
            .flatMap { path -> generateSequence(File(path).canonicalFile) { it.parentFile } }
            .firstOrNull { it.name.endsWith(".app") && File(it, "Contents/MacOS/KittyTune").isFile }

        if (bundle == null || !bundle.parentFile.canWrite()) {
            // A development launch or a read-only installation needs the regular Finder workflow.
            check(ProcessBuilder("/usr/bin/open", dmg.path).start().waitFor() == 0)
            com.alananasss.kittytune.core.Toaster.show(com.alananasss.kittytune.core.str("update_mac_manual"))
            hideDialog()
            return false
        }

        val arch = when (System.getProperty("os.arch").lowercase()) {
            "aarch64", "arm64" -> "arm64"
            "amd64", "x86_64" -> "x86_64"
            else -> error("Unsupported macOS architecture")
        }
        val work = java.nio.file.Files.createTempDirectory("kittytune-mac-update-").toFile()
        val script = File(work, "install.sh")
        checkNotNull(javaClass.getResourceAsStream("/updater/install-macos.sh")).use { input ->
            script.outputStream().use { input.copyTo(it) }
        }
        val log = File(work, "update.log")
        val leftovers = if (isMigrating) NativeMigration.writeLeftoverList(File(work, "leftovers.txt")).path else ""
        ProcessBuilder(
            "/bin/bash", script.path, ProcessHandle.current().pid().toString(),
            dmg.path, bundle.path, arch, work.path,
            com.alananasss.kittytune.core.str("update_mac_failed") + "\n" + log.path,
            leftovers,
        ).redirectErrorStream(true).redirectOutput(log).start()
        return true
    }

    /**
     * Replaces the AppImage this process was started from (`$APPIMAGE`) with [downloaded], in place. Renaming
     * over a running AppImage is safe: the running one keeps its mounted image until it exits.
     */
    private fun replaceRunningAppImage(downloaded: File): File? = runCatching {
        val current = System.getenv("APPIMAGE")?.let(::File)?.takeIf { it.isFile && it.parentFile?.canWrite() == true }
            ?: return null
        val staged = File(current.parentFile, ".${current.name}.native")
        downloaded.copyTo(staged, overwrite = true)
        staged.setExecutable(true, false)
        java.nio.file.Files.move(
            staged.toPath(), current.toPath(),
            java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
        )
        runCatching { downloaded.delete() }
        current
    }.onFailure { com.alananasss.kittytune.utils.Logger.w("UpdateManager", "Could not replace the AppImage: ${it.message}") }
        .getOrNull()

    /**
     * Hands the move to the native build over to `updater/windows-migrate-native.ps1`, which runs once this
     * process has exited: it installs the 2.x MSI where that package installs itself, checks the new
     * executable, points the existing shortcuts at it, removes the old installation folder and the JVM
     * build's leftovers, and starts KittyTune 2.x.
     */
    private fun startWindowsMigration(installer: File): Boolean {
        val oldExe = resolveKittyTuneExe() ?: return false
        val expected = releaseInfo?.versionName?.removePrefix("v").orEmpty()
        if (expected.isBlank()) return false
        val tmpDir = File(System.getProperty("java.io.tmpdir"), "KittyTuneUpdates").apply { mkdirs() }
        val stamp = System.currentTimeMillis()
        val script = File(tmpDir, "migrate_native_$stamp.ps1")
        val body = requireNotNull(javaClass.getResourceAsStream("/updater/windows-migrate-native.ps1")).use { it.readBytes() }
        // With a BOM, Windows PowerShell 5.1 reads the script as UTF-8 rather than the ANSI code page.
        script.writeBytes(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + body)
        val leftovers = NativeMigration.writeLeftoverList(File(tmpDir, "migrate_leftovers_$stamp.txt"))
        ProcessBuilder(
            "powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-ExecutionPolicy", "Bypass",
            "-File", script.absolutePath,
            "-TargetPid", ProcessHandle.current().pid().toString(),
            "-Installer", installer.absolutePath,
            "-OldExe", oldExe.absolutePath,
            "-ExpectedVersion", expected,
            "-LogFile", File(tmpDir, "kittytune_migration.log").absolutePath,
            "-MsiLog", File(tmpDir, "kittytune_migration_msi.log").absolutePath,
            "-CleanupList", leftovers.absolutePath,
            "-FailureMessage", com.alananasss.kittytune.core.str("native_migration_failed_dialog"),
        ).start()
        return true
    }

    private fun relaunchJavaDevMode() {
        try {
            val osName = System.getProperty("os.name", "").lowercase()
            val javaExeName = if (osName.contains("win")) "bin/java.exe" else "bin/java"
            val javaBin = File(System.getProperty("java.home"), javaExeName)
            val classPath = System.getProperty("java.class.path")
            if (javaBin.exists() && !classPath.isNullOrBlank()) {
                val devNull = if (osName.contains("win")) File("NUL") else File("/dev/null")
                ProcessBuilder(javaBin.absolutePath, "-cp", classPath, "com.alananasss.kittytune.MainKt")
                    .redirectOutput(devNull)
                    .redirectError(devNull)
                    .start()
            } else {
                com.alananasss.kittytune.core.Toaster.show(com.alananasss.kittytune.core.str("update_restarting_toast"))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun cleanupOldUpdateCache() {
        try {
            val updateDir = File(System.getProperty("java.io.tmpdir"), "KittyTuneUpdates")
            if (updateDir.exists()) {
                updateDir.listFiles()?.forEach { f ->
                    if (f.isFile && (f.name.endsWith(".msi", ignoreCase = true) || f.name.endsWith(".exe", ignoreCase = true) || f.name.startsWith("update_"))) {
                        if (!f.name.endsWith(".log", ignoreCase = true) && !f.name.endsWith(".ps1", ignoreCase = true)) {
                            runCatching { f.delete() }
                        }
                    }
                }
            }
            AppDirs.cacheDir.listFiles()?.forEach { f ->
                if (f.isFile && (f.name.endsWith(".msi", ignoreCase = true) || f.name.startsWith("update_"))) {
                    runCatching { f.delete() }
                }
            }
        } catch (_: Exception) {}
    }

    fun cancelDownload() {
        _downloadProgress.value = 0f
        _downloadSize.value = 0L
        downloadedInstallerFile = null
        if (releaseInfo != null) {
            _status.value = UpdateStatus.AVAILABLE
        } else {
            _status.value = UpdateStatus.IDLE
        }
        cleanupOldUpdateCache()
        _isDialogVisible.value = false
    }

    fun dismiss() {
        if (_status.value == UpdateStatus.DOWNLOADING || _status.value == UpdateStatus.PAUSED) {
            cancelDownload()
        } else {
            _isDialogVisible.value = false
        }
    }

    /**
     * For testing updates before they are published: `KITTYTUNE_UPDATE_FEED` names a JSON file in the format of
     * GitHub's release list (served over http, e.g. `python3 -m http.server`), read instead of GitHub. It also
     * skips the check cooldown. See docs/update-path-validation.md.
     */
    private val testFeedUrl: String? = System.getenv("KITTYTUNE_UPDATE_FEED")?.trim()?.takeIf { it.isNotEmpty() }

    private fun fetchTestFeed(url: String): List<GithubRelease> {
        val request = Request.Builder().url(url).header("User-Agent", "KittyTuneDesktop").build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Update feed answered HTTP ${response.code}" }
            return com.google.gson.Gson().fromJson(response.body.string(), Array<GithubRelease>::class.java).toList()
        }
    }

    private fun isNewerVersion(current: String, remote: String): Boolean {
        return try {
            val cleanCurrent = current.replace(Regex("[^0-9.]"), "")
            val cleanRemote = remote.replace(Regex("[^0-9.]"), "")
            val v1 = cleanCurrent.split(".").map { it.toIntOrNull() ?: 0 }
            val v2 = cleanRemote.split(".").map { it.toIntOrNull() ?: 0 }
            for (i in 0 until max(v1.size, v2.size)) {
                val v1Part = v1.getOrElse(i) { 0 }
                val v2Part = v2.getOrElse(i) { 0 }
                if (v2Part > v1Part) return true
                if (v2Part < v1Part) return false
            }
            false
        } catch (e: Exception) {
            false
        }
    }
}

private interface NativeCLibrary : com.sun.jna.Library {
    fun system(cmd: String): Int

    companion object {
        val INSTANCE: NativeCLibrary? by lazy {
            runCatching {
                com.sun.jna.Native.load("c", NativeCLibrary::class.java) as NativeCLibrary
            }.getOrNull()
        }
    }
}
