package com.chlinux.app.ui.screens

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chlinux.app.R
import com.chlinux.app.distro.ChrootManager
import com.chlinux.app.distro.DistroOverviewItem
import com.chlinux.app.distro.HostSystemStats
import com.chlinux.app.distro.InstallBannerMode
import com.chlinux.app.distro.InstallProgress
import com.chlinux.app.distro.InstalledDistro
import com.chlinux.app.distro.RootfsInstallManager
import com.chlinux.app.distro.VncConfig
import com.chlinux.app.root.RootStatus
import com.chlinux.app.terminal.ChrootSessionManager
import com.chlinux.app.terminal.NavBarLabelStyle
import com.chlinux.app.terminal.PtySession
import com.chlinux.app.ui.theme.ChLinuxCard
import com.chlinux.app.ui.theme.LocalUiAppearanceConfig
import com.chlinux.app.update.AppUpdateChecker
import com.chlinux.app.update.ReleaseUpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.NetworkInterface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    rootStatus: RootStatus,
    distros: List<DistroOverviewItem>,
    isLoading: Boolean,
    selectedTab: Int,
    availableUpdate: ReleaseUpdateInfo? = null,
    onDismissUpdate: () -> Unit = {},
    onSelectTab: (Int) -> Unit,
    onRefresh: () -> Unit,
    onAddDistro: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectDistro: (InstalledDistro) -> Unit,
    onQuickOpenTerminal: (InstalledDistro) -> Unit,
    onQuickToggleMount: (DistroOverviewItem) -> Unit,
    onUnmountAllDistros: () -> Unit,
    onOpenHostShell: () -> Unit,
    onResumeSession: (PtySession) -> Unit,
    onCloseAllSessions: () -> Unit,
    onOpenVncViewer: (InstalledDistro) -> Unit,
    onOpenCustomVnc: (host: String, port: Int, password: String) -> Unit,
    onStartAndOpenVnc: (InstalledDistro) -> Unit,
    onStopVnc: (InstalledDistro) -> Unit,
    onSetupVncDesktop: (InstalledDistro, desktopEnv: String, password: String) -> Unit,
    onInstallVncAudio: (InstalledDistro) -> Unit,
    onSaveVncConfig: (InstalledDistro, VncConfig) -> Unit,
    onEnableTermuxX11: (InstalledDistro) -> Unit,
    onOpenInstallProgress: () -> Unit = {},
    onCancelInstall: () -> Unit = {},
    onDismissInstallStatus: () -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme
    val uiConfig = LocalUiAppearanceConfig.current
    val context = LocalContext.current

    val activeSessions by ChrootSessionManager.sessions.collectAsState()
    val wakeLockHolders by ChrootSessionManager.wakeLockHolders.collectAsState()
    val installBannerMode by RootfsInstallManager.bannerMode.collectAsState()

    var showAboutDialog by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var hostStats by remember { mutableStateOf<HostSystemStats?>(null) }

    // Load & refresh host system monitor stats whenever Home loads or refreshes
    LaunchedEffect(isLoading, distros.size) {
        if (!isLoading) {
            hostStats = readHostSystemStats(context)
        }
    }

    val effectiveSearchVisible = showSearchBar || distros.size > 3
    val filteredDistros = remember(distros, searchQuery, effectiveSearchVisible) {
        val q = searchQuery.trim().lowercase()
        if (!effectiveSearchVisible || q.isEmpty()) {
            distros
        } else {
            distros.filter {
                it.distro.name.lowercase().contains(q) ||
                    it.distro.distroType.lowercase().contains(q) ||
                    it.distro.rootfsPath.lowercase().contains(q) ||
                    it.distro.badgeText.lowercase().contains(q)
            }
        }
    }

    val anyMounted = distros.any { it.mountedCount > 0 }
    val activeVncCount = distros.count { it.vncRunning }
    val sessionCountByDistro = remember(activeSessions) {
        activeSessions.groupingBy { it.distro.id }.eachCount()
    }

    Scaffold(
        containerColor = cs.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "ChLinux",
                                fontWeight = FontWeight.SemiBold
                            )
                            if (uiConfig.showHomeHeaderMeta) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = cs.primaryContainer
                                ) {
                                    Text(
                                        text = "ROOT",
                                        color = cs.onPrimaryContainer,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        if (uiConfig.showHomeHeaderMeta) {
                            Text(
                                text = "${rootStatus.arch} • Kernel ${rootStatus.kernelVersion.substringBefore('-')}",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenHostShell) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = "Android Root Shell"
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings"
                        )
                    }
                    IconButton(onClick = { showAboutDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "About ChLinux"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 0 && distros.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = onAddDistro,
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("Add Distro") }
                )
            }
        },
        bottomBar = {
            val showLabels = uiConfig.navBarLabelStyle != NavBarLabelStyle.NONE
            val alwaysShow = uiConfig.navBarLabelStyle == NavBarLabelStyle.ALWAYS
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { onSelectTab(0) },
                    alwaysShowLabel = alwaysShow,
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Dns,
                            contentDescription = "Distros"
                        )
                    },
                    label = if (showLabels) ({ Text("Distros") }) else null
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { onSelectTab(1) },
                    alwaysShowLabel = alwaysShow,
                    icon = {
                        BadgedBox(
                            badge = {
                                if (activeVncCount > 0) {
                                    Badge { Text("$activeVncCount") }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DesktopWindows,
                                contentDescription = "VNC"
                            )
                        }
                    },
                    label = if (showLabels) ({ Text("VNC") }) else null
                )
            }
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (selectedTab == 1) {
                VncTabContent(
                    distros = distros,
                    localIp = hostStats?.localIp ?: "Offline",
                    onOpenVncViewer = onOpenVncViewer,
                    onOpenCustomVnc = onOpenCustomVnc,
                    onStartAndOpenVnc = onStartAndOpenVnc,
                    onStopVnc = onStopVnc,
                    onSetupVncDesktop = onSetupVncDesktop,
                    onInstallVncAudio = onInstallVncAudio,
                    onSaveVncConfig = onSaveVncConfig,
                    onEnableTermuxX11 = onEnableTermuxX11
                )
            } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Top 3 Summary Stats
                if (uiConfig.showHomeStats) {
                    item(key = "summary_stats") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SummaryStatCard(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Rounded.Dns,
                                label = "Distros",
                                value = "${distros.size}"
                            )
                            SummaryStatCard(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Rounded.Storage,
                                label = "Mounted",
                                value = "${distros.count { it.isFullyMounted }}/${distros.size}"
                            )
                            SummaryStatCard(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Rounded.VerifiedUser,
                                label = "SELinux",
                                value = rootStatus.selinuxMode.take(10).ifBlank { "OK" }
                            )
                        }
                    }
                }

                // Compact Host Resource Monitor Card (RAM, /data Storage, Local IP)
                if (uiConfig.showHomeHostMonitor && hostStats != null) {
                    item(key = "host_monitor") {
                        HostResourceMonitorCard(
                            stats = hostStats!!,
                            onCopyIp = { ip ->
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("ChLinux IP", ip))
                                Toast.makeText(context, "Copied IP: $ip", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }

                // Active PTY Sessions Banner
                if (activeSessions.isNotEmpty()) {
                    item(key = "active_sessions_banner") {
                        ActiveSessionsBanner(
                            sessions = activeSessions,
                            wakeLockCount = wakeLockHolders.size,
                            onResume = { onResumeSession(activeSessions.last()) },
                            onCloseAll = onCloseAllSessions
                        )
                    }
                }

                // Active / Failed RootFS Download Banner (isolated observer so only this card recomposes)
                if (installBannerMode != InstallBannerMode.NONE) {
                    item(key = "active_install_banner") {
                        ActiveInstallBannerHost(
                            onOpenProgress = onOpenInstallProgress,
                            onCancel = onCancelInstall,
                            onDismiss = onDismissInstallStatus
                        )
                    }
                }

                // Section Header + Unmount All + Search Toggle
                item(key = "section_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Installed Linux Distros",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (distros.size in 2..3) {
                                IconButton(
                                    onClick = {
                                        showSearchBar = !showSearchBar
                                        if (!showSearchBar) searchQuery = ""
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (showSearchBar) Icons.Rounded.Close else Icons.Rounded.Search,
                                        contentDescription = "Filter distros",
                                        modifier = Modifier.size(18.dp),
                                        tint = cs.onSurfaceVariant
                                    )
                                }
                            }
                            if (anyMounted) {
                                TextButton(
                                    onClick = onUnmountAllDistros,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PowerSettingsNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Unmount All",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }

                // Quick Search / Filter Bar
                if (effectiveSearchVisible) {
                    item(key = "search_bar") {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search installed distros...") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear search",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Empty State vs Distro List
                if (distros.isEmpty() && !isLoading) {
                    item(key = "empty_state") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp, horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Rounded.Memory,
                                    contentDescription = null,
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "No distros installed",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Tap Add Distro to install a Linux chroot environment.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(onClick = onAddDistro) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add Distro")
                                }
                            }
                        }
                    }
                } else if (filteredDistros.isEmpty() && searchQuery.isNotBlank()) {
                    item(key = "no_search_matches") {
                        Text(
                            text = "No distros match \"$searchQuery\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp)
                        )
                    }
                } else {
                    items(filteredDistros, key = { it.distro.id }) { item ->
                        InstalledDistroCard(
                            item = item,
                            activeSessionCount = sessionCountByDistro[item.distro.id] ?: 0,
                            compact = uiConfig.compactHomeCards,
                            onClick = { onSelectDistro(item.distro) },
                            onQuickMountToggle = { onQuickToggleMount(item) },
                            onQuickOpenTerminal = { onQuickOpenTerminal(item.distro) }
                        )
                    }
                }
            }
            }
        }
    }

    // Automatic Update Available Dialog on Home (with In-App Download & Root Install)
    if (availableUpdate != null) {
        val installedVer = remember(context) { AppUpdateChecker.getInstalledVersionName(context) }
        val updateScope = rememberCoroutineScope()
        var isUpdating by remember(availableUpdate) { mutableStateOf(false) }
        var updateStage by remember(availableUpdate) { mutableStateOf("") }
        var updateProgress by remember(availableUpdate) { mutableStateOf<Float?>(null) }
        var updateError by remember(availableUpdate) { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isUpdating) onDismissUpdate() },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = cs.primary
                )
            },
            title = {
                Text(
                    text = "Update Available",
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = cs.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "v$installedVer  →  ${availableUpdate.latestTag}",
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = cs.onPrimaryContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    if (isUpdating) {
                        Text(
                            text = updateStage.ifBlank { "Preparing update..." },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                        if (updateProgress != null) {
                            LinearProgressIndicator(
                                progress = { updateProgress!! },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    } else if (updateError != null) {
                        Text(
                            text = updateError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.error
                        )
                    } else if (availableUpdate.releaseNotes.isNotBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = availableUpdate.releaseNotes.take(900),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    } else {
                        Text(
                            text = "A new version of ChLinux (${availableUpdate.latestTag}) is ready to install.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isUpdating,
                    onClick = {
                        if (availableUpdate.apkDownloadUrl != null) {
                            isUpdating = true
                            updateError = null
                            updateScope.launch {
                                val (ok, msg) = AppUpdateChecker.downloadAndInstallUpdate(
                                    context = context,
                                    info = availableUpdate
                                ) { stage, frac ->
                                    updateStage = stage
                                    updateProgress = frac
                                }
                                isUpdating = false
                                if (ok) {
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    onDismissUpdate()
                                } else {
                                    updateError = msg
                                }
                            }
                        } else {
                            val url = availableUpdate.releaseUrl
                            onDismissUpdate()
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            } catch (_: Throwable) {
                            }
                        }
                    }
                ) {
                    Text(if (availableUpdate.apkDownloadUrl != null) "Install Update" else "Open GitHub")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!isUpdating) {
                        TextButton(
                            onClick = {
                                val url = availableUpdate.releaseUrl
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                } catch (_: Throwable) {
                                }
                            }
                        ) {
                            Text("GitHub")
                        }
                        TextButton(onClick = onDismissUpdate) {
                            Text("Later")
                        }
                    }
                }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.primaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_foreground),
                            contentDescription = "ChLinux",
                            colorFilter = ColorFilter.tint(cs.onPrimaryContainer),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column {
                        Text(
                            text = "ChLinux",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        val appVersion = remember(context) {
                            runCatching {
                                context.packageManager.getPackageInfo(context.packageName, 0).versionName
                            }.getOrNull().orEmpty().ifBlank { "1.1.0" }
                        }
                        Text(
                            text = "Version $appVersion",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "ChLinux is an open-source, root-powered Linux chroot manager and native PTY terminal emulator for Android. It lets you install and manage ARM64 Linux distributions, control required partition mounts (/dev, /dev/pts, /dev/shm, /proc, /sys, /system, /sdcard), create backups and custom bind mounts, pin distro shortcuts, and run multi-tab chroot or host root terminal sessions with command snippets and per-session WakeLock support.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Developer",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                        Text(
                            text = "Created by Dx4Grey",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.primary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Source",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = cs.secondaryContainer,
                            modifier = Modifier.clickable {
                                try {
                                    val intent = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://github.com/DX4GREY/chlinux")
                                    )
                                    context.startActivity(intent)
                                } catch (_: Throwable) {
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "github.com/DX4GREY/chlinux",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = cs.onSecondaryContainer
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Open GitHub",
                                    tint = cs.onSecondaryContainer,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun HostResourceMonitorCard(
    stats: HostSystemStats,
    onCopyIp: (String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    ChLinuxCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // RAM Usage
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "RAM",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${stats.ramUsedFormatted} / ${stats.ramTotalFormatted}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    LinearProgressIndicator(
                        progress = { stats.ramFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                    )
                }

                // /data Storage Usage
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "/data Free",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stats.storageFreeFormatted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    LinearProgressIndicator(
                        progress = { stats.storageFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                    )
                }
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Wifi,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Local IP",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }

                val hasIp = stats.localIp != "Offline"
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (hasIp) cs.secondaryContainer else cs.surfaceVariant,
                    modifier = if (hasIp) {
                        Modifier.clickable { onCopyIp(stats.localIp) }
                    } else Modifier
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = stats.localIp,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (hasIp) cs.onSecondaryContainer else cs.onSurfaceVariant
                        )
                        if (hasIp) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy IP",
                                tint = cs.onSecondaryContainer,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveSessionsBanner(
    sessions: List<PtySession>,
    wakeLockCount: Int,
    onResume: () -> Unit,
    onCloseAll: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cs.secondaryContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Terminal,
                contentDescription = null,
                tint = cs.onSecondaryContainer,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${sessions.size} Active Session${if (sessions.size > 1) "s" else ""}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSecondaryContainer
                )
                val names = sessions.map { it.distro.name }.distinct().joinToString(", ")
                val suffix = if (wakeLockCount > 0) " • $wakeLockCount WakeLock" else ""
                Text(
                    text = "$names$suffix",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSecondaryContainer.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(
                onClick = onResume,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text("Resume", style = MaterialTheme.typography.labelMedium)
            }
            IconButton(
                onClick = onCloseAll,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close all sessions",
                    tint = cs.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ActiveInstallBannerHost(
    onOpenProgress: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val progress by RootfsInstallManager.progress.collectAsState()
    val current = progress ?: return
    if (current.isRunning || current.isError) {
        ActiveInstallBanner(
            progress = current,
            onOpenProgress = onOpenProgress,
            onCancel = onCancel,
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun ActiveInstallBanner(
    progress: InstallProgress,
    onOpenProgress: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isErr = progress.isError
    val containerColor = if (isErr) cs.errorContainer else cs.primaryContainer
    val contentColor = if (isErr) cs.onErrorContainer else cs.onPrimaryContainer
    val targetSuffix = if (progress.targetName.isNotBlank()) " • ${progress.targetName}" else ""
    val title = if (isErr) {
        "Install Failed$targetSuffix"
    } else {
        "${progress.stage}$targetSuffix"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenProgress),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isErr) Icons.Rounded.ErrorOutline else Icons.Rounded.CloudDownload,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = progress.detail.ifBlank {
                            if (isErr) "Tap Log to inspect the error" else "Downloading in background..."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onOpenProgress,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        text = if (isErr) "Log" else "View",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                IconButton(
                    onClick = if (isErr) onDismiss else onCancel,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = if (isErr) "Dismiss install status" else "Cancel installation",
                        tint = contentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (!isErr) {
                if (progress.progress != null) {
                    LinearProgressIndicator(
                        progress = { progress.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryStatCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    value: String
) {
    val cs = MaterialTheme.colorScheme
    ChLinuxCard(
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun InstalledDistroCard(
    item: DistroOverviewItem,
    activeSessionCount: Int,
    compact: Boolean = false,
    onClick: () -> Unit,
    onQuickMountToggle: () -> Unit,
    onQuickOpenTerminal: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val distro = item.distro

    ChLinuxCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(
                start = if (compact) 12.dp else 14.dp,
                end = if (compact) 8.dp else 10.dp,
                top = if (compact) 9.dp else 14.dp,
                bottom = if (compact) 9.dp else 14.dp
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = cs.primaryContainer,
                modifier = Modifier.size(if (compact) 38.dp else 46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = distro.badgeText,
                        color = cs.onPrimaryContainer,
                        style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.width(if (compact) 10.dp else 12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = distro.name,
                        style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (activeSessionCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = cs.tertiaryContainer
                        ) {
                            Text(
                                text = if (activeSessionCount > 1) "${activeSessionCount} PTY" else "PTY",
                                color = cs.onTertiaryContainer,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (distro.autoMountOnBoot) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = cs.secondaryContainer
                        ) {
                            Text(
                                text = "BOOT",
                                color = cs.onSecondaryContainer,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                if (!compact) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = distro.rootfsPath,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(if (compact) 3.dp else 5.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        text = "Mounts ${item.mountedCount}/${item.totalMounts}",
                        color = if (item.isFullyMounted) cs.primary else cs.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text("•", color = cs.onSurfaceVariant)
                    if (item.sizeFormatted == "...") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(11.dp),
                                strokeWidth = 1.6.dp
                            )
                            Text(
                                text = "Calculating...",
                                color = cs.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    } else {
                        Text(
                            text = item.sizeFormatted,
                            color = cs.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Quick Actions: Mount/Unmount + Direct Terminal
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilledTonalIconButton(
                    onClick = onQuickMountToggle,
                    modifier = Modifier.size(36.dp),
                    colors = if (item.isFullyMounted) {
                        IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = cs.secondaryContainer,
                            contentColor = cs.onSecondaryContainer
                        )
                    } else {
                        IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = cs.surfaceVariant,
                            contentColor = cs.onSurfaceVariant
                        )
                    }
                ) {
                    Icon(
                        imageVector = if (item.isFullyMounted) {
                            Icons.Rounded.PowerSettingsNew
                        } else {
                            Icons.Rounded.PlayArrow
                        },
                        contentDescription = if (item.isFullyMounted) "Unmount partitions" else "Mount partitions",
                        modifier = Modifier.size(18.dp)
                    )
                }

                FilledTonalIconButton(
                    onClick = onQuickOpenTerminal,
                    modifier = Modifier.size(36.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = cs.primaryContainer,
                        contentColor = cs.onPrimaryContainer
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = "Open Terminal",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private suspend fun readHostSystemStats(context: Context): HostSystemStats =
    withContext(Dispatchers.IO) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val ramTotal = memInfo.totalMem.coerceAtLeast(1L)
        val ramUsed = (ramTotal - memInfo.availMem).coerceAtLeast(0L)
        val ramFrac = (ramUsed.toFloat() / ramTotal.toFloat()).coerceIn(0f, 1f)

        val statFs = runCatching { StatFs("/data") }.getOrNull()
        val storageTotal = statFs?.totalBytes?.coerceAtLeast(1L) ?: 1L
        val storageFree = statFs?.availableBytes?.coerceAtLeast(0L) ?: 0L
        val storageUsed = (storageTotal - storageFree).coerceAtLeast(0L)
        val storageFrac = (storageUsed.toFloat() / storageTotal.toFloat()).coerceIn(0f, 1f)

        val localIp = detectLocalIpv4Address()

        HostSystemStats(
            ramUsedFormatted = ChrootManager.formatBytes(ramUsed),
            ramTotalFormatted = ChrootManager.formatBytes(ramTotal),
            ramFraction = ramFrac,
            storageFreeFormatted = ChrootManager.formatBytes(storageFree),
            storageTotalFormatted = ChrootManager.formatBytes(storageTotal),
            storageFraction = storageFrac,
            localIp = localIp
        )
    }

private fun detectLocalIpv4Address(): String {
    return runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        val preferred = interfaces.sortedBy { iface ->
            when {
                iface.name.startsWith("wlan") -> 0
                iface.name.startsWith("eth") -> 1
                iface.name.startsWith("rndis") || iface.name.startsWith("ap") -> 2
                else -> 3
            }
        }
        for (iface in preferred) {
            if (!iface.isUp || iface.isLoopback) continue
            for (addr in iface.inetAddresses.toList()) {
                if (!addr.isLoopbackAddress && addr is Inet4Address) {
                    val host = addr.hostAddress
                    if (!host.isNullOrBlank()) return@runCatching host
                }
            }
        }
        "Offline"
    }.getOrDefault("Offline")
}
