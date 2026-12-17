package com.chlinux.app.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chlinux.app.distro.ChrootManager
import com.chlinux.app.root.RootManager
import com.chlinux.app.root.RootStatus
import com.chlinux.app.terminal.AppAccentColor
import com.chlinux.app.terminal.AppThemeMode
import com.chlinux.app.terminal.CursorStyle
import com.chlinux.app.terminal.ExtraKeysPreset
import com.chlinux.app.terminal.NavBarLabelStyle
import com.chlinux.app.terminal.TerminalColorScheme
import com.chlinux.app.terminal.TerminalPrefs
import com.chlinux.app.terminal.UiCardStyle
import com.chlinux.app.terminal.UiCornerStyle
import com.chlinux.app.terminal.VolumeKeyAction
import com.chlinux.app.ui.theme.ChLinuxCard
import com.chlinux.app.update.AppUpdateChecker
import com.chlinux.app.update.UpdateCheckResult
import com.chlinux.app.vnc.VncInputMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    rootStatus: RootStatus?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    // Appearance & UI
    var selectedTheme by remember { mutableStateOf(TerminalPrefs.getThemeMode(context)) }
    var dynamicColor by remember { mutableStateOf(TerminalPrefs.getDynamicColor(context)) }
    var selectedAccent by remember { mutableStateOf(TerminalPrefs.getAccentColor(context)) }
    var selectedCornerStyle by remember { mutableStateOf(TerminalPrefs.getCornerStyle(context)) }
    var selectedCardStyle by remember { mutableStateOf(TerminalPrefs.getCardStyle(context)) }
    var uiFontScale by remember { mutableFloatStateOf(TerminalPrefs.getUiFontScale(context)) }

    // Home & Navigation UI
    var defaultStartTab by remember { mutableIntStateOf(TerminalPrefs.getDefaultStartTab(context)) }
    var navBarLabelStyle by remember { mutableStateOf(TerminalPrefs.getNavBarLabelStyle(context)) }
    var compactHomeCards by remember { mutableStateOf(TerminalPrefs.getCompactHomeCards(context)) }
    var showHomeStats by remember { mutableStateOf(TerminalPrefs.getShowHomeStats(context)) }
    var showHomeHostMonitor by remember { mutableStateOf(TerminalPrefs.getShowHomeHostMonitor(context)) }
    var showHomeHeaderMeta by remember { mutableStateOf(TerminalPrefs.getShowHomeHeaderMeta(context)) }

    // Terminal
    var fontSizeSp by remember { mutableFloatStateOf(TerminalPrefs.getFontSizeSp(context)) }
    var customFontName by remember { mutableStateOf(TerminalPrefs.getCustomFontName(context)) }
    var fontReloadNonce by remember { mutableIntStateOf(0) }
    var selectedCursor by remember { mutableStateOf(TerminalPrefs.getCursorStyle(context)) }
    var cursorBlink by remember { mutableStateOf(TerminalPrefs.getCursorBlink(context)) }
    var lineSpacing by remember { mutableFloatStateOf(TerminalPrefs.getLineSpacing(context)) }
    var terminalPaddingDp by remember { mutableIntStateOf(TerminalPrefs.getTerminalPaddingDp(context)) }
    var selectedColorScheme by remember { mutableStateOf(TerminalPrefs.getColorScheme(context)) }
    var hasWallpaper by remember { mutableStateOf(TerminalPrefs.hasTerminalWallpaper(context)) }
    var wallpaperDim by remember { mutableFloatStateOf(TerminalPrefs.getTerminalWallpaperDim(context)) }
    var wallpaperReloadNonce by remember { mutableIntStateOf(0) }
    var extraKeysPreset by remember { mutableStateOf(TerminalPrefs.getExtraKeysPreset(context)) }
    var volumeKeyAction by remember { mutableStateOf(TerminalPrefs.getVolumeKeyAction(context)) }
    var scrollbackLines by remember { mutableIntStateOf(TerminalPrefs.getScrollbackLines(context)) }
    var keepScreenOn by remember { mutableStateOf(TerminalPrefs.getKeepScreenOn(context)) }
    var hapticEnabled by remember { mutableStateOf(TerminalPrefs.getHapticEnabled(context)) }
    var showExtraKeys by remember { mutableStateOf(TerminalPrefs.getShowExtraKeys(context)) }
    var autoShowKeyboard by remember { mutableStateOf(TerminalPrefs.getAutoShowKeyboard(context)) }
    var confirmCloseTab by remember { mutableStateOf(TerminalPrefs.getConfirmCloseTab(context)) }

    // VNC Desktop
    var vncInputMode by remember { mutableStateOf(TerminalPrefs.getVncDefaultInputMode(context)) }
    var vncSensitivity by remember { mutableFloatStateOf(TerminalPrefs.getVncTrackpadSensitivity(context)) }
    var vncAutoLandscape by remember { mutableStateOf(TerminalPrefs.getVncAutoLandscape(context)) }
    var vncBubbleOpacity by remember { mutableFloatStateOf(TerminalPrefs.getVncBubbleOpacity(context)) }
    var vncStartMuted by remember { mutableStateOf(TerminalPrefs.getVncStartMuted(context)) }
    var vncDefaultResolution by remember { mutableStateOf(TerminalPrefs.getVncDefaultResolution(context)) }

    // Chroot & System
    var defaultDnsInput by remember { mutableStateOf(TerminalPrefs.getDefaultDns(context)) }
    var autoAcquireWakeLock by remember { mutableStateOf(TerminalPrefs.getAutoAcquireWakeLock(context)) }
    var cacheSizeBytes by remember { mutableLongStateOf(0L) }
    var showResetConfirm by remember { mutableStateOf(false) }

    // Updates
    var autoCheckUpdates by remember { mutableStateOf(TerminalPrefs.getAutoCheckUpdates(context)) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var isInstallingUpdate by remember { mutableStateOf(false) }
    var installUpdateStage by remember { mutableStateOf("") }
    var installUpdateProgress by remember { mutableStateOf<Float?>(null) }

    val installedVersion = remember(context) {
        AppUpdateChecker.getInstalledVersionName(context)
    }

    val previewFontFamily = remember(fontReloadNonce) {
        runCatching { FontFamily(TerminalPrefs.loadTerminalTypeface(context)) }
            .getOrDefault(FontFamily.Monospace)
    }

    val previewWallpaperBitmap: ImageBitmap? = remember(wallpaperReloadNonce, hasWallpaper) {
        if (!hasWallpaper) {
            null
        } else {
            val f = TerminalPrefs.getTerminalWallpaperFile(context)
            runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.absolutePath, opts)
                var sample = 1
                while (opts.outWidth / sample > 720 || opts.outHeight / sample > 720) {
                    sample *= 2
                }
                BitmapFactory.decodeFile(
                    f.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = sample }
                )?.asImageBitmap()
            }.getOrNull()
        }
    }

    fun reloadFromPrefs() {
        selectedTheme = TerminalPrefs.getThemeMode(context)
        dynamicColor = TerminalPrefs.getDynamicColor(context)
        selectedAccent = TerminalPrefs.getAccentColor(context)
        selectedCornerStyle = TerminalPrefs.getCornerStyle(context)
        selectedCardStyle = TerminalPrefs.getCardStyle(context)
        uiFontScale = TerminalPrefs.getUiFontScale(context)
        defaultStartTab = TerminalPrefs.getDefaultStartTab(context)
        navBarLabelStyle = TerminalPrefs.getNavBarLabelStyle(context)
        compactHomeCards = TerminalPrefs.getCompactHomeCards(context)
        showHomeStats = TerminalPrefs.getShowHomeStats(context)
        showHomeHostMonitor = TerminalPrefs.getShowHomeHostMonitor(context)
        showHomeHeaderMeta = TerminalPrefs.getShowHomeHeaderMeta(context)
        fontSizeSp = TerminalPrefs.getFontSizeSp(context)
        customFontName = TerminalPrefs.getCustomFontName(context)
        fontReloadNonce++
        selectedCursor = TerminalPrefs.getCursorStyle(context)
        cursorBlink = TerminalPrefs.getCursorBlink(context)
        lineSpacing = TerminalPrefs.getLineSpacing(context)
        terminalPaddingDp = TerminalPrefs.getTerminalPaddingDp(context)
        selectedColorScheme = TerminalPrefs.getColorScheme(context)
        hasWallpaper = TerminalPrefs.hasTerminalWallpaper(context)
        wallpaperDim = TerminalPrefs.getTerminalWallpaperDim(context)
        wallpaperReloadNonce++
        extraKeysPreset = TerminalPrefs.getExtraKeysPreset(context)
        volumeKeyAction = TerminalPrefs.getVolumeKeyAction(context)
        scrollbackLines = TerminalPrefs.getScrollbackLines(context)
        keepScreenOn = TerminalPrefs.getKeepScreenOn(context)
        hapticEnabled = TerminalPrefs.getHapticEnabled(context)
        showExtraKeys = TerminalPrefs.getShowExtraKeys(context)
        autoShowKeyboard = TerminalPrefs.getAutoShowKeyboard(context)
        confirmCloseTab = TerminalPrefs.getConfirmCloseTab(context)
        vncInputMode = TerminalPrefs.getVncDefaultInputMode(context)
        vncSensitivity = TerminalPrefs.getVncTrackpadSensitivity(context)
        vncAutoLandscape = TerminalPrefs.getVncAutoLandscape(context)
        vncBubbleOpacity = TerminalPrefs.getVncBubbleOpacity(context)
        vncStartMuted = TerminalPrefs.getVncStartMuted(context)
        vncDefaultResolution = TerminalPrefs.getVncDefaultResolution(context)
        defaultDnsInput = TerminalPrefs.getDefaultDns(context)
        autoAcquireWakeLock = TerminalPrefs.getAutoAcquireWakeLock(context)
        autoCheckUpdates = TerminalPrefs.getAutoCheckUpdates(context)
    }

    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull()?.let { raw ->
                        TerminalPrefs.importAllFromJson(context, raw)
                    } ?: false
                }
                if (ok) {
                    reloadFromPrefs()
                    Toast.makeText(context, "Settings & snippets imported", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Invalid ChLinux settings JSON file", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val fontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val (ok, msg) = withContext(Dispatchers.IO) {
                    TerminalPrefs.saveCustomFontFromUri(context, uri)
                }
                if (ok) {
                    customFontName = msg
                    fontReloadNonce++
                    Toast.makeText(context, "Loaded font: $msg", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val (ok, msg) = withContext(Dispatchers.IO) {
                    TerminalPrefs.saveTerminalWallpaperFromUri(context, uri)
                }
                if (ok) {
                    hasWallpaper = true
                    wallpaperReloadNonce++
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        cacheSizeBytes = withContext(Dispatchers.IO) { computeDirSize(context.cacheDir) }
    }

    Scaffold(
        containerColor = cs.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Appearance & Theme Card
            ChLinuxCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionTitle(icon = Icons.Rounded.Palette, title = "Appearance & Theme")

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "App Theme",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = selectedTheme == mode,
                                    onClick = {
                                        selectedTheme = mode
                                        TerminalPrefs.saveThemeMode(context, mode)
                                    },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                        SettingSwitchRow(
                            title = "Dynamic Color (Monet)",
                            subtitle = "Use Android wallpaper Material You palette",
                            checked = dynamicColor,
                            onCheckedChange = {
                                dynamicColor = it
                                TerminalPrefs.saveDynamicColor(context, it)
                            }
                        )
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Accent Color Palette",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Text(
                                    text = "Tap to override Monet",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppAccentColor.entries.forEach { accent ->
                                val isActive = selectedAccent == accent &&
                                    (!dynamicColor || Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
                                FilterChip(
                                    selected = isActive,
                                    onClick = {
                                        if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            dynamicColor = false
                                            TerminalPrefs.saveDynamicColor(context, false)
                                        }
                                        selectedAccent = accent
                                        TerminalPrefs.saveAccentColor(context, accent)
                                    },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(Color(accent.previewHex))
                                                .border(
                                                    width = 1.dp,
                                                    color = cs.outline.copy(alpha = 0.5f),
                                                    shape = CircleShape
                                                )
                                        )
                                    },
                                    label = { Text(accent.label) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Card Style",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UiCardStyle.entries.forEach { style ->
                                FilterChip(
                                    selected = selectedCardStyle == style,
                                    onClick = {
                                        selectedCardStyle = style
                                        TerminalPrefs.saveCardStyle(context, style)
                                    },
                                    label = { Text(style.label) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Corner Roundness",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UiCornerStyle.entries.forEach { style ->
                                FilterChip(
                                    selected = selectedCornerStyle == style,
                                    onClick = {
                                        selectedCornerStyle = style
                                        TerminalPrefs.saveCornerStyle(context, style)
                                    },
                                    label = { Text(style.label) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "UI Text Scale",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${(uiFontScale * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = FontFamily.Monospace,
                                color = cs.primary
                            )
                        }
                        Slider(
                            value = uiFontScale,
                            onValueChange = { raw ->
                                uiFontScale = (raw * 20f).roundToInt() / 20f
                            },
                            onValueChangeFinished = {
                                TerminalPrefs.saveUiFontScale(context, uiFontScale)
                            },
                            valueRange = TerminalPrefs.MIN_UI_FONT_SCALE..TerminalPrefs.MAX_UI_FONT_SCALE
                        )
                    }
                }
            }

            // 2. Home & Navigation UI Card
            ChLinuxCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionTitle(icon = Icons.Rounded.DashboardCustomize, title = "Home & Navigation UI")

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Default Start Tab (On App Launch)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0 to "Distros", 1 to "VNC").forEach { (idx, label) ->
                                FilterChip(
                                    selected = defaultStartTab == idx,
                                    onClick = {
                                        defaultStartTab = idx
                                        TerminalPrefs.saveDefaultStartTab(context, idx)
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Navigation Bar Labels",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NavBarLabelStyle.entries.forEach { style ->
                                FilterChip(
                                    selected = navBarLabelStyle == style,
                                    onClick = {
                                        navBarLabelStyle = style
                                        TerminalPrefs.saveNavBarLabelStyle(context, style)
                                    },
                                    label = { Text(style.label) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    SettingSwitchRow(
                        title = "Compact Distro Cards",
                        subtitle = "Slimmer layout hiding rootfs path to fit more distros on Home",
                        checked = compactHomeCards,
                        onCheckedChange = {
                            compactHomeCards = it
                            TerminalPrefs.saveCompactHomeCards(context, it)
                        }
                    )

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    SettingSwitchRow(
                        title = "Show Summary Stats Row",
                        subtitle = "Display Distros, Mounted, and SELinux stat cards on Home",
                        checked = showHomeStats,
                        onCheckedChange = {
                            showHomeStats = it
                            TerminalPrefs.saveShowHomeStats(context, it)
                        }
                    )

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    SettingSwitchRow(
                        title = "Show Host Resource Monitor",
                        subtitle = "Display live RAM, /data storage, and Local IP monitor on Home",
                        checked = showHomeHostMonitor,
                        onCheckedChange = {
                            showHomeHostMonitor = it
                            TerminalPrefs.saveShowHomeHostMonitor(context, it)
                        }
                    )

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    SettingSwitchRow(
                        title = "Show Header Root Badge & Kernel",
                        subtitle = "Disable for a minimal top app bar on Home",
                        checked = showHomeHeaderMeta,
                        onCheckedChange = {
                            showHomeHeaderMeta = it
                            TerminalPrefs.saveShowHomeHeaderMeta(context, it)
                        }
                    )
                }
            }

            // 3. Terminal Customization Card
            ChLinuxCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionTitle(icon = Icons.Rounded.Terminal, title = "Terminal")

                    // Live Terminal Preview
                    LiveTerminalPreviewCard(
                        scheme = selectedColorScheme,
                        fontSizeSp = fontSizeSp,
                        fontFamily = previewFontFamily,
                        lineSpacing = lineSpacing,
                        paddingDp = terminalPaddingDp,
                        cursorStyle = selectedCursor,
                        cursorBlink = cursorBlink,
                        wallpaperBitmap = previewWallpaperBitmap,
                        wallpaperDim = wallpaperDim
                    )

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Default Font Size",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.1f", fontSizeSp)} sp",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = FontFamily.Monospace,
                                color = cs.primary
                            )
                        }
                        Slider(
                            value = fontSizeSp,
                            onValueChange = { raw ->
                                val snapped = (raw * 2f).roundToInt() / 2f
                                fontSizeSp = snapped
                                TerminalPrefs.saveFontSizeSp(context, snapped)
                            },
                            valueRange = TerminalPrefs.MIN_FONT_SIZE_SP..TerminalPrefs.MAX_FONT_SIZE_SP
                        )
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    // Custom Terminal Font (.ttf / .otf)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Terminal Font",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = customFontName ?: "Default Monospace",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "*/*"))
                                }
                            ) {
                                Icon(Icons.Rounded.FontDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import")
                            }
                            if (customFontName != null) {
                                IconButton(
                                    onClick = {
                                        TerminalPrefs.clearCustomFont(context)
                                        customFontName = null
                                        fontReloadNonce++
                                        Toast.makeText(context, "Restored default monospace font", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Reset font")
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Color Scheme",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TerminalColorScheme.entries.forEach { scheme ->
                                FilterChip(
                                    selected = selectedColorScheme == scheme,
                                    onClick = {
                                        selectedColorScheme = scheme
                                        TerminalPrefs.saveColorScheme(context, scheme)
                                    },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(Color(scheme.bg))
                                                .border(1.dp, Color(scheme.cursor), CircleShape)
                                        )
                                    },
                                    label = { Text(scheme.label) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Cursor Style",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CursorStyle.entries.forEach { style ->
                                FilterChip(
                                    selected = selectedCursor == style,
                                    onClick = {
                                        selectedCursor = style
                                        TerminalPrefs.saveCursorStyle(context, style)
                                    },
                                    label = { Text(style.label) }
                                )
                            }
                        }
                    }

                    SettingSwitchRow(
                        title = "Cursor Blinking",
                        subtitle = "Animate blinking cursor when terminal is idle",
                        checked = cursorBlink,
                        onCheckedChange = {
                            cursorBlink = it
                            TerminalPrefs.saveCursorBlink(context, it)
                        }
                    )

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Line Spacing",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.2f", lineSpacing)}x",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = FontFamily.Monospace,
                                color = cs.primary
                            )
                        }
                        Slider(
                            value = lineSpacing,
                            onValueChange = { raw ->
                                val snapped = (raw * 20f).roundToInt() / 20f
                                lineSpacing = snapped
                                TerminalPrefs.saveLineSpacing(context, snapped)
                            },
                            valueRange = TerminalPrefs.MIN_LINE_SPACING..TerminalPrefs.MAX_LINE_SPACING
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Screen Edge Padding",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${terminalPaddingDp} dp",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = FontFamily.Monospace,
                                color = cs.primary
                            )
                        }
                        Slider(
                            value = terminalPaddingDp.toFloat(),
                            onValueChange = { raw ->
                                val snapped = ((raw / 2f).roundToInt() * 2)
                                    .coerceIn(TerminalPrefs.MIN_TERMINAL_PADDING_DP, TerminalPrefs.MAX_TERMINAL_PADDING_DP)
                                terminalPaddingDp = snapped
                                TerminalPrefs.saveTerminalPaddingDp(context, snapped)
                            },
                            valueRange = TerminalPrefs.MIN_TERMINAL_PADDING_DP.toFloat()..TerminalPrefs.MAX_TERMINAL_PADDING_DP.toFloat()
                        )
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    // Terminal Background Wallpaper & Dimming
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Terminal Wallpaper",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (hasWallpaper) "Custom image active" else "Solid color scheme background",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { wallpaperPicker.launch(arrayOf("image/*")) }
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (hasWallpaper) "Change" else "Choose")
                            }
                            if (hasWallpaper) {
                                IconButton(
                                    onClick = {
                                        TerminalPrefs.clearTerminalWallpaper(context)
                                        hasWallpaper = false
                                        wallpaperReloadNonce++
                                        Toast.makeText(context, "Terminal wallpaper removed", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove wallpaper")
                                }
                            }
                        }
                    }

                    if (hasWallpaper) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Wallpaper Dimming",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "${(wallpaperDim * 100f).roundToInt()}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = FontFamily.Monospace,
                                    color = cs.primary
                                )
                            }
                            Slider(
                                value = wallpaperDim,
                                onValueChange = { raw ->
                                    val snapped = (raw * 20f).roundToInt() / 20f
                                    wallpaperDim = snapped
                                    TerminalPrefs.saveTerminalWallpaperDim(context, snapped)
                                },
                                valueRange = TerminalPrefs.MIN_WALLPAPER_DIM..TerminalPrefs.MAX_WALLPAPER_DIM
                            )
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Extra Keys Layout",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExtraKeysPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = extraKeysPreset == preset,
                                    onClick = {
                                        extraKeysPreset = preset
                                        TerminalPrefs.saveExtraKeysPreset(context, preset)
                                    },
                                    label = { Text(preset.label) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Volume Keys Action",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VolumeKeyAction.entries.forEach { action ->
                                FilterChip(
                                    selected = volumeKeyAction == action,
                                    onClick = {
                                        volumeKeyAction = action
                                        TerminalPrefs.saveVolumeKeyAction(context, action)
                                    },
                                    label = { Text(action.label) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Scrollback Buffer (New Sessions)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(1000, 2500, 5000, 10000).forEach { count ->
                                FilterChip(
                                    selected = scrollbackLines == count,
                                    onClick = {
                                        scrollbackLines = count
                                        TerminalPrefs.saveScrollbackLines(context, count)
                                    },
                                    label = { Text("$count lines") }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    SettingSwitchRow(
                        title = "Keep Screen On",
                        subtitle = "Prevent screen sleep while inside terminal or VNC viewer",
                        checked = keepScreenOn,
                        onCheckedChange = {
                            keepScreenOn = it
                            TerminalPrefs.saveKeepScreenOn(context, it)
                        }
                    )

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    SettingSwitchRow(
                        title = "Extra Keys & Bell Haptics",
                        subtitle = "Vibrate subtly on extra keys and terminal bell",
                        checked = hapticEnabled,
                        onCheckedChange = {
                            hapticEnabled = it
                            TerminalPrefs.saveHapticEnabled(context, it)
                        }
                    )

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    SettingSwitchRow(
                        title = "Show Extra Keys Bar",
                        subtitle = "Display shortcut keys bar above keyboard",
                        checked = showExtraKeys,
                        onCheckedChange = {
                            showExtraKeys = it
                            TerminalPrefs.saveShowExtraKeys(context, it)
                        }
                    )

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    SettingSwitchRow(
                        title = "Auto-Show Soft Keyboard",
                        subtitle = "Disable if using a Bluetooth or hardware keyboard",
                        checked = autoShowKeyboard,
                        onCheckedChange = {
                            autoShowKeyboard = it
                            TerminalPrefs.saveAutoShowKeyboard(context, it)
                        }
                    )

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    SettingSwitchRow(
                        title = "Confirm Before Closing Active Tab",
                        subtitle = "Ask confirmation before closing a running terminal tab",
                        checked = confirmCloseTab,
                        onCheckedChange = {
                            confirmCloseTab = it
                            TerminalPrefs.saveConfirmCloseTab(context, it)
                        }
                    )
                }
            }

            // 4. VNC Desktop Card
            ChLinuxCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionTitle(icon = Icons.Rounded.DesktopWindows, title = "VNC Desktop")

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Default Input Mode",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VncInputMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = vncInputMode == mode,
                                    onClick = {
                                        vncInputMode = mode
                                        TerminalPrefs.saveVncDefaultInputMode(context, mode)
                                    },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Trackpad Pointer Sensitivity",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.2f", vncSensitivity)}x",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = FontFamily.Monospace,
                                color = cs.primary
                            )
                        }
                        Slider(
                            value = vncSensitivity,
                            onValueChange = { raw ->
                                val snapped = (raw * 20f).roundToInt() / 20f
                                vncSensitivity = snapped
                                TerminalPrefs.saveVncTrackpadSensitivity(context, snapped)
                            },
                            valueRange = TerminalPrefs.MIN_VNC_SENSITIVITY..TerminalPrefs.MAX_VNC_SENSITIVITY
                        )
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Floating Menu Bubble Opacity",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${(vncBubbleOpacity * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = FontFamily.Monospace,
                                color = cs.primary
                            )
                        }
                        Slider(
                            value = vncBubbleOpacity,
                            onValueChange = { raw ->
                                val snapped = (raw * 20f).roundToInt() / 20f
                                vncBubbleOpacity = snapped
                                TerminalPrefs.saveVncBubbleOpacity(context, snapped)
                            },
                            valueRange = TerminalPrefs.MIN_VNC_BUBBLE_OPACITY..TerminalPrefs.MAX_VNC_BUBBLE_OPACITY
                        )
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Default Resolution (New Distros)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "auto" to "Auto (Screen)",
                                "1280x720" to "1280x720",
                                "1600x900" to "1600x900",
                                "1920x1080" to "1920x1080"
                            ).forEach { (value, label) ->
                                FilterChip(
                                    selected = vncDefaultResolution.equals(value, ignoreCase = true),
                                    onClick = {
                                        vncDefaultResolution = value
                                        TerminalPrefs.saveVncDefaultResolution(context, value)
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val count = withContext(Dispatchers.IO) {
                                        val all = ChrootManager.loadInstalledDistros()
                                        all.forEach { d ->
                                            ChrootManager.updateVncConfig(
                                                d,
                                                d.vncConfig.copy(resolution = vncDefaultResolution),
                                                applyFilesNow = false
                                            )
                                        }
                                        all.size
                                    }
                                    Toast.makeText(
                                        context,
                                        if (count > 0) "Applied $vncDefaultResolution to $count distro(s)" else "No installed distros",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Apply Resolution to Installed Distros")
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    SettingSwitchRow(
                        title = "Auto-Landscape in VNC",
                        subtitle = "Automatically lock to landscape orientation when opening VNC",
                        checked = vncAutoLandscape,
                        onCheckedChange = {
                            vncAutoLandscape = it
                            TerminalPrefs.saveVncAutoLandscape(context, it)
                        }
                    )

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    SettingSwitchRow(
                        title = "Start VNC Audio Muted",
                        subtitle = "Keep desktop audio muted until unmuted from the floating menu",
                        checked = vncStartMuted,
                        onCheckedChange = {
                            vncStartMuted = it
                            TerminalPrefs.saveVncStartMuted(context, it)
                        }
                    )
                }
            }

            // 5. Chroot & System Card
            ChLinuxCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionTitle(icon = Icons.Rounded.Dns, title = "Chroot & System")

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Default DNS for New Distros",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "Cloudflare" to "1.1.1.1, 1.0.0.1",
                                "Google" to "8.8.8.8, 8.8.4.4",
                                "AdGuard" to "94.140.14.14, 94.140.15.15"
                            ).forEach { (label, value) ->
                                FilterChip(
                                    selected = defaultDnsInput.trim() == value,
                                    onClick = {
                                        defaultDnsInput = value
                                        TerminalPrefs.saveDefaultDns(context, value)
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = defaultDnsInput,
                            onValueChange = {
                                defaultDnsInput = it
                                TerminalPrefs.saveDefaultDns(context, it)
                            },
                            label = { Text("Nameservers (comma-separated)") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val servers = defaultDnsInput
                                        .split(',', ' ', '\n', '\t')
                                        .map { it.trim() }
                                        .filter { it.isNotBlank() }
                                        .distinct()
                                    val count = withContext(Dispatchers.IO) {
                                        val all = ChrootManager.loadInstalledDistros()
                                        var updatedCount = 0
                                        all.forEach { d ->
                                            if (ChrootManager.updateDns(d, servers)) updatedCount++
                                        }
                                        updatedCount
                                    }
                                    Toast.makeText(
                                        context,
                                        if (count > 0) "Applied DNS to $count distro(s)" else "No installed distros",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Apply DNS to Installed Distros")
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    SettingSwitchRow(
                        title = "Auto-Acquire WakeLock",
                        subtitle = "Keep CPU awake automatically on every new terminal session",
                        checked = autoAcquireWakeLock,
                        onCheckedChange = {
                            autoAcquireWakeLock = it
                            TerminalPrefs.saveAutoAcquireWakeLock(context, it)
                        }
                    )

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { clearDirChildren(context.cacheDir) }
                                cacheSizeBytes = withContext(Dispatchers.IO) { computeDirSize(context.cacheDir) }
                                Toast.makeText(context, "Temporary cache cleared", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clear Temporary Cache (${ChrootManager.formatBytes(cacheSizeBytes)})")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    val savedPath = withContext(Dispatchers.IO) {
                                        val json = TerminalPrefs.exportAllToJson(context)
                                        val tmp = File(context.cacheDir, "chlinux-settings.json")
                                        tmp.writeText(json)
                                        val dest = "/storage/emulated/0/Download/chlinux-settings.json"
                                        val res = RootManager.exec(
                                            "mkdir -p /storage/emulated/0/Download && cp '${tmp.absolutePath}' '$dest' && chmod 644 '$dest'"
                                        )
                                        tmp.delete()
                                        if (res.isSuccess) "/sdcard/Download/chlinux-settings.json" else null
                                    }
                                    Toast.makeText(
                                        context,
                                        if (savedPath != null) "Exported to $savedPath" else "Export failed",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = {
                                importPicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    OutlinedButton(
                        onClick = { showResetConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.error),
                        border = BorderStroke(1.dp, cs.error.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Reset Settings to Defaults")
                    }
                }
            }

            // 6. App Updates Card
            ChLinuxCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionTitle(icon = Icons.Rounded.SystemUpdate, title = "App Updates")

                    SettingSwitchRow(
                        title = "Auto-Check Updates on Launch",
                        subtitle = "Show an update dialog on Home when a newer release is available",
                        checked = autoCheckUpdates,
                        onCheckedChange = {
                            autoCheckUpdates = it
                            TerminalPrefs.saveAutoCheckUpdates(context, it)
                        }
                    )

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    Text(
                        text = "Installed version: v$installedVersion",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace
                    )

                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                isCheckingUpdate = true
                                updateResult = AppUpdateChecker.checkForUpdate(installedVersion)
                                isCheckingUpdate = false
                            }
                        },
                        enabled = !isCheckingUpdate,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Checking GitHub...")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Check for Updates")
                        }
                    }

                    when (val st = updateResult) {
                        is UpdateCheckResult.UpToDate -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = cs.secondaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "You are on the latest version (${st.currentTag}).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSecondaryContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        is UpdateCheckResult.UpdateAvailable -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = cs.primaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "New release available: ${st.info.latestTag}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.onPrimaryContainer
                                    )
                                    if (isInstallingUpdate) {
                                        Text(
                                            text = installUpdateStage.ifBlank { "Updating..." },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = cs.onPrimaryContainer
                                        )
                                        if (installUpdateProgress != null) {
                                            LinearProgressIndicator(
                                                progress = { installUpdateProgress!! },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        } else {
                                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    if (st.info.apkDownloadUrl != null) {
                                                        isInstallingUpdate = true
                                                        scope.launch {
                                                            val (ok, msg) = AppUpdateChecker.downloadAndInstallUpdate(
                                                                context = context,
                                                                info = st.info
                                                            ) { stage, frac ->
                                                                installUpdateStage = stage
                                                                installUpdateProgress = frac
                                                            }
                                                            isInstallingUpdate = false
                                                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                        }
                                                    } else {
                                                        openExternalUrl(context, st.info.releaseUrl)
                                                    }
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(if (st.info.apkDownloadUrl != null) "Install ${st.info.latestTag}" else "Open GitHub")
                                            }
                                            OutlinedButton(
                                                onClick = { openExternalUrl(context, st.info.releaseUrl) }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                    contentDescription = "Open GitHub Release",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        is UpdateCheckResult.Error -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = cs.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = st.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        null -> Unit
                    }
                }
            }

            // 7. Root & Environment Diagnostics Card
            ChLinuxCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionTitle(icon = Icons.Rounded.Memory, title = "Root & Environment")

                    DiagnosticRow("Root Binary", RootManager.cachedSuPath)
                    DiagnosticRow("Chroot Binary", RootManager.cachedChrootBinary)
                    DiagnosticRow("BusyBox", RootManager.cachedBusyBox ?: "Not found")
                    DiagnosticRow("SELinux", rootStatus?.selinuxMode?.ifBlank { "Unknown" } ?: "Unknown")
                    DiagnosticRow("Architecture", rootStatus?.arch ?: Build.SUPPORTED_ABIS.firstOrNull().orEmpty())
                    DiagnosticRow("Kernel", rootStatus?.kernelVersion?.ifBlank { "Unknown" } ?: "Unknown")
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    tint = cs.error
                )
            },
            title = { Text("Reset Settings?") },
            text = {
                Text(
                    text = "This restores all UI, terminal, VNC, and system settings to defaults and removes any custom terminal font or wallpaper. Installed Linux distros and saved command snippets are not affected.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
                    onClick = {
                        showResetConfirm = false
                        TerminalPrefs.resetAllSettings(context)
                        reloadFromPrefs()
                        Toast.makeText(context, "Settings restored to defaults", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun LiveTerminalPreviewCard(
    scheme: TerminalColorScheme,
    fontSizeSp: Float,
    fontFamily: FontFamily,
    lineSpacing: Float,
    paddingDp: Int,
    cursorStyle: CursorStyle,
    cursorBlink: Boolean,
    wallpaperBitmap: ImageBitmap?,
    wallpaperDim: Float
) {
    val cs = MaterialTheme.colorScheme
    var blinkVisible by remember(cursorBlink) { mutableStateOf(true) }

    LaunchedEffect(cursorBlink) {
        if (!cursorBlink) {
            blinkVisible = true
            return@LaunchedEffect
        }
        while (true) {
            delay(530L)
            blinkVisible = !blinkVisible
        }
    }

    val clampedFontSp = fontSizeSp.coerceIn(8f, 18f)
    val lineHeightSp = (clampedFontSp * lineSpacing * 1.25f).sp
    val bgColor = Color(scheme.bg)
    val fgColor = Color(scheme.fg)
    val cursorColor = Color(scheme.cursor)
    val promptColor = Color(scheme.ansi16.getOrElse(2) { scheme.cursor })
    val pathColor = Color(scheme.ansi16.getOrElse(4) { scheme.cursor })

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .border(1.dp, cs.outlineVariant, MaterialTheme.shapes.small)
            .background(bgColor)
    ) {
        if (wallpaperBitmap != null) {
            Image(
                bitmap = wallpaperBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(bgColor.copy(alpha = wallpaperDim))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = paddingDp.coerceIn(4, 24).dp, vertical = (paddingDp / 2).coerceIn(6, 16).dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "root@chlinux",
                    color = promptColor,
                    fontSize = clampedFontSp.sp,
                    lineHeight = lineHeightSp,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = ":",
                    color = fgColor,
                    fontSize = clampedFontSp.sp,
                    lineHeight = lineHeightSp,
                    fontFamily = fontFamily
                )
                Text(
                    text = "~",
                    color = pathColor,
                    fontSize = clampedFontSp.sp,
                    lineHeight = lineHeightSp,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "# uname -sm",
                    color = fgColor,
                    fontSize = clampedFontSp.sp,
                    lineHeight = lineHeightSp,
                    fontFamily = fontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "Linux aarch64",
                color = fgColor.copy(alpha = 0.9f),
                fontSize = clampedFontSp.sp,
                lineHeight = lineHeightSp,
                fontFamily = fontFamily
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "root@chlinux",
                    color = promptColor,
                    fontSize = clampedFontSp.sp,
                    lineHeight = lineHeightSp,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = ":~# ",
                    color = fgColor,
                    fontSize = clampedFontSp.sp,
                    lineHeight = lineHeightSp,
                    fontFamily = fontFamily
                )
                Box(
                    modifier = Modifier.size(width = (clampedFontSp * 0.6f).dp, height = (clampedFontSp * 1.15f).dp),
                    contentAlignment = Alignment.BottomStart
                ) {
                    if (blinkVisible) {
                        when (cursorStyle) {
                            CursorStyle.BLOCK -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(cursorColor.copy(alpha = 0.8f))
                                )
                            }
                            CursorStyle.UNDERLINE -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.5.dp)
                                        .background(cursorColor)
                                )
                            }
                            CursorStyle.BAR -> {
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .height((clampedFontSp * 1.15f).dp)
                                        .background(cursorColor)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(icon: ImageVector, title: String) {
    val cs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = cs.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun computeDirSize(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    var total = 0L
    val stack = ArrayDeque<File>()
    stack.add(dir)
    while (stack.isNotEmpty()) {
        val current = stack.removeLast()
        val children = current.listFiles() ?: continue
        for (f in children) {
            if (f.isDirectory) stack.add(f) else total += f.length()
        }
    }
    return total
}

private fun clearDirChildren(dir: File?) {
    if (dir == null || !dir.exists()) return
    dir.listFiles()?.forEach { it.deleteRecursively() }
}

private fun openExternalUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Throwable) {
    }
}
