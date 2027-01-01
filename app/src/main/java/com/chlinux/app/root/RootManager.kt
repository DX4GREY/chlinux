package com.chlinux.app.root

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

data class RootResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
) {
    val isSuccess: Boolean get() = exitCode == 0
    val combinedOutput: String
        get() = buildString {
            if (stdout.isNotBlank()) append(stdout.trimEnd())
            if (stderr.isNotBlank()) {
                if (isNotEmpty()) append('\n')
                append(stderr.trimEnd())
            }
        }
}

data class RootStatus(
    val granted: Boolean,
    val suBinary: String?,
    val suVersion: String = "",
    val uidLine: String = "",
    val kernelVersion: String = "",
    val arch: String = "aarch64",
    val selinuxMode: String = "",
    val busyBoxPath: String? = null,
    val chrootBinary: String = "chroot",
    val errorMessage: String? = null
)

object RootManager {
    private val suCandidates = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/data/adb/ksu/bin/su",
        "/data/adb/ap/bin/su",
        "/vendor/bin/su",
        "su"
    )

    private val busyBoxCandidates = listOf(
        "/data/adb/magisk/busybox",
        "/data/adb/ksu/bin/busybox",
        "/data/adb/ap/bin/busybox",
        "/system/xbin/busybox",
        "/system/bin/busybox",
        "/sbin/busybox"
    )

    @Volatile
    var cachedSuPath: String = "su"
        private set

    @Volatile
    var supportsMountMaster: Boolean = false
        private set

    @Volatile
    var cachedBusyBox: String? = null
        private set

    @Volatile
    var cachedChrootBinary: String = "chroot"
        private set

    fun buildSuInteractiveArgs(): List<String> {
        return if (supportsMountMaster) {
            listOf(cachedSuPath, "--mount-master")
        } else {
            listOf(cachedSuPath)
        }
    }

    fun buildSuCommandArgs(command: String): Array<String> {
        return if (supportsMountMaster) {
            arrayOf(cachedSuPath, "--mount-master", "-c", command)
        } else {
            arrayOf(cachedSuPath, "-c", command)
        }
    }

    // Persistent root shell for ultra-fast short commands (~2-5ms vs ~150ms per su fork)
    private val shellLock = Any()
    private val cmdSeq = AtomicLong(1L)
    private var persistentProc: Process? = null
    private var persistentWriter: BufferedWriter? = null
    private var persistentReader: BufferedReader? = null

    fun findSuBinary(): String {
        for (path in suCandidates) {
            if (path == "su") return "su"
            val file = File(path)
            if (file.exists() && file.canExecute()) {
                return path
            }
        }
        return "su"
    }

    fun shellQuote(value: String): String {
        return "'" + value.replace("'", "'\"'\"'") + "'"
    }

    private fun closePersistentShell() {
        try { persistentWriter?.close() } catch (_: Throwable) {}
        try { persistentReader?.close() } catch (_: Throwable) {}
        try { persistentProc?.destroy() } catch (_: Throwable) {}
        persistentWriter = null
        persistentReader = null
        persistentProc = null
    }

    private fun ensurePersistentShell(): Boolean {
        val proc = persistentProc
        if (proc != null && proc.isAlive && persistentWriter != null && persistentReader != null) {
            return true
        }
        closePersistentShell()
        return try {
            val p = ProcessBuilder(buildSuInteractiveArgs())
                .redirectErrorStream(true)
                .start()
            persistentProc = p
            persistentWriter = BufferedWriter(OutputStreamWriter(p.outputStream))
            persistentReader = BufferedReader(InputStreamReader(p.inputStream))
            true
        } catch (_: Throwable) {
            closePersistentShell()
            false
        }
    }

    /**
     * Executes a fast command over the persistent root shell (no fork/IPC overhead).
     */
    suspend fun execFast(command: String): RootResult = withContext(Dispatchers.IO) {
        synchronized(shellLock) {
            if (!ensurePersistentShell()) {
                return@withContext execInternal(buildSuInteractiveArgs(), command, 15_000L)
            }
            val token = "__CHLINUX_END_${cmdSeq.incrementAndGet()}__"
            try {
                val writer = persistentWriter!!
                val reader = persistentReader!!
                writer.write(command)
                writer.write("\nprintf '\\n$token:%d\\n' \$?\n")
                writer.flush()

                val out = StringBuilder()
                var exitCode = 0
                var matched = false
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.startsWith("$token:")) {
                        exitCode = line.substringAfter("$token:").trim().toIntOrNull() ?: 0
                        matched = true
                        break
                    }
                    out.append(line).append('\n')
                }
                if (!matched) {
                    closePersistentShell()
                    return@withContext execInternal(buildSuInteractiveArgs(), command, 15_000L)
                }
                RootResult(exitCode = exitCode, stdout = out.toString(), stderr = "")
            } catch (_: Throwable) {
                closePersistentShell()
                execInternal(buildSuInteractiveArgs(), command, 15_000L)
            }
        }
    }

    /**
     * Single-shot root check + environment probe (1 su invocation instead of 2).
     */
    suspend fun checkRootAccess(): RootStatus = withContext(Dispatchers.IO) {
        val suBin = findSuBinary()
        cachedSuPath = suBin

        val probeScript = """
            ID_OUT="$(id 2>/dev/null)"
            echo "ID=${'$'}ID_OUT"
            echo "KERNEL=$(uname -r 2>/dev/null || echo Linux)"
            echo "ARCH=$(uname -m 2>/dev/null || echo aarch64)"
            echo "SELINUX=$(getenforce 2>/dev/null || echo Unknown)"
            echo "SUV=$(su -v 2>/dev/null | head -n 1 || echo Root)"
            BB=""
            for b in ${busyBoxCandidates.joinToString(" ")}; do
                if [ -x "${'$'}b" ]; then BB="${'$'}b"; break; fi
            done
            if [ -z "${'$'}BB" ]; then BB="$(command -v busybox 2>/dev/null || true)"; fi
            echo "BUSYBOX=${'$'}BB"
            CH=""
            if [ -n "${'$'}BB" ] && "${'$'}BB" chroot --help >/dev/null 2>&1; then
                CH="${'$'}BB chroot"
            elif [ -x /system/bin/chroot ]; then
                CH="/system/bin/chroot"
            elif command -v chroot >/dev/null 2>&1; then
                CH="$(command -v chroot)"
            else
                CH="chroot"
            fi
            echo "CHROOT=${'$'}CH"
        """.trimIndent()

        // Try --mount-master first so chroot mounts live in the global mount namespace (PID 1)
        // and persist even if the app is swiped away from recents.
        var usedMountMaster = true
        var res = execInternal(listOf(suBin, "--mount-master"), probeScript, timeoutMs = 15_000L)
        if (!res.isSuccess || !res.stdout.contains("uid=0")) {
            usedMountMaster = false
            res = execInternal(listOf(suBin), probeScript, timeoutMs = 15_000L)
        }
        val map = mutableMapOf<String, String>()
        res.stdout.lineSequence().forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                map[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
            }
        }

        val uidLine = map["ID"].orEmpty()
        if (!res.isSuccess || !uidLine.contains("uid=0")) {
            supportsMountMaster = false
            val detail = when {
                res.stderr.isNotBlank() -> res.stderr.trim()
                res.stdout.isNotBlank() -> res.stdout.trim()
                else -> "Root permission was denied or su binary was not found."
            }
            return@withContext RootStatus(
                granted = false,
                suBinary = suBin,
                errorMessage = detail
            )
        }

        supportsMountMaster = usedMountMaster
        val busybox = map["BUSYBOX"]?.takeIf { it.isNotBlank() }
        val chrootBin = map["CHROOT"]?.takeIf { it.isNotBlank() } ?: "chroot"
        cachedBusyBox = busybox
        cachedChrootBinary = chrootBin

        // Reset & warm persistent shell in the detected mount namespace
        synchronized(shellLock) {
            closePersistentShell()
            ensurePersistentShell()
        }

        RootStatus(
            granted = true,
            suBinary = suBin,
            suVersion = map["SUV"].orEmpty().ifBlank { "Root (uid=0)" },
            uidLine = uidLine,
            kernelVersion = map["KERNEL"].orEmpty().ifBlank { "Linux" },
            arch = map["ARCH"].orEmpty().ifBlank { "aarch64" },
            selinuxMode = map["SELINUX"].orEmpty().ifBlank { "Unknown" },
            busyBoxPath = busybox,
            chrootBinary = chrootBin
        )
    }

    /**
     * Runs a standalone root command in its own process (for long-running operations like tar, du, rm -rf).
     */
    suspend fun exec(
        command: String,
        timeoutMs: Long = 30_000L,
        onProcessCreated: ((Process) -> Unit)? = null
    ): RootResult =
        withContext(Dispatchers.IO) {
            execInternal(buildSuInteractiveArgs(), command, timeoutMs, onProcessCreated)
        }

    private fun execInternal(
        suCmd: List<String>,
        command: String,
        timeoutMs: Long,
        onProcessCreated: ((Process) -> Unit)? = null
    ): RootResult {
        var process: Process? = null
        return try {
            process = ProcessBuilder(suCmd).start()
            onProcessCreated?.invoke(process)

            val stdoutBuilder = StringBuilder()
            val stderrBuilder = StringBuilder()

            val outThread = Thread {
                try {
                    BufferedReader(InputStreamReader(process.inputStream)).use { br ->
                        var line: String?
                        while (br.readLine().also { line = it } != null) {
                            stdoutBuilder.append(line).append('\n')
                        }
                    }
                } catch (_: Throwable) {
                }
            }

            val errThread = Thread {
                try {
                    BufferedReader(InputStreamReader(process.errorStream)).use { br ->
                        var line: String?
                        while (br.readLine().also { line = it } != null) {
                            stderrBuilder.append(line).append('\n')
                        }
                    }
                } catch (_: Throwable) {
                }
            }

            outThread.start()
            errThread.start()

            process.outputStream.bufferedWriter().use { writer ->
                writer.write(command)
                writer.write("\nexit \$?\n")
                writer.flush()
            }

            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                outThread.join(500)
                errThread.join(500)
                return RootResult(-1, stdoutBuilder.toString(), "Command timed out after ${timeoutMs}ms")
            }

            outThread.join(2000)
            errThread.join(2000)

            RootResult(
                exitCode = process.exitValue(),
                stdout = stdoutBuilder.toString(),
                stderr = stderrBuilder.toString()
            )
        } catch (t: Throwable) {
            if (t is InterruptedException) {
                process?.destroyForcibly()
                Thread.currentThread().interrupt()
            }
            RootResult(-1, "", t.message ?: t::class.java.simpleName)
        } finally {
            process?.destroy()
        }
    }
}
