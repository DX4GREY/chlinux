package com.chlinux.app.terminal

class TerminalRow(cols: Int) {
    var chars: IntArray = IntArray(cols) { ' '.code }
    var fg: IntArray = IntArray(cols) { TerminalColors.DEFAULT_FG }
    var bg: IntArray = IntArray(cols) { TerminalColors.DEFAULT_BG }
    var flags: ByteArray = ByteArray(cols)

    val size: Int get() = chars.size

    fun clear(fillFg: Int = TerminalColors.DEFAULT_FG, fillBg: Int = TerminalColors.DEFAULT_BG) {
        clearRange(0, chars.size, fillFg, fillBg)
    }

    fun clearRange(
        startCol: Int,
        endColExclusive: Int,
        fillFg: Int = TerminalColors.DEFAULT_FG,
        fillBg: Int = TerminalColors.DEFAULT_BG
    ) {
        val s = startCol.coerceIn(0, chars.size)
        val e = endColExclusive.coerceIn(s, chars.size)
        for (i in s until e) {
            chars[i] = ' '.code
            fg[i] = fillFg
            bg[i] = fillBg
            flags[i] = 0
        }
    }

    fun setCell(col: Int, codePoint: Int, cellFg: Int, cellBg: Int, cellFlags: Byte) {
        if (col < 0 || col >= chars.size) return
        chars[col] = codePoint
        fg[col] = cellFg
        bg[col] = cellBg
        flags[col] = cellFlags
    }

    fun copyFrom(other: TerminalRow) {
        val len = minOf(chars.size, other.chars.size)
        System.arraycopy(other.chars, 0, chars, 0, len)
        System.arraycopy(other.fg, 0, fg, 0, len)
        System.arraycopy(other.bg, 0, bg, 0, len)
        System.arraycopy(other.flags, 0, flags, 0, len)
        if (len < chars.size) {
            clearRange(len, chars.size)
        }
    }

    fun resize(newCols: Int) {
        if (newCols == chars.size) return
        val newChars = IntArray(newCols) { ' '.code }
        val newFg = IntArray(newCols) { TerminalColors.DEFAULT_FG }
        val newBg = IntArray(newCols) { TerminalColors.DEFAULT_BG }
        val newFlags = ByteArray(newCols)
        val copyLen = minOf(chars.size, newCols)
        System.arraycopy(chars, 0, newChars, 0, copyLen)
        System.arraycopy(fg, 0, newFg, 0, copyLen)
        System.arraycopy(bg, 0, newBg, 0, copyLen)
        System.arraycopy(flags, 0, newFlags, 0, copyLen)
        chars = newChars
        fg = newFg
        bg = newBg
        flags = newFlags
    }

    fun cloneRow(): TerminalRow {
        val copy = TerminalRow(chars.size)
        copy.copyFrom(this)
        return copy
    }

    fun toPlainString(): String {
        val sb = StringBuilder(chars.size)
        for (cp in chars) {
            if (cp > 0) sb.appendCodePoint(cp)
        }
        return sb.toString().trimEnd()
    }

    companion object {
        const val FLAG_BOLD: Byte = 1
        const val FLAG_DIM: Byte = 2
        const val FLAG_ITALIC: Byte = 4
        const val FLAG_UNDERLINE: Byte = 8
        const val FLAG_INVERSE: Byte = 16
        const val FLAG_STRIKE: Byte = 32
    }
}

class TerminalBuffer(
    var rows: Int,
    var cols: Int,
    private val maxScrollback: Int = 2000
) {
    private var screen: Array<TerminalRow> = Array(rows) { TerminalRow(cols) }
    private val scrollback: ArrayDeque<TerminalRow> = ArrayDeque()

    val scrollbackSize: Int get() = scrollback.size

    fun getScreenRow(row: Int): TerminalRow = screen[row.coerceIn(0, rows - 1)]

    fun getDisplayRow(visualRow: Int, scrollOffset: Int): TerminalRow {
        val clampedOffset = scrollOffset.coerceIn(0, scrollback.size)
        val totalIndex = scrollback.size - clampedOffset + visualRow
        return when {
            totalIndex < 0 -> TerminalRow(cols)
            totalIndex < scrollback.size -> scrollback[totalIndex]
            else -> {
                val screenIdx = totalIndex - scrollback.size
                if (screenIdx in 0 until rows) screen[screenIdx] else TerminalRow(cols)
            }
        }
    }

    fun scrollUp(
        topMargin: Int,
        bottomMargin: Int,
        count: Int,
        saveToScrollback: Boolean,
        fillFg: Int = TerminalColors.DEFAULT_FG,
        fillBg: Int = TerminalColors.DEFAULT_BG
    ) {
        val top = topMargin.coerceIn(0, rows - 1)
        val bottom = bottomMargin.coerceIn(top, rows - 1)
        val n = count.coerceIn(1, bottom - top + 1)

        if (saveToScrollback && top == 0 && bottom == rows - 1 && maxScrollback > 0) {
            for (i in 0 until n) {
                scrollback.addLast(screen[i].cloneRow())
                while (scrollback.size > maxScrollback) {
                    scrollback.removeFirst()
                }
            }
        }

        for (r in top..bottom - n) {
            screen[r].copyFrom(screen[r + n])
        }
        for (r in (bottom - n + 1)..bottom) {
            screen[r].clear(fillFg, fillBg)
        }
    }

    fun scrollDown(
        topMargin: Int,
        bottomMargin: Int,
        count: Int,
        fillFg: Int = TerminalColors.DEFAULT_FG,
        fillBg: Int = TerminalColors.DEFAULT_BG
    ) {
        val top = topMargin.coerceIn(0, rows - 1)
        val bottom = bottomMargin.coerceIn(top, rows - 1)
        val n = count.coerceIn(1, bottom - top + 1)

        for (r in bottom downTo top + n) {
            screen[r].copyFrom(screen[r - n])
        }
        for (r in top until top + n) {
            screen[r].clear(fillFg, fillBg)
        }
    }

    fun clearAll(fillFg: Int = TerminalColors.DEFAULT_FG, fillBg: Int = TerminalColors.DEFAULT_BG) {
        for (r in 0 until rows) {
            screen[r].clear(fillFg, fillBg)
        }
    }

    fun clearScrollback() {
        scrollback.clear()
    }

    /**
     * Resizes the terminal screen while preserving cursor visibility and scrollback:
     * - When shrinking below cursorRow, excess top lines move into scrollback so bottom content stays visible.
     * - When growing, lines from scrollback are pulled back onto the top of the screen so no empty gap appears.
     * Returns the new adjusted cursor row.
     */
    fun resizePreservingCursor(newRows: Int, newCols: Int, currentCursorRow: Int): Int {
        val r = newRows.coerceAtLeast(4)
        val c = newCols.coerceAtLeast(10)
        if (r == rows && c == cols) return currentCursorRow.coerceIn(0, r - 1)

        for (row in screen) {
            row.resize(c)
        }

        if (r == rows) {
            cols = c
            return currentCursorRow.coerceIn(0, r - 1)
        }

        var adjustedCursor = currentCursorRow.coerceIn(0, rows - 1)

        if (r < rows) {
            // Shrinking vertically (e.g. keyboard opened)
            val overflow = (adjustedCursor - (r - 1)).coerceAtLeast(0)
            if (overflow > 0 && maxScrollback > 0) {
                for (i in 0 until overflow) {
                    scrollback.addLast(screen[i].cloneRow())
                    while (scrollback.size > maxScrollback) {
                        scrollback.removeFirst()
                    }
                }
            }
            val newScreen = Array(r) { idx ->
                val srcIdx = idx + overflow
                if (srcIdx in screen.indices) screen[srcIdx] else TerminalRow(c)
            }
            screen = newScreen
            adjustedCursor = (adjustedCursor - overflow).coerceIn(0, r - 1)
        } else {
            // Growing vertically (e.g. keyboard closed)
            val extra = r - rows
            val pullCount = if (maxScrollback > 0) minOf(extra, scrollback.size) else 0
            val pulled = ArrayList<TerminalRow>(pullCount)
            for (i in 0 until pullCount) {
                val popped = scrollback.removeLast()
                popped.resize(c)
                pulled.add(popped)
            }
            pulled.reverse()

            val newScreen = Array(r) { idx ->
                when {
                    idx < pullCount -> pulled[idx]
                    idx - pullCount < screen.size -> screen[idx - pullCount]
                    else -> TerminalRow(c)
                }
            }
            screen = newScreen
            adjustedCursor = (adjustedCursor + pullCount).coerceIn(0, r - 1)
        }

        rows = r
        cols = c
        return adjustedCursor
    }

    fun dumpVisibleText(scrollOffset: Int): String {
        val sb = StringBuilder()
        for (r in 0 until rows) {
            sb.append(getDisplayRow(r, scrollOffset).toPlainString())
            if (r < rows - 1) sb.append('\n')
        }
        return sb.toString().trimEnd()
    }

    val totalLines: Int get() = scrollback.size + rows

    fun getAbsoluteRow(absRow: Int): TerminalRow? {
        return when {
            absRow < 0 -> null
            absRow < scrollback.size -> scrollback[absRow]
            absRow - scrollback.size < rows -> screen[absRow - scrollback.size]
            else -> null
        }
    }

    fun extractText(startAbsRow: Int, startCol: Int, endAbsRow: Int, endCol: Int): String {
        var r1 = startAbsRow
        var c1 = startCol
        var r2 = endAbsRow
        var c2 = endCol
        if (r1 > r2 || (r1 == r2 && c1 > c2)) {
            val tr = r1; r1 = r2; r2 = tr
            val tc = c1; c1 = c2; c2 = tc
        }
        val sb = StringBuilder()
        for (r in r1..r2) {
            val row = getAbsoluteRow(r) ?: continue
            val colStart = if (r == r1) c1.coerceIn(0, row.size - 1) else 0
            val colEnd = if (r == r2) c2.coerceIn(0, row.size - 1) else row.size - 1
            val lineSb = StringBuilder()
            for (c in colStart..colEnd) {
                val cp = row.chars[c]
                if (cp > 0) lineSb.appendCodePoint(cp)
            }
            sb.append(if (r == r2) lineSb.toString().trimEnd() else lineSb.toString().trimEnd())
            if (r < r2) sb.append('\n')
        }
        return sb.toString()
    }
}
