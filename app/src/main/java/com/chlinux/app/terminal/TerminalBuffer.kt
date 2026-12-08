package com.chlinux.app.terminal

data class TerminalSearchMatch(
    val absRow: Int,
    val startCol: Int,
    val endCol: Int
)

class TerminalRow(cols: Int) {
    var chars: IntArray = IntArray(cols) { ' '.code }
    var fg: IntArray = IntArray(cols) { TerminalColors.DEFAULT_FG }
    var bg: IntArray = IntArray(cols) { TerminalColors.DEFAULT_BG }
    var flags: ByteArray = ByteArray(cols)

    /** True when this row wrapped automatically at the right margin (soft wrap), false on hard newline. */
    var softWrapped: Boolean = false

    val size: Int get() = chars.size

    fun clear(fillFg: Int = TerminalColors.DEFAULT_FG, fillBg: Int = TerminalColors.DEFAULT_BG) {
        softWrapped = false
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
        if (e >= chars.size) {
            softWrapped = false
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
        softWrapped = other.softWrapped
        if (len < chars.size) {
            clearRange(len, chars.size)
        }
    }

    fun resizeNoReflow(newCols: Int) {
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

    fun usedLength(): Int {
        if (softWrapped) return chars.size
        var end = chars.size
        while (end > 0) {
            val i = end - 1
            if (chars[i] != ' '.code || bg[i] != TerminalColors.DEFAULT_BG || flags[i].toInt() != 0) {
                break
            }
            end--
        }
        return end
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
    val totalLines: Int get() = scrollback.size + rows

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
     * Resizes the terminal buffer cleanly:
     * - On main buffer (maxScrollback > 0) when column count changes: performs full Termux/xterm
     *   soft-wrap reflow across scrollback + screen so zooming in/out NEVER chops or loses text!
     * - On alt buffer (maxScrollback == 0): direct grid resize so full-screen TUI apps redraw via SIGWINCH.
     * Returns Pair(newCursorRow, newCursorCol).
     */
    fun resizePreservingCursor(
        newRows: Int,
        newCols: Int,
        currentCursorRow: Int,
        currentCursorCol: Int
    ): Pair<Int, Int> {
        val r = newRows.coerceAtLeast(4)
        val c = newCols.coerceAtLeast(10)
        if (r == rows && c == cols) {
            return currentCursorRow.coerceIn(0, r - 1) to currentCursorCol.coerceIn(0, c - 1)
        }

        // Alt screen (no scrollback): resize grid directly without reflow
        if (maxScrollback <= 0) {
            for (row in screen) {
                row.resizeNoReflow(c)
            }
            val newScreen = Array(r) { idx ->
                if (idx < screen.size) screen[idx] else TerminalRow(c)
            }
            screen = newScreen
            rows = r
            cols = c
            return currentCursorRow.coerceIn(0, r - 1) to currentCursorCol.coerceIn(0, c - 1)
        }

        // Main screen: combine scrollback + active screen rows up to the last used/cursor row
        val oldScrollSize = scrollback.size
        val cursorAbsRow = oldScrollSize + currentCursorRow.coerceIn(0, rows - 1)
        val clampedCursorCol = currentCursorCol.coerceIn(0, cols - 1)

        // Find last non-empty screen row (at least cursor row)
        var lastScreenRow = currentCursorRow.coerceIn(0, rows - 1)
        for (i in rows - 1 downTo lastScreenRow) {
            if (screen[i].usedLength() > 0) {
                lastScreenRow = i
                break
            }
        }

        val combinedCount = oldScrollSize + lastScreenRow + 1
        val allOldRows = ArrayList<TerminalRow>(combinedCount)
        allOldRows.addAll(scrollback)
        for (i in 0..lastScreenRow) {
            allOldRows.add(screen[i])
        }

        val reflowed = ArrayList<TerminalRow>(combinedCount + 16)
        var newCursorAbsRow = 0
        var newCursorCol = 0

        var idx = 0
        while (idx < allOldRows.size) {
            val logicalStart = idx
            while (idx < allOldRows.size - 1 && allOldRows[idx].softWrapped) {
                idx++
            }
            val logicalEnd = idx
            idx++

            // Measure total cells in this logical line & find cursor offset if cursor lies here
            var cursorOffsetInLogical = -1
            var totalCells = 0
            for (li in logicalStart..logicalEnd) {
                val row = allOldRows[li]
                val segLen = if (li < logicalEnd) row.size else row.usedLength()
                if (li == cursorAbsRow) {
                    cursorOffsetInLogical = totalCells + clampedCursorCol
                }
                totalCells += segLen
            }

            if (cursorOffsetInLogical >= 0 && cursorOffsetInLogical > totalCells) {
                totalCells = cursorOffsetInLogical
            }

            if (totalCells == 0) {
                val emptyRow = TerminalRow(c)
                if (cursorOffsetInLogical >= 0) {
                    newCursorAbsRow = reflowed.size
                    newCursorCol = 0
                }
                reflowed.add(emptyRow)
                continue
            }

            // Copy all cells of this logical line into temporary flat arrays
            val flatChars = IntArray(totalCells) { ' '.code }
            val flatFg = IntArray(totalCells) { TerminalColors.DEFAULT_FG }
            val flatBg = IntArray(totalCells) { TerminalColors.DEFAULT_BG }
            val flatFlags = ByteArray(totalCells)

            var pos = 0
            for (li in logicalStart..logicalEnd) {
                val row = allOldRows[li]
                val segLen = if (li < logicalEnd) row.size else row.usedLength()
                val copyLen = minOf(segLen, totalCells - pos)
                if (copyLen > 0) {
                    System.arraycopy(row.chars, 0, flatChars, pos, copyLen)
                    System.arraycopy(row.fg, 0, flatFg, pos, copyLen)
                    System.arraycopy(row.bg, 0, flatBg, pos, copyLen)
                    System.arraycopy(row.flags, 0, flatFlags, pos, copyLen)
                    pos += copyLen
                }
            }

            // Slice logical line into chunks of width `c`
            var chunkStart = 0
            while (chunkStart < totalCells) {
                val chunkEnd = minOf(chunkStart + c, totalCells)
                val chunkLen = chunkEnd - chunkStart
                val outRow = TerminalRow(c)
                System.arraycopy(flatChars, chunkStart, outRow.chars, 0, chunkLen)
                System.arraycopy(flatFg, chunkStart, outRow.fg, 0, chunkLen)
                System.arraycopy(flatBg, chunkStart, outRow.bg, 0, chunkLen)
                System.arraycopy(flatFlags, chunkStart, outRow.flags, 0, chunkLen)
                outRow.softWrapped = chunkEnd < totalCells

                if (cursorOffsetInLogical in chunkStart until chunkEnd) {
                    newCursorAbsRow = reflowed.size
                    newCursorCol = (cursorOffsetInLogical - chunkStart).coerceIn(0, c - 1)
                }
                reflowed.add(outRow)
                chunkStart = chunkEnd
            }

            if (cursorOffsetInLogical == totalCells) {
                if (totalCells % c == 0 && totalCells > 0) {
                    // Cursor sits at start of next wrapped row
                    newCursorAbsRow = reflowed.size
                    newCursorCol = 0
                    val extra = TerminalRow(c)
                    reflowed.last().softWrapped = true
                    reflowed.add(extra)
                } else {
                    newCursorAbsRow = reflowed.size - 1
                    newCursorCol = (totalCells % c).coerceIn(0, c - 1)
                }
            }
        }

        // Partition reflowed lines back into scrollback + r visible screen rows
        scrollback.clear()
        val newScreen = Array(r) { TerminalRow(c) }
        val finalCursorRow: Int

        if (reflowed.size <= r) {
            for (i in reflowed.indices) {
                newScreen[i] = reflowed[i]
            }
            finalCursorRow = newCursorAbsRow.coerceIn(0, r - 1)
        } else {
            val screenStart = reflowed.size - r
            val sbStart = (screenStart - maxScrollback).coerceAtLeast(0)
            for (i in sbStart until screenStart) {
                scrollback.addLast(reflowed[i])
            }
            for (i in 0 until r) {
                newScreen[i] = reflowed[screenStart + i]
            }
            finalCursorRow = (newCursorAbsRow - screenStart).coerceIn(0, r - 1)
        }

        screen = newScreen
        rows = r
        cols = c
        return finalCursorRow to newCursorCol.coerceIn(0, c - 1)
    }

    fun dumpVisibleText(scrollOffset: Int): String {
        val sb = StringBuilder()
        for (r in 0 until rows) {
            sb.append(getDisplayRow(r, scrollOffset).toPlainString())
            if (r < rows - 1) sb.append('\n')
        }
        return sb.toString().trimEnd()
    }

    fun dumpFullOutputText(): String {
        val sb = StringBuilder()
        val total = scrollback.size + rows
        for (abs in 0 until total) {
            val row = getAbsoluteRow(abs) ?: continue
            sb.append(row.toPlainString())
            if (abs < total - 1 && !row.softWrapped) sb.append('\n')
        }
        return sb.toString().trimEnd()
    }

    fun findMatches(query: String): List<TerminalSearchMatch> {
        if (query.isEmpty()) return emptyList()
        val needle = query.lowercase()
        val needleLen = needle.length
        val matches = mutableListOf<TerminalSearchMatch>()
        val total = scrollback.size + rows
        for (abs in 0 until total) {
            val row = getAbsoluteRow(abs) ?: continue
            val text = row.toPlainString()
            if (text.isEmpty()) continue
            val lower = text.lowercase()
            var from = 0
            while (from <= lower.length - needleLen) {
                val idx = lower.indexOf(needle, from)
                if (idx < 0) break
                matches.add(
                    TerminalSearchMatch(
                        absRow = abs,
                        startCol = idx,
                        endCol = (idx + needleLen - 1).coerceAtMost(row.size - 1)
                    )
                )
                from = idx + needleLen
            }
        }
        return matches
    }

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
            sb.append(lineSb.toString().trimEnd())
            if (r < r2 && !row.softWrapped) sb.append('\n')
        }
        return sb.toString()
    }
}
