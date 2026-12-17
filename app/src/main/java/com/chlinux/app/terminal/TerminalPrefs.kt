package com.chlinux.app.terminal

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import com.chlinux.app.vnc.VncInputMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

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

enum class AppAccentColor(val key: String, val label: String, val previewHex: Long) {
    BLUE("blue", "Ocean", 0xFF3B82F6),
    EMERALD("emerald", "Emerald", 0xFF10B981),
    CYAN("cyan", "Cyan", 0xFF06B6D4),
    VIOLET("violet", "Violet", 0xFF8B5CF6),
    AMBER("amber", "Amber", 0xFFF59E0B),
    ROSE("rose", "Rose", 0xFFF43F5E),
    CRIMSON("crimson", "Crimson", 0xFFDC2626),
    MONOCHROME("mono", "Mono", 0xFF94A3B8);

    companion object {
        fun fromKey(key: String?): AppAccentColor =
            entries.firstOrNull { it.key == key } ?: BLUE
    }
}

enum class UiCornerStyle(
    val key: String,
    val label: String,
    val smallDp: Int,
    val mediumDp: Int,
    val largeDp: Int
) {
    SHARP("sharp", "Sharp", 2, 4, 6),
    BALANCED("balanced", "Balanced", 8, 12, 16),
    ROUNDED("rounded", "Rounded", 14, 20, 26),
    PILL("pill", "Extra Soft", 20, 26, 32);

    companion object {
        fun fromKey(key: String?): UiCornerStyle =
            entries.firstOrNull { it.key == key } ?: BALANCED
    }
}

enum class UiCardStyle(val key: String, val label: String) {
    ELEVATED("elevated", "Elevated"),
    FILLED("filled", "Tonal Flat"),
    OUTLINED("outlined", "Outlined");

    companion object {
        fun fromKey(key: String?): UiCardStyle =
            entries.firstOrNull { it.key == key } ?: ELEVATED
    }
}

enum class NavBarLabelStyle(val key: String, val label: String) {
    ALWAYS("always", "Always"),
    SELECTED("selected", "Selected"),
    NONE("none", "Icons Only");

    companion object {
        fun fromKey(key: String?): NavBarLabelStyle =
            entries.firstOrNull { it.key == key } ?: ALWAYS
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

enum class ExtraKeysPreset(val key: String, val label: String) {
    FULL_2ROW("full_2row", "Full (2 Rows)"),
    COMPACT_1ROW("compact_1row", "Compact (1 Row)"),
    CODING_VIM("coding_vim", "Coding / Vim");

    companion object {
        fun fromKey(key: String?): ExtraKeysPreset =
            entries.firstOrNull { it.key == key } ?: FULL_2ROW
    }
}

enum class VolumeKeyAction(val key: String, val label: String) {
    SYSTEM("system", "System Audio"),
    ZOOM("zoom", "Font Zoom +/-"),
    MODIFIERS("modifiers", "Ctrl / Alt");

    companion object {
        fun fromKey(key: String?): VolumeKeyAction =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

data class UiAppearanceConfig(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val accentColor: AppAccentColor = AppAccentColor.BLUE,
    val cornerStyle: UiCornerStyle = UiCornerStyle.BALANCED,
    val cardStyle: UiCardStyle = UiCardStyle.ELEVATED,
    val uiFontScale: Float = 1.0f,
    val defaultStartTab: Int = 0,
    val compactHomeCards: Boolean = false,
    val showHomeStats: Boolean = true,
    val showHomeHostMonitor: Boolean = true,
    val showHomeHeaderMeta: Boolean = true,
    val navBarLabelStyle: NavBarLabelStyle = NavBarLabelStyle.ALWAYS
)

data class CommandSnippet(
    val id: String,
    val title: String,
    val command: String,
    val runImmediately: Boolean = true
)

object TerminalPrefs {
    private const val PREFS_NAME = "chlinux_terminal_prefs"
    private const val CUSTOM_FONT_FILENAME = "custom_terminal_font.ttf"
    private const val WALLPAPER_FILENAME = "terminal_wallpaper.img"

    // Appearance & UI
    private const val KEY_THEME_MODE = "app_theme_mode"
    private const val KEY_DYNAMIC_COLOR = "app_dynamic_color"
    private const val KEY_ACCENT_COLOR = "app_accent_color"
    private const val KEY_CORNER_STYLE = "ui_corner_style"
    private const val KEY_CARD_STYLE = "ui_card_style"
    private const val KEY_UI_FONT_SCALE = "ui_font_scale"
    private const val KEY_DEFAULT_START_TAB = "ui_default_start_tab"
    private const val KEY_COMPACT_HOME_CARDS = "ui_compact_home_cards"
    private const val KEY_SHOW_HOME_STATS = "ui_show_home_stats"
    private const val KEY_SHOW_HOME_HOST_MONITOR = "ui_show_home_host_monitor"
    private const val KEY_SHOW_HOME_HEADER_META = "ui_show_home_header_meta"
    private const val KEY_NAV_BAR_LABEL_STYLE = "ui_nav_bar_label_style"

    // Terminal
    private const val KEY_FONT_SIZE_SP = "terminal_font_size_sp"
    private const val KEY_CURSOR_STYLE = "terminal_cursor_style"
    private const val KEY_CURSOR_BLINK = "terminal_cursor_blink"
    private const val KEY_LINE_SPACING = "terminal_line_spacing"
    private const val KEY_TERMINAL_PADDING_DP = "terminal_padding_dp"
    private const val KEY_CUSTOM_FONT_NAME = "terminal_custom_font_name"
    private const val KEY_WALLPAPER_DIM = "terminal_wallpaper_dim"
    private const val KEY_EXTRA_KEYS_PRESET = "terminal_extra_keys_preset"
    private const val KEY_VOLUME_KEY_ACTION = "terminal_volume_key_action"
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
    private const val KEY_VNC_BUBBLE_OPACITY = "vnc_bubble_opacity"
    private const val KEY_VNC_START_MUTED = "vnc_start_muted"
    private const val KEY_VNC_DEFAULT_RESOLUTION = "vnc_default_resolution"

    // Chroot & System
    private const val KEY_DEFAULT_DNS = "chroot_default_dns"
    private const val KEY_AUTO_WAKELOCK = "session_auto_wakelock"

    // Updates
    private const val KEY_AUTO_CHECK_UPDATES = "app_auto_check_updates"

    const val DEFAULT_FONT_SIZE_SP = 13.5f
    const val MIN_FONT_SIZE_SP = 3f
    const val MAX_FONT_SIZE_SP = 26f
    const val DEFAULT_LINE_SPACING = 1.08f
    const val MIN_LINE_SPACING = 1.0f
    const val MAX_LINE_SPACING = 1.5f
    const val DEFAULT_TERMINAL_PADDING_DP = 6
    const val MIN_TERMINAL_PADDING_DP = 0
    const val MAX_TERMINAL_PADDING_DP = 24
    const val DEFAULT_WALLPAPER_DIM = 0.72f
    const val MIN_WALLPAPER_DIM = 0.20f
    const val MAX_WALLPAPER_DIM = 0.95f
    const val DEFAULT_UI_FONT_SCALE = 1.0f
    const val MIN_UI_FONT_SCALE = 0.85f
    const val MAX_UI_FONT_SCALE = 1.20f
    const val DEFAULT_SCROLLBACK_LINES = 2500
    const val DEFAULT_VNC_SENSITIVITY = 1.35f
    const val MIN_VNC_SENSITIVITY = 0.5f
    const val MAX_VNC_SENSITIVITY = 2.5f
    const val DEFAULT_VNC_BUBBLE_OPACITY = 0.78f
    const val MIN_VNC_BUBBLE_OPACITY = 0.30f
    const val MAX_VNC_BUBBLE_OPACITY = 1.0f
    const val DEFAULT_VNC_RESOLUTION = "1280x720"
    const val DEFAULT_DNS = "8.8.8.8, 1.1.1.1"

    private val _uiConfig = MutableStateFlow(UiAppearanceConfig())
    val uiConfig: StateFlow<UiAppearanceConfig> = _uiConfig.asStateFlow()

    private val _themeMode = MutableStateFlow(AppThemeMode.SYSTEM)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _dynamicColor = MutableStateFlow(true)
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    @Volatile
    var cachedDefaultDns: String = DEFAULT_DNS
        private set

    @Volatile
    var cachedVncDefaultResolution: String = DEFAULT_VNC_RESOLUTION
        private set

    fun init(context: Context) {
        refreshUiFlow(context)
        cachedDefaultDns = getDefaultDns(context)
        cachedVncDefaultResolution = getVncDefaultResolution(context)
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun refreshUiFlow(context: Context) {
        val tm = getThemeMode(context)
        val dc = getDynamicColor(context)
        _themeMode.value = tm
        _dynamicColor.value = dc
        _uiConfig.value = UiAppearanceConfig(
            themeMode = tm,
            dynamicColor = dc,
            accentColor = getAccentColor(context),
            cornerStyle = getCornerStyle(context),
            cardStyle = getCardStyle(context),
            uiFontScale = getUiFontScale(context),
            defaultStartTab = getDefaultStartTab(context),
            compactHomeCards = getCompactHomeCards(context),
            showHomeStats = getShowHomeStats(context),
            showHomeHostMonitor = getShowHomeHostMonitor(context),
            showHomeHeaderMeta = getShowHomeHeaderMeta(context),
            navBarLabelStyle = getNavBarLabelStyle(context)
        )
    }

    // --- Appearance & UI ---

    fun getThemeMode(context: Context): AppThemeMode =
        AppThemeMode.fromKey(prefs(context).getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.key))

    fun saveThemeMode(context: Context, mode: AppThemeMode) {
        prefs(context).edit().putString(KEY_THEME_MODE, mode.key).apply()
        refreshUiFlow(context)
    }

    fun getDynamicColor(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DYNAMIC_COLOR, true)

    fun saveDynamicColor(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
        refreshUiFlow(context)
    }

    fun getAccentColor(context: Context): AppAccentColor =
        AppAccentColor.fromKey(prefs(context).getString(KEY_ACCENT_COLOR, AppAccentColor.BLUE.key))

    fun saveAccentColor(context: Context, accent: AppAccentColor) {
        prefs(context).edit().putString(KEY_ACCENT_COLOR, accent.key).apply()
        refreshUiFlow(context)
    }

    fun getCornerStyle(context: Context): UiCornerStyle =
        UiCornerStyle.fromKey(prefs(context).getString(KEY_CORNER_STYLE, UiCornerStyle.BALANCED.key))

    fun saveCornerStyle(context: Context, style: UiCornerStyle) {
        prefs(context).edit().putString(KEY_CORNER_STYLE, style.key).apply()
        refreshUiFlow(context)
    }

    fun getCardStyle(context: Context): UiCardStyle =
        UiCardStyle.fromKey(prefs(context).getString(KEY_CARD_STYLE, UiCardStyle.ELEVATED.key))

    fun saveCardStyle(context: Context, style: UiCardStyle) {
        prefs(context).edit().putString(KEY_CARD_STYLE, style.key).apply()
        refreshUiFlow(context)
    }

    fun getUiFontScale(context: Context): Float =
        prefs(context).getFloat(KEY_UI_FONT_SCALE, DEFAULT_UI_FONT_SCALE)
            .coerceIn(MIN_UI_FONT_SCALE, MAX_UI_FONT_SCALE)

    fun saveUiFontScale(context: Context, scale: Float) {
        prefs(context).edit()
            .putFloat(KEY_UI_FONT_SCALE, scale.coerceIn(MIN_UI_FONT_SCALE, MAX_UI_FONT_SCALE))
            .apply()
        refreshUiFlow(context)
    }

    fun getDefaultStartTab(context: Context): Int =
        prefs(context).getInt(KEY_DEFAULT_START_TAB, 0).coerceIn(0, 1)

    fun saveDefaultStartTab(context: Context, tab: Int) {
        prefs(context).edit().putInt(KEY_DEFAULT_START_TAB, tab.coerceIn(0, 1)).apply()
        refreshUiFlow(context)
    }

    fun getCompactHomeCards(context: Context): Boolean =
        prefs(context).getBoolean(KEY_COMPACT_HOME_CARDS, false)

    fun saveCompactHomeCards(context: Context, compact: Boolean) {
        prefs(context).edit().putBoolean(KEY_COMPACT_HOME_CARDS, compact).apply()
        refreshUiFlow(context)
    }

    fun getShowHomeStats(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_HOME_STATS, true)

    fun saveShowHomeStats(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_HOME_STATS, show).apply()
        refreshUiFlow(context)
    }

    fun getShowHomeHostMonitor(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_HOME_HOST_MONITOR, true)

    fun saveShowHomeHostMonitor(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_HOME_HOST_MONITOR, show).apply()
        refreshUiFlow(context)
    }

    fun getShowHomeHeaderMeta(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_HOME_HEADER_META, true)

    fun saveShowHomeHeaderMeta(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_HOME_HEADER_META, show).apply()
        refreshUiFlow(context)
    }

    fun getNavBarLabelStyle(context: Context): NavBarLabelStyle =
        NavBarLabelStyle.fromKey(prefs(context).getString(KEY_NAV_BAR_LABEL_STYLE, NavBarLabelStyle.ALWAYS.key))

    fun saveNavBarLabelStyle(context: Context, style: NavBarLabelStyle) {
        prefs(context).edit().putString(KEY_NAV_BAR_LABEL_STYLE, style.key).apply()
        refreshUiFlow(context)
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

    fun getCursorBlink(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CURSOR_BLINK, true)

    fun saveCursorBlink(context: Context, blink: Boolean) {
        prefs(context).edit().putBoolean(KEY_CURSOR_BLINK, blink).apply()
    }

    fun getLineSpacing(context: Context): Float =
        prefs(context).getFloat(KEY_LINE_SPACING, DEFAULT_LINE_SPACING)
            .coerceIn(MIN_LINE_SPACING, MAX_LINE_SPACING)

    fun saveLineSpacing(context: Context, value: Float) {
        prefs(context).edit()
            .putFloat(KEY_LINE_SPACING, value.coerceIn(MIN_LINE_SPACING, MAX_LINE_SPACING))
            .apply()
    }

    fun getTerminalPaddingDp(context: Context): Int =
        prefs(context).getInt(KEY_TERMINAL_PADDING_DP, DEFAULT_TERMINAL_PADDING_DP)
            .coerceIn(MIN_TERMINAL_PADDING_DP, MAX_TERMINAL_PADDING_DP)

    fun saveTerminalPaddingDp(context: Context, dp: Int) {
        prefs(context).edit()
            .putInt(KEY_TERMINAL_PADDING_DP, dp.coerceIn(MIN_TERMINAL_PADDING_DP, MAX_TERMINAL_PADDING_DP))
            .apply()
    }

    fun getExtraKeysPreset(context: Context): ExtraKeysPreset =
        ExtraKeysPreset.fromKey(prefs(context).getString(KEY_EXTRA_KEYS_PRESET, ExtraKeysPreset.FULL_2ROW.key))

    fun saveExtraKeysPreset(context: Context, preset: ExtraKeysPreset) {
        prefs(context).edit().putString(KEY_EXTRA_KEYS_PRESET, preset.key).apply()
    }

    fun getVolumeKeyAction(context: Context): VolumeKeyAction =
        VolumeKeyAction.fromKey(prefs(context).getString(KEY_VOLUME_KEY_ACTION, VolumeKeyAction.SYSTEM.key))

    fun saveVolumeKeyAction(context: Context, action: VolumeKeyAction) {
        prefs(context).edit().putString(KEY_VOLUME_KEY_ACTION, action.key).apply()
    }

    fun getCustomFontFile(context: Context): File = File(context.filesDir, CUSTOM_FONT_FILENAME)

    fun getCustomFontName(context: Context): String? {
        val file = getCustomFontFile(context)
        if (!file.exists() || file.length() <= 0L) return null
        return prefs(context).getString(KEY_CUSTOM_FONT_NAME, "Custom Font")?.ifBlank { "Custom Font" }
    }

    fun loadTerminalTypeface(context: Context): Typeface {
        val file = getCustomFontFile(context)
        if (file.exists() && file.length() > 0L) {
            runCatching {
                return Typeface.createFromFile(file)
            }
        }
        return Typeface.MONOSPACE
    }

    fun saveCustomFontFromUri(context: Context, uri: Uri): Pair<Boolean, String> {
        val dest = getCustomFontFile(context)
        val tmp = File(context.cacheDir, "tmp_font_test.ttf")
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { out -> input.copyTo(out) }
            } ?: return false to "Unable to open selected font file"

            // Validate font can be loaded by Android Typeface
            Typeface.createFromFile(tmp)
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()

            val displayName = resolveUriDisplayName(context, uri) ?: "Custom Font"
            prefs(context).edit().putString(KEY_CUSTOM_FONT_NAME, displayName).apply()
            true to displayName
        } catch (_: Throwable) {
            tmp.delete()
            false to "Invalid font file (.ttf / .otf required)"
        }
    }

    fun clearCustomFont(context: Context) {
        runCatching { getCustomFontFile(context).delete() }
        prefs(context).edit().remove(KEY_CUSTOM_FONT_NAME).apply()
    }

    fun getTerminalWallpaperFile(context: Context): File = File(context.filesDir, WALLPAPER_FILENAME)

    fun hasTerminalWallpaper(context: Context): Boolean {
        val f = getTerminalWallpaperFile(context)
        return f.exists() && f.length() > 0L
    }

    fun saveTerminalWallpaperFromUri(context: Context, uri: Uri): Pair<Boolean, String> {
        val dest = getTerminalWallpaperFile(context)
        val tmp = File(context.cacheDir, "tmp_wallpaper_test.img")
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { out -> input.copyTo(out) }
            } ?: return false to "Unable to open selected image"

            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tmp.absolutePath, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                tmp.delete()
                return false to "Selected file is not a valid image"
            }

            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
            true to "Terminal wallpaper updated"
        } catch (_: Throwable) {
            tmp.delete()
            false to "Failed to load wallpaper image"
        }
    }

    fun clearTerminalWallpaper(context: Context) {
        runCatching { getTerminalWallpaperFile(context).delete() }
    }

    fun getTerminalWallpaperDim(context: Context): Float =
        prefs(context).getFloat(KEY_WALLPAPER_DIM, DEFAULT_WALLPAPER_DIM)
            .coerceIn(MIN_WALLPAPER_DIM, MAX_WALLPAPER_DIM)

    fun saveTerminalWallpaperDim(context: Context, value: Float) {
        prefs(context).edit()
            .putFloat(KEY_WALLPAPER_DIM, value.coerceIn(MIN_WALLPAPER_DIM, MAX_WALLPAPER_DIM))
            .apply()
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

    fun getVncBubbleOpacity(context: Context): Float =
        prefs(context).getFloat(KEY_VNC_BUBBLE_OPACITY, DEFAULT_VNC_BUBBLE_OPACITY)
            .coerceIn(MIN_VNC_BUBBLE_OPACITY, MAX_VNC_BUBBLE_OPACITY)

    fun saveVncBubbleOpacity(context: Context, opacity: Float) {
        prefs(context).edit()
            .putFloat(KEY_VNC_BUBBLE_OPACITY, opacity.coerceIn(MIN_VNC_BUBBLE_OPACITY, MAX_VNC_BUBBLE_OPACITY))
            .apply()
    }

    fun getVncStartMuted(context: Context): Boolean =
        prefs(context).getBoolean(KEY_VNC_START_MUTED, false)

    fun saveVncStartMuted(context: Context, muted: Boolean) {
        prefs(context).edit().putBoolean(KEY_VNC_START_MUTED, muted).apply()
    }

    fun getVncDefaultResolution(context: Context): String =
        prefs(context).getString(KEY_VNC_DEFAULT_RESOLUTION, DEFAULT_VNC_RESOLUTION)
            .orEmpty().ifBlank { DEFAULT_VNC_RESOLUTION }

    fun saveVncDefaultResolution(context: Context, resolution: String) {
        val clean = resolution.trim().ifBlank { DEFAULT_VNC_RESOLUTION }
        prefs(context).edit().putString(KEY_VNC_DEFAULT_RESOLUTION, clean).apply()
        cachedVncDefaultResolution = clean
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

    // --- Reset to Defaults ---

    fun resetAllSettings(context: Context) {
        val savedSnippets = prefs(context).getString(KEY_COMMAND_SNIPPETS, null)
        prefs(context).edit().clear().apply()
        if (savedSnippets != null) {
            prefs(context).edit().putString(KEY_COMMAND_SNIPPETS, savedSnippets).apply()
        }
        clearCustomFont(context)
        clearTerminalWallpaper(context)
        cachedDefaultDns = DEFAULT_DNS
        cachedVncDefaultResolution = DEFAULT_VNC_RESOLUTION
        refreshUiFlow(context)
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
            put("schema", 2)
            // Appearance & UI
            put("themeMode", getThemeMode(context).key)
            put("dynamicColor", getDynamicColor(context))
            put("accentColor", getAccentColor(context).key)
            put("cornerStyle", getCornerStyle(context).key)
            put("cardStyle", getCardStyle(context).key)
            put("uiFontScale", getUiFontScale(context).toDouble())
            put("defaultStartTab", getDefaultStartTab(context))
            put("compactHomeCards", getCompactHomeCards(context))
            put("showHomeStats", getShowHomeStats(context))
            put("showHomeHostMonitor", getShowHomeHostMonitor(context))
            put("showHomeHeaderMeta", getShowHomeHeaderMeta(context))
            put("navBarLabelStyle", getNavBarLabelStyle(context).key)
            // Terminal
            put("fontSizeSp", getFontSizeSp(context).toDouble())
            put("cursorStyle", getCursorStyle(context).key)
            put("cursorBlink", getCursorBlink(context))
            put("lineSpacing", getLineSpacing(context).toDouble())
            put("terminalPaddingDp", getTerminalPaddingDp(context))
            put("wallpaperDim", getTerminalWallpaperDim(context).toDouble())
            put("extraKeysPreset", getExtraKeysPreset(context).key)
            put("volumeKeyAction", getVolumeKeyAction(context).key)
            put("colorScheme", getColorScheme(context).key)
            put("keepScreenOn", getKeepScreenOn(context))
            put("hapticEnabled", getHapticEnabled(context))
            put("scrollbackLines", getScrollbackLines(context))
            put("showExtraKeys", getShowExtraKeys(context))
            put("autoShowKeyboard", getAutoShowKeyboard(context))
            put("confirmCloseTab", getConfirmCloseTab(context))
            // VNC
            put("vncInputMode", getVncDefaultInputMode(context).name)
            put("vncSensitivity", getVncTrackpadSensitivity(context).toDouble())
            put("vncAutoLandscape", getVncAutoLandscape(context))
            put("vncBubbleOpacity", getVncBubbleOpacity(context).toDouble())
            put("vncStartMuted", getVncStartMuted(context))
            put("vncDefaultResolution", getVncDefaultResolution(context))
            // System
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
            if (obj.has("accentColor")) saveAccentColor(context, AppAccentColor.fromKey(obj.optString("accentColor")))
            if (obj.has("cornerStyle")) saveCornerStyle(context, UiCornerStyle.fromKey(obj.optString("cornerStyle")))
            if (obj.has("cardStyle")) saveCardStyle(context, UiCardStyle.fromKey(obj.optString("cardStyle")))
            if (obj.has("uiFontScale")) saveUiFontScale(context, obj.optDouble("uiFontScale", DEFAULT_UI_FONT_SCALE.toDouble()).toFloat())
            if (obj.has("defaultStartTab")) saveDefaultStartTab(context, obj.optInt("defaultStartTab", 0))
            if (obj.has("compactHomeCards")) saveCompactHomeCards(context, obj.optBoolean("compactHomeCards", false))
            if (obj.has("showHomeStats")) saveShowHomeStats(context, obj.optBoolean("showHomeStats", true))
            if (obj.has("showHomeHostMonitor")) saveShowHomeHostMonitor(context, obj.optBoolean("showHomeHostMonitor", true))
            if (obj.has("showHomeHeaderMeta")) saveShowHomeHeaderMeta(context, obj.optBoolean("showHomeHeaderMeta", true))
            if (obj.has("navBarLabelStyle")) saveNavBarLabelStyle(context, NavBarLabelStyle.fromKey(obj.optString("navBarLabelStyle")))

            if (obj.has("fontSizeSp")) saveFontSizeSp(context, obj.optDouble("fontSizeSp", DEFAULT_FONT_SIZE_SP.toDouble()).toFloat())
            if (obj.has("cursorStyle")) saveCursorStyle(context, CursorStyle.fromKey(obj.optString("cursorStyle")))
            if (obj.has("cursorBlink")) saveCursorBlink(context, obj.optBoolean("cursorBlink", true))
            if (obj.has("lineSpacing")) saveLineSpacing(context, obj.optDouble("lineSpacing", DEFAULT_LINE_SPACING.toDouble()).toFloat())
            if (obj.has("terminalPaddingDp")) saveTerminalPaddingDp(context, obj.optInt("terminalPaddingDp", DEFAULT_TERMINAL_PADDING_DP))
            if (obj.has("wallpaperDim")) saveTerminalWallpaperDim(context, obj.optDouble("wallpaperDim", DEFAULT_WALLPAPER_DIM.toDouble()).toFloat())
            if (obj.has("extraKeysPreset")) saveExtraKeysPreset(context, ExtraKeysPreset.fromKey(obj.optString("extraKeysPreset")))
            if (obj.has("volumeKeyAction")) saveVolumeKeyAction(context, VolumeKeyAction.fromKey(obj.optString("volumeKeyAction")))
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
            if (obj.has("vncBubbleOpacity")) saveVncBubbleOpacity(context, obj.optDouble("vncBubbleOpacity", DEFAULT_VNC_BUBBLE_OPACITY.toDouble()).toFloat())
            if (obj.has("vncStartMuted")) saveVncStartMuted(context, obj.optBoolean("vncStartMuted", false))
            if (obj.has("vncDefaultResolution")) saveVncDefaultResolution(context, obj.optString("vncDefaultResolution", DEFAULT_VNC_RESOLUTION))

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

    private fun resolveUriDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }
}
