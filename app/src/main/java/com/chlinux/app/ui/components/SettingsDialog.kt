package com.chlinux.app.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chlinux.app.terminal.AppThemeMode
import com.chlinux.app.terminal.CursorStyle
import com.chlinux.app.terminal.TerminalColorScheme
import com.chlinux.app.terminal.TerminalPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt

private sealed class UpdateCheckState {
    data object Idle : UpdateCheckState()
    data object Checking : UpdateCheckState()
    data class UpToDate(val currentTag: String) : UpdateCheckState()
    data class Available(val latestTag: String, val releaseUrl: String) : UpdateCheckState()
    data class Error(val message: String) : UpdateCheckState()
}

@Composable
fun SettingsDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    var selectedTheme by remember { mutableStateOf(TerminalPrefs.getThemeMode(context)) }
    var fontSizeSp by remember { mutableFloatStateOf(TerminalPrefs.getFontSizeSp(context)) }
    var selectedCursor by remember { mutableStateOf(TerminalPrefs.getCursorStyle(context)) }
    var selectedColorScheme by remember { mutableStateOf(TerminalPrefs.getColorScheme(context)) }
    var keepScreenOn by remember { mutableStateOf(TerminalPrefs.getKeepScreenOn(context)) }
    var hapticEnabled by remember { mutableStateOf(TerminalPrefs.getHapticEnabled(context)) }
    var updateState by remember { mutableStateOf<UpdateCheckState>(UpdateCheckState.Idle) }

    val installedVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "1.1.0" }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Appearance / Theme
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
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

                HorizontalDivider()

                // Terminal Configuration
                Text(
                    text = "Terminal",
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.primary,
                    fontWeight = FontWeight.SemiBold
                )

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Default Font Size",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${String.format(Locale.US, "%.1f", fontSizeSp)} sp",
                            style = MaterialTheme.typography.labelMedium,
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

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Color Scheme",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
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

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Cursor Style",
                        style = MaterialTheme.typography.bodySmall,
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Keep Screen On",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Prevent screen sleep while inside terminal",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = keepScreenOn,
                        onCheckedChange = { enabled ->
                            keepScreenOn = enabled
                            TerminalPrefs.saveKeepScreenOn(context, enabled)
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Extra Keys & Bell Haptics",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Vibrate subtly on extra keys and terminal bell",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = hapticEnabled,
                        onCheckedChange = { enabled ->
                            hapticEnabled = enabled
                            TerminalPrefs.saveHapticEnabled(context, enabled)
                        }
                    )
                }

                HorizontalDivider()

                // GitHub Updates
                Text(
                    text = "Updates",
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Installed version: v$installedVersion",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace
                )

                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            updateState = UpdateCheckState.Checking
                            updateState = checkLatestGithubRelease(installedVersion)
                        }
                    },
                    enabled = updateState !is UpdateCheckState.Checking,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (updateState is UpdateCheckState.Checking) {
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

                when (val st = updateState) {
                    is UpdateCheckState.UpToDate -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = cs.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "You are on the latest version (${st.currentTag}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSecondaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    is UpdateCheckState.Available -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = cs.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "New release available: ${st.latestTag}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.onPrimaryContainer
                                )
                                TextButton(
                                    onClick = { openUrl(context, st.releaseUrl) }
                                ) {
                                    Text("Download on GitHub")
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    is UpdateCheckState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = cs.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = st.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    else -> Unit
                }

                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Throwable) {
    }
}

private suspend fun checkLatestGithubRelease(installedVersion: String): UpdateCheckState =
    withContext(Dispatchers.IO) {
        try {
            val conn = (URL("https://api.github.com/repos/DX4GREY/chlinux/releases/latest")
                .openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ChLinux-Android/$installedVersion")
            }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                conn.disconnect()
                return@withContext UpdateCheckState.Error("GitHub API returned HTTP $code")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val json = JSONObject(body)
            val latestTag = json.optString("tag_name").trim()
            val htmlUrl = json.optString(
                "html_url",
                "https://github.com/DX4GREY/chlinux/releases"
            )
            if (latestTag.isBlank()) {
                return@withContext UpdateCheckState.Error("No release tag found.")
            }

            if (compareSemVer(latestTag, installedVersion) > 0) {
                UpdateCheckState.Available(latestTag, htmlUrl)
            } else {
                UpdateCheckState.UpToDate("v${installedVersion.trimStart('v', 'V')}")
            }
        } catch (t: Throwable) {
            UpdateCheckState.Error("Update check failed: ${t.message ?: "Network error"}")
        }
    }

private fun compareSemVer(a: String, b: String): Int {
    val pa = a.trimStart('v', 'V').substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val pb = b.trimStart('v', 'V').substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val maxLen = maxOf(pa.size, pb.size)
    for (i in 0 until maxLen) {
        val va = pa.getOrElse(i) { 0 }
        val vb = pb.getOrElse(i) { 0 }
        if (va != vb) return va.compareTo(vb)
    }
    return 0
}
