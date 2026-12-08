package com.chlinux.app.terminal

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class AppThemeMode(val key: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark"),
    AMOLED("amoled", "AMOLED");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class CursorStyle(val key: String, val label: String) {
    BLOCK("block", "Block"),
    UNDERLINE("underline", "Underline"),
    BAR("bar", "Bar");

    companion object {
        fun fromKey(key: String?): CursorStyle =
            entries.firstOrNull { it.key == key } ?: BLOCK
    }
}

data class CommandSnippet(
    val id: String,
    val title: String,
    val command: String,
    val runImmediately: Boolean = true
)

object TerminalPrefs {
    private const val PREFS_NAME = "chlinux_terminal_prefs"
    private const val KEY_FONT_SIZE_SP = "terminal_font_size_sp"
    private const val KEY_COMMAND_SNIPPETS = "command_snippets_v1"
    private const val KEY_THEME_MODE = "app_theme_mode"
    private const val KEY_CURSOR_STYLE = "terminal_cursor_style"
    private const val KEY_KEEP_SCREEN_ON = "terminal_keep_screen_on"
    private const val KEY_COLOR_SCHEME = "terminal_color_scheme"
    private const val KEY_HAPTIC_ENABLED = "terminal_haptic_enabled"

    const val DEFAULT_FONT_SIZE_SP = 13.5f
    const val MIN_FONT_SIZE_SP = 3f
    const val MAX_FONT_SIZE_SP = 26f

    private val _themeMode = MutableStateFlow(AppThemeMode.SYSTEM)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    fun init(context: Context) {
        _themeMode.value = getThemeMode(context)
    }

    fun getThemeMode(context: Context): AppThemeMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.key))
    }

    fun saveThemeMode(context: Context, mode: AppThemeMode) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.key)
            .apply()
        _themeMode.value = mode
    }

    fun getCursorStyle(context: Context): CursorStyle {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return CursorStyle.fromKey(prefs.getString(KEY_CURSOR_STYLE, CursorStyle.BLOCK.key))
    }

    fun saveCursorStyle(context: Context, style: CursorStyle) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CURSOR_STYLE, style.key)
            .apply()
    }

    fun getKeepScreenOn(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_KEEP_SCREEN_ON, false)
    }

    fun saveKeepScreenOn(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_KEEP_SCREEN_ON, enabled)
            .apply()
    }

    fun getColorScheme(context: Context): TerminalColorScheme {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return TerminalColorScheme.fromKey(prefs.getString(KEY_COLOR_SCHEME, TerminalColorScheme.DEFAULT.key))
    }

    fun saveColorScheme(context: Context, scheme: TerminalColorScheme) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_COLOR_SCHEME, scheme.key)
            .apply()
    }

    fun getHapticEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_HAPTIC_ENABLED, true)
    }

    fun saveHapticEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HAPTIC_ENABLED, enabled)
            .apply()
    }

    private val defaultSnippets = listOf(
        CommandSnippet(
            id = "preset_sysinfo",
            title = "System Info",
            command = "uname -a",
            runImmediately = true
        ),
        CommandSnippet(
            id = "preset_disk",
            title = "Disk Usage",
            command = "df -h",
            runImmediately = true
        ),
        CommandSnippet(
            id = "preset_ip",
            title = "Network IP",
            command = "ip -br a || ifconfig",
            runImmediately = true
        ),
        CommandSnippet(
            id = "preset_update",
            title = "Update Packages",
            command = "apt update && apt upgrade -y || apk update && apk upgrade",
            runImmediately = false
        )
    )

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

    fun getSnippets(context: Context): List<CommandSnippet> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_COMMAND_SNIPPETS)) {
            return defaultSnippets
        }
        val raw = prefs.getString(KEY_COMMAND_SNIPPETS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val title = obj.optString("title").trim()
                    val command = obj.optString("command")
                    if (title.isNotEmpty() && command.isNotEmpty()) {
                        add(
                            CommandSnippet(
                                id = obj.optString("id", "snip_$i"),
                                title = title,
                                command = command,
                                runImmediately = obj.optBoolean("runImmediately", true)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(defaultSnippets)
    }

    fun saveSnippets(context: Context, snippets: List<CommandSnippet>) {
        val arr = JSONArray()
        for (item in snippets) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("command", item.command)
                    put("runImmediately", item.runImmediately)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_COMMAND_SNIPPETS, arr.toString())
            .apply()
    }
}
