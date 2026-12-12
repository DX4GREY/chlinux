package com.chlinux.app.terminal

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

class TerminalEmulator(
    initialRows: Int = 24,
    initialCols: Int = 80,
    maxScrollback: Int = 2500,
    private val onSendResponse: (ByteArray) -> Unit = {},
    private val onTitleChanged: (String) -> Unit = {},
    private val onBell: () -> Unit = {}
) {
    val lock = Any()

    var rows: Int = initialRows.coerceAtLeast(4)
        private set
    var cols: Int = initialCols.coerceAtLeast(10)
        private set

    private val mainBuffer = TerminalBuffer(rows, cols, maxScrollback = maxScrollback.coerceIn(500, 10000))
    private val altBuffer = TerminalBuffer(rows, cols, maxScrollback = 0)
    var usingAltScreen: Boolean = false
        private set

    val activeBuffer: TerminalBuffer
        get() = if (usingAltScreen) altBuffer else mainBuffer

    var cursorRow: Int = 0
        private set
    var cursorCol: Int = 0
        private set
    var cursorVisible: Boolean = true
        private set
    var applicationCursorKeys: Boolean = false
        private set
    var bracketedPasteMode: Boolean = false
        private set
    var windowTitle: String = ""
        private set

    private var savedCursorRow = 0
    private var savedCursorCol = 0
    private var savedMainCursorRow = 0
    private var savedMainCursorCol = 0

    private var scrollTop = 0
    private var scrollBottom = rows - 1
    private var wrapPending = false

    private var currentFg = TerminalColors.DEFAULT_FG
    private var currentBg = TerminalColors.DEFAULT_BG
    private var currentFlags: Byte = 0

    private enum class ParseState {
        NORMAL,
        ESC,
        CSI,
        OSC,
        OSC_ESC,
        CHARSET
    }

    private var state = ParseState.NORMAL
    private val csiBuffer = StringBuilder()
    private val oscBuffer = StringBuilder()

    // Streaming UTF-8 decoder to handle multibyte characters across PTY read chunks
    private val utf8Decoder = StandardCharsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPLACE)
        .onUnmappableCharacter(CodingErrorAction.REPLACE)
    private val pendingBytes = ByteArrayOutputStream()

    fun resize(newRows: Int, newCols: Int) = synchronized(lock) {
        val r = newRows.coerceAtLeast(4)
        val c = newCols.coerceAtLeast(10)
        if (r == rows && c == cols) return
        rows = r
        cols = c
        if (usingAltScreen) {
            val (mainRow, mainCol) = mainBuffer.resizePreservingCursor(r, c, savedMainCursorRow, savedMainCursorCol)
            savedMainCursorRow = mainRow
            savedMainCursorCol = mainCol
            val (altRow, altCol) = altBuffer.resizePreservingCursor(r, c, cursorRow, cursorCol)
            cursorRow = altRow
            cursorCol = altCol
        } else {
            val (mainRow, mainCol) = mainBuffer.resizePreservingCursor(r, c, cursorRow, cursorCol)
            cursorRow = mainRow
            cursorCol = mainCol
            altBuffer.resizePreservingCursor(r, c, 0, 0)
        }
        scrollTop = 0
        scrollBottom = rows - 1
        cursorRow = cursorRow.coerceIn(0, rows - 1)
        cursorCol = cursorCol.coerceIn(0, cols - 1)
        wrapPending = false
    }

    fun appendBytes(data: ByteArray, length: Int) = synchronized(lock) {
        if (length <= 0) return
        pendingBytes.write(data, 0, length)
        val bytes = pendingBytes.toByteArray()
        pendingBytes.reset()

        val inBuf = ByteBuffer.wrap(bytes)
        val outBuf = CharBuffer.allocate(bytes.size * 2 + 16)
        utf8Decoder.decode(inBuf, outBuf, false)
        outBuf.flip()

        if (inBuf.hasRemaining()) {
            val leftover = ByteArray(inBuf.remaining())
            inBuf.get(leftover)
            pendingBytes.write(leftover)
        }

        var i = 0
        val limit = outBuf.limit()
        while (i < limit) {
            val ch = outBuf.get(i)
            val cp: Int
            if (Character.isHighSurrogate(ch) && i + 1 < limit && Character.isLowSurrogate(outBuf.get(i + 1))) {
                cp = Character.toCodePoint(ch, outBuf.get(i + 1))
                i += 2
            } else {
                cp = ch.code
                i += 1
            }
            processCodePoint(cp)
        }
    }

    fun appendLocalMessage(text: String) {
        val bytes = text.replace("\n", "\r\n").toByteArray(StandardCharsets.UTF_8)
        appendBytes(bytes, bytes.size)
    }

    private fun processCodePoint(cp: Int) {
        when (state) {
            ParseState.NORMAL -> processNormal(cp)
            ParseState.ESC -> processEsc(cp)
            ParseState.CSI -> processCsi(cp)
            ParseState.OSC -> processOsc(cp)
            ParseState.OSC_ESC -> {
                if (cp == '\\'.code) {
                    finishOsc()
                    state = ParseState.NORMAL
                } else {
                    state = ParseState.OSC
                    oscBuffer.append('\u001B')
                    processOsc(cp)
                }
            }
            ParseState.CHARSET -> {
                state = ParseState.NORMAL
            }
        }
    }

    private fun processNormal(cp: Int) {
        when (cp) {
            0x00 -> Unit // NUL
            0x07 -> onBell() // BEL
            0x08 -> { // BS
                wrapPending = false
                if (cursorCol > 0) cursorCol--
            }
            0x09 -> { // TAB
                wrapPending = false
                val nextTab = ((cursorCol / 8) + 1) * 8
                cursorCol = nextTab.coerceAtMost(cols - 1)
            }
            0x0A, 0x0B, 0x0C -> { // LF, VT, FF
                lineFeed()
            }
            0x0D -> { // CR
                wrapPending = false
                cursorCol = 0
            }
            0x1B -> { // ESC
                state = ParseState.ESC
            }
            else -> {
                if (cp >= 0x20 && cp != 0x7F) {
                    putChar(cp)
                }
            }
        }
    }

    private fun processEsc(cp: Int) {
        when (cp) {
            '['.code -> {
                csiBuffer.clear()
                state = ParseState.CSI
            }
            ']'.code -> {
                oscBuffer.clear()
                state = ParseState.OSC
            }
            '('.code, ')'.code, '*'.code, '+'.code -> {
                state = ParseState.CHARSET
            }
            '7'.code -> { // DECSC
                savedCursorRow = cursorRow
                savedCursorCol = cursorCol
                state = ParseState.NORMAL
            }
            '8'.code -> { // DECRC
                cursorRow = savedCursorRow.coerceIn(0, rows - 1)
                cursorCol = savedCursorCol.coerceIn(0, cols - 1)
                wrapPending = false
                state = ParseState.NORMAL
            }
            'D'.code -> { // IND
                lineFeed()
                state = ParseState.NORMAL
            }
            'E'.code -> { // NEL
                cursorCol = 0
                lineFeed()
                state = ParseState.NORMAL
            }
            'M'.code -> { // RI (Reverse Index)
                reverseIndex()
                state = ParseState.NORMAL
            }
            'c'.code -> { // RIS (Full reset)
                reset()
                state = ParseState.NORMAL
            }
            else -> {
                state = ParseState.NORMAL
            }
        }
    }

    private fun processCsi(cp: Int) {
        if (cp in 0x40..0x7E) {
            executeCsi(csiBuffer.toString(), cp.toChar())
            csiBuffer.clear()
            state = ParseState.NORMAL
        } else if (cp == 0x1B) {
            csiBuffer.clear()
            state = ParseState.ESC
        } else {
            if (csiBuffer.length < 128) {
                csiBuffer.appendCodePoint(cp)
            }
        }
    }

    private fun processOsc(cp: Int) {
        when (cp) {
            0x07 -> {
                finishOsc()
                state = ParseState.NORMAL
            }
            0x1B -> {
                state = ParseState.OSC_ESC
            }
            else -> {
                if (oscBuffer.length < 512) {
                    oscBuffer.appendCodePoint(cp)
                }
            }
        }
    }

    private fun finishOsc() {
        val text = oscBuffer.toString()
        val sep = text.indexOf(';')
        if (sep > 0) {
            val code = text.substring(0, sep)
            val payload = text.substring(sep + 1)
            if (code == "0" || code == "2") {
                windowTitle = payload
                onTitleChanged(payload)
            }
        }
        oscBuffer.clear()
    }

    private fun parseParams(raw: String): List<Int> {
        if (raw.isEmpty()) return emptyList()
        return raw.split(';').map { it.toIntOrNull() ?: 0 }
    }

    private fun executeCsi(rawParams: String, cmd: Char) {
        val isPrivate = rawParams.startsWith("?")
        val cleaned = if (isPrivate || rawParams.startsWith(">") || rawParams.startsWith("!")) {
            rawParams.substring(1)
        } else {
            rawParams
        }
        val params = parseParams(cleaned)
        fun p(index: Int, default: Int): Int {
            val v = params.getOrNull(index) ?: 0
            return if (v == 0) default else v
        }

        if (isPrivate) {
            when (cmd) {
                'h' -> handlePrivateMode(params, true)
                'l' -> handlePrivateMode(params, false)
            }
            return
        }

        when (cmd) {
            'A' -> { // CUU
                wrapPending = false
                cursorRow = (cursorRow - p(0, 1)).coerceAtLeast(scrollTop)
            }
            'B', 'e' -> { // CUD
                wrapPending = false
                cursorRow = (cursorRow + p(0, 1)).coerceAtMost(scrollBottom)
            }
            'C', 'a' -> { // CUF
                wrapPending = false
                cursorCol = (cursorCol + p(0, 1)).coerceAtMost(cols - 1)
            }
            'D' -> { // CUB
                wrapPending = false
                cursorCol = (cursorCol - p(0, 1)).coerceAtLeast(0)
            }
            'E' -> { // CNL
                wrapPending = false
                cursorRow = (cursorRow + p(0, 1)).coerceAtMost(rows - 1)
                cursorCol = 0
            }
            'F' -> { // CPL
                wrapPending = false
                cursorRow = (cursorRow - p(0, 1)).coerceAtLeast(0)
                cursorCol = 0
            }
            'G', '`' -> { // CHA
                wrapPending = false
                cursorCol = (p(0, 1) - 1).coerceIn(0, cols - 1)
            }
            'd' -> { // VPA
                wrapPending = false
                cursorRow = (p(0, 1) - 1).coerceIn(0, rows - 1)
            }
            'H', 'f' -> { // CUP / HVP
                wrapPending = false
                cursorRow = (p(0, 1) - 1).coerceIn(0, rows - 1)
                cursorCol = (p(1, 1) - 1).coerceIn(0, cols - 1)
            }
            'J' -> { // ED (Erase in Display)
                val mode = params.getOrNull(0) ?: 0
                when (mode) {
                    0 -> {
                        activeBuffer.getScreenRow(cursorRow).clearRange(cursorCol, cols, currentFg, currentBg)
                        for (r in cursorRow + 1 until rows) {
                            activeBuffer.getScreenRow(r).clear(currentFg, currentBg)
                        }
                    }
                    1 -> {
                        for (r in 0 until cursorRow) {
                            activeBuffer.getScreenRow(r).clear(currentFg, currentBg)
                        }
                        activeBuffer.getScreenRow(cursorRow).clearRange(0, cursorCol + 1, currentFg, currentBg)
                    }
                    2 -> {
                        activeBuffer.clearAll(currentFg, currentBg)
                        if (!usingAltScreen) {
                            activeBuffer.clearScrollback()
                        }
                    }
                    3 -> {
                        activeBuffer.clearAll(currentFg, currentBg)
                        activeBuffer.clearScrollback()
                    }
                }
            }
            'K' -> { // EL (Erase in Line)
                val mode = params.getOrNull(0) ?: 0
                val row = activeBuffer.getScreenRow(cursorRow)
                when (mode) {
                    0 -> row.clearRange(cursorCol, cols, currentFg, currentBg)
                    1 -> row.clearRange(0, cursorCol + 1, currentFg, currentBg)
                    2 -> row.clear(currentFg, currentBg)
                }
            }
            'L' -> { // IL (Insert Lines)
                if (cursorRow in scrollTop..scrollBottom) {
                    activeBuffer.scrollDown(cursorRow, scrollBottom, p(0, 1), currentFg, currentBg)
                }
            }
            'M' -> { // DL (Delete Lines)
                if (cursorRow in scrollTop..scrollBottom) {
                    activeBuffer.scrollUp(cursorRow, scrollBottom, p(0, 1), false, currentFg, currentBg)
                }
            }
            'P' -> { // DCH (Delete Characters)
                val n = p(0, 1).coerceAtMost(cols - cursorCol)
                val row = activeBuffer.getScreenRow(cursorRow)
                for (c in cursorCol until cols - n) {
                    row.chars[c] = row.chars[c + n]
                    row.fg[c] = row.fg[c + n]
                    row.bg[c] = row.bg[c + n]
                    row.flags[c] = row.flags[c + n]
                }
                row.clearRange(cols - n, cols, currentFg, currentBg)
            }
            '@' -> { // ICH (Insert Blank Characters)
                val n = p(0, 1).coerceAtMost(cols - cursorCol)
                val row = activeBuffer.getScreenRow(cursorRow)
                for (c in cols - 1 downTo cursorCol + n) {
                    row.chars[c] = row.chars[c - n]
                    row.fg[c] = row.fg[c - n]
                    row.bg[c] = row.bg[c - n]
                    row.flags[c] = row.flags[c - n]
                }
                row.clearRange(cursorCol, cursorCol + n, currentFg, currentBg)
            }
            'X' -> { // ECH (Erase Characters)
                val n = p(0, 1)
                activeBuffer.getScreenRow(cursorRow)
                    .clearRange(cursorCol, (cursorCol + n).coerceAtMost(cols), currentFg, currentBg)
            }
            'S' -> { // SU (Scroll Up)
                activeBuffer.scrollUp(scrollTop, scrollBottom, p(0, 1), !usingAltScreen, currentFg, currentBg)
            }
            'T' -> { // SD (Scroll Down)
                activeBuffer.scrollDown(scrollTop, scrollBottom, p(0, 1), currentFg, currentBg)
            }
            'r' -> { // DECSTBM (Set Scroll Region)
                val top = (p(0, 1) - 1).coerceIn(0, rows - 1)
                val bottom = (p(1, rows) - 1).coerceIn(0, rows - 1)
                if (top < bottom) {
                    scrollTop = top
                    scrollBottom = bottom
                } else {
                    scrollTop = 0
                    scrollBottom = rows - 1
                }
                cursorRow = 0
                cursorCol = 0
                wrapPending = false
            }
            'm' -> handleSgr(if (params.isEmpty()) listOf(0) else params)
            'n' -> { // DSR (Device Status Report)
                when (params.getOrNull(0) ?: 0) {
                    5 -> onSendResponse("\u001B[0n".toByteArray(StandardCharsets.US_ASCII))
                    6 -> {
                        val reply = "\u001B[${cursorRow + 1};${cursorCol + 1}R"
                        onSendResponse(reply.toByteArray(StandardCharsets.US_ASCII))
                    }
                }
            }
            'c' -> { // DA
                onSendResponse("\u001B[?1;2c".toByteArray(StandardCharsets.US_ASCII))
            }
            's' -> {
                savedCursorRow = cursorRow
                savedCursorCol = cursorCol
            }
            'u' -> {
                cursorRow = savedCursorRow.coerceIn(0, rows - 1)
                cursorCol = savedCursorCol.coerceIn(0, cols - 1)
                wrapPending = false
            }
        }
    }

    private fun handlePrivateMode(params: List<Int>, enable: Boolean) {
        for (mode in params) {
            when (mode) {
                1 -> applicationCursorKeys = enable
                25 -> cursorVisible = enable
                47, 1047 -> {
                    if (enable && !usingAltScreen) {
                        usingAltScreen = true
                        altBuffer.clearAll()
                    } else if (!enable && usingAltScreen) {
                        usingAltScreen = false
                    }
                }
                1049 -> {
                    if (enable && !usingAltScreen) {
                        savedMainCursorRow = cursorRow
                        savedMainCursorCol = cursorCol
                        usingAltScreen = true
                        altBuffer.clearAll()
                        cursorRow = 0
                        cursorCol = 0
                        scrollTop = 0
                        scrollBottom = rows - 1
                        wrapPending = false
                    } else if (!enable && usingAltScreen) {
                        usingAltScreen = false
                        cursorRow = savedMainCursorRow.coerceIn(0, rows - 1)
                        cursorCol = savedMainCursorCol.coerceIn(0, cols - 1)
                        scrollTop = 0
                        scrollBottom = rows - 1
                        wrapPending = false
                    }
                }
                2004 -> bracketedPasteMode = enable
            }
        }
    }

    private fun handleSgr(params: List<Int>) {
        var i = 0
        while (i < params.size) {
            when (val code = params[i]) {
                0 -> {
                    currentFg = TerminalColors.DEFAULT_FG
                    currentBg = TerminalColors.DEFAULT_BG
                    currentFlags = 0
                }
                1 -> currentFlags = (currentFlags.toInt() or TerminalRow.FLAG_BOLD.toInt()).toByte()
                2 -> currentFlags = (currentFlags.toInt() or TerminalRow.FLAG_DIM.toInt()).toByte()
                3 -> currentFlags = (currentFlags.toInt() or TerminalRow.FLAG_ITALIC.toInt()).toByte()
                4 -> currentFlags = (currentFlags.toInt() or TerminalRow.FLAG_UNDERLINE.toInt()).toByte()
                7 -> currentFlags = (currentFlags.toInt() or TerminalRow.FLAG_INVERSE.toInt()).toByte()
                9 -> currentFlags = (currentFlags.toInt() or TerminalRow.FLAG_STRIKE.toInt()).toByte()
                21, 22 -> currentFlags = (currentFlags.toInt() and (TerminalRow.FLAG_BOLD.toInt() or TerminalRow.FLAG_DIM.toInt()).inv()).toByte()
                23 -> currentFlags = (currentFlags.toInt() and TerminalRow.FLAG_ITALIC.toInt().inv()).toByte()
                24 -> currentFlags = (currentFlags.toInt() and TerminalRow.FLAG_UNDERLINE.toInt().inv()).toByte()
                27 -> currentFlags = (currentFlags.toInt() and TerminalRow.FLAG_INVERSE.toInt().inv()).toByte()
                29 -> currentFlags = (currentFlags.toInt() and TerminalRow.FLAG_STRIKE.toInt().inv()).toByte()
                in 30..37 -> currentFg = TerminalColors.ansi16[code - 30]
                39 -> currentFg = TerminalColors.DEFAULT_FG
                in 40..47 -> currentBg = TerminalColors.ansi16[code - 40]
                49 -> currentBg = TerminalColors.DEFAULT_BG
                in 90..97 -> currentFg = TerminalColors.ansi16[code - 90 + 8]
                in 100..107 -> currentBg = TerminalColors.ansi16[code - 100 + 8]
                38, 48 -> {
                    val isFg = code == 38
                    val mode = params.getOrNull(i + 1)
                    if (mode == 5 && i + 2 < params.size) {
                        val color = TerminalColors.from256(params[i + 2])
                        if (isFg) currentFg = color else currentBg = color
                        i += 2
                    } else if (mode == 2 && i + 4 < params.size) {
                        val color = TerminalColors.fromRgb(params[i + 2], params[i + 3], params[i + 4])
                        if (isFg) currentFg = color else currentBg = color
                        i += 4
                    }
                }
            }
            i++
        }
    }

    private fun putChar(cp: Int) {
        if (wrapPending) {
            wrapPending = false
            activeBuffer.getScreenRow(cursorRow).softWrapped = true
            cursorCol = 0
            lineFeed(isSoftWrap = true)
        }
        val row = activeBuffer.getScreenRow(cursorRow)
        row.setCell(cursorCol, cp, currentFg, currentBg, currentFlags)
        if (cursorCol >= cols - 1) {
            wrapPending = true
        } else {
            cursorCol++
        }
    }

    private fun lineFeed(isSoftWrap: Boolean = false) {
        if (!isSoftWrap) {
            activeBuffer.getScreenRow(cursorRow).softWrapped = false
        }
        wrapPending = false
        if (cursorRow == scrollBottom) {
            activeBuffer.scrollUp(scrollTop, scrollBottom, 1, !usingAltScreen, currentFg, currentBg)
        } else if (cursorRow < rows - 1) {
            cursorRow++
        }
    }

    private fun reverseIndex() {
        wrapPending = false
        if (cursorRow == scrollTop) {
            activeBuffer.scrollDown(scrollTop, scrollBottom, 1, currentFg, currentBg)
        } else if (cursorRow > 0) {
            cursorRow--
        }
    }

    private fun reset() {
        usingAltScreen = false
        mainBuffer.clearAll()
        mainBuffer.clearScrollback()
        altBuffer.clearAll()
        cursorRow = 0
        cursorCol = 0
        scrollTop = 0
        scrollBottom = rows - 1
        currentFg = TerminalColors.DEFAULT_FG
        currentBg = TerminalColors.DEFAULT_BG
        currentFlags = 0
        cursorVisible = true
        applicationCursorKeys = false
        bracketedPasteMode = false
        wrapPending = false
    }
}
