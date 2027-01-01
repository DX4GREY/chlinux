package com.chlinux.app.ui.screens

import android.net.Uri
import android.widget.Toast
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
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chlinux.app.distro.ChrootManager
import com.chlinux.app.distro.DistroCatalog
import com.chlinux.app.distro.DistroCatalogItem
import com.chlinux.app.distro.InstallProgress
import com.chlinux.app.distro.InstalledDistro
import com.chlinux.app.distro.RootfsInstallManager
import com.chlinux.app.distro.RootfsInstallRequest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
    canNavigateBack: Boolean,
    onBack: () -> Unit,
    onInstallComplete: (InstalledDistro) -> Unit
) {
    val context = LocalContext.current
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
                customSourceName = RootfsInstallRequest.stripArchiveSuffix(resolvedName)
                    .ifBlank { "Custom Linux" }
            }
        }
    }

    val activeInstall by RootfsInstallManager.progress.collectAsState()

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
                    if (canNavigateBack) {
                        IconButton(onClick = {
                            val current = activeInstall
                            if (current != null && !current.isRunning) {
                                val installed = current.installedDistro
                                RootfsInstallManager.clearIfFinished()
                                if (current.isComplete && installed != null) {
                                    onInstallComplete(installed)
                                    return@IconButton
                                }
                            }
                            onBack()
                        }) {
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
        val progress = activeInstall
        if (progress != null) {
            InstallProgressView(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                progress = progress,
                canNavigateBack = canNavigateBack,
                onMoveToBackground = onBack,
                onCancel = {
                    RootfsInstallManager.cancelInstall(context)
                },
                onContinueHome = {
                    val installed = progress.installedDistro
                    RootfsInstallManager.clearIfFinished()
                    if (installed != null) {
                        onInstallComplete(installed)
                    } else {
                        onBack()
                    }
                },
                onRetryOrDismiss = {
                    RootfsInstallManager.clearIfFinished()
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
                        val started = RootfsInstallManager.startCatalogInstall(
                            context = context,
                            item = chosen,
                            customName = chosenName
                        )
                        if (!started) {
                            Toast.makeText(
                                context,
                                "Another installation is already running",
                                Toast.LENGTH_SHORT
                            ).show()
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
                        val started = if (uri != null) {
                            RootfsInstallManager.startContentUriInstall(
                                context = context,
                                uri = uri,
                                fileNameHint = uriFileName,
                                customName = name
                            )
                        } else {
                            RootfsInstallManager.startLocalOrUrlInstall(
                                context = context,
                                sourcePathOrUrl = src,
                                customName = name
                            )
                        }
                        if (!started) {
                            Toast.makeText(
                                context,
                                "Another installation is already running",
                                Toast.LENGTH_SHORT
                            ).show()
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
    canNavigateBack: Boolean,
    onMoveToBackground: () -> Unit,
    onCancel: () -> Unit,
    onContinueHome: () -> Unit,
    onRetryOrDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme

    val titleText = if (progress.targetName.isNotBlank()) {
        "${progress.stage} • ${progress.targetName}"
    } else {
        progress.stage
    }
    val pct = progress.progress?.let { (it.coerceIn(0f, 1f) * 100f).toInt() }

    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        progress.isRunning -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.6.dp
                            )
                        }
                        progress.isError -> {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = cs.error,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        progress.isCancelled -> {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = titleText,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (progress.isRunning && pct != null) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "$pct%",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = FontFamily.Monospace,
                                    color = cs.primary
                                )
                            }
                        }
                        Text(
                            text = progress.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                if (progress.isRunning) {
                    Spacer(modifier = Modifier.height(14.dp))
                    if (progress.progress != null) {
                        LinearProgressIndicator(
                            progress = { progress.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Running in background — safe to leave the app.",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }

        InstallLogCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            logLines = progress.logLines
        )

        when {
            progress.isRunning -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (canNavigateBack) {
                        OutlinedButton(
                            onClick = onMoveToBackground,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("Background")
                        }
                    }
                    OutlinedButton(
                        onClick = onCancel,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = cs.error
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Cancel")
                    }
                }
            }

            progress.isComplete -> {
                Button(
                    onClick = onContinueHome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Continue to Home")
                }
            }

            progress.isError || progress.isCancelled -> {
                OutlinedButton(
                    onClick = onRetryOrDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(if (progress.isError) "Back & Retry" else "Back to Catalog")
                }
            }
        }
    }
}

@Composable
private fun InstallLogCard(
    modifier: Modifier,
    logLines: List<String>
) {
    val cs = MaterialTheme.colorScheme
    val logScroll = rememberScrollState()

    LaunchedEffect(logLines.size) {
        logScroll.animateScrollTo(logScroll.maxValue)
    }

    OutlinedCard(modifier = modifier) {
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
                logLines.forEach { line ->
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
}
