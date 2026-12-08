package com.chlinux.app.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chlinux.app.distro.ChrootManager
import com.chlinux.app.distro.DistroDetails
import com.chlinux.app.distro.InstalledDistro
import com.chlinux.app.distro.MountStatusItem
import com.chlinux.app.terminal.ChrootSessionManager
import com.chlinux.app.ui.components.ProcessingOverlay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DistroDetailScreen(
    distro: InstalledDistro,
    onBack: () -> Unit,
    onOpenChroot: (InstalledDistro) -> Unit,
    onDistroUpdated: (InstalledDistro) -> Unit,
    onDistroDeleted: () -> Unit
) {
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
                            val totalMounts = details?.totalMounts ?: 6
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

            // Mounting Partitions Card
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
                        val total = details?.totalMounts ?: 6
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

                    // Single smart Mount / Unmount toggle button based on live mount status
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

            // Management Card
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

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${currentDistro.name}?") },
            text = {
                Text(
                    "ChLinux will stop all processes, safely unmount all 6 partitions (dev, dev/pts, proc, sys, system, sdcard), and remove ${currentDistro.rootfsPath}. Your /sdcard data remains safe."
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

    if (showShellDialog) {
        AlertDialog(
            onDismissRequest = { showShellDialog = false },
            title = { Text("Change Default Shell") },
            text = {
                OutlinedTextField(
                    value = shellInput,
                    onValueChange = { shellInput = it },
                    label = { Text("Shell Path (e.g. /bin/bash, /bin/ash)") },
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
