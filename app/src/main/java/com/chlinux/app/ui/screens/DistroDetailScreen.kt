package com.chlinux.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AddToHomeScreen
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.chlinux.app.MainActivity
import com.chlinux.app.R
import com.chlinux.app.distro.ChrootManager
import com.chlinux.app.distro.CustomMountStatusItem
import com.chlinux.app.distro.DistroDetails
import com.chlinux.app.distro.InstalledDistro
import com.chlinux.app.distro.MountPartition
import com.chlinux.app.distro.MountStatusItem
import com.chlinux.app.distro.VncConfig
import com.chlinux.app.terminal.ChrootSessionManager
import com.chlinux.app.ui.components.ProcessingOverlay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DistroDetailScreen(
    distro: InstalledDistro,
    onBack: () -> Unit,
    onOpenChroot: (InstalledDistro) -> Unit,
    onOpenVncViewer: (InstalledDistro) -> Unit,
    onRunCommandInTerminal: (InstalledDistro, String) -> Unit,
    onDistroUpdated: (InstalledDistro) -> Unit,
    onDistroDeleted: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val cs = MaterialTheme.colorScheme

    var currentDistro by remember(distro.id) { mutableStateOf(distro) }
    var details by remember(distro.id) { mutableStateOf<DistroDetails?>(null) }
    var isRefreshing by remember { mutableStateOf(true) }
    var isBusy by remember { mutableStateOf(false) }
    var busyMessage by remember { mutableStateOf("") }
    var statusBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showMountRequiredDialog by remember { mutableStateOf(false) }
    var missingMountLabels by remember { mutableStateOf<List<String>>(emptyList()) }

    var showDnsDialog by remember { mutableStateOf(false) }
    var dnsInput by remember { mutableStateOf("8.8.8.8, 1.1.1.1") }

    var showShellDialog by remember { mutableStateOf(false) }
    var shellInput by remember { mutableStateOf(distro.defaultShell) }

    var showUserDialog by remember { mutableStateOf(false) }
    var userInput by remember { mutableStateOf(distro.defaultUser) }
    var showCreateUserForm by remember { mutableStateOf(false) }
    var newUserName by remember { mutableStateOf("") }
    var newUserPassword by remember { mutableStateOf("") }

    var showAddCustomMountDialog by remember { mutableStateOf(false) }
    var customHostPath by remember { mutableStateOf("/data/local/tmp") }
    var customTargetPath by remember { mutableStateOf("/mnt/tmp") }
    var customMountReadOnly by remember { mutableStateOf(false) }

    var showStartupDialog by remember { mutableStateOf(false) }
    var startupScriptInput by remember { mutableStateOf(distro.startupScript) }

    var showEditIdentityDialog by remember { mutableStateOf(false) }
    var editNameInput by remember { mutableStateOf(distro.name) }
    var editBadgeInput by remember { mutableStateOf(distro.badgeText) }

    var showCloneDialog by remember { mutableStateOf(false) }
    var cloneNameInput by remember { mutableStateOf("${distro.name} Copy") }

    var showAddEnvDialog by remember { mutableStateOf(false) }
    var envKeyInput by remember { mutableStateOf("") }
    var envValueInput by remember { mutableStateOf("") }

    var showVncSetupDialog by remember { mutableStateOf(false) }
    var vncSetupDesktop by remember { mutableStateOf(distro.vncConfig.desktopEnv) }
    var vncSetupPassword by remember { mutableStateOf(distro.vncConfig.password) }

    var showVncConfigDialog by remember { mutableStateOf(false) }
    var vncDisplayInput by remember { mutableStateOf(distro.vncConfig.displayNumber.toString()) }
    var vncResolutionInput by remember { mutableStateOf(distro.vncConfig.resolution) }
    var vncDesktopInput by remember { mutableStateOf(distro.vncConfig.desktopEnv) }
    var vncPasswordInput by remember { mutableStateOf(distro.vncConfig.password) }
    var vncLocalhostOnly by remember { mutableStateOf(distro.vncConfig.localhostOnly) }

    suspend fun reloadFast(refreshSizeAsync: Boolean = false) {
        isRefreshing = true
        val fast = ChrootManager.inspectDistroFast(currentDistro)
        details = fast
        isRefreshing = false

        if (refreshSizeAsync || ChrootManager.getCachedSizeBytes(currentDistro.rootfsPath) == null) {
            scope.launch {
                val bytes = ChrootManager.computeDistroSizeBytes(
                    currentDistro.rootfsPath,
                    forceRefresh = refreshSizeAsync
                )
                details = details?.copy(
                    rootfsSizeBytes = bytes,
                    rootfsSizeFormatted = ChrootManager.formatBytes(bytes)
                )
            }
        }
    }

    LaunchedEffect(currentDistro.id) {
        reloadFast(refreshSizeAsync = false)
    }

    Scaffold(
        containerColor = cs.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = currentDistro.name,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentDistro.rootfsPath,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, enabled = !isBusy) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { scope.launch { reloadFast(refreshSizeAsync = true) } },
                            enabled = !isRefreshing && !isBusy
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh"
                                )
                            }
                        }
                    }
                )
                if (isRefreshing) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (statusBanner != null) {
                    val (ok, msg) = statusBanner!!
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (ok) cs.secondaryContainer else cs.errorContainer
                        )
                    ) {
                        Text(
                            text = msg,
                            color = if (ok) cs.onSecondaryContainer else cs.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Hero Card + Open Chroot CTA
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = cs.primaryContainer,
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = currentDistro.badgeText,
                                        color = cs.onPrimaryContainer,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = details?.osReleasePretty ?: currentDistro.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val mountCount = details?.mountedCount ?: 0
                                val totalMounts = details?.totalMounts ?: MountPartition.mountOrder.size
                                val isMountedAll = details?.isFullyMounted == true
                                Text(
                                    text = if (isMountedAll) {
                                        "Ready • All partitions mounted ($mountCount/$totalMounts)"
                                    } else {
                                        "Partitions mounted: $mountCount/$totalMounts"
                                    },
                                    color = if (isMountedAll) cs.primary else cs.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            IconButton(
                                onClick = {
                                    editNameInput = currentDistro.name
                                    editBadgeInput = currentDistro.badgeText
                                    showEditIdentityDialog = true
                                },
                                enabled = !isBusy
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit Distro Name & Badge",
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    busyMessage = "Checking mount status..."
                                    val statuses = ChrootManager.getMountStatuses(currentDistro)
                                    val missing = statuses.filterNot { it.isMounted }
                                    isBusy = false
                                    busyMessage = ""
                                    if (missing.isEmpty()) {
                                        statusBanner = null
                                        onOpenChroot(currentDistro)
                                    } else {
                                        missingMountLabels = missing.map { it.partition.displayLabel }
                                        reloadFast(refreshSizeAsync = false)
                                        showMountRequiredDialog = true
                                    }
                                }
                            },
                            enabled = !isBusy && (details?.rootfsExists != false),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Terminal,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open Chroot", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Storage & System Info Card
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Storage,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Storage & System Info",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        InfoRow(
                            label = "RootFS Size",
                            value = details?.rootfsSizeFormatted ?: "Calculating...",
                            showLoadingSpinner = (details == null || details?.rootfsSizeFormatted == "Calculating...")
                        )
                        InfoRow(label = "Architecture", value = currentDistro.arch)
                        InfoRow(label = "Package Manager", value = currentDistro.packageManager.uppercase())
                        InfoRow(
                            label = "Login User",
                            value = currentDistro.defaultUser,
                            trailingAction = {
                                IconButton(
                                    onClick = {
                                        userInput = currentDistro.defaultUser
                                        showCreateUserForm = false
                                        newUserName = ""
                                        newUserPassword = ""
                                        showUserDialog = true
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Edit Login User",
                                        tint = cs.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        )
                        InfoRow(
                            label = "Default Shell",
                            value = details?.detectedShell ?: currentDistro.defaultShell,
                            trailingAction = {
                                IconButton(
                                    onClick = {
                                        shellInput = currentDistro.defaultShell
                                        showShellDialog = true
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Edit Shell",
                                        tint = cs.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        )
                        InfoRow(
                            label = "DNS (/etc/resolv.conf)",
                            value = details?.dnsServers?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Not configured",
                            trailingAction = {
                                IconButton(
                                    onClick = {
                                        dnsInput = details?.dnsServers?.joinToString(", ").orEmpty().ifBlank { "8.8.8.8, 1.1.1.1" }
                                        showDnsDialog = true
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Edit DNS",
                                        tint = cs.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        )
                        InfoRow(
                            label = "Active Chroot Processes",
                            value = "${details?.runningPids?.size ?: 0} PID"
                        )

                        if (details != null && details!!.dataPartitionTotal != "0 B") {
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "/data Partition",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                                Text(
                                    text = "${details!!.dataPartitionFree} free of ${details!!.dataPartitionTotal}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            LinearProgressIndicator(
                                progress = { details!!.dataPartitionUsageFraction },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Required Mount Partitions Card (7/7 including /dev/shm tmpfs)
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Dns,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Mount Partitions",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            val count = details?.mountedCount ?: 0
                            val total = details?.totalMounts ?: MountPartition.mountOrder.size
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (count == total) cs.primaryContainer else cs.surfaceVariant
                            ) {
                                Text(
                                    text = "$count/$total MOUNTED",
                                    color = if (count == total) cs.onPrimaryContainer else cs.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }

                        // Single smart Mount / Unmount toggle button
                        val isFullyMounted = details?.isFullyMounted == true
                        if (isFullyMounted) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        busyMessage = "Unmounting all partitions..."
                                        ChrootSessionManager.closeSessionsForDistro(currentDistro.id)
                                        statusBanner = ChrootManager.unmountAll(currentDistro, killProcessesFirst = true)
                                        reloadFast(refreshSizeAsync = false)
                                        isBusy = false
                                        busyMessage = ""
                                    }
                                },
                                enabled = !isBusy && !isRefreshing,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                            ) {
                                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Unmount Partitions", fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            FilledTonalButton(
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        busyMessage = "Mounting all partitions..."
                                        statusBanner = ChrootManager.mountAll(currentDistro)
                                        reloadFast(refreshSizeAsync = false)
                                        isBusy = false
                                        busyMessage = ""
                                    }
                                },
                                enabled = !isBusy && !isRefreshing,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Mount Partitions", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        HorizontalDivider()

                        val mountItems = details?.mounts.orEmpty()
                        if (mountItems.isEmpty() && isRefreshing) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        } else {
                            mountItems.forEachIndexed { idx, mountItem ->
                                MountPartitionRow(
                                    item = mountItem,
                                    enabled = !isBusy,
                                    onToggle = { shouldMount ->
                                        scope.launch {
                                            isBusy = true
                                            busyMessage = if (shouldMount) {
                                                "Mounting ${mountItem.partition.displayLabel}..."
                                            } else {
                                                "Unmounting ${mountItem.partition.displayLabel}..."
                                            }
                                            statusBanner = if (shouldMount) {
                                                ChrootManager.mountPartition(currentDistro, mountItem.partition)
                                            } else {
                                                ChrootManager.unmountPartition(currentDistro, mountItem.partition)
                                            }
                                            reloadFast(refreshSizeAsync = false)
                                            isBusy = false
                                            busyMessage = ""
                                        }
                                    }
                                )
                                if (idx < mountItems.lastIndex) {
                                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }

                // Custom Bind Mounts Card
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderShared,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Custom Bind Mounts",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            TextButton(
                                onClick = {
                                    customHostPath = "/data/local/tmp"
                                    customTargetPath = "/mnt/tmp"
                                    customMountReadOnly = false
                                    showAddCustomMountDialog = true
                                },
                                enabled = !isBusy
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add")
                            }
                        }

                        val customList = details?.customMounts.orEmpty()
                        if (customList.isEmpty()) {
                            Text(
                                text = "No custom bind mounts configured. Add extra host paths such as USB OTG or /data/local/tmp.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        } else {
                            customList.forEachIndexed { idx, cmItem ->
                                CustomMountRow(
                                    item = cmItem,
                                    enabled = !isBusy,
                                    onToggle = { shouldMount ->
                                        scope.launch {
                                            isBusy = true
                                            busyMessage = if (shouldMount) {
                                                "Mounting ${cmItem.mount.displayTarget}..."
                                            } else {
                                                "Unmounting ${cmItem.mount.displayTarget}..."
                                            }
                                            statusBanner = if (shouldMount) {
                                                ChrootManager.mountCustomMount(currentDistro, cmItem.mount)
                                            } else {
                                                ChrootManager.unmountCustomMount(currentDistro, cmItem.mount)
                                            }
                                            reloadFast(refreshSizeAsync = false)
                                            isBusy = false
                                            busyMessage = ""
                                        }
                                    },
                                    onRemove = {
                                        scope.launch {
                                            isBusy = true
                                            busyMessage = "Removing ${cmItem.mount.displayTarget}..."
                                            val (updated, res) = ChrootManager.removeCustomMount(currentDistro, cmItem.mount)
                                            currentDistro = updated
                                            onDistroUpdated(updated)
                                            statusBanner = res
                                            reloadFast(refreshSizeAsync = false)
                                            isBusy = false
                                            busyMessage = ""
                                        }
                                    }
                                )
                                if (idx < customList.lastIndex) {
                                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }

                // Startup Script & Network (SSH) Card
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Startup Script & Network",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        val localIp = details?.localIpAddress ?: "Checking..."
                        InfoRow(
                            label = "Local IP (SSH)",
                            value = localIp,
                            trailingAction = if (localIp != "Offline" && localIp != "Checking...") {
                                {
                                    IconButton(
                                        onClick = {
                                            val sshCmd = "ssh ${currentDistro.defaultUser}@$localIp"
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("ChLinux SSH", sshCmd))
                                            Toast.makeText(context, "Copied: $sshCmd", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy SSH command",
                                            tint = cs.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            } else null
                        )

                        val ports = details?.listeningPorts.orEmpty()
                        if (ports.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Listening TCP Ports (${ports.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ports.forEach { lp ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = cs.secondaryContainer,
                                            modifier = Modifier.clickable {
                                                val host = if (localIp != "Offline" && localIp != "Checking...") localIp else "127.0.0.1"
                                                val target = "$host:${lp.port}"
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cm.setPrimaryClip(ClipData.newPlainText("ChLinux Port", target))
                                                Toast.makeText(context, "Copied: $target", Toast.LENGTH_SHORT).show()
                                            }
                                        ) {
                                            Text(
                                                text = ":${lp.port} ${lp.processName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = cs.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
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
                                    text = "Auto-run on Mount",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Run startup commands automatically after mounting",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = currentDistro.autoRunStartupOnMount,
                                enabled = !isBusy,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        val updated = ChrootManager.updateStartupConfig(
                                            currentDistro,
                                            currentDistro.startupScript,
                                            enabled
                                        )
                                        currentDistro = updated
                                        onDistroUpdated(updated)
                                    }
                                }
                            )
                        }

                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-mount on Boot",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Mount chroot partitions automatically when Android boots",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = currentDistro.autoMountOnBoot,
                                enabled = !isBusy,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        val updated = ChrootManager.updateAutoMountOnBoot(
                                            currentDistro,
                                            enabled
                                        )
                                        currentDistro = updated
                                        onDistroUpdated(updated)
                                    }
                                }
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = cs.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    startupScriptInput = currentDistro.startupScript
                                    showStartupDialog = true
                                }
                        ) {
                            Text(
                                text = currentDistro.startupScript.ifBlank { "# No startup script configured (tap to edit)" },
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = if (currentDistro.startupScript.isBlank()) cs.onSurfaceVariant else cs.onSurface,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(10.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    startupScriptInput = currentDistro.startupScript
                                    showStartupDialog = true
                                },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Edit Script")
                            }
                            FilledTonalButton(
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        busyMessage = "Running startup script..."
                                        statusBanner = ChrootManager.runStartupScript(currentDistro)
                                        reloadFast(refreshSizeAsync = false)
                                        isBusy = false
                                        busyMessage = ""
                                    }
                                },
                                enabled = !isBusy && currentDistro.startupScript.isNotBlank() && (details?.isFullyMounted == true),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Run Now")
                            }
                        }
                    }
                }

                // Environment Variables Card
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Environment Variables",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            TextButton(
                                onClick = {
                                    envKeyInput = ""
                                    envValueInput = ""
                                    showAddEnvDialog = true
                                },
                                enabled = !isBusy
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add")
                            }
                        }

                        if (currentDistro.customEnvVars.isEmpty()) {
                            Text(
                                text = "No custom environment variables set. Add variables like DISPLAY, TZ, or HTTP_PROXY.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        } else {
                            val entries = currentDistro.customEnvVars.entries.toList()
                            entries.forEachIndexed { idx, (k, v) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$k=$v",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                val next = currentDistro.customEnvVars.toMutableMap().apply { remove(k) }
                                                val updated = ChrootManager.updateCustomEnvVars(currentDistro, next)
                                                currentDistro = updated
                                                onDistroUpdated(updated)
                                            }
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove $k",
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                if (idx < entries.lastIndex) {
                                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }

                // Linux GUI & VNC Desktop Card (Built-in Viewer, Setup Wizard, External VNC, Termux-X11)
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    val vncCfg = currentDistro.vncConfig
                    val isVncRunning = details?.vncRunning == true
                    val isVncInstalled = details?.vncInstalled == true
                    val dm = context.resources.displayMetrics
                    val localIpVnc = details?.localIpAddress ?: "127.0.0.1"

                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.DesktopWindows,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Linux Desktop (VNC / X11)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isVncRunning) cs.primaryContainer else cs.surfaceVariant
                            ) {
                                Text(
                                    text = if (isVncRunning) "VNC :${vncCfg.displayNumber} LIVE" else "STOPPED",
                                    color = if (isVncRunning) cs.onPrimaryContainer else cs.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        val resSummary = if (vncCfg.resolution.equals("auto", ignoreCase = true)) "Auto" else vncCfg.resolution
                        val netSummary = if (vncCfg.localhostOnly) "Localhost" else "LAN (${localIpVnc}:${vncCfg.port})"
                        Text(
                            text = "${vncCfg.desktopEnv.uppercase()} • $resSummary • Port ${vncCfg.port} • $netSummary",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = cs.onSurfaceVariant
                        )

                        // Primary CTA: Start & Open Built-in VNC Viewer (or Open Viewer directly if already running)
                        Button(
                            onClick = {
                                if (isVncRunning) {
                                    onOpenVncViewer(currentDistro)
                                } else {
                                    scope.launch {
                                        isBusy = true
                                        busyMessage = "Starting VNC :${vncCfg.displayNumber}..."
                                        val statuses = ChrootManager.getMountStatuses(currentDistro)
                                        if (statuses.any { !it.isMounted }) {
                                            busyMessage = "Mounting partitions..."
                                            val (okM, msgM) = ChrootManager.mountAll(currentDistro)
                                            if (!okM) {
                                                statusBanner = false to msgM
                                                isBusy = false
                                                busyMessage = ""
                                                return@launch
                                            }
                                        }
                                        busyMessage = "Starting VNC server :${vncCfg.displayNumber}..."
                                        val (ok, msg) = ChrootManager.controlVncServer(
                                            distro = currentDistro,
                                            start = true,
                                            screenWidthPx = dm.widthPixels,
                                            screenHeightPx = dm.heightPixels
                                        )
                                        statusBanner = ok to msg
                                        reloadFast(refreshSizeAsync = false)
                                        isBusy = false
                                        busyMessage = ""
                                        if (ok) {
                                            onOpenVncViewer(currentDistro)
                                        }
                                    }
                                }
                            },
                            enabled = !isBusy && (details?.rootfsExists != false),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.DesktopWindows, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isVncRunning) "Open Built-in VNC Viewer" else "Start & Open VNC Desktop",
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // Row 2: Stop VNC (if running) + External VNC App (vnc://)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isVncRunning) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            isBusy = true
                                            busyMessage = "Stopping VNC :${vncCfg.displayNumber}..."
                                            statusBanner = ChrootManager.controlVncServer(currentDistro, start = false)
                                            reloadFast(refreshSizeAsync = false)
                                            isBusy = false
                                            busyMessage = ""
                                        }
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Stop VNC")
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = {
                                        vncSetupDesktop = vncCfg.desktopEnv
                                        vncSetupPassword = vncCfg.password
                                        showVncSetupDialog = true
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isVncInstalled) "Reinstall GUI" else "Setup Desktop")
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    vncDisplayInput = vncCfg.displayNumber.toString()
                                    vncResolutionInput = vncCfg.resolution
                                    vncDesktopInput = vncCfg.desktopEnv
                                    vncPasswordInput = vncCfg.password
                                    vncLocalhostOnly = vncCfg.localhostOnly
                                    showVncConfigDialog = true
                                },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("VNC Settings")
                            }
                        }

                        // Row 3: External VNC Client (vnc://) + Termux-X11 Bridge
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val targetHost = if (vncCfg.localhostOnly || localIpVnc == "Offline" || localIpVnc == "Checking...") {
                                        "127.0.0.1"
                                    } else {
                                        localIpVnc
                                    }
                                    val uri = Uri.parse("vnc://$targetHost:${vncCfg.port}")
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                    } catch (_: Throwable) {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("ChLinux VNC", "$targetHost:${vncCfg.port}"))
                                        Toast.makeText(
                                            context,
                                            "No external VNC app installed. Copied $targetHost:${vncCfg.port}",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("External App", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        busyMessage = "Configuring Termux-X11 bridge..."
                                        val (updated, res) = ChrootManager.enableTermuxX11Bridge(currentDistro)
                                        currentDistro = updated
                                        onDistroUpdated(updated)
                                        statusBanner = res
                                        reloadFast(refreshSizeAsync = false)
                                        isBusy = false
                                        busyMessage = ""
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Termux-X11", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // Management & Backup Card
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Distro Management",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )

                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    busyMessage = "Preparing .tar.zst backup..."
                                    statusBanner = ChrootManager.backupDistroToZst(currentDistro) { prog ->
                                        busyMessage = prog
                                    }
                                    isBusy = false
                                    busyMessage = ""
                                }
                            },
                            enabled = !isBusy && (details?.rootfsExists != false),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Backup Distro (.tar.zst)")
                        }

                        OutlinedButton(
                            onClick = {
                                cloneNameInput = "${currentDistro.name} Copy"
                                showCloneDialog = true
                            },
                            enabled = !isBusy && (details?.rootfsExists != false),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.FileCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Clone Distro")
                        }

                        OutlinedButton(
                            onClick = {
                                if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
                                    Toast.makeText(
                                        context,
                                        "Home screen shortcuts are not supported by your launcher",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    return@OutlinedButton
                                }
                                val launchIntent = Intent(context, MainActivity::class.java).apply {
                                    action = MainActivity.ACTION_LAUNCH_DISTRO_SHORTCUT
                                    putExtra(MainActivity.EXTRA_SHORTCUT_DISTRO_ID, currentDistro.id)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                }
                                val shortcut = ShortcutInfoCompat.Builder(
                                    context,
                                    "chlinux_distro_${currentDistro.id}"
                                )
                                    .setShortLabel(currentDistro.name)
                                    .setLongLabel("Open ${currentDistro.name}")
                                    .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                                    .setIntent(launchIntent)
                                    .build()
                                val ok = ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
                                Toast.makeText(
                                    context,
                                    if (ok) "Pinned ${currentDistro.name} to home screen" else "Unable to pin shortcut",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            enabled = !isBusy && (details?.rootfsExists != false),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.AddToHomeScreen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pin to Home Screen")
                        }

                        if ((details?.runningPids?.size ?: 0) > 0) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        busyMessage = "Stopping chroot processes..."
                                        ChrootSessionManager.closeSessionsForDistro(currentDistro.id)
                                        val killed = ChrootManager.killChrootProcesses(currentDistro)
                                        statusBanner = true to "Stopped $killed process(es) inside ${currentDistro.name}"
                                        reloadFast(refreshSizeAsync = false)
                                        isBusy = false
                                        busyMessage = ""
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.StopCircle, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Stop All Chroot Processes")
                            }
                        }

                        OutlinedButton(
                            onClick = { showDeleteConfirm = true },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.error)
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Delete Distro")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            ProcessingOverlay(
                visible = isBusy,
                message = busyMessage
            )
        }
    }

    // Mount Required Dialog
    if (showMountRequiredDialog) {
        AlertDialog(
            onDismissRequest = { showMountRequiredDialog = false },
            title = { Text("Partitions Not Mounted") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Please mount all required chroot partitions first before opening chroot."
                    )
                    if (missingMountLabels.isNotEmpty()) {
                        Text(
                            text = "Unmounted: ${missingMountLabels.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = cs.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showMountRequiredDialog = false
                        scope.launch {
                            isBusy = true
                            busyMessage = "Mounting all partitions..."
                            statusBanner = ChrootManager.mountAll(currentDistro)
                            reloadFast(refreshSizeAsync = false)
                            isBusy = false
                            busyMessage = ""
                        }
                    }
                ) {
                    Text("Mount Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMountRequiredDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Login User Dialog (select existing or create non-root user)
    if (showUserDialog) {
        val availableUsers = details?.availableUsers.orEmpty().ifEmpty { listOf("root") }
        AlertDialog(
            onDismissRequest = { showUserDialog = false },
            title = { Text("Login User") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Select the default Linux user for chroot terminal sessions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableUsers.forEach { u ->
                            FilterChip(
                                selected = userInput == u,
                                onClick = { userInput = u },
                                label = { Text(u, fontFamily = FontFamily.Monospace) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = userInput,
                        onValueChange = { userInput = it },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    HorizontalDivider()

                    if (!showCreateUserForm) {
                        TextButton(
                            onClick = { showCreateUserForm = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Create New Non-Root User")
                        }
                    } else {
                        OutlinedTextField(
                            value = newUserName,
                            onValueChange = { newUserName = it },
                            label = { Text("New Username (e.g. ubuntu)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newUserPassword,
                            onValueChange = { newUserPassword = it },
                            label = { Text("Password (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        FilledTonalButton(
                            onClick = {
                                val uName = newUserName.trim()
                                val uPass = newUserPassword
                                showUserDialog = false
                                scope.launch {
                                    isBusy = true
                                    busyMessage = "Creating user '$uName'..."
                                    val (ok, msg) = ChrootManager.createLinuxUser(currentDistro, uName, uPass)
                                    if (ok) {
                                        val updated = ChrootManager.updateDistroUser(currentDistro, uName)
                                        currentDistro = updated
                                        onDistroUpdated(updated)
                                    }
                                    statusBanner = ok to msg
                                    reloadFast(refreshSizeAsync = false)
                                    isBusy = false
                                    busyMessage = ""
                                }
                            },
                            enabled = newUserName.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Create & Set as Login User")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUserDialog = false
                        scope.launch {
                            isBusy = true
                            busyMessage = "Updating login user..."
                            val updated = ChrootManager.updateDistroUser(currentDistro, userInput)
                            currentDistro = updated
                            onDistroUpdated(updated)
                            statusBanner = true to "Default login user set to '${updated.defaultUser}'"
                            reloadFast(refreshSizeAsync = false)
                            isBusy = false
                            busyMessage = ""
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUserDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Add Custom Bind Mount Dialog
    if (showAddCustomMountDialog) {
        AlertDialog(
            onDismissRequest = { showAddCustomMountDialog = false },
            title = { Text("Add Custom Bind Mount") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customHostPath,
                        onValueChange = { customHostPath = it },
                        label = { Text("Android Host Path") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = customTargetPath,
                        onValueChange = { customTargetPath = it },
                        label = { Text("Target Path Inside Chroot") },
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
                                text = "Read-Only (ro)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Protect host folder from writes/deletes inside chroot",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = customMountReadOnly,
                            onCheckedChange = { customMountReadOnly = it }
                        )
                    }
                    Text(
                        text = "Example: /data/local/tmp -> /mnt/tmp or /mnt/media_rw/XXXX -> /mnt/usb",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val src = customHostPath
                        val tgt = customTargetPath
                        val ro = customMountReadOnly
                        showAddCustomMountDialog = false
                        scope.launch {
                            isBusy = true
                            busyMessage = "Adding custom mount..."
                            val (updated, res) = ChrootManager.addCustomMount(currentDistro, src, tgt, ro)
                            currentDistro = updated
                            onDistroUpdated(updated)
                            statusBanner = res
                            reloadFast(refreshSizeAsync = false)
                            isBusy = false
                            busyMessage = ""
                        }
                    }
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCustomMountDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Edit Startup Script Dialog
    if (showStartupDialog) {
        AlertDialog(
            onDismissRequest = { showStartupDialog = false },
            title = { Text("Startup Script") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                startupScriptInput = "mkdir -p /run/sshd\n/usr/sbin/sshd || service ssh start"
                            },
                            label = { Text("Preset: SSHD") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = {
                                startupScriptInput = "service cron start || crond"
                            },
                            label = { Text("Preset: Cron") }
                        )
                    }
                    OutlinedTextField(
                        value = startupScriptInput,
                        onValueChange = { startupScriptInput = it },
                        label = { Text("Shell commands executed inside chroot") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showStartupDialog = false
                        scope.launch {
                            isBusy = true
                            busyMessage = "Saving startup script..."
                            val updated = ChrootManager.updateStartupConfig(
                                currentDistro,
                                startupScriptInput,
                                currentDistro.autoRunStartupOnMount
                            )
                            currentDistro = updated
                            onDistroUpdated(updated)
                            statusBanner = true to "Startup script saved"
                            isBusy = false
                            busyMessage = ""
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartupDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Delete Confirmation Dialog
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${currentDistro.name}?") },
            text = {
                Text(
                    "ChLinux will stop all processes, safely unmount all 7 required partitions and custom mounts, and remove ${currentDistro.rootfsPath}. Your /sdcard data remains safe."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            isBusy = true
                            busyMessage = "Unmounting & deleting distro..."
                            ChrootSessionManager.closeSessionsForDistro(currentDistro.id)
                            val (ok, msg) = ChrootManager.deleteDistro(currentDistro)
                            isBusy = false
                            busyMessage = ""
                            if (ok) {
                                onDistroDeleted()
                            } else {
                                statusBanner = false to msg
                                reloadFast(refreshSizeAsync = false)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.error,
                        contentColor = cs.onError
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // DNS Edit Dialog
    if (showDnsDialog) {
        AlertDialog(
            onDismissRequest = { showDnsDialog = false },
            title = { Text("Configure DNS") },
            text = {
                OutlinedTextField(
                    value = dnsInput,
                    onValueChange = { dnsInput = it },
                    label = { Text("Nameservers (comma-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDnsDialog = false
                        val list = dnsInput.split(',').map { it.trim() }.filter { it.isNotBlank() }
                        scope.launch {
                            isBusy = true
                            busyMessage = "Updating DNS configuration..."
                            val ok = ChrootManager.updateDns(currentDistro, list)
                            statusBanner = if (ok) {
                                true to "DNS updated (${list.joinToString(", ")})"
                            } else {
                                false to "Failed to update /etc/resolv.conf"
                            }
                            reloadFast(refreshSizeAsync = false)
                            isBusy = false
                            busyMessage = ""
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDnsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Shell Edit Dialog
    if (showShellDialog) {
        AlertDialog(
            onDismissRequest = { showShellDialog = false },
            title = { Text("Change Default Shell") },
            text = {
                OutlinedTextField(
                    value = shellInput,
                    onValueChange = { shellInput = it },
                    label = { Text("Shell Path (e.g. /bin/bash, /bin/zsh, /bin/ash)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showShellDialog = false
                        scope.launch {
                            isBusy = true
                            busyMessage = "Updating default shell..."
                            val updated = ChrootManager.updateDistroShell(currentDistro, shellInput)
                            currentDistro = updated
                            onDistroUpdated(updated)
                            statusBanner = true to "Default shell set to ${updated.defaultShell}"
                            reloadFast(refreshSizeAsync = false)
                            isBusy = false
                            busyMessage = ""
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showShellDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Edit Distro Name & Badge Dialog
    if (showEditIdentityDialog) {
        AlertDialog(
            onDismissRequest = { showEditIdentityDialog = false },
            title = { Text("Edit Distro") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editNameInput,
                        onValueChange = { editNameInput = it },
                        label = { Text("Distro Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editBadgeInput,
                        onValueChange = { editBadgeInput = it.uppercase().take(4) },
                        label = { Text("Badge Text (1–4 chars, e.g. UBU, DEV)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEditIdentityDialog = false
                        scope.launch {
                            val updated = ChrootManager.updateDistroIdentity(
                                currentDistro,
                                editNameInput,
                                editBadgeInput
                            )
                            currentDistro = updated
                            onDistroUpdated(updated)
                            statusBanner = true to "Updated distro identity"
                        }
                    },
                    enabled = editNameInput.isNotBlank()
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditIdentityDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Clone Distro Dialog
    if (showCloneDialog) {
        AlertDialog(
            onDismissRequest = { showCloneDialog = false },
            title = { Text("Clone ${currentDistro.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Creates an independent rootfs copy (excluding virtual and bind mounts) so you can experiment safely.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = cloneNameInput,
                        onValueChange = { cloneNameInput = it },
                        label = { Text("New Distro Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetName = cloneNameInput
                        showCloneDialog = false
                        scope.launch {
                            isBusy = true
                            busyMessage = "Cloning ${currentDistro.name}..."
                            val (_, res) = ChrootManager.cloneDistro(currentDistro, targetName) { msg ->
                                busyMessage = msg
                            }
                            statusBanner = res
                            isBusy = false
                            busyMessage = ""
                        }
                    },
                    enabled = cloneNameInput.isNotBlank()
                ) {
                    Text("Clone")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCloneDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Add Environment Variable Dialog
    if (showAddEnvDialog) {
        AlertDialog(
            onDismissRequest = { showAddEnvDialog = false },
            title = { Text("Add Environment Variable") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = { envKeyInput = "TZ"; envValueInput = "Asia/Jakarta" },
                            label = { Text("TZ") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = { envKeyInput = "DISPLAY"; envValueInput = ":0" },
                            label = { Text("DISPLAY=:0") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = { envKeyInput = "PULSE_SERVER"; envValueInput = "127.0.0.1" },
                            label = { Text("PULSE") }
                        )
                    }
                    OutlinedTextField(
                        value = envKeyInput,
                        onValueChange = { envKeyInput = it },
                        label = { Text("Key (e.g. DISPLAY)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = envValueInput,
                        onValueChange = { envValueInput = it },
                        label = { Text("Value (e.g. :0)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val k = envKeyInput.trim()
                        val v = envValueInput.trim()
                        if (Regex("^[A-Za-z_][A-Za-z0-9_]*$").matches(k)) {
                            showAddEnvDialog = false
                            scope.launch {
                                val next = currentDistro.customEnvVars.toMutableMap().apply { put(k, v) }
                                val updated = ChrootManager.updateCustomEnvVars(currentDistro, next)
                                currentDistro = updated
                                onDistroUpdated(updated)
                                statusBanner = true to "Set $k=$v"
                            }
                        } else {
                            Toast.makeText(context, "Invalid variable name", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = envKeyInput.isNotBlank()
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddEnvDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // One-Tap Desktop & VNC Setup Wizard Dialog
    if (showVncSetupDialog) {
        AlertDialog(
            onDismissRequest = { showVncSetupDialog = false },
            title = { Text("Setup Desktop & VNC") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Installs TigerVNC + a lightweight Linux desktop inside ${currentDistro.name} and configures ~/.vnc/xstartup automatically.",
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
                        text = "Installation will run live inside a ChLinux terminal tab so you can monitor download progress.",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val chosenDe = vncSetupDesktop
                        val chosenPass = vncSetupPassword
                        showVncSetupDialog = false
                        scope.launch {
                            isBusy = true
                            busyMessage = "Preparing VNC desktop installer..."
                            val statuses = ChrootManager.getMountStatuses(currentDistro)
                            if (statuses.any { !it.isMounted }) {
                                busyMessage = "Mounting partitions..."
                                val (okM, msgM) = ChrootManager.mountAll(currentDistro)
                                if (!okM) {
                                    statusBanner = false to msgM
                                    isBusy = false
                                    busyMessage = ""
                                    return@launch
                                }
                            }
                            val (updated, cmd) = ChrootManager.prepareVncDesktopSetupScript(
                                distro = currentDistro,
                                desktopEnv = chosenDe,
                                password = chosenPass
                            )
                            currentDistro = updated
                            onDistroUpdated(updated)
                            isBusy = false
                            busyMessage = ""
                            onRunCommandInTerminal(updated, cmd)
                        }
                    }
                ) {
                    Text("Install in Terminal")
                }
            },
            dismissButton = {
                TextButton(onClick = { showVncSetupDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // VNC Server Settings Dialog
    if (showVncConfigDialog) {
        AlertDialog(
            onDismissRequest = { showVncConfigDialog = false },
            title = { Text("VNC Server Settings") },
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
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val disp = (vncDisplayInput.toIntOrNull() ?: 1).coerceIn(1, 99)
                        val newCfg = VncConfig(
                            displayNumber = disp,
                            resolution = vncResolutionInput.trim().ifBlank { "1280x720" },
                            depth = 24,
                            localhostOnly = vncLocalhostOnly,
                            desktopEnv = vncDesktopInput,
                            password = vncPasswordInput
                        )
                        showVncConfigDialog = false
                        scope.launch {
                            isBusy = true
                            busyMessage = "Saving VNC settings & xstartup..."
                            val updated = ChrootManager.updateVncConfig(currentDistro, newCfg, applyFilesNow = true)
                            currentDistro = updated
                            onDistroUpdated(updated)
                            statusBanner = true to "VNC settings saved (:${newCfg.displayNumber}, ${newCfg.resolution})"
                            reloadFast(refreshSizeAsync = false)
                            isBusy = false
                            busyMessage = ""
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showVncConfigDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    showLoadingSpinner: Boolean = false,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showLoadingSpinner) {
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 1.6.dp
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium
            )
            if (trailingAction != null) {
                Spacer(modifier = Modifier.width(4.dp))
                trailingAction()
            }
        }
    }
}

@Composable
private fun MountPartitionRow(
    item: MountStatusItem,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = item.partition.displayLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = cs.surfaceVariant
                ) {
                    Text(
                        text = item.partition.fsType.uppercase(),
                        color = cs.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
            Text(
                text = item.partition.description,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
            Text(
                text = if (item.isMounted) item.mountDetail else "Target: ${item.targetPath}",
                color = if (item.isMounted) cs.primary else cs.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = item.isMounted,
            onCheckedChange = onToggle,
            enabled = enabled
        )
    }
}

@Composable
private fun CustomMountRow(
    item: CustomMountStatusItem,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onRemove: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.mount.displayTarget,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )
                if (item.mount.readOnly) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = cs.tertiaryContainer
                    ) {
                        Text(
                            text = "RO",
                            color = cs.onTertiaryContainer,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Text(
                text = "Host: ${item.mount.hostSource}",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (item.isMounted) item.mountDetail else "Not mounted",
                color = if (item.isMounted) cs.primary else cs.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = item.isMounted,
            onCheckedChange = onToggle,
            enabled = enabled
        )
        IconButton(
            onClick = onRemove,
            enabled = enabled,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove custom mount",
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
