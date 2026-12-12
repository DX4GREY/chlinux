package com.chlinux.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chlinux.app.distro.DistroOverviewItem
import com.chlinux.app.distro.InstalledDistro
import com.chlinux.app.distro.VncConfig

@Composable
fun VncTabContent(
    distros: List<DistroOverviewItem>,
    localIp: String,
    onOpenVncViewer: (InstalledDistro) -> Unit,
    onOpenCustomVnc: (host: String, port: Int, password: String) -> Unit,
    onStartAndOpenVnc: (InstalledDistro) -> Unit,
    onStopVnc: (InstalledDistro) -> Unit,
    onSetupVncDesktop: (InstalledDistro, desktopEnv: String, password: String) -> Unit,
    onInstallVncAudio: (InstalledDistro) -> Unit,
    onSaveVncConfig: (InstalledDistro, VncConfig) -> Unit,
    onEnableTermuxX11: (InstalledDistro) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current

    val activeVncItems = remember(distros) { distros.filter { it.vncRunning } }

    var setupTargetDistro by remember { mutableStateOf<InstalledDistro?>(null) }
    var vncSetupDesktop by remember { mutableStateOf("xfce4") }
    var vncSetupPassword by remember { mutableStateOf("") }

    var configTargetDistro by remember { mutableStateOf<InstalledDistro?>(null) }
    var vncDisplayInput by remember { mutableStateOf("1") }
    var vncResolutionInput by remember { mutableStateOf("1280x720") }
    var vncDesktopInput by remember { mutableStateOf("xfce4") }
    var vncPasswordInput by remember { mutableStateOf("") }
    var vncLocalhostOnly by remember { mutableStateOf(true) }
    var vncAudioEnabled by remember { mutableStateOf(true) }

    var showCustomConnectDialog by remember { mutableStateOf(false) }
    var customHost by remember { mutableStateOf("127.0.0.1") }
    var customPort by remember { mutableStateOf("5901") }
    var customPass by remember { mutableStateOf("") }

    fun openExternalVnc(distro: InstalledDistro) {
        val cfg = distro.vncConfig
        val host = if (cfg.localhostOnly || localIp == "Offline" || localIp.isBlank()) "127.0.0.1" else localIp
        val uri = Uri.parse("vnc://$host:${cfg.port}")
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: Throwable) {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("ChLinux VNC", "$host:${cfg.port}"))
            Toast.makeText(
                context,
                "No external VNC app installed. Copied $host:${cfg.port}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section 1: Active VNC Sessions Header + Custom Connect
        item(key = "active_vnc_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Active VNC Sessions (${activeVncItems.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(
                    onClick = { showCustomConnectDialog = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Custom VNC")
                }
            }
        }

        if (activeVncItems.isEmpty()) {
            item(key = "no_active_vnc") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DesktopWindows,
                            contentDescription = null,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "No active VNC servers running. Start any distro desktop below to launch a fullscreen session.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(activeVncItems, key = { "active_vnc_${it.distro.id}" }) { item ->
                val d = item.distro
                val cfg = d.vncConfig
                val resText = if (cfg.resolution.equals("auto", ignoreCase = true)) "Auto" else cfg.resolution
                val hostAddr = if (cfg.localhostOnly || localIp == "Offline") "127.0.0.1:${cfg.port}" else "$localIp:${cfg.port}"

                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.elevatedCardColors(containerColor = cs.secondaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = cs.primaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = d.badgeText,
                                        color = cs.onPrimaryContainer,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = d.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.onSecondaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = cs.primary
                                    ) {
                                        Text(
                                            text = "LIVE :${cfg.displayNumber}",
                                            color = cs.onPrimary,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${cfg.desktopEnv.uppercase()} • $resText • $hostAddr",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = cs.onSecondaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            IconButton(
                                onClick = { openExternalVnc(d) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Open in External VNC App",
                                    tint = cs.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onOpenVncViewer(d) },
                                modifier = Modifier.weight(1.4f)
                            ) {
                                Icon(Icons.Rounded.DesktopWindows, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open Desktop", fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { onStopVnc(d) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Stop")
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Distro VNC Desktops
        item(key = "distro_vnc_header") {
            Text(
                text = "Distro VNC Desktops",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (distros.isEmpty()) {
            item(key = "empty_vnc_distros") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp, horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No Linux distros installed yet. Switch to the Distros tab to install one first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            items(distros, key = { "vnc_distro_${it.distro.id}" }) { item ->
                val d = item.distro
                val cfg = d.vncConfig
                val resText = if (cfg.resolution.equals("auto", ignoreCase = true)) "Auto" else cfg.resolution
                val netText = if (cfg.localhostOnly) "Localhost" else "LAN"

                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = cs.primaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = d.badgeText,
                                        color = cs.onPrimaryContainer,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = d.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = when {
                                            item.vncRunning -> cs.primaryContainer
                                            item.vncInstalled -> cs.secondaryContainer
                                            else -> cs.surfaceVariant
                                        }
                                    ) {
                                        Text(
                                            text = when {
                                                item.vncRunning -> "RUNNING"
                                                item.vncInstalled -> "READY"
                                                else -> "NO VNC"
                                            },
                                            color = when {
                                                item.vncRunning -> cs.onPrimaryContainer
                                                item.vncInstalled -> cs.onSecondaryContainer
                                                else -> cs.onSurfaceVariant
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${cfg.desktopEnv.uppercase()} • $resText • :${cfg.displayNumber} (${cfg.port}) • $netText" +
                                        if (cfg.audioEnabled && item.pulseInstalled) " • Audio" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (item.vncRunning) {
                                Button(
                                    onClick = { onOpenVncViewer(d) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.DesktopWindows, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open Viewer")
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = { onStartAndOpenVnc(d) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Start & Open")
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    setupTargetDistro = d
                                    vncSetupDesktop = cfg.desktopEnv
                                    vncSetupPassword = cfg.password
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (item.vncInstalled) "Setup GUI" else "Install VNC")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    configTargetDistro = d
                                    vncDisplayInput = cfg.displayNumber.toString()
                                    vncResolutionInput = cfg.resolution
                                    vncDesktopInput = cfg.desktopEnv
                                    vncPasswordInput = cfg.password
                                    vncLocalhostOnly = cfg.localhostOnly
                                    vncAudioEnabled = cfg.audioEnabled
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Settings", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (item.vncInstalled && !item.pulseInstalled) {
                                FilledTonalButton(
                                    onClick = { onInstallVncAudio(d) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Audio", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { openExternalVnc(d) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("External", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            OutlinedButton(
                                onClick = { onEnableTermuxX11(d) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("X11", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }

    // Setup Desktop & VNC Wizard Dialog
    val setupDistro = setupTargetDistro
    if (setupDistro != null) {
        AlertDialog(
            onDismissRequest = { setupTargetDistro = null },
            title = { Text("Setup Desktop & VNC") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Installs TigerVNC + a lightweight Linux desktop inside ${setupDistro.name} and configures ~/.vnc/xstartup automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    Text(
                        text = "Desktop Environment",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("xfce4" to "XFCE4", "lxqt" to "LXQt", "openbox" to "Openbox").forEach { (key, label) ->
                            FilterChip(
                                selected = vncSetupDesktop == key,
                                onClick = { vncSetupDesktop = key },
                                label = { Text(label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = vncSetupPassword,
                        onValueChange = { vncSetupPassword = it.take(8) },
                        label = { Text("VNC Password (optional, max 8 chars)") },
                        placeholder = { Text("Leave empty for passwordless localhost") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Installation runs live in a ChLinux terminal tab.",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = setupDistro
                        val de = vncSetupDesktop
                        val pass = vncSetupPassword
                        setupTargetDistro = null
                        onSetupVncDesktop(target, de, pass)
                    }
                ) {
                    Text("Install in Terminal")
                }
            },
            dismissButton = {
                TextButton(onClick = { setupTargetDistro = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // VNC Settings Dialog
    val cfgDistro = configTargetDistro
    if (cfgDistro != null) {
        AlertDialog(
            onDismissRequest = { configTargetDistro = null },
            title = { Text("VNC Settings • ${cfgDistro.name}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Resolution",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "1280x720" to "720p",
                            "1600x900" to "900p",
                            "1920x1080" to "1080p",
                            "auto" to "Auto Screen"
                        ).forEach { (resVal, label) ->
                            FilterChip(
                                selected = vncResolutionInput.equals(resVal, ignoreCase = true),
                                onClick = { vncResolutionInput = resVal },
                                label = { Text(label) }
                            )
                        }
                    }

                    Text(
                        text = "Desktop Session (xstartup)",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("xfce4" to "XFCE4", "lxqt" to "LXQt", "openbox" to "Openbox").forEach { (key, label) ->
                            FilterChip(
                                selected = vncDesktopInput == key,
                                onClick = { vncDesktopInput = key },
                                label = { Text(label) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = vncDisplayInput,
                        onValueChange = { vncDisplayInput = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("Display Number (1 = port 5901)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = vncPasswordInput,
                        onValueChange = { vncPasswordInput = it.take(8) },
                        label = { Text("VNC Password (blank = none on localhost)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Localhost Only (127.0.0.1)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Disable to allow remote VNC access over Wi-Fi LAN",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = vncLocalhostOnly,
                            onCheckedChange = { vncLocalhostOnly = it }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Built-in Audio (PulseAudio)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Stream Linux desktop audio directly to Android speaker",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = vncAudioEnabled,
                            onCheckedChange = { vncAudioEnabled = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = cfgDistro
                        val disp = (vncDisplayInput.toIntOrNull() ?: 1).coerceIn(1, 99)
                        val newCfg = VncConfig(
                            displayNumber = disp,
                            resolution = vncResolutionInput.trim().ifBlank { "1280x720" },
                            depth = 24,
                            localhostOnly = vncLocalhostOnly,
                            desktopEnv = vncDesktopInput,
                            password = vncPasswordInput,
                            audioEnabled = vncAudioEnabled
                        )
                        configTargetDistro = null
                        onSaveVncConfig(target, newCfg)
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { configTargetDistro = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Custom VNC Connection Dialog
    if (showCustomConnectDialog) {
        AlertDialog(
            onDismissRequest = { showCustomConnectDialog = false },
            title = { Text("Connect Custom VNC") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customHost,
                        onValueChange = { customHost = it },
                        label = { Text("Host / IP Address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = customPort,
                        onValueChange = { customPort = it.filter { ch -> ch.isDigit() }.take(5) },
                        label = { Text("Port (e.g. 5901)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = customPass,
                        onValueChange = { customPass = it.take(8) },
                        label = { Text("Password (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val h = customHost.trim().ifBlank { "127.0.0.1" }
                        val p = (customPort.toIntOrNull() ?: 5901).coerceIn(1, 65535)
                        val pw = customPass
                        showCustomConnectDialog = false
                        onOpenCustomVnc(h, p, pw)
                    }
                ) {
                    Text("Connect")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomConnectDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
