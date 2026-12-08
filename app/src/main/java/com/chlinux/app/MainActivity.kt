package com.chlinux.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.chlinux.app.distro.ChrootManager
import com.chlinux.app.distro.DistroOverviewItem
import com.chlinux.app.distro.InstalledDistro
import com.chlinux.app.root.RootManager
import com.chlinux.app.root.RootStatus
import com.chlinux.app.service.ChrootTerminalService
import com.chlinux.app.terminal.ChrootSessionManager
import com.chlinux.app.terminal.TerminalPrefs
import com.chlinux.app.ui.components.ProcessingOverlay
import com.chlinux.app.ui.components.SplashScreen
import com.chlinux.app.ui.screens.DistroDetailScreen
import com.chlinux.app.ui.screens.HomeScreen
import com.chlinux.app.ui.screens.RootGateScreen
import com.chlinux.app.ui.screens.SetupScreen
import com.chlinux.app.ui.screens.TerminalScreen
import com.chlinux.app.ui.theme.ChLinuxTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private data class PendingTerminalTarget(
    val sessionId: String?,
    val distroId: String?,
    val autoMount: Boolean = false
)

private sealed class AppRoute {
    data object Splash : AppRoute()
    data object RootGate : AppRoute()
    data class Setup(val canGoBack: Boolean) : AppRoute()
    data object Home : AppRoute()
    data class DistroDetail(val distro: InstalledDistro) : AppRoute()
    data class Terminal(val distro: InstalledDistro, val sessionId: String? = null) : AppRoute()
}

class MainActivity : ComponentActivity() {

    companion object {
        const val ACTION_LAUNCH_DISTRO_SHORTCUT = "com.chlinux.app.action.LAUNCH_DISTRO_SHORTCUT"
        const val EXTRA_SHORTCUT_DISTRO_ID = "extra_shortcut_distro_id"
    }

    private val pendingOpenTerminal = MutableStateFlow<PendingTerminalTarget?>(null)

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            ChrootTerminalService.sync(this)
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
            val themeMode by TerminalPrefs.themeMode.collectAsState()
            ChLinuxTheme(themeMode = themeMode) {
                ChLinuxApp(
                    pendingOpenTerminal = pendingOpenTerminal,
                    onConsumedPendingOpen = { pendingOpenTerminal.value = null }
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
    onConsumedPendingOpen: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var route by remember { mutableStateOf<AppRoute>(AppRoute.Splash) }
    var splashStatus by remember { mutableStateOf("Checking root access...") }
    var shortcutBusyMessage by remember { mutableStateOf<String?>(null) }
    var isCheckingRoot by remember { mutableStateOf(false) }
    var rootStatus by remember { mutableStateOf<RootStatus?>(null) }

    var distroOverviews by remember { mutableStateOf<List<DistroOverviewItem>>(emptyList()) }
    var isLoadingHome by remember { mutableStateOf(false) }

    val pendingTarget by pendingOpenTerminal.collectAsState()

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
            is AppRoute.DistroDetail -> {
                route = AppRoute.Home
                scope.launch { refreshHomeDistros(forceSizeRefresh = false) }
            }
            is AppRoute.Setup -> {
                if (current.canGoBack) {
                    route = AppRoute.Home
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
                    onRefresh = {
                        scope.launch { refreshHomeDistros(forceSizeRefresh = true) }
                    },
                    onAddDistro = {
                        route = AppRoute.Setup(canGoBack = true)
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
                    }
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
        }

        ProcessingOverlay(
            visible = shortcutBusyMessage != null,
            message = shortcutBusyMessage.orEmpty()
        )
    }
}
