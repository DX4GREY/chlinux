package com.chlinux.app.terminal

import android.content.Context
import com.chlinux.app.vnc.VncInputMode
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

    // Appearance
    private const val KEY_THEME_MODE = "app_theme_mode"
    private const val KEY_DYNAMIC_COLOR = "app_dynamic_color"

    // Terminal
    private const val KEY_FONT_SIZE_SP = "terminal_font_size_sp"
    private const val KEY_CURSOR_STYLE = "terminal_cursor_style"
    private const val KEY_KEEP_SCREEN_ON = "terminal_keep_screen_on"
    private const val KEY_COLOR_SCHEME = "terminal_color_scheme"
    private const val KEY_HAPTIC_ENABLED = "terminal_haptic_enabled"
    private const val KEY_SCROLLBACK_LINES = "terminal_scrollback_lines"
    private const val KEY_SHOW_EXTRA_KEYS = "terminal_show_extra_keys"
    private const val KEY_AUTO_SHOW_KEYBOARD = "terminal_auto_show_keyboard"
    private const val KEY_CONFIRM_CLOSE_TAB = "terminal_confirm_close_tab"
    private const val KEY_COMMAND_SNIPPETS = "command_snippets_v1"

    // VNC Desktop
    private const val KEY_VNC_INPUT_MODE = "vnc_default_input_mode"
    private const val KEY_VNC_SENSITIVITY = "vnc_trackpad_sensitivity"
    private const val KEY_VNC_AUTO_LANDSCAPE = "vnc_auto_landscape"

    // Chroot & System
    private const val KEY_DEFAULT_DNS = "chroot_default_dns"
    private const val KEY_AUTO_WAKELOCK = "session_auto_wakelock"

    // Updates
    private const val KEY_AUTO_CHECK_UPDATES = "app_auto_check_updates"

    const val DEFAULT_FONT_SIZE_SP = 13.5f
    const val MIN_FONT_SIZE_SP = 3f
    const val MAX_FONT_SIZE_SP = 26f
    const val DEFAULT_SCROLLBACK_LINES = 2500
    const val DEFAULT_VNC_SENSITIVITY = 1.35f
    const val MIN_VNC_SENSITIVITY = 0.5f
    const val MAX_VNC_SENSITIVITY = 2.5f
    const val DEFAULT_DNS = "8.8.8.8, 1.1.1.1"

    private val _themeMode = MutableStateFlow(AppThemeMode.SYSTEM)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _dynamicColor = MutableStateFlow(true)
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    @Volatile
    var cachedDefaultDns: String = DEFAULT_DNS
        private set

    fun init(context: Context) {
        _themeMode.value = getThemeMode(context)
        _dynamicColor.value = getDynamicColor(context)
        cachedDefaultDns = getDefaultDns(context)
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // --- Appearance ---

    fun getThemeMode(context: Context): AppThemeMode =
        AppThemeMode.fromKey(prefs(context).getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.key))

    fun saveThemeMode(context: Context, mode: AppThemeMode) {
        prefs(context).edit().putString(KEY_THEME_MODE, mode.key).apply()
        _themeMode.value = mode
    }

    fun getDynamicColor(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DYNAMIC_COLOR, true)

    fun saveDynamicColor(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
        _dynamicColor.value = enabled
    }

    // --- Terminal ---

    fun getFontSizeSp(context: Context): Float =
        prefs(context).getFloat(KEY_FONT_SIZE_SP, DEFAULT_FONT_SIZE_SP)
            .coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP)

    fun saveFontSizeSp(context: Context, sizeSp: Float) {
        val clamped = sizeSp.coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP)
        prefs(context).edit().putFloat(KEY_FONT_SIZE_SP, clamped).apply()
    }

    fun getCursorStyle(context: Context): CursorStyle =
        CursorStyle.fromKey(prefs(context).getString(KEY_CURSOR_STYLE, CursorStyle.BLOCK.key))

    fun saveCursorStyle(context: Context, style: CursorStyle) {
        prefs(context).edit().putString(KEY_CURSOR_STYLE, style.key).apply()
    }

    fun getKeepScreenOn(context: Context): Boolean =
        prefs(context).getBoolean(KEY_KEEP_SCREEN_ON, false)

    fun saveKeepScreenOn(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_KEEP_SCREEN_ON, enabled).apply()
    }

    fun getColorScheme(context: Context): TerminalColorScheme =
        TerminalColorScheme.fromKey(prefs(context).getString(KEY_COLOR_SCHEME, TerminalColorScheme.DEFAULT.key))

    fun saveColorScheme(context: Context, scheme: TerminalColorScheme) {
        prefs(context).edit().putString(KEY_COLOR_SCHEME, scheme.key).apply()
    }

    fun getHapticEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HAPTIC_ENABLED, true)

    fun saveHapticEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HAPTIC_ENABLED, enabled).apply()
    }

    fun getScrollbackLines(context: Context): Int =
        prefs(context).getInt(KEY_SCROLLBACK_LINES, DEFAULT_SCROLLBACK_LINES).coerceIn(500, 10000)

    fun saveScrollbackLines(context: Context, lines: Int) {
        prefs(context).edit().putInt(KEY_SCROLLBACK_LINES, lines.coerceIn(500, 10000)).apply()
    }

    fun getShowExtraKeys(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_EXTRA_KEYS, true)

    fun saveShowExtraKeys(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_EXTRA_KEYS, enabled).apply()
    }

    fun getAutoShowKeyboard(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_SHOW_KEYBOARD, true)

    fun saveAutoShowKeyboard(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_SHOW_KEYBOARD, enabled).apply()
    }

    fun getConfirmCloseTab(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CONFIRM_CLOSE_TAB, false)

    fun saveConfirmCloseTab(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CONFIRM_CLOSE_TAB, enabled).apply()
    }

    // --- VNC Desktop ---

    fun getVncDefaultInputMode(context: Context): VncInputMode {
        val raw = prefs(context).getString(KEY_VNC_INPUT_MODE, VncInputMode.TRACKPAD.name)
        return VncInputMode.entries.firstOrNull { it.name == raw } ?: VncInputMode.TRACKPAD
    }

    fun saveVncDefaultInputMode(context: Context, mode: VncInputMode) {
        prefs(context).edit().putString(KEY_VNC_INPUT_MODE, mode.name).apply()
    }

    fun getVncTrackpadSensitivity(context: Context): Float =
        prefs(context).getFloat(KEY_VNC_SENSITIVITY, DEFAULT_VNC_SENSITIVITY)
            .coerceIn(MIN_VNC_SENSITIVITY, MAX_VNC_SENSITIVITY)

    fun saveVncTrackpadSensitivity(context: Context, value: Float) {
        prefs(context).edit()
            .putFloat(KEY_VNC_SENSITIVITY, value.coerceIn(MIN_VNC_SENSITIVITY, MAX_VNC_SENSITIVITY))
            .apply()
    }

    fun getVncAutoLandscape(context: Context): Boolean =
        prefs(context).getBoolean(KEY_VNC_AUTO_LANDSCAPE, false)

    fun saveVncAutoLandscape(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_VNC_AUTO_LANDSCAPE, enabled).apply()
    }

    // --- Chroot & System ---

    fun getDefaultDns(context: Context): String =
        prefs(context).getString(KEY_DEFAULT_DNS, DEFAULT_DNS).orEmpty().ifBlank { DEFAULT_DNS }

    fun saveDefaultDns(context: Context, dns: String) {
        val clean = dns.trim().ifBlank { DEFAULT_DNS }
        prefs(context).edit().putString(KEY_DEFAULT_DNS, clean).apply()
        cachedDefaultDns = clean
    }

    fun getAutoAcquireWakeLock(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_WAKELOCK, false)

    fun saveAutoAcquireWakeLock(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_WAKELOCK, enabled).apply()
    }

    // --- Updates ---

    fun getAutoCheckUpdates(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_CHECK_UPDATES, true)

    fun saveAutoCheckUpdates(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_CHECK_UPDATES, enabled).apply()
    }

    // --- Snippets ---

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

    fun getSnippets(context: Context): List<CommandSnippet> {
        val p = prefs(context)
        if (!p.contains(KEY_COMMAND_SNIPPETS)) {
            return defaultSnippets
        }
        val raw = p.getString(KEY_COMMAND_SNIPPETS, null) ?: return emptyList()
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
        prefs(context).edit().putString(KEY_COMMAND_SNIPPETS, arr.toString()).apply()
    }

    // --- Backup / Restore Settings & Snippets ---

    fun exportAllToJson(context: Context): String {
        val snippetsArr = JSONArray()
        for (s in getSnippets(context)) {
            snippetsArr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("command", s.command)
                    put("runImmediately", s.runImmediately)
                }
            )
        }
        return JSONObject().apply {
            put("schema", 1)
            put("themeMode", getThemeMode(context).key)
            put("dynamicColor", getDynamicColor(context))
            put("fontSizeSp", getFontSizeSp(context).toDouble())
            put("cursorStyle", getCursorStyle(context).key)
            put("colorScheme", getColorScheme(context).key)
            put("keepScreenOn", getKeepScreenOn(context))
            put("hapticEnabled", getHapticEnabled(context))
            put("scrollbackLines", getScrollbackLines(context))
            put("showExtraKeys", getShowExtraKeys(context))
            put("autoShowKeyboard", getAutoShowKeyboard(context))
            put("confirmCloseTab", getConfirmCloseTab(context))
            put("vncInputMode", getVncDefaultInputMode(context).name)
            put("vncSensitivity", getVncTrackpadSensitivity(context).toDouble())
            put("vncAutoLandscape", getVncAutoLandscape(context))
            put("defaultDns", getDefaultDns(context))
            put("autoAcquireWakeLock", getAutoAcquireWakeLock(context))
            put("autoCheckUpdates", getAutoCheckUpdates(context))
            put("snippets", snippetsArr)
        }.toString(2)
    }

    fun importAllFromJson(context: Context, rawJson: String): Boolean {
        return runCatching {
            val obj = JSONObject(rawJson)
            if (obj.has("themeMode")) saveThemeMode(context, AppThemeMode.fromKey(obj.optString("themeMode")))
            if (obj.has("dynamicColor")) saveDynamicColor(context, obj.optBoolean("dynamicColor", true))
            if (obj.has("fontSizeSp")) saveFontSizeSp(context, obj.optDouble("fontSizeSp", DEFAULT_FONT_SIZE_SP.toDouble()).toFloat())
            if (obj.has("cursorStyle")) saveCursorStyle(context, CursorStyle.fromKey(obj.optString("cursorStyle")))
            if (obj.has("colorScheme")) saveColorScheme(context, TerminalColorScheme.fromKey(obj.optString("colorScheme")))
            if (obj.has("keepScreenOn")) saveKeepScreenOn(context, obj.optBoolean("keepScreenOn", false))
            if (obj.has("hapticEnabled")) saveHapticEnabled(context, obj.optBoolean("hapticEnabled", true))
            if (obj.has("scrollbackLines")) saveScrollbackLines(context, obj.optInt("scrollbackLines", DEFAULT_SCROLLBACK_LINES))
            if (obj.has("showExtraKeys")) saveShowExtraKeys(context, obj.optBoolean("showExtraKeys", true))
            if (obj.has("autoShowKeyboard")) saveAutoShowKeyboard(context, obj.optBoolean("autoShowKeyboard", true))
            if (obj.has("confirmCloseTab")) saveConfirmCloseTab(context, obj.optBoolean("confirmCloseTab", false))
            if (obj.has("vncInputMode")) {
                val m = VncInputMode.entries.firstOrNull { it.name == obj.optString("vncInputMode") } ?: VncInputMode.TRACKPAD
                saveVncDefaultInputMode(context, m)
            }
            if (obj.has("vncSensitivity")) {
                saveVncTrackpadSensitivity(context, obj.optDouble("vncSensitivity", DEFAULT_VNC_SENSITIVITY.toDouble()).toFloat())
            }
            if (obj.has("vncAutoLandscape")) saveVncAutoLandscape(context, obj.optBoolean("vncAutoLandscape", false))
            if (obj.has("defaultDns")) saveDefaultDns(context, obj.optString("defaultDns", DEFAULT_DNS))
            if (obj.has("autoAcquireWakeLock")) saveAutoAcquireWakeLock(context, obj.optBoolean("autoAcquireWakeLock", false))
            if (obj.has("autoCheckUpdates")) saveAutoCheckUpdates(context, obj.optBoolean("autoCheckUpdates", true))

            val snArr = obj.optJSONArray("snippets")
            if (snArr != null) {
                val parsed = buildList {
                    for (i in 0 until snArr.length()) {
                        val s = snArr.optJSONObject(i) ?: continue
                        val t = s.optString("title").trim()
                        val c = s.optString("command")
                        if (t.isNotEmpty() && c.isNotEmpty()) {
                            add(
                                CommandSnippet(
                                    id = s.optString("id", "imp_$i"),
                                    title = t,
                                    command = c,
                                    runImmediately = s.optBoolean("runImmediately", true)
                                )
                            )
                        }
                    }
                }
                saveSnippets(context, parsed)
            }
            true
        }.getOrDefault(false)
    }
}
