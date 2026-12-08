package com.chlinux.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.chlinux.app.distro.ChrootManager
import com.chlinux.app.distro.DistroCatalog
import com.chlinux.app.distro.DistroCatalogItem
import com.chlinux.app.distro.InstallProgress
import com.chlinux.app.distro.InstalledDistro
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
    canNavigateBack: Boolean,
    onBack: () -> Unit,
    onInstallComplete: (InstalledDistro) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme

    var selectedCatalogItem by remember { mutableStateOf<DistroCatalogItem?>(null) }
    var customInstanceName by remember { mutableStateOf("") }
    var showCustomSourceDialog by remember { mutableStateOf(false) }
    var customSourceInput by remember { mutableStateOf("/sdcard/Download/") }
    var customSourceName by remember { mutableStateOf("Custom Linux") }
    var pickedArchiveUri by remember { mutableStateOf<Uri?>(null) }
    var pickedArchiveName by remember { mutableStateOf("") }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val resolvedName = ChrootManager.resolveDisplayNameFromUri(context, uri)
            pickedArchiveUri = uri
            pickedArchiveName = resolvedName
            customSourceInput = resolvedName
            if (customSourceName.isBlank() || customSourceName == "Custom Linux") {
                customSourceName = resolvedName
                    .removeSuffix(".tar.zst")
                    .removeSuffix(".tar.xz")
                    .removeSuffix(".tar.gz")
                    .removeSuffix(".tar.bz2")
                    .removeSuffix(".tgz")
                    .removeSuffix(".txz")
                    .removeSuffix(".tzst")
                    .removeSuffix(".tar")
                    .ifBlank { "Custom Linux" }
            }
        }
    }

    var activeInstall by remember { mutableStateOf<InstallProgress?>(null) }
    var isInstalling by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = cs.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (canNavigateBack) "Add Linux Distro" else "Linux Setup",
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (canNavigateBack) {
                                "Choose an ARM64 Linux distro to install"
                            } else {
                                "Select your first Linux distro to install"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    if (canNavigateBack && !isInstalling) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (activeInstall != null) {
            InstallProgressView(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                progress = activeInstall!!,
                onContinueHome = {
                    val installed = activeInstall?.installedDistro
                    activeInstall = null
                    isInstalling = false
                    if (installed != null) {
                        onInstallComplete(installed)
                    }
                },
                onRetryOrDismiss = {
                    activeInstall = null
                    isInstalling = false
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = cs.secondaryContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Automatic Chroot Mounting",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSecondaryContainer
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "RootFS is installed under /data/local/chlinux with automatic mounts for /dev, /dev/pts, /dev/shm (tmpfs), /proc, /sys, /system, and /sdcard.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                items(DistroCatalog.items, key = { it.id }) { item ->
                    DistroCatalogCard(
                        item = item,
                        onClick = {
                            selectedCatalogItem = item
                            customInstanceName = item.name
                        }
                    )
                }

                item {
                    OutlinedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                customSourceName = "Custom Linux"
                                customSourceInput = "/sdcard/Download/"
                                pickedArchiveUri = null
                                pickedArchiveName = ""
                                showCustomSourceDialog = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = cs.tertiaryContainer,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderZip,
                                        contentDescription = null,
                                        tint = cs.onTertiaryContainer
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Import Local RootFS / Custom URL",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Install from a local .tar.gz / .tar.xz / .tar.zst / .tar.bz2 archive or a custom tarball URL",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    val itemToConfirm = selectedCatalogItem
    if (itemToConfirm != null) {
        AlertDialog(
            onDismissRequest = { selectedCatalogItem = null },
            title = { Text("Install ${itemToConfirm.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = itemToConfirm.description,
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = customInstanceName,
                        onValueChange = { customInstanceName = it },
                        label = { Text("Instance Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Download: ${itemToConfirm.approxDownloadSize} • Package: ${itemToConfirm.packageManager} • Shell: ${itemToConfirm.defaultShell}",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val chosen = itemToConfirm
                        val chosenName = customInstanceName
                        selectedCatalogItem = null
                        isInstalling = true
                        activeInstall = InstallProgress(
                            stage = "Starting Installation",
                            detail = "Preparing ${chosen.name}...",
                            progress = null,
                            logLines = listOf("-> Starting installation of ${chosen.name}")
                        )
                        scope.launch {
                            val result = ChrootManager.installFromCatalog(
                                context = context,
                                item = chosen,
                                customName = chosenName,
                                onProgress = { prog -> activeInstall = prog }
                            )
                            isInstalling = false
                            if (result != null) {
                                onInstallComplete(result)
                            }
                        }
                    }
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Install")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedCatalogItem = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showCustomSourceDialog) {
        AlertDialog(
            onDismissRequest = { showCustomSourceDialog = false },
            title = { Text("Import Local RootFS / URL") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customSourceName,
                        onValueChange = { customSourceName = it },
                        label = { Text("Distro Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (pickedArchiveUri != null) {
                                "Change File ($pickedArchiveName)"
                            } else {
                                "Browse File from Storage"
                            },
                            maxLines = 1
                        )
                    }
                    OutlinedTextField(
                        value = customSourceInput,
                        onValueChange = {
                            customSourceInput = it
                            pickedArchiveUri = null
                            pickedArchiveName = ""
                        },
                        label = { Text("Or enter File Path / URL") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Supports .tar.zst, .tar.xz, .tar.gz, .tar.bz2, .tar or direct URL.",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uri = pickedArchiveUri
                        val uriFileName = pickedArchiveName
                        val src = customSourceInput
                        val name = customSourceName
                        showCustomSourceDialog = false
                        isInstalling = true
                        activeInstall = InstallProgress(
                            stage = "Starting Import",
                            detail = if (uri != null) uriFileName else src,
                            progress = null,
                            logLines = listOf("-> Starting custom rootfs import: ${if (uri != null) uriFileName else src}")
                        )
                        scope.launch {
                            val result = if (uri != null) {
                                ChrootManager.installFromContentUri(
                                    context = context,
                                    uri = uri,
                                    fileNameHint = uriFileName,
                                    customName = name,
                                    onProgress = { prog -> activeInstall = prog }
                                )
                            } else {
                                ChrootManager.installFromLocalOrCustomUrl(
                                    context = context,
                                    sourcePathOrUrl = src,
                                    customName = name,
                                    onProgress = { prog -> activeInstall = prog }
                                )
                            }
                            isInstalling = false
                            if (result != null) {
                                onInstallComplete(result)
                            }
                        }
                    }
                ) {
                    Text("Install")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomSourceDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DistroCatalogCard(
    item: DistroCatalogItem,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.primaryContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = item.badgeText,
                        color = cs.onPrimaryContainer,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (item.recommended) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = cs.secondaryContainer
                        ) {
                            Text(
                                text = "POPULAR",
                                color = cs.onSecondaryContainer,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.tagline,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MetaTag(text = item.approxDownloadSize)
                    MetaTag(text = item.packageManager.uppercase())
                    MetaTag(text = item.defaultShell)
                }
            }
        }
    }
}

@Composable
private fun MetaTag(text: String) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = cs.surfaceVariant
    ) {
        Text(
            text = text,
            color = cs.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun InstallProgressView(
    modifier: Modifier,
    progress: InstallProgress,
    onContinueHome: () -> Unit,
    onRetryOrDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val logScroll = rememberScrollState()

    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!progress.isError && !progress.isComplete) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.6.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (progress.isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (progress.isError) cs.error else cs.primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = progress.stage,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = progress.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (!progress.isError && !progress.isComplete) {
                    if (progress.progress != null) {
                        LinearProgressIndicator(
                            progress = { progress.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        OutlinedCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "INSTALL LOG",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(logScroll),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    progress.logLines.forEach { line ->
                        Text(
                            text = line,
                            color = if (line.startsWith("!!")) cs.error else cs.onSurface,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        if (progress.isComplete) {
            Button(
                onClick = onContinueHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Continue to Home")
            }
        } else if (progress.isError) {
            OutlinedButton(
                onClick = onRetryOrDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Back & Retry")
            }
        }
    }
}
