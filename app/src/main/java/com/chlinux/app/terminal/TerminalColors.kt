package com.chlinux.app.terminal

object TerminalColors {
    const val DEFAULT_FG: Int = 0xFFE6EDF3.toInt()
    const val DEFAULT_BG: Int = 0xFF0A0E14.toInt()
    const val CURSOR_COLOR: Int = 0xFF38BDF8.toInt()

    // 16 standard ANSI colors (Tokyo/GitHub Dark inspired)
    val ansi16: IntArray = intArrayOf(
        0xFF161B22.toInt(), // 0 Black
        0xFFFF6B6B.toInt(), // 1 Red
        0xFF3FB950.toInt(), // 2 Green
        0xFFE3B341.toInt(), // 3 Yellow
        0xFF58A6FF.toInt(), // 4 Blue
        0xFFBC8CFF.toInt(), // 5 Magenta
        0xFF39C5CF.toInt(), // 6 Cyan
        0xFFC9D1D9.toInt(), // 7 White
        0xFF6E7681.toInt(), // 8 Bright Black
        0xFFFF8E8E.toInt(), // 9 Bright Red
        0xFF56D364.toInt(), // 10 Bright Green
        0xFFF2CC60.toInt(), // 11 Bright Yellow
        0xFF79C0FF.toInt(), // 12 Bright Blue
        0xFFD2A8FF.toInt(), // 13 Bright Magenta
        0xFF56D4DD.toInt(), // 14 Bright Cyan
        0xFFF0F6FC.toInt()  // 15 Bright White
    )

    val palette256: IntArray = IntArray(256).apply {
        for (i in 0 until 16) {
            this[i] = ansi16[i]
        }
        val levels = intArrayOf(0x00, 0x5F, 0x87, 0xAF, 0xD7, 0xFF)
        var idx = 16
        for (r in 0..5) {
            for (g in 0..5) {
                for (b in 0..5) {
                    this[idx++] = (0xFF shl 24) or (levels[r] shl 16) or (levels[g] shl 8) or levels[b]
                }
            }
        }
        for (i in 0 until 24) {
            val v = 8 + i * 10
            this[232 + i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
    }

    fun from256(index: Int): Int {
        return palette256[index.coerceIn(0, 255)]
    }

    fun fromRgb(r: Int, g: Int, b: Int): Int {
        return (0xFF shl 24) or
            ((r and 0xFF) shl 16) or
            ((g and 0xFF) shl 8) or
            (b and 0xFF)
    }
}
