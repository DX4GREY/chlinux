package com.chlinux.app.terminal

import android.content.Context

object TerminalPrefs {
    private const val PREFS_NAME = "chlinux_terminal_prefs"
    private const val KEY_FONT_SIZE_SP = "terminal_font_size_sp"
    const val DEFAULT_FONT_SIZE_SP = 13.5f
    const val MIN_FONT_SIZE_SP = 8f
    const val MAX_FONT_SIZE_SP = 26f

    fun getFontSizeSp(context: Context): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getFloat(KEY_FONT_SIZE_SP, DEFAULT_FONT_SIZE_SP)
            .coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP)
    }

    fun saveFontSizeSp(context: Context, sizeSp: Float) {
        val clamped = sizeSp.coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_FONT_SIZE_SP, clamped)
            .apply()
    }
}
