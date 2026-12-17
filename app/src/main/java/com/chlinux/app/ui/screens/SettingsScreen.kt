package com.chlinux.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chlinux.app.distro.ChrootManager
import com.chlinux.app.root.RootManager
import com.chlinux.app.root.RootStatus
import com.chlinux.app.terminal.AppThemeMode
import com.chlinux.app.terminal.CursorStyle
import com.chlinux.app.terminal.TerminalColorScheme
import com.chlinux.app.terminal.TerminalPrefs
import com.chlinux.app.update.AppUpdateChecker
import com.chlinux.app.update.UpdateCheckResult
import com.chlinux.app.vnc.VncInputMode
import kotlinx.coroutines.Dispatchers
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

    // Appearance
    var selectedTheme by remember { mutableStateOf(TerminalPrefs.getThemeMode(context)) }
    var dynamicColor by remember { mutableStateOf(TerminalPrefs.getDynamicColor(context)) }

    // Terminal
    var fontSizeSp by remember { mutableFloatStateOf(TerminalPrefs.getFontSizeSp(context)) }
    var selectedCursor by remember { mutableStateOf(TerminalPrefs.getCursorStyle(context)) }
    var selectedColorScheme by remember { mutableStateOf(TerminalPrefs.getColorScheme(context)) }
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

    // Chroot & System
    var defaultDnsInput by remember { mutableStateOf(TerminalPrefs.getDefaultDns(context)) }
    var autoAcquireWakeLock by remember { mutableStateOf(TerminalPrefs.getAutoAcquireWakeLock(context)) }
    var cacheSizeBytes by remember { mutableLongStateOf(0L) }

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

    fun reloadFromPrefs() {
        selectedTheme = TerminalPrefs.getThemeMode(context)
        dynamicColor = TerminalPrefs.getDynamicColor(context)
        fontSizeSp = TerminalPrefs.getFontSizeSp(context)
        selectedCursor = TerminalPrefs.getCursorStyle(context)
        selectedColorScheme = TerminalPrefs.getColorScheme(context)
        scrollbackLines = TerminalPrefs.getScrollbackLines(context)
        keepScreenOn = TerminalPrefs.getKeepScreenOn(context)
        hapticEnabled = TerminalPrefs.getHapticEnabled(context)
        showExtraKeys = TerminalPrefs.getShowExtraKeys(context)
        autoShowKeyboard = TerminalPrefs.getAutoShowKeyboard(context)
        confirmCloseTab = TerminalPrefs.getConfirmCloseTab(context)
        vncInputMode = TerminalPrefs.getVncDefaultInputMode(context)
        vncSensitivity = TerminalPrefs.getVncTrackpadSensitivity(context)
        vncAutoLandscape = TerminalPrefs.getVncAutoLandscape(context)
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
            // 1. Appearance Card
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionTitle(icon = Icons.Rounded.Palette, title = "Appearance")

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
                }
            }

            // 2. Terminal Card
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionTitle(icon = Icons.Rounded.Terminal, title = "Terminal")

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
                        subtitle = "Display 7x2 shortcut keys bar above keyboard",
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

            // 3. VNC Desktop Card
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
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

                    SettingSwitchRow(
                        title = "Auto-Landscape in VNC",
                        subtitle = "Automatically lock to landscape orientation when opening VNC",
                        checked = vncAutoLandscape,
                        onCheckedChange = {
                            vncAutoLandscape = it
                            TerminalPrefs.saveVncAutoLandscape(context, it)
                        }
                    )
                }
            }

            // 4. Chroot & System Card
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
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
                }
            }

            // 5. App Updates Card
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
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

            // 6. Root & Environment Diagnostics Card
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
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
