package com.chlinux.app.terminal

import com.chlinux.app.distro.ChrootManager
import com.chlinux.app.distro.InstalledDistro
import com.chlinux.app.jni.NativePty
import com.chlinux.app.root.RootManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean

class PtySession(
    val sessionId: String,
    val sessionIndex: Int,
    val distro: InstalledDistro,
    initialRows: Int = 28,
    initialCols: Int = 80,
    maxScrollback: Int = TerminalPrefs.DEFAULT_SCROLLBACK_LINES,
    private val onStateChanged: () -> Unit = {},
    private val onSessionExited: (String) -> Unit = {}
) {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _exitCode = MutableStateFlow<Int?>(null)
    val exitCode: StateFlow<Int?> = _exitCode.asStateFlow()

    private val _title = MutableStateFlow("${distro.name} #$sessionIndex")
    val title: StateFlow<String> = _title.asStateFlow()

    @Volatile
    var onVisualDirty: (() -> Unit)? = null

    @Volatile
    var onBellEvent: (() -> Unit)? = null

    private val started = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private val exitDispatched = AtomicBoolean(false)

    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var winchJob: Job? = null

    @Volatile
    private var ptmFd: Int = -1

    @Volatile
    private var ptsName: String? = null

    @Volatile
    private var childPid: Int = -1

    @Volatile
    private var lastSentRows: Int = -1

    @Volatile
    private var lastSentCols: Int = -1

    val emulator: TerminalEmulator = TerminalEmulator(
        initialRows = initialRows,
        initialCols = initialCols,
        maxScrollback = maxScrollback,
        onSendResponse = { bytes -> writeBytes(bytes) },
        onTitleChanged = { newTitle ->
            if (newTitle.isNotBlank()) {
                _title.value = newTitle
            }
        },
        onBell = {
            onBellEvent?.invoke()
        }
    )

    fun start(rows: Int = emulator.rows, cols: Int = emulator.cols) {
        if (!started.compareAndSet(false, true)) return

        if (!NativePty.isLoaded) {
            emulator.appendLocalMessage(
                "\u001B[1;31m[ChLinux] Native PTY library failed to load: ${NativePty.loadError}\u001B[0m\n"
            )
            notifyDirty()
            _isRunning.value = false
            _exitCode.value = -1
            onStateChanged()
            return
        }

        val suBin = RootManager.cachedSuPath
        val launchScript = if (distro.isHostShell) {
            "export TERM=xterm-256color COLORTERM=truecolor; cd /data/local/tmp 2>/dev/null || cd /; exec /system/bin/sh"
        } else {
            ChrootManager.buildChrootEntryCommand(distro)
        }
        val pidOut = IntArray(1)

        val envVars = arrayOf(
            "TERM=xterm-256color",
            "COLORTERM=truecolor",
            "LANG=C.UTF-8",
            "HOME=/root",
            "PATH=/system/bin:/system/xbin:/sbin:/vendor/bin:/data/adb/magisk:/data/adb/ksu/bin"
        )

        val args = RootManager.buildSuCommandArgs(launchScript)

        emulator.resize(rows, cols)
        notifyDirty()

        val fd = NativePty.createSubprocess(
            cmd = suBin,
            cwd = "/",
            args = args,
            envVars = envVars,
            processIdOut = pidOut,
            rows = rows,
            cols = cols
        )

        if (fd < 0) {
            _isRunning.value = false
            _exitCode.value = fd
            dispatchExitOnce()
            return
        }

        ptmFd = fd
        ptsName = NativePty.getPtsName(fd)
        childPid = pidOut[0]
        lastSentRows = rows
        lastSentCols = cols
        _isRunning.value = true
        onStateChanged()

        val readerThread = Thread({
            val buf = ByteArray(8192)
            var syncedAfterFirstRead = false
            try {
                while (!closed.get()) {
                    val currentFd = ptmFd
                    if (currentFd < 0) break
                    val n = NativePty.readPty(currentFd, buf, buf.size)
                    if (n > 0) {
                        emulator.appendBytes(buf, n)
                        notifyDirty()
                        if (!syncedAfterFirstRead) {
                            syncedAfterFirstRead = true
                            scheduleRootSigwinch()
                        }
                    } else {
                        break
                    }
                }
            } finally {
                closeFdSafe()
                _isRunning.value = false
                if (_exitCode.value == null) _exitCode.value = 0
                sessionScope.cancel()
                dispatchExitOnce()
                val pid = childPid
                if (pid > 0) {
                    NativePty.sendSignal(pid, 1) // SIGHUP
                }
            }
        }, "ChLinux-PTY-Read-$sessionId")
        readerThread.isDaemon = true
        readerThread.start()

        val reaperThread = Thread({
            val pid = childPid
            if (pid > 0) {
                val code = NativePty.waitFor(pid)
                _exitCode.value = code
                if (!exitDispatched.get()) {
                    try {
                        Thread.sleep(60)
                    } catch (_: InterruptedException) {
                    }
                    closeFdSafe()
                    _isRunning.value = false
                    sessionScope.cancel()
                    dispatchExitOnce()
                }
            }
        }, "ChLinux-PTY-Reap-$sessionId")
        reaperThread.isDaemon = true
        reaperThread.start()
    }

    private fun dispatchExitOnce() {
        if (exitDispatched.compareAndSet(false, true)) {
            onSessionExited(sessionId)
        }
    }

    fun resize(rows: Int, cols: Int, cellWidth: Int = 0, cellHeight: Int = 0) {
        val r = rows.coerceAtLeast(4)
        val c = cols.coerceAtLeast(10)
        emulator.resize(r, c)
        val fd = ptmFd
        if (fd >= 0 && _isRunning.value && (r != lastSentRows || c != lastSentCols)) {
            lastSentRows = r
            lastSentCols = c
            NativePty.setPtyWindowSize(fd, r, c, cellWidth, cellHeight)
            scheduleRootSigwinch()
        }
        notifyDirty()
    }

    /**
     * Ensures all running programs attached to this session's PTY slave (/dev/pts/N)
     * receive SIGWINCH immediately after zoom/resize (handles su/KernelSU CTTY differences).
     */
    private fun scheduleRootSigwinch() {
        val slavePath = ptsName ?: return
        winchJob?.cancel()
        winchJob = sessionScope.launch {
            delay(50L)
            if (!_isRunning.value || closed.get()) return@launch
            val cmd = """
                PIDS="$(ls -l /proc/[0-9]*/fd/0 /proc/[0-9]*/fd/1 /proc/[0-9]*/fd/2 2>/dev/null | grep -E " -> ${slavePath}$" | sed -E 's|.*/proc/([0-9]+)/.*|\1|' | sort -u)"
                if [ -n "${'$'}PIDS" ]; then
                    kill -28 ${'$'}PIDS 2>/dev/null || kill -WINCH ${'$'}PIDS 2>/dev/null || true
                fi
            """.trimIndent()
            RootManager.execFast(cmd)
        }
    }

    fun writeText(text: String) {
        if (text.isEmpty()) return
        writeBytes(text.toByteArray(StandardCharsets.UTF_8))
    }

    fun writeBytes(data: ByteArray) {
        val fd = ptmFd
        if (fd < 0 || !_isRunning.value || data.isEmpty()) return
        NativePty.writePty(fd, data, 0, data.size)
    }

    fun sendCtrlChar(ch: Char) {
        val upper = ch.uppercaseChar()
        val code = when (upper) {
            '@' -> 0x00
            in 'A'..'Z' -> upper.code - 'A'.code + 1
            '[' -> 0x1B
            '\\' -> 0x1C
            ']' -> 0x1D
            '^' -> 0x1E
            '_' -> 0x1F
            else -> return
        }
        writeBytes(byteArrayOf(code.toByte()))
    }

    fun sendArrowUp() = writeText(if (emulator.applicationCursorKeys) "\u001BOA" else "\u001B[A")
    fun sendArrowDown() = writeText(if (emulator.applicationCursorKeys) "\u001BOB" else "\u001B[B")
    fun sendArrowRight() = writeText(if (emulator.applicationCursorKeys) "\u001BOC" else "\u001B[C")
    fun sendArrowLeft() = writeText(if (emulator.applicationCursorKeys) "\u001BOD" else "\u001B[D")
    fun sendHome() = writeText("\u001B[H")
    fun sendEnd() = writeText("\u001B[F")
    fun sendPageUp() = writeText("\u001B[5~")
    fun sendPageDown() = writeText("\u001B[6~")

    fun paste(text: String) {
        if (text.isEmpty()) return
        val payload = if (emulator.bracketedPasteMode) {
            "\u001B[200~$text\u001B[201~"
        } else {
            text
        }
        writeText(payload)
    }

    fun previewLines(maxLines: Int = 4): String {
        return synchronized(emulator.lock) {
            val all = emulator.activeBuffer.dumpVisibleText(0)
                .lineSequence()
                .filter { it.isNotBlank() }
                .toList()
            all.takeLast(maxLines).joinToString("\n")
        }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        sessionScope.cancel()
        val pid = childPid
        if (pid > 0) {
            NativePty.sendSignal(pid, 1) // SIGHUP
            NativePty.sendSignal(pid, 9) // SIGKILL
        }
        closeFdSafe()
        _isRunning.value = false
    }

    private fun closeFdSafe() {
        val fd = ptmFd
        if (fd >= 0) {
            ptmFd = -1
            NativePty.closeFd(fd)
        }
    }

    private fun notifyDirty() {
        onVisualDirty?.invoke()
    }
}
