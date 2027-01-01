package com.chlinux.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.chlinux.app.distro.ChrootManager
import com.chlinux.app.distro.DistroOverviewItem
import com.chlinux.app.distro.InstalledDistro
import com.chlinux.app.distro.RootfsInstallManager
import com.chlinux.app.root.RootManager
import com.chlinux.app.root.RootStatus
import com.chlinux.app.service.ChrootTerminalService
import com.chlinux.app.service.RootfsInstallService
import com.chlinux.app.terminal.ChrootSessionManager
import com.chlinux.app.terminal.TerminalPrefs
import com.chlinux.app.ui.components.ProcessingOverlay
import com.chlinux.app.ui.components.SplashScreen
import com.chlinux.app.ui.screens.DistroDetailScreen
import com.chlinux.app.ui.screens.HomeScreen
import com.chlinux.app.ui.screens.RootGateScreen
import com.chlinux.app.ui.screens.SettingsScreen
import com.chlinux.app.ui.screens.SetupScreen
import com.chlinux.app.ui.screens.TerminalScreen
import com.chlinux.app.ui.screens.VncViewerScreen
import com.chlinux.app.ui.theme.ChLinuxTheme
import com.chlinux.app.update.AppUpdateChecker
import com.chlinux.app.update.ReleaseUpdateInfo
import com.chlinux.app.update.UpdateCheckResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private data class PendingTerminalTarget(
    val sessionId: String?,
    val distroId: String?,
    val autoMount: Boolean = false
)

private data class PendingSharePayload(
    val streamUri: Uri? = null,
    val displayName: String? = null,
    val sharedText: String? = null
)

private sealed class AppRoute {
    data object Splash : AppRoute()
    data object RootGate : AppRoute()
    data class Setup(val canGoBack: Boolean) : AppRoute()
    data object Home : AppRoute()
    data object Settings : AppRoute()
    data class DistroDetail(val distro: InstalledDistro) : AppRoute()
    data class Terminal(val distro: InstalledDistro, val sessionId: String? = null) : AppRoute()
    data class VncViewer(
        val distro: InstalledDistro,
        val host: String = "127.0.0.1",
        val port: Int = distro.vncConfig.port,
        val password: String = distro.vncConfig.password,
        val audioEnabled: Boolean = distro.vncConfig.audioEnabled,
        val audioPort: Int = distro.vncConfig.audioPort
    ) : AppRoute()
}

class MainActivity : ComponentActivity() {

    companion object {
        const val ACTION_LAUNCH_DISTRO_SHORTCUT = "com.chlinux.app.action.LAUNCH_DISTRO_SHORTCUT"
        const val EXTRA_SHORTCUT_DISTRO_ID = "extra_shortcut_distro_id"
    }

    private val pendingOpenTerminal = MutableStateFlow<PendingTerminalTarget?>(null)
    private val pendingShare = MutableStateFlow<PendingSharePayload?>(null)
    private val pendingOpenInstallProgress = MutableStateFlow(false)
    private val pendingOpenInstalledDistroId = MutableStateFlow<String?>(null)

    var volumeKeyInterceptor: ((keyCode: Int, isDown: Boolean) -> Boolean)? = null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val interceptor = volumeKeyInterceptor
            if (interceptor != null) {
                if (event.action == KeyEvent.ACTION_DOWN && interceptor(event.keyCode, true)) {
                    return true
                }
                if (event.action == KeyEvent.ACTION_UP && interceptor(event.keyCode, false)) {
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            ChrootTerminalService.sync(this)
            RootfsInstallService.refreshNotification(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TerminalPrefs.init(this)
        ChrootSessionManager.init(this)
        ensureNotificationPermission()
        handleNavigationIntent(intent)
        enableEdgeToEdge()
        setContent {
            val uiConfig by TerminalPrefs.uiConfig.collectAsState()
            ChLinuxTheme(uiConfig = uiConfig) {
                ChLinuxApp(
                    pendingOpenTerminal = pendingOpenTerminal,
                    onConsumedPendingOpen = { pendingOpenTerminal.value = null },
                    pendingShare = pendingShare,
                    onConsumedPendingShare = { pendingShare.value = null },
                    pendingOpenInstallProgress = pendingOpenInstallProgress,
                    onConsumedPendingInstallProgress = { pendingOpenInstallProgress.value = false },
                    pendingOpenInstalledDistroId = pendingOpenInstalledDistroId,
                    onConsumedPendingInstalledDistroId = { pendingOpenInstalledDistroId.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNavigationIntent(intent)
    }

    private fun handleNavigationIntent(intent: Intent?) {
        when (intent?.action) {
            ChrootTerminalService.ACTION_OPEN_TERMINAL -> {
                val sessionId = intent.getStringExtra(ChrootTerminalService.EXTRA_SESSION_ID)
                val distroId = intent.getStringExtra(ChrootTerminalService.EXTRA_DISTRO_ID)
                if (!sessionId.isNullOrBlank() || !distroId.isNullOrBlank()) {
                    pendingOpenTerminal.value = PendingTerminalTarget(
                        sessionId = sessionId,
                        distroId = distroId,
                        autoMount = false
                    )
                }
            }

            RootfsInstallService.ACTION_OPEN_INSTALL_PROGRESS -> {
                pendingOpenInstallProgress.value = true
            }

            RootfsInstallService.ACTION_OPEN_INSTALL_COMPLETE -> {
                val distroId = intent.getStringExtra(RootfsInstallService.EXTRA_DISTRO_ID).orEmpty()
                pendingOpenInstalledDistroId.value = distroId
            }

            ACTION_LAUNCH_DISTRO_SHORTCUT -> {
                val distroId = intent.getStringExtra(EXTRA_SHORTCUT_DISTRO_ID)
                if (!distroId.isNullOrBlank()) {
                    pendingOpenTerminal.value = PendingTerminalTarget(
                        sessionId = null,
                        distroId = distroId,
                        autoMount = true
                    )
                }
            }

            Intent.ACTION_SEND -> {
                val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (uri != null) {
                    val name = ChrootManager.resolveDisplayNameFromUri(this, uri)
                    pendingShare.value = PendingSharePayload(streamUri = uri, displayName = name)
                } else if (!text.isNullOrBlank()) {
                    pendingShare.value = PendingSharePayload(sharedText = text)
                }
            }
        }
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val status = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            )
            if (status != PackageManager.PERMISSION_GRANTED) {
                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
private fun ChLinuxApp(
    pendingOpenTerminal: MutableStateFlow<PendingTerminalTarget?>,
    onConsumedPendingOpen: () -> Unit,
    pendingShare: MutableStateFlow<PendingSharePayload?>,
    onConsumedPendingShare: () -> Unit,
    pendingOpenInstallProgress: MutableStateFlow<Boolean>,
    onConsumedPendingInstallProgress: () -> Unit,
    pendingOpenInstalledDistroId: MutableStateFlow<String?>,
    onConsumedPendingInstalledDistroId: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var route by remember { mutableStateOf<AppRoute>(AppRoute.Splash) }
    var homeSelectedTab by remember { mutableIntStateOf(TerminalPrefs.getDefaultStartTab(context)) }
    var splashStatus by remember { mutableStateOf("Checking root access...") }
    var shortcutBusyMessage by remember { mutableStateOf<String?>(null) }
    var isCheckingRoot by remember { mutableStateOf(false) }
    var rootStatus by remember { mutableStateOf<RootStatus?>(null) }

    var distroOverviews by remember { mutableStateOf<List<DistroOverviewItem>>(emptyList()) }
    var isLoadingHome by remember { mutableStateOf(false) }

    var availableUpdate by remember { mutableStateOf<ReleaseUpdateInfo?>(null) }
    var hasAutoCheckedUpdate by remember { mutableStateOf(false) }

    val pendingTarget by pendingOpenTerminal.collectAsState()
    val sharePayload by pendingShare.collectAsState()
    val openInstallProgress by pendingOpenInstallProgress.collectAsState()
    val openInstalledDistroId by pendingOpenInstalledDistroId.collectAsState()
    val completedDistro by RootfsInstallManager.completedDistro.collectAsState()
    var lastNotifiedCompletedId by remember { mutableStateOf<String?>(null) }

    fun loadSizesInBackground(items: List<DistroOverviewItem>, forceRefresh: Boolean) {
        for (item in items) {
            if (!forceRefresh && ChrootManager.getCachedSizeBytes(item.distro.rootfsPath) != null) {
                continue
            }
            scope.launch {
                val bytes = ChrootManager.computeDistroSizeBytes(
                    item.distro.rootfsPath,
                    forceRefresh = forceRefresh
                )
                val formatted = ChrootManager.formatBytes(bytes)
                distroOverviews = distroOverviews.map { existing ->
                    if (existing.distro.id == item.distro.id) {
                        existing.copy(sizeFormatted = formatted)
                    } else {
                        existing
                    }
                }
            }
        }
    }

    suspend fun refreshHomeDistros(forceSizeRefresh: Boolean = false): List<DistroOverviewItem> {
        isLoadingHome = true
        val list = ChrootManager.loadDistroOverviewsFast(ChrootSessionManager.activeDistroIds())
        distroOverviews = list
        isLoadingHome = false
        loadSizesInBackground(list, forceRefresh = forceSizeRefresh)
        return list
    }

    suspend fun resolvePendingTarget(
        target: PendingTerminalTarget,
        installed: List<DistroOverviewItem>,
        onStatus: (String) -> Unit
    ): Pair<InstalledDistro, String?>? {
        val bySession = target.sessionId?.let { ChrootSessionManager.findSessionById(it) }
        if (bySession != null) {
            return bySession.distro to bySession.sessionId
        }
        val dId = target.distroId ?: return null
        val distro = installed.firstOrNull { it.distro.id == dId }?.distro
            ?: ChrootManager.loadInstalledDistros().firstOrNull { it.id == dId }
            ?: run {
                Toast.makeText(context, "Distro not found", Toast.LENGTH_SHORT).show()
                return null
            }

        if (target.autoMount) {
            val statuses = ChrootManager.getMountStatuses(distro)
            if (statuses.any { !it.isMounted }) {
                onStatus("Mounting ${distro.name}...")
                val (ok, msg) = ChrootManager.mountAll(distro)
                if (!ok) {
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    return null
                }
            }
            val session = ChrootSessionManager.getOrCreateSessionForDistro(distro)
            if (!session.isRunning.value && session.exitCode.value == null) {
                session.start()
            }
            return distro to session.sessionId
        }

        val session = ChrootSessionManager.getOrCreateSessionForDistro(distro)
        if (!session.isRunning.value && session.exitCode.value == null) {
            session.start()
        }
        return distro to session.sessionId
    }

    suspend fun runRootCheckAndRoute(fromSplash: Boolean) {
        val startedAt = System.currentTimeMillis()
        if (fromSplash) {
            splashStatus = "Checking root access..."
        } else {
            isCheckingRoot = true
        }

        val status = RootManager.checkRootAccess()
        rootStatus = status
        isCheckingRoot = false

        if (status.granted) {
            if (fromSplash) {
                splashStatus = "Loading installed distros..."
            }
            val installed = refreshHomeDistros(forceSizeRefresh = false)

            // Keep splash visible briefly (~450ms total) for a clean, non-jarring transition
            if (fromSplash) {
                val elapsed = System.currentTimeMillis() - startedAt
                if (elapsed < 450L) {
                    delay(450L - elapsed)
                }
            }

            if (pendingOpenInstallProgress.value) {
                onConsumedPendingInstallProgress()
                route = AppRoute.Setup(canGoBack = true)
                return
            }

            val completedId = pendingOpenInstalledDistroId.value
            if (completedId != null) {
                onConsumedPendingInstalledDistroId()
                RootfsInstallManager.clearIfFinished()
                val match = if (completedId.isNotBlank()) {
                    installed.firstOrNull { it.distro.id == completedId }?.distro
                        ?: ChrootManager.loadInstalledDistros().firstOrNull { it.id == completedId }
                } else {
                    null
                }
                route = if (match != null) AppRoute.DistroDetail(match) else AppRoute.Home
                return
            }

            val target = pendingOpenTerminal.value
            val resolved = if (target != null) {
                resolvePendingTarget(target, installed) { msg ->
                    if (fromSplash) splashStatus = msg
                }
            } else {
                null
            }
            if (resolved != null) {
                onConsumedPendingOpen()
                route = AppRoute.Terminal(resolved.first, resolved.second)
            } else {
                if (target != null) onConsumedPendingOpen()
                route = AppRoute.Home
            }
        } else {
            if (fromSplash) {
                val elapsed = System.currentTimeMillis() - startedAt
                if (elapsed < 350L) {
                    delay(350L - elapsed)
                }
            }
            route = AppRoute.RootGate
        }
    }

    LaunchedEffect(Unit) {
        runRootCheckAndRoute(fromSplash = true)
    }

    // Automatic GitHub update check once per app session when Home is displayed
    LaunchedEffect(route) {
        if (route is AppRoute.Home && !hasAutoCheckedUpdate) {
            hasAutoCheckedUpdate = true
            if (TerminalPrefs.getAutoCheckUpdates(context)) {
                val installedVer = AppUpdateChecker.getInstalledVersionName(context)
                val result = AppUpdateChecker.checkForUpdate(installedVer)
                if (result is UpdateCheckResult.UpdateAvailable) {
                    availableUpdate = result.info
                }
            }
        }
    }

    LaunchedEffect(openInstallProgress, rootStatus?.granted, route) {
        if (!openInstallProgress) return@LaunchedEffect
        if (rootStatus?.granted != true) return@LaunchedEffect
        if (route is AppRoute.Splash) return@LaunchedEffect
        onConsumedPendingInstallProgress()
        route = AppRoute.Setup(canGoBack = true)
    }

    LaunchedEffect(openInstalledDistroId, rootStatus?.granted, route) {
        val targetId = openInstalledDistroId ?: return@LaunchedEffect
        if (rootStatus?.granted != true) return@LaunchedEffect
        if (route is AppRoute.Splash) return@LaunchedEffect
        onConsumedPendingInstalledDistroId()
        RootfsInstallManager.clearIfFinished()
        val refreshed = refreshHomeDistros(forceSizeRefresh = false)
        val match = if (targetId.isNotBlank()) {
            refreshed.firstOrNull { it.distro.id == targetId }?.distro
                ?: ChrootManager.loadInstalledDistros().firstOrNull { it.id == targetId }
        } else {
            null
        }
        route = if (match != null) AppRoute.DistroDetail(match) else AppRoute.Home
    }

    LaunchedEffect(completedDistro?.id, rootStatus?.granted) {
        val completed = completedDistro ?: return@LaunchedEffect
        if (rootStatus?.granted == true && lastNotifiedCompletedId != completed.id) {
            lastNotifiedCompletedId = completed.id
            RootfsInstallManager.consumeCompletedDistro()
            refreshHomeDistros(forceSizeRefresh = false)
            if (route !is AppRoute.Setup) {
                Toast.makeText(context, "${completed.name} installed!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(pendingTarget, rootStatus?.granted) {
        val target = pendingTarget ?: return@LaunchedEffect
        if (rootStatus?.granted != true) return@LaunchedEffect
        if (route is AppRoute.Splash) return@LaunchedEffect
        val resolved = resolvePendingTarget(target, distroOverviews) { msg ->
            shortcutBusyMessage = msg
        }
        shortcutBusyMessage = null
        if (resolved != null) {
            route = AppRoute.Terminal(resolved.first, resolved.second)
        }
        onConsumedPendingOpen()
    }

    BackHandler(enabled = route !is AppRoute.Splash && route !is AppRoute.RootGate && route !is AppRoute.Home) {
        when (val current = route) {
            is AppRoute.Terminal -> {
                if (current.distro.isHostShell) {
                    route = AppRoute.Home
                    scope.launch { refreshHomeDistros(forceSizeRefresh = false) }
                } else {
                    route = AppRoute.DistroDetail(current.distro)
                }
            }
            is AppRoute.VncViewer -> {
                homeSelectedTab = 1
                route = AppRoute.Home
                scope.launch { refreshHomeDistros(forceSizeRefresh = false) }
            }
            is AppRoute.DistroDetail -> {
                route = AppRoute.Home
                scope.launch { refreshHomeDistros(forceSizeRefresh = false) }
            }
            is AppRoute.Settings -> {
                route = AppRoute.Home
            }
            is AppRoute.Setup -> {
                if (current.canGoBack) {
                    val currentInstall = RootfsInstallManager.progress.value
                    if (currentInstall != null && !currentInstall.isRunning) {
                        RootfsInstallManager.clearIfFinished()
                    }
                    route = AppRoute.Home
                    scope.launch { refreshHomeDistros(forceSizeRefresh = false) }
                }
            }
            else -> Unit
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val current = route) {
            is AppRoute.Splash -> {
                SplashScreen(statusText = splashStatus)
            }

            is AppRoute.RootGate -> {
                RootGateScreen(
                    isChecking = isCheckingRoot,
                    rootStatus = rootStatus,
                    onRetryRoot = {
                        scope.launch { runRootCheckAndRoute(fromSplash = false) }
                    }
                )
            }

            is AppRoute.Setup -> {
                SetupScreen(
                    canNavigateBack = current.canGoBack,
                    onBack = {
                        route = AppRoute.Home
                        scope.launch { refreshHomeDistros(forceSizeRefresh = false) }
                    },
                    onInstallComplete = { _ ->
                        route = AppRoute.Home
                        scope.launch { refreshHomeDistros(forceSizeRefresh = false) }
                    }
                )
            }

            is AppRoute.Home -> {
                HomeScreen(
                    rootStatus = rootStatus ?: RootStatus(granted = true, suBinary = "su"),
                    distros = distroOverviews,
                    isLoading = isLoadingHome,
                    selectedTab = homeSelectedTab,
                    availableUpdate = availableUpdate,
                    onDismissUpdate = { availableUpdate = null },
                    onSelectTab = { tab ->
                        homeSelectedTab = tab
                        if (tab == 1) {
                            scope.launch { refreshHomeDistros(forceSizeRefresh = false) }
                        }
                    },
                    onRefresh = {
                        scope.launch { refreshHomeDistros(forceSizeRefresh = true) }
                    },
                    onAddDistro = {
                        if (!RootfsInstallManager.isRunning()) {
                            RootfsInstallManager.clearIfFinished()
                        }
                        route = AppRoute.Setup(canGoBack = true)
                    },
                    onOpenInstallProgress = {
                        route = AppRoute.Setup(canGoBack = true)
                    },
                    onCancelInstall = {
                        RootfsInstallManager.cancelInstall(context)
                    },
                    onDismissInstallStatus = {
                        RootfsInstallManager.clearIfFinished()
                    },
                    onOpenSettings = {
                        route = AppRoute.Settings
                    },
                    onSelectDistro = { selected ->
                        route = AppRoute.DistroDetail(selected)
                    },
                    onQuickOpenTerminal = { targetDistro ->
                        scope.launch {
                            val statuses = ChrootManager.getMountStatuses(targetDistro)
                            if (statuses.any { !it.isMounted }) {
                                shortcutBusyMessage = "Mounting ${targetDistro.name}..."
                                val (ok, msg) = ChrootManager.mountAll(targetDistro)
                                shortcutBusyMessage = null
                                if (!ok) {
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    return@launch
                                }
                                refreshHomeDistros(forceSizeRefresh = false)
                            }
                            val session = ChrootSessionManager.getOrCreateSessionForDistro(targetDistro)
                            if (!session.isRunning.value && session.exitCode.value == null) {
                                session.start()
                            }
                            route = AppRoute.Terminal(targetDistro, sessionId = session.sessionId)
                        }
                    },
                    onQuickToggleMount = { item ->
                        scope.launch {
                            val distro = item.distro
                            val result = if (item.isFullyMounted) {
                                shortcutBusyMessage = "Unmounting ${distro.name}..."
                                ChrootSessionManager.closeSessionsForDistro(distro.id)
                                ChrootManager.unmountAll(distro, killProcessesFirst = true)
                            } else {
                                shortcutBusyMessage = "Mounting ${distro.name}..."
                                ChrootManager.mountAll(distro)
                            }
                            shortcutBusyMessage = null
                            Toast.makeText(context, result.second, Toast.LENGTH_SHORT).show()
                            refreshHomeDistros(forceSizeRefresh = false)
                        }
                    },
                    onUnmountAllDistros = {
                        scope.launch {
                            val mounted = distroOverviews.filter { it.mountedCount > 0 }
                            if (mounted.isEmpty()) return@launch
                            shortcutBusyMessage = "Unmounting ${mounted.size} distro(s)..."
                            var okCount = 0
                            for (item in mounted) {
                                ChrootSessionManager.closeSessionsForDistro(item.distro.id)
                                val (ok, _) = ChrootManager.unmountAll(item.distro, killProcessesFirst = true)
                                if (ok) okCount++
                            }
                            shortcutBusyMessage = null
                            Toast.makeText(
                                context,
                                "Unmounted $okCount/${mounted.size} distro(s)",
                                Toast.LENGTH_SHORT
                            ).show()
                            refreshHomeDistros(forceSizeRefresh = false)
                        }
                    },
                    onOpenHostShell = {
                        val hostDistro = InstalledDistro.androidHostShell()
                        val session = ChrootSessionManager.getOrCreateSessionForDistro(hostDistro)
                        if (!session.isRunning.value && session.exitCode.value == null) {
                            session.start()
                        }
                        route = AppRoute.Terminal(hostDistro, sessionId = session.sessionId)
                    },
                    onResumeSession = { sess ->
                        route = AppRoute.Terminal(sess.distro, sessionId = sess.sessionId)
                    },
                    onCloseAllSessions = {
                        ChrootSessionManager.closeAllSessions()
                        Toast.makeText(context, "Closed all terminal sessions", Toast.LENGTH_SHORT).show()
                        scope.launch { refreshHomeDistros(forceSizeRefresh = false) }
                    },
                    onOpenVncViewer = { targetDistro ->
                        route = AppRoute.VncViewer(targetDistro)
                    },
                    onOpenCustomVnc = { host, port, password ->
                        val customDistro = InstalledDistro(
                            id = "custom_vnc",
                            name = "$host:$port",
                            distroType = "custom",
                            version = "VNC",
                            rootfsPath = "/",
                            badgeText = "VNC"
                        )
                        route = AppRoute.VncViewer(
                            distro = customDistro,
                            host = host,
                            port = port,
                            password = password,
                            audioEnabled = false,
                            audioPort = 0
                        )
                    },
                    onStartAndOpenVnc = { targetDistro ->
                        scope.launch {
                            val dm = context.resources.displayMetrics
                            val statuses = ChrootManager.getMountStatuses(targetDistro)
                            if (statuses.any { !it.isMounted }) {
                                shortcutBusyMessage = "Mounting ${targetDistro.name}..."
                                val (okM, msgM) = ChrootManager.mountAll(targetDistro)
                                if (!okM) {
                                    shortcutBusyMessage = null
                                    Toast.makeText(context, msgM, Toast.LENGTH_LONG).show()
                                    return@launch
                                }
                            }
                            shortcutBusyMessage = "Starting VNC :${targetDistro.vncConfig.displayNumber}..."
                            val (ok, msg) = ChrootManager.controlVncServer(
                                distro = targetDistro,
                                start = true,
                                screenWidthPx = dm.widthPixels,
                                screenHeightPx = dm.heightPixels
                            )
                            shortcutBusyMessage = null
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            refreshHomeDistros(forceSizeRefresh = false)
                            if (ok) {
                                route = AppRoute.VncViewer(targetDistro)
                            }
                        }
                    },
                    onStopVnc = { targetDistro ->
                        scope.launch {
                            shortcutBusyMessage = "Stopping VNC :${targetDistro.vncConfig.displayNumber}..."
                            val (_, msg) = ChrootManager.controlVncServer(targetDistro, start = false)
                            shortcutBusyMessage = null
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            refreshHomeDistros(forceSizeRefresh = false)
                        }
                    },
                    onSetupVncDesktop = { targetDistro, desktopEnv, password ->
                        scope.launch {
                            val statuses = ChrootManager.getMountStatuses(targetDistro)
                            if (statuses.any { !it.isMounted }) {
                                shortcutBusyMessage = "Mounting ${targetDistro.name}..."
                                val (okM, msgM) = ChrootManager.mountAll(targetDistro)
                                if (!okM) {
                                    shortcutBusyMessage = null
                                    Toast.makeText(context, msgM, Toast.LENGTH_LONG).show()
                                    return@launch
                                }
                            }
                            shortcutBusyMessage = "Preparing VNC desktop installer..."
                            val (updated, cmd) = ChrootManager.prepareVncDesktopSetupScript(
                                distro = targetDistro,
                                desktopEnv = desktopEnv,
                                password = password
                            )
                            shortcutBusyMessage = null
                            refreshHomeDistros(forceSizeRefresh = false)
                            val session = ChrootSessionManager.createNewSession(updated)
                            session.start()
                            route = AppRoute.Terminal(updated, sessionId = session.sessionId)
                            delay(700L)
                            session.writeText("$cmd\r")
                        }
                    },
                    onInstallVncAudio = { targetDistro ->
                        scope.launch {
                            val statuses = ChrootManager.getMountStatuses(targetDistro)
                            if (statuses.any { !it.isMounted }) {
                                shortcutBusyMessage = "Mounting ${targetDistro.name}..."
                                val (okM, msgM) = ChrootManager.mountAll(targetDistro)
                                if (!okM) {
                                    shortcutBusyMessage = null
                                    Toast.makeText(context, msgM, Toast.LENGTH_LONG).show()
                                    return@launch
                                }
                            }
                            shortcutBusyMessage = "Preparing PulseAudio installer..."
                            val cmd = ChrootManager.prepareAudioInstallScript(targetDistro)
                            shortcutBusyMessage = null
                            val session = ChrootSessionManager.createNewSession(targetDistro)
                            session.start()
                            route = AppRoute.Terminal(targetDistro, sessionId = session.sessionId)
                            delay(700L)
                            session.writeText("$cmd\r")
                        }
                    },
                    onSaveVncConfig = { targetDistro, newCfg ->
                        scope.launch {
                            shortcutBusyMessage = "Saving VNC settings..."
                            ChrootManager.updateVncConfig(targetDistro, newCfg, applyFilesNow = true)
                            shortcutBusyMessage = null
                            Toast.makeText(
                                context,
                                "Saved VNC settings (:${newCfg.displayNumber}, ${newCfg.resolution})",
                                Toast.LENGTH_SHORT
                            ).show()
                            refreshHomeDistros(forceSizeRefresh = false)
                        }
                    },
                    onEnableTermuxX11 = { targetDistro ->
                        scope.launch {
                            shortcutBusyMessage = "Configuring Termux-X11 bridge..."
                            val (_, res) = ChrootManager.enableTermuxX11Bridge(targetDistro)
                            shortcutBusyMessage = null
                            Toast.makeText(context, res.second, Toast.LENGTH_LONG).show()
                            refreshHomeDistros(forceSizeRefresh = false)
                        }
                    }
                )
            }

            is AppRoute.Settings -> {
                SettingsScreen(
                    rootStatus = rootStatus,
                    onBack = { route = AppRoute.Home }
                )
            }

            is AppRoute.DistroDetail -> {
                DistroDetailScreen(
                    distro = current.distro,
                    onBack = {
                        route = AppRoute.Home
                        scope.launch { refreshHomeDistros(forceSizeRefresh = false) }
                    },
                    onOpenChroot = { targetDistro ->
                        val session = ChrootSessionManager.getOrCreateSessionForDistro(targetDistro)
                        if (!session.isRunning.value && session.exitCode.value == null) {
                            session.start()
                        }
                        route = AppRoute.Terminal(targetDistro, sessionId = session.sessionId)
                    },
                    onRunCommandInTerminal = { targetDistro, cmd ->
                        val session = ChrootSessionManager.createNewSession(targetDistro)
                        session.start()
                        route = AppRoute.Terminal(targetDistro, sessionId = session.sessionId)
                        scope.launch {
                            delay(700L)
                            session.writeText("$cmd\r")
                        }
                    },
                    onDistroUpdated = { updated ->
                        route = AppRoute.DistroDetail(updated)
                    },
                    onDistroDeleted = {
                        scope.launch {
                            refreshHomeDistros(forceSizeRefresh = false)
                            route = AppRoute.Home
                        }
                    }
                )
            }

            is AppRoute.Terminal -> {
                TerminalScreen(
                    distro = current.distro,
                    initialSessionId = current.sessionId,
                    availableDistros = distroOverviews.map { it.distro },
                    onBack = {
                        if (current.distro.isHostShell) {
                            route = AppRoute.Home
                            scope.launch { refreshHomeDistros(forceSizeRefresh = false) }
                        } else {
                            route = AppRoute.DistroDetail(current.distro)
                        }
                    }
                )
            }

            is AppRoute.VncViewer -> {
                VncViewerScreen(
                    distro = current.distro,
                    host = current.host,
                    port = current.port,
                    password = current.password,
                    audioEnabled = current.audioEnabled,
                    audioPort = current.audioPort,
                    onBack = {
                        homeSelectedTab = 1
                        route = AppRoute.Home
                        scope.launch { refreshHomeDistros(forceSizeRefresh = false) }
                    }
                )
            }
        }

        ProcessingOverlay(
            visible = shortcutBusyMessage != null,
            message = shortcutBusyMessage.orEmpty()
        )

        // Android Share Sheet -> Save to Chroot Dialog
        val activeShare = sharePayload
        if (activeShare != null && rootStatus?.granted == true && route !is AppRoute.Splash) {
            val installedDistros = distroOverviews.map { it.distro }
            var selectedDistroId by remember(activeShare, installedDistros) {
                mutableStateOf(installedDistros.firstOrNull()?.id.orEmpty())
            }
            var targetDir by remember(activeShare) { mutableStateOf("/root") }

            AlertDialog(
                onDismissRequest = onConsumedPendingShare,
                title = { Text("Save to ChLinux") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (activeShare.streamUri != null) {
                            Text(
                                text = "File: ${activeShare.displayName ?: "shared_file"}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else if (!activeShare.sharedText.isNullOrBlank()) {
                            Text(
                                text = "Text: ${activeShare.sharedText.take(120)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (installedDistros.isEmpty()) {
                            Text(
                                text = "No installed Linux distros found. Install a distro first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            Text(
                                text = "Target Distro",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                installedDistros.forEach { d ->
                                    FilterChip(
                                        selected = selectedDistroId == d.id,
                                        onClick = { selectedDistroId = d.id },
                                        label = { Text(d.name) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = targetDir,
                                onValueChange = { targetDir = it },
                                label = { Text("Directory inside chroot") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val chosen = installedDistros.firstOrNull { it.id == selectedDistroId }
                            val payload = activeShare
                            val dir = targetDir
                            onConsumedPendingShare()
                            if (chosen != null) {
                                scope.launch {
                                    shortcutBusyMessage = "Saving to ${chosen.name}..."
                                    val (_, msg) = if (payload.streamUri != null) {
                                        ChrootManager.saveSharedUriToDistro(
                                            context = context,
                                            uri = payload.streamUri,
                                            displayName = payload.displayName ?: "shared_file",
                                            distro = chosen,
                                            targetDirInsideChroot = dir
                                        )
                                    } else {
                                        ChrootManager.saveSharedTextToDistro(
                                            context = context,
                                            text = payload.sharedText.orEmpty(),
                                            distro = chosen,
                                            targetDirInsideChroot = dir
                                        )
                                    }
                                    shortcutBusyMessage = null
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        enabled = installedDistros.isNotEmpty() && selectedDistroId.isNotBlank()
                    ) {
                        Text("Save")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onConsumedPendingShare) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}
