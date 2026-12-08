package com.chlinux.app.terminal

enum class TerminalColorScheme(
    val key: String,
    val label: String,
    val bg: Int,
    val fg: Int,
    val cursor: Int,
    val ansi16: IntArray
) {
    DEFAULT(
        key = "default",
        label = "ChLinux Dark",
        bg = 0xFF0A0E14.toInt(),
        fg = 0xFFE6EDF3.toInt(),
        cursor = 0xFF38BDF8.toInt(),
        ansi16 = intArrayOf(
            0xFF161B22.toInt(), 0xFFFF6B6B.toInt(), 0xFF3FB950.toInt(), 0xFFE3B341.toInt(),
            0xFF58A6FF.toInt(), 0xFFBC8CFF.toInt(), 0xFF39C5CF.toInt(), 0xFFC9D1D9.toInt(),
            0xFF6E7681.toInt(), 0xFFFF8E8E.toInt(), 0xFF56D364.toInt(), 0xFFF2CC60.toInt(),
            0xFF79C0FF.toInt(), 0xFFD2A8FF.toInt(), 0xFF56D4DD.toInt(), 0xFFF0F6FC.toInt()
        )
    ),
    TOKYO_NIGHT(
        key = "tokyo_night",
        label = "Tokyo Night",
        bg = 0xFF1A1B26.toInt(),
        fg = 0xFFC0CAF5.toInt(),
        cursor = 0xFF7AA2F7.toInt(),
        ansi16 = intArrayOf(
            0xFF15161E.toInt(), 0xFFF7768E.toInt(), 0xFF9ECE6A.toInt(), 0xFFE0AF68.toInt(),
            0xFF7AA2F7.toInt(), 0xFFBB9AF7.toInt(), 0xFF7DCFFF.toInt(), 0xFFA9B1D6.toInt(),
            0xFF414868.toInt(), 0xFFF7768E.toInt(), 0xFF9ECE6A.toInt(), 0xFFE0AF68.toInt(),
            0xFF7AA2F7.toInt(), 0xFFBB9AF7.toInt(), 0xFF7DCFFF.toInt(), 0xFFC0CAF5.toInt()
        )
    ),
    CATPPUCCIN(
        key = "catppuccin",
        label = "Catppuccin",
        bg = 0xFF1E1E2E.toInt(),
        fg = 0xFFCDD6F4.toInt(),
        cursor = 0xFFF5E0DC.toInt(),
        ansi16 = intArrayOf(
            0xFF45475A.toInt(), 0xFFF38BA8.toInt(), 0xFFA6E3A1.toInt(), 0xFFF9E2AF.toInt(),
            0xFF89B4FA.toInt(), 0xFFF5C2E7.toInt(), 0xFF94E2D5.toInt(), 0xFFBAC2DE.toInt(),
            0xFF585B70.toInt(), 0xFFF38BA8.toInt(), 0xFFA6E3A1.toInt(), 0xFFF9E2AF.toInt(),
            0xFF89B4FA.toInt(), 0xFFF5C2E7.toInt(), 0xFF94E2D5.toInt(), 0xFFA6ADC8.toInt()
        )
    ),
    DRACULA(
        key = "dracula",
        label = "Dracula",
        bg = 0xFF282A36.toInt(),
        fg = 0xFFF8F8F2.toInt(),
        cursor = 0xFFBD93F9.toInt(),
        ansi16 = intArrayOf(
            0xFF21222C.toInt(), 0xFFFF5555.toInt(), 0xFF50FA7B.toInt(), 0xFFF1FA8C.toInt(),
            0xFFBD93F9.toInt(), 0xFFFF79C6.toInt(), 0xFF8BE9FD.toInt(), 0xFFF8F8F2.toInt(),
            0xFF6272A4.toInt(), 0xFFFF6E6E.toInt(), 0xFF69FF94.toInt(), 0xFFFFFFA5.toInt(),
            0xFFD6ACFF.toInt(), 0xFFFF92DF.toInt(), 0xFFA4FFFF.toInt(), 0xFFFFFFFF.toInt()
        )
    ),
    GRUVBOX(
        key = "gruvbox",
        label = "Gruvbox",
        bg = 0xFF1D2021.toInt(),
        fg = 0xFFEBDBB2.toInt(),
        cursor = 0xFFFABD2F.toInt(),
        ansi16 = intArrayOf(
            0xFF282828.toInt(), 0xFFCC241D.toInt(), 0xFF98971A.toInt(), 0xFFD79921.toInt(),
            0xFF458588.toInt(), 0xFFB16286.toInt(), 0xFF689D6A.toInt(), 0xFFA89984.toInt(),
            0xFF928374.toInt(), 0xFFFB4934.toInt(), 0xFFB8BB26.toInt(), 0xFFFABD2F.toInt(),
            0xFF83A598.toInt(), 0xFFD3869B.toInt(), 0xFF8EC07C.toInt(), 0xFFEBDBB2.toInt()
        )
    ),
    NORD(
        key = "nord",
        label = "Nord",
        bg = 0xFF2E3440.toInt(),
        fg = 0xFFD8DEE9.toInt(),
        cursor = 0xFF88C0D0.toInt(),
        ansi16 = intArrayOf(
            0xFF3B4252.toInt(), 0xFFBF616A.toInt(), 0xFFA3BE8C.toInt(), 0xFFEBCB8B.toInt(),
            0xFF81A1C1.toInt(), 0xFFB48EAD.toInt(), 0xFF88C0D0.toInt(), 0xFFE5E9F0.toInt(),
            0xFF4C566A.toInt(), 0xFFBF616A.toInt(), 0xFFA3BE8C.toInt(), 0xFFEBCB8B.toInt(),
            0xFF81A1C1.toInt(), 0xFFB48EAD.toInt(), 0xFF8FBCBB.toInt(), 0xFFECEFF4.toInt()
        )
    ),
    ONE_DARK(
        key = "one_dark",
        label = "One Dark",
        bg = 0xFF1E2127.toInt(),
        fg = 0xFFABB2BF.toInt(),
        cursor = 0xFF528BFF.toInt(),
        ansi16 = intArrayOf(
            0xFF282C34.toInt(), 0xFFE06C75.toInt(), 0xFF98C379.toInt(), 0xFFE5C07B.toInt(),
            0xFF61AFEF.toInt(), 0xFFC678DD.toInt(), 0xFF56B6C2.toInt(), 0xFFABB2BF.toInt(),
            0xFF5C6370.toInt(), 0xFFE06C75.toInt(), 0xFF98C379.toInt(), 0xFFE5C07B.toInt(),
            0xFF61AFEF.toInt(), 0xFFC678DD.toInt(), 0xFF56B6C2.toInt(), 0xFFFFFFFF.toInt()
        )
    );

    companion object {
        fun fromKey(key: String?): TerminalColorScheme =
            entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

object TerminalColors {
    const val DEFAULT_FG: Int = 0xFFE6EDF3.toInt()
    const val DEFAULT_BG: Int = 0xFF0A0E14.toInt()
    const val CURSOR_COLOR: Int = 0xFF38BDF8.toInt()

    // 16 standard ANSI colors (default scheme)
    val ansi16: IntArray = TerminalColorScheme.DEFAULT.ansi16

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

    fun remapColor(color: Int, scheme: TerminalColorScheme): Int {
        if (scheme == TerminalColorScheme.DEFAULT) return color
        if (color == DEFAULT_BG) return scheme.bg
        if (color == DEFAULT_FG) return scheme.fg
        for (i in 0 until 16) {
            if (color == ansi16[i]) return scheme.ansi16[i]
        }
        return color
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
