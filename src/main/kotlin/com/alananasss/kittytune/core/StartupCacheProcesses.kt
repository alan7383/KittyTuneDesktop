package com.alananasss.kittytune.core

import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.WinBase
import com.sun.jna.platform.win32.WinNT.HANDLE
import com.sun.jna.WString
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import java.io.IOException
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit

internal fun startupCacheProcesses(runtime: StartupCacheRuntime): CacheProcessRunner =
    if (System.getProperty("os.name").startsWith("Windows")) WindowsCacheProcesses() else LinuxCacheProcesses(runtime.linuxCommands)

private class LinuxCacheProcesses(private val commands: List<String>) : CacheProcessRunner {
    private interface LibC : Library { fun kill(pid: Int, signal: Int): Int }
    private val libc = Native.load("c", LibC::class.java)

    override fun run(executable: Path, environment: Map<String, String>, directory: Path,
                     stdout: Path, stderr: Path, cancelled: () -> Boolean): Int {
        val (setsid, nice, xvfb, dbus) = commands
        val builder = ProcessBuilder(setsid, nice, "-n", "19", xvfb, "-a", "-s", "-screen 0 1280x800x24 -nolisten tcp",
            dbus, "--", executable.toString()).directory(directory.toFile())
            .redirectOutput(stdout.toFile()).redirectError(stderr.toFile())
        builder.environment().apply { clear(); putAll(environment) }
        val process = builder.start()
        val deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(10)
        try {
            while (!process.waitFor(100, TimeUnit.MILLISECONDS)) {
                if (cancelled()) throw CancellationException()
                if (System.nanoTime() > deadline) throw IOException("Startup cache worker timed out")
            }
            return process.exitValue()
        } finally {
            val descendants = process.descendants().toList()
            if (process.isAlive) {
                val group = runCatching { java.nio.file.Files.readString(Path.of("/proc/${process.pid()}/stat"))
                    .substringAfterLast(')').trim().split(' ').getOrNull(2)?.toLongOrNull() }.getOrNull()
                if (group == process.pid() && group > 1) libc.kill(-group.toInt(), 15)
            }
            descendants.forEach { if (it.isAlive) it.destroyForcibly() }
            if (process.isAlive) process.destroyForcibly()
            process.waitFor(5, TimeUnit.SECONDS)
        }
    }
    override fun close() = Unit
}

private interface CacheKernel32 : StdCallLibrary {
    fun CreateJobObjectW(attributes: Pointer?, name: WString?): HANDLE?
    fun SetInformationJobObject(job: HANDLE, information: Int, data: Pointer, size: Int): Boolean
    fun AssignProcessToJobObject(job: HANDLE, process: HANDLE): Boolean
    fun TerminateJobObject(job: HANDLE, code: Int): Boolean
    fun TerminateProcess(process: HANDLE, code: Int): Boolean
    fun WaitForSingleObject(handle: HANDLE, milliseconds: Int): Int
    fun CreateFileW(name: WString, access: Int, share: Int, attributes: WinBase.SECURITY_ATTRIBUTES,
                    disposition: Int, flags: Int, template: HANDLE?): HANDLE?
    fun CreateProcessW(application: WString, command: CharArray, processAttributes: Pointer?, threadAttributes: Pointer?,
                       inherit: Boolean, flags: Int, environment: Pointer, directory: WString,
                       startup: WinBase.STARTUPINFO, process: WinBase.PROCESS_INFORMATION): Boolean
    fun ResumeThread(thread: HANDLE): Int
    fun GetExitCodeProcess(process: HANDLE, code: IntByReference): Boolean
    fun CloseHandle(handle: HANDLE): Boolean
}

private interface CacheUser32 : StdCallLibrary {
    fun CreateDesktopW(name: WString, device: Pointer?, mode: Pointer?, flags: Int, access: Int, attributes: Pointer?): HANDLE?
    fun CloseDesktop(desktop: HANDLE): Boolean
    fun GetProcessWindowStation(): HANDLE?
    fun GetUserObjectInformationW(handle: HANDLE, index: Int, data: Pointer, size: Int, needed: IntByReference): Boolean
}

private class WindowsCacheProcesses : CacheProcessRunner {
    private val kernel = Native.load("kernel32", CacheKernel32::class.java)
    private val user = Native.load("user32", CacheUser32::class.java)
    private val name = "KittyTuneCache-${UUID.randomUUID()}"
    private val station = Memory(1024).use { buffer ->
        check(user.GetUserObjectInformationW(handle(user.GetProcessWindowStation()), 2, buffer, 1024, IntByReference()))
        buffer.getWideString(0)
    }
    private val desktop = handle(user.CreateDesktopW(WString(name), null, null, 0, 0x1ff, null))

    private fun check(value: Boolean) { if (!value) throw IOException("Windows cache worker error ${Native.getLastError()}") }
    private fun handle(pointer: HANDLE?): HANDLE {
        if (pointer == null || Pointer.nativeValue(pointer.pointer) == -1L) throw IOException("Windows cache worker error ${Native.getLastError()}")
        return pointer
    }

    override fun run(executable: Path, environment: Map<String, String>, directory: Path,
                     stdout: Path, stderr: Path, cancelled: () -> Boolean): Int {
        require(Native.POINTER_SIZE == 8)
        val job = handle(kernel.CreateJobObjectW(null, null))
        val process = WinBase.PROCESS_INFORMATION()
        val handles = mutableListOf<HANDLE>()
        try {
            Memory(8).use { limit ->
                limit.setInt(0, 5)
                limit.setInt(4, (10000 / Runtime.getRuntime().availableProcessors()).coerceIn(100, 10000))
                check(kernel.SetInformationJobObject(job, 15, limit, 8))
            }
            // JOBOBJECT_EXTENDED_LIMIT_INFORMATION, Windows 64-bit.
            Memory(144).use { limits ->
                limits.clear()
                limits.setInt(16, 0x2000)
                check(kernel.SetInformationJobObject(job, 9, limits, 144))
            }
            val attributes = WinBase.SECURITY_ATTRIBUTES().apply { bInheritHandle = true }
            fun file(path: String, read: Boolean): HANDLE = handle(kernel.CreateFileW(WString(path),
                if (read) 0x80000000.toInt() else 0x40000000, 3, attributes, if (read) 3 else 2, 0x80, null)).also { handles += it }
            val startup = WinBase.STARTUPINFO().apply {
                lpDesktop = "$station\\$name"
                dwFlags = 0x100
                hStdInput = file("NUL", true)
                hStdOutput = file(stdout.toString(), false)
                hStdError = file(stderr.toString(), false)
            }
            val block = environment.toSortedMap(String.CASE_INSENSITIVE_ORDER).entries.joinToString("\u0000") { "${it.key}=${it.value}" } + "\u0000\u0000"
            val bytes = block.toByteArray(Charsets.UTF_16LE)
            Memory(bytes.size.toLong()).use { memory ->
                memory.write(0, bytes, 0, bytes.size)
                check(kernel.CreateProcessW(WString(executable.toString()), ("\"$executable\"\u0000").toCharArray(), null, null,
                    true, 0x4000 or 0x400 or 4, memory, WString(directory.toString()), startup, process))
            }
            check(kernel.AssignProcessToJobObject(job, handle(process.hProcess)))
            check(kernel.ResumeThread(handle(process.hThread)) != -1)
            val code = IntByReference(259)
            val deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(10)
            while (true) {
                check(kernel.GetExitCodeProcess(handle(process.hProcess), code))
                if (code.value != 259) return code.value
                if (cancelled() || Thread.currentThread().isInterrupted) throw CancellationException()
                if (System.nanoTime() > deadline) throw IOException("Startup cache worker timed out")
                Thread.sleep(100)
            }
        } finally {
            kernel.TerminateJobObject(job, 1)
            process.hProcess?.let { kernel.TerminateProcess(it, 1) }
            process.hProcess?.let { kernel.WaitForSingleObject(it, 5000) }
            kernel.WaitForSingleObject(job, 5000)
            process.hThread?.let { kernel.CloseHandle(it) }
            process.hProcess?.let { kernel.CloseHandle(it) }
            handles.forEach { kernel.CloseHandle(it) }
            kernel.CloseHandle(job)
        }
    }
    override fun close() { user.CloseDesktop(desktop) }
}
