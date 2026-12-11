package com.alananasss.kittytune.data

import com.alananasss.kittytune.data.network.GithubRelease
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The in-app update with real packages and the real Windows Installer.
 *
 * WindowsUpdateTest answers for Windows Installer, and that hid a 2.0.0 that could not update at all: the folder it
 * asks for was never recorded. This one installs and removes KittyTune for the current user, so it only runs on a
 * machine made for it: KITTYTUNE_UPDATE_MSI_DIR holds 2.0.0.msi, 2.1.0.msi (as released) and new.msi.
 */
class WindowsUpdateInstallTest {
    private val packages = System.getenv("KITTYTUNE_UPDATE_MSI_DIR")?.let(::File)
    private val work = kotlin.io.path.createTempDirectory("kitty update O'Brien ").toFile()

    @Test
    fun `released versions and this one update in place`() {
        assumeTrue(packages != null && System.getenv("CI") == "true" && System.getProperty("os.name").startsWith("Windows"))
        val new = File(packages!!, "new.msi")
        val version = property(new, "ProductVersion").removeSuffix(".0")

        // What went wrong: 2.0.0 gives up on the released 2.1.0.
        install(File(packages, "2.0.0.msi"))
        assertContains(update(script200(File(packages, "2.1.0.msi"), "2.1.0"), succeeds = false), "Cannot determine the directory")
        assertInstalled("2.0.0")

        assertUpdated(update(script200(new, version)), version)
        remove()

        // 2.1.0 carries the same updater as 2.0.0.
        install(File(packages, "2.1.0.msi"))
        assertUpdated(update(script200(new, version)), version)

        // This version's own updater, to a later package: the same files under the next number.
        val next = File(work, "next.msi").also { new.copyTo(it) }
        powershell("""
            ${'$'}i = New-Object -ComObject WindowsInstaller.Installer; ${'$'}db = ${'$'}i.OpenDatabase('${quote(next)}', 1)
            foreach (${'$'}sql in "UPDATE ``Property`` SET ``Value``='{${java.util.UUID.randomUUID().toString().uppercase()}}' WHERE ``Property``='ProductCode'",
                "UPDATE ``Property`` SET ``Value``='99.0.0.0' WHERE ``Property``='ProductVersion'",
                "DELETE FROM ``LaunchCondition``", "DELETE FROM ``Upgrade``",
                "INSERT INTO ``Upgrade`` (``UpgradeCode``,``VersionMax``,``Attributes``,``ActionProperty``) VALUES ('${property(new, "UpgradeCode")}','99.0.0.0',513,'KT_UPGRADE_DETECTED')") {
                ${'$'}v = ${'$'}db.OpenView(${'$'}sql); [void]${'$'}v.Execute(); [void]${'$'}v.Close()
            }
            # Windows takes two packages with one package code for the same one.
            ${'$'}summary = ${'$'}db.SummaryInformation(1)
            [void]${'$'}summary.GetType().InvokeMember('Property', [Reflection.BindingFlags]::SetProperty, ${'$'}null, ${'$'}summary, @(9, '{${java.util.UUID.randomUUID().toString().uppercase()}}'))
            [void]${'$'}summary.Persist()
            [void]${'$'}db.Commit()
        """)
        assertUpdated(update(ownScript(next, version)), version, registered = "99.0.0.0")

        // And when the package cannot be installed, KittyTune comes back instead of staying closed.
        val broken = File(work, "broken.msi").apply { writeText("not a package") }
        assertContains(update(ownScript(broken, "100.0.0"), succeeds = false), "Reopening KittyTune")
        remove()
    }

    private val exe: File get() = File(System.getenv("USERPROFILE"), "AppData/Local/Programs/KittyTune/kittytune/KittyTune.exe").absoluteFile
    private val log = File(work, "update.log")

    private fun script200(msi: File, version: String) = checkNotNull(javaClass.getResource("/updater/updater-2.0.0.ps1")).readText()
        .replace("@INSTALLER@", quote(msi)).replace("@EXE@", quote(exe)).replace("@VERSION@", "v$version")
        .replace("@MSI_LOG@", quote(File(work, "msi.log"))).replace("@LOG@", quote(log))

    private fun ownScript(msi: File, version: String): String {
        val prior = UpdateManager.releaseInfo
        try {
            UpdateManager.releaseInfo = GithubRelease(tagName = "v$version")
            return UpdateManager.buildWindowsUpdaterScript(2147483000, msi, exe, log, File(work, "msi.log"))
        } finally {
            UpdateManager.releaseInfo = prior
        }
    }

    /** Runs the updater as the app does, and returns its log. */
    private fun update(script: String, succeeds: Boolean = true): String {
        log.delete()
        val (exit, output) = run(script)
        val text = log.takeIf { it.isFile }?.readText().orEmpty()
        println("--- updater, exit $exit\n$text")
        // Windows Installer's own words on what stopped it.
        val msiLog = File(work, "msi.log").takeIf { it.isFile && succeeds && exit != 0 }?.readBytes()?.toString(Charsets.UTF_16LE).orEmpty().lines()
        val stopped = msiLog.indexOfFirst { "Return value 3" in it }
        if (stopped >= 0) println("--- msiexec\n" + msiLog.subList(maxOf(0, stopped - 25), minOf(msiLog.size, stopped + 3)).joinToString("\n"))
        stopKittyTune()
        assertEquals(succeeds, exit == 0, "$text\n$output")
        return text
    }

    private fun assertUpdated(log: String, version: String, registered: String = "$version.0") {
        assertContains(log, "Relaunching verified version $version")
        assertInstalled(version, registered)
        assertEquals(exe.parentFile.path.lowercase(), products().single().split('|')[1].trimEnd('\\').lowercase(), "the folder must be recorded")
    }

    private fun assertInstalled(version: String, registered: String = "$version.0") {
        assertTrue(exe.isFile, "$exe is missing")
        assertEquals(registered, products().single().substringBefore('|'), "one KittyTune only, of the version installed")
    }

    /** version|folder of every KittyTune registered, under any code. Not `Products`: an elevated process gets no per-user one from it. */
    private fun products() = powershell("""
        ${'$'}i = New-Object -ComObject WindowsInstaller.Installer
        foreach (${'$'}p in @(${'$'}i.ProductsEx('', '', 7) | ForEach-Object { ${'$'}_.ProductCode() })) { if (${'$'}i.ProductInfo(${'$'}p, 'ProductName') -eq 'KittyTune') { ${'$'}i.ProductInfo(${'$'}p, 'VersionString') + '|' + ${'$'}i.ProductInfo(${'$'}p, 'InstallLocation') } }
    """).lines().filter { it.isNotBlank() }

    private fun property(msi: File, name: String) = powershell("""
        ${'$'}i = New-Object -ComObject WindowsInstaller.Installer; ${'$'}v = ${'$'}i.OpenDatabase('${quote(msi)}', 0).OpenView("SELECT ``Value`` FROM ``Property`` WHERE ``Property``='$name'")
        [void]${'$'}v.Execute(); ${'$'}v.Fetch().StringData(1)
    """).trim()

    private fun install(msi: File) = powershell("""
        ${'$'}p = Start-Process msiexec.exe -ArgumentList '/i', '"${quote(msi)}"', '/qn', '/norestart' -Wait -PassThru
        if (${'$'}p.ExitCode -ne 0) { throw "msiexec: ${'$'}(${'$'}p.ExitCode)" }
    """)

    private fun remove() = powershell("""
        ${'$'}i = New-Object -ComObject WindowsInstaller.Installer
        foreach (${'$'}c in @(${'$'}i.ProductsEx('', '', 7) | ForEach-Object { ${'$'}_.ProductCode() })) { if (${'$'}i.ProductInfo(${'$'}c, 'ProductName') -eq 'KittyTune') {
            ${'$'}p = Start-Process msiexec.exe -ArgumentList '/x', ${'$'}c, '/qn', '/norestart' -Wait -PassThru
            if (${'$'}p.ExitCode -ne 0) { throw "msiexec /x: ${'$'}(${'$'}p.ExitCode)" }
        } }
    """)

    private fun stopKittyTune() = powershell("Start-Sleep 3; Get-Process KittyTune -ErrorAction SilentlyContinue | Stop-Process -Force; Start-Sleep 2")

    private fun quote(file: File) = file.path.replace("'", "''")

    private fun powershell(script: String): String {
        val (exit, output) = run("\$ErrorActionPreference = 'Stop'\n" + script.trimIndent())
        check(exit == 0) { output }
        return output
    }

    private fun run(script: String): Pair<Int, String> {
        val file = File.createTempFile("run", ".ps1", work)
        file.writeBytes(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + script.toByteArray())
        val output = File.createTempFile("run", ".out", work)
        val process = ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", file.path)
            .redirectErrorStream(true).redirectOutput(output).start()
        check(process.waitFor(10, TimeUnit.MINUTES)) { process.destroyForcibly(); "timed out: ${output.readText()}" }
        return process.exitValue() to output.readText()
    }
}
