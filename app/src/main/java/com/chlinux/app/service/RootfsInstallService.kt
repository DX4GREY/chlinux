package com.chlinux.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.chlinux.app.MainActivity
import com.chlinux.app.R
import com.chlinux.app.distro.ChrootManager
import com.chlinux.app.distro.InstallCancelToken
import com.chlinux.app.distro.InstallProgress
import com.chlinux.app.distro.RootfsInstallManager
import com.chlinux.app.distro.RootfsInstallRequest
import com.chlinux.app.terminal.TerminalPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RootfsInstallService : Service() {

    private lateinit var notificationManager: NotificationManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var wakeLock: PowerManager.WakeLock? = null
    private var currentJob: Job? = null
    private var currentCancelToken: InstallCancelToken? = null
    private var activeRunId: Long = 0L
    @Volatile
    private var isInForeground: Boolean = false

    @Volatile
    private var lastNotifTimeMs: Long = 0L

    @Volatile
    private var lastNotifStage: String = ""

    @Volatile
    private var lastNotifPercent: Int = -2

    private val openProgressPendingIntent: PendingIntent by lazy {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_INSTALL_PROGRESS
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        PendingIntent.getActivity(
            this,
            REQ_CODE_OPEN_PROGRESS,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private val cancelInstallPendingIntent: PendingIntent by lazy {
        val cancelIntent = Intent(this, RootfsInstallService::class.java).apply {
            action = ACTION_CANCEL_INSTALL
        }
        PendingIntent.getService(
            this,
            REQ_CODE_CANCEL_INSTALL,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    override fun onCreate() {
        super.onCreate()
        TerminalPrefs.init(this)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannels()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_INSTALL -> handleStartInstall()
            ACTION_CANCEL_INSTALL -> handleCancelInstall()
            ACTION_REFRESH_NOTIFICATION -> handleRefreshNotification()
            else -> {
                if (currentJob?.isActive != true) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun handleStartInstall() {
        val pending = RootfsInstallManager.consumePendingRequest()
        if (pending == null) {
            if (currentJob?.isActive == true) {
                handleRefreshNotification()
            } else {
                // Always satisfy startForegroundService contract before stopping.
                val minimal = buildProgressNotification(
                    InstallProgress(
                        stage = "Preparing Installation",
                        detail = "Checking download status...",
                        progress = null,
                        targetName = "ChLinux"
                    )
                )
                startForegroundCompat(NOTIF_ID_PROGRESS, minimal)
                isInForeground = true
                stopForegroundCompat(removeNotification = true)
                stopSelf()
            }
            return
        }

        val (request, cancelToken) = pending
        notificationManager.cancel(NOTIF_ID_RESULT)

        val initialProgress = RootfsInstallManager.progress.value ?: InstallProgress(
            stage = "Starting Installation",
            detail = "Preparing ${request.displayName}...",
            progress = null,
            targetName = request.displayName
        )

        lastNotifTimeMs = System.currentTimeMillis()
        lastNotifStage = initialProgress.stage
        lastNotifPercent = percentOf(initialProgress.progress)
        startForegroundCompat(NOTIF_ID_PROGRESS, buildProgressNotification(initialProgress))
        isInForeground = true
        acquireWakeLock()

        val myRunId = ++activeRunId
        currentCancelToken = cancelToken

        currentJob = serviceScope.launch {
            var lastProgress: InstallProgress? = null
            val onProgress: (InstallProgress) -> Unit = { prog ->
                lastProgress = prog
                RootfsInstallManager.updateProgress(prog)
                maybePostProgressNotification(prog)
            }

            try {
                when (request) {
                    is RootfsInstallRequest.Catalog -> {
                        ChrootManager.installFromCatalog(
                            context = applicationContext,
                            item = request.item,
                            customName = request.customName,
                            onProgress = onProgress,
                            cancelToken = cancelToken
                        )
                    }

                    is RootfsInstallRequest.ContentUri -> {
                        ChrootManager.installFromContentUri(
                            context = applicationContext,
                            uri = request.uri,
                            fileNameHint = request.fileNameHint,
                            customName = request.customName,
                            onProgress = onProgress,
                            cancelToken = cancelToken
                        )
                    }

                    is RootfsInstallRequest.LocalOrUrl -> {
                        ChrootManager.installFromLocalOrCustomUrl(
                            context = applicationContext,
                            sourcePathOrUrl = request.sourcePathOrUrl,
                            customName = request.customName,
                            onProgress = onProgress,
                            cancelToken = cancelToken
                        )
                    }
                }
            } catch (_: CancellationException) {
                if (lastProgress?.isCancelled != true) {
                    val cancelled = InstallProgress(
                        stage = "Installation Cancelled",
                        detail = "Cancelled by user",
                        progress = null,
                        logLines = lastProgress?.logLines.orEmpty() + "-> Cancelled by user",
                        isCancelled = true,
                        targetName = request.displayName
                    )
                    lastProgress = cancelled
                    RootfsInstallManager.updateProgress(cancelled)
                }
            } finally {
                withContext(NonCancellable + Dispatchers.Main.immediate) {
                    RootfsInstallManager.markFinishedIfMatching(cancelToken)
                    if (activeRunId == myRunId) {
                        currentJob = null
                        currentCancelToken = null
                        releaseWakeLock()
                        stopForegroundCompat(removeNotification = true)

                        val finalProg = lastProgress ?: RootfsInstallManager.progress.value
                        when {
                            finalProg?.isComplete == true -> {
                                postResultNotification(finalProg)
                            }
                            finalProg?.isError == true -> {
                                postResultNotification(finalProg)
                            }
                            else -> {
                                notificationManager.cancel(NOTIF_ID_RESULT)
                            }
                        }
                        stopSelf()
                    }
                }
            }
        }
    }

    private fun handleCancelInstall() {
        currentCancelToken?.cancel()
        currentJob?.cancel()
        if (currentJob?.isActive != true) {
            releaseWakeLock()
            stopForegroundCompat(removeNotification = true)
            notificationManager.cancel(NOTIF_ID_RESULT)
            stopSelf()
        }
    }

    private fun handleRefreshNotification() {
        val current = RootfsInstallManager.progress.value
        if (current != null && current.isRunning && isInForeground) {
            lastNotifTimeMs = System.currentTimeMillis()
            lastNotifStage = current.stage
            lastNotifPercent = percentOf(current.progress)
            postNotificationSafely(NOTIF_ID_PROGRESS, buildProgressNotification(current))
        }
    }

    private fun percentOf(frac: Float?): Int {
        return if (frac != null) (frac * 100f).toInt().coerceIn(0, 100) else -1
    }

    private fun maybePostProgressNotification(prog: InstallProgress) {
        if (!prog.isRunning || !isInForeground) return
        val now = System.currentTimeMillis()
        val percent = percentOf(prog.progress)
        val stageChanged = prog.stage != lastNotifStage
        val hitFull = percent == 100 && lastNotifPercent != 100
        if (!stageChanged && !hitFull) {
            val elapsed = now - lastNotifTimeMs
            if (elapsed < PROGRESS_THROTTLE_MS) return
            if (percent == lastNotifPercent && elapsed < SAME_PERCENT_THROTTLE_MS) return
        }
        lastNotifTimeMs = now
        lastNotifStage = prog.stage
        lastNotifPercent = percent
        postNotificationSafely(NOTIF_ID_PROGRESS, buildProgressNotification(prog))
    }

    private fun postResultNotification(prog: InstallProgress) {
        val notification = buildResultNotification(prog)
        postNotificationSafely(NOTIF_ID_RESULT, notification)
    }

    private fun postNotificationSafely(id: Int, notification: Notification) {
        try {
            notificationManager.notify(id, notification)
        } catch (_: Throwable) {
        }
    }

    private fun buildProgressNotification(prog: InstallProgress): Notification {
        val target = prog.targetName.ifBlank { "Linux RootFS" }
        val title = "${prog.stage} • $target"
        val detail = prog.detail.ifBlank { "Working in background..." }
        val percent = percentOf(prog.progress)

        val builder = NotificationCompat.Builder(this, CHANNEL_ID_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setSubText(if (percent >= 0) "$percent%" else "ChLinux")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openProgressPendingIntent)
            .addAction(0, "Cancel", cancelInstallPendingIntent)

        if (percent >= 0) {
            builder.setProgress(100, percent, false)
        } else {
            builder.setProgress(0, 0, true)
        }

        return builder.build()
    }

    private fun buildResultNotification(prog: InstallProgress): Notification {
        val target = prog.targetName.ifBlank { prog.installedDistro?.name ?: "Linux RootFS" }
        if (prog.isComplete) {
            val openCompleteIntent = Intent(this, MainActivity::class.java).apply {
                action = ACTION_OPEN_INSTALL_COMPLETE
                prog.installedDistro?.id?.let { putExtra(EXTRA_DISTRO_ID, it) }
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPendingIntent = PendingIntent.getActivity(
                this,
                REQ_CODE_OPEN_COMPLETE,
                openCompleteIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val detail = prog.detail.ifBlank { "$target is ready to use." }
            return NotificationCompat.Builder(this, CHANNEL_ID_STATUS)
                .setSmallIcon(R.drawable.ic_stat_terminal)
                .setContentTitle("Installation Complete • $target")
                .setContentText(detail)
                .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(openPendingIntent)
                .build()
        }

        val openProgressIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_INSTALL_PROGRESS
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            REQ_CODE_OPEN_PROGRESS,
            openProgressIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val detail = prog.detail.ifBlank { "RootFS installation failed." }
        return NotificationCompat.Builder(this, CHANNEL_ID_STATUS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle("Installation Failed • $target")
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openPendingIntent)
            .build()
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val progressChannel = NotificationChannel(
                CHANNEL_ID_PROGRESS,
                "RootFS Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing progress notifications while downloading and installing Linux rootfs archives"
                setShowBadge(false)
            }
            val statusChannel = NotificationChannel(
                CHANNEL_ID_STATUS,
                "RootFS Install Status",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications when a rootfs installation finishes or fails"
                setShowBadge(true)
            }
            notificationManager.createNotificationChannel(progressChannel)
            notificationManager.createNotificationChannel(statusChannel)
        }
    }

    private fun startForegroundCompat(id: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(id, notification)
        }
    }

    private fun stopForegroundCompat(removeNotification: Boolean) {
        isInForeground = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(if (removeNotification) STOP_FOREGROUND_REMOVE else STOP_FOREGROUND_DETACH)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(removeNotification)
        }
    }

    private fun acquireWakeLock() {
        try {
            val existing = wakeLock
            if (existing != null && existing.isHeld) return
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "ChLinux:RootfsInstall"
            ).apply {
                setReferenceCounted(false)
                acquire(WAKELOCK_TIMEOUT_MS)
            }
        } catch (_: Throwable) {
        }
    }

    private fun releaseWakeLock() {
        val wl = wakeLock
        wakeLock = null
        if (wl != null) {
            try {
                if (wl.isHeld) wl.release()
            } catch (_: Throwable) {
            }
        }
    }

    override fun onDestroy() {
        currentCancelToken?.cancel()
        currentJob?.cancel()
        serviceScope.cancel()
        releaseWakeLock()
        isInForeground = false
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID_PROGRESS = "chlinux_rootfs_download_progress"
        const val CHANNEL_ID_STATUS = "chlinux_rootfs_download_status"

        const val ACTION_START_INSTALL = "com.chlinux.app.action.START_ROOTFS_INSTALL"
        const val ACTION_CANCEL_INSTALL = "com.chlinux.app.action.CANCEL_ROOTFS_INSTALL"
        const val ACTION_REFRESH_NOTIFICATION = "com.chlinux.app.action.REFRESH_INSTALL_NOTIFICATION"
        const val ACTION_OPEN_INSTALL_PROGRESS = "com.chlinux.app.action.OPEN_INSTALL_PROGRESS"
        const val ACTION_OPEN_INSTALL_COMPLETE = "com.chlinux.app.action.OPEN_INSTALL_COMPLETE"
        const val EXTRA_DISTRO_ID = "extra_distro_id"

        private const val NOTIF_ID_PROGRESS = 9101
        private const val NOTIF_ID_RESULT = 9102

        private const val REQ_CODE_OPEN_PROGRESS = 9111
        private const val REQ_CODE_CANCEL_INSTALL = 9112
        private const val REQ_CODE_OPEN_COMPLETE = 9113

        private const val PROGRESS_THROTTLE_MS = 1000L
        private const val SAME_PERCENT_THROTTLE_MS = 2000L
        private const val WAKELOCK_TIMEOUT_MS = 60L * 60L * 1000L

        fun refreshNotification(context: Context) {
            if (!RootfsInstallManager.isRunning()) return
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, RootfsInstallService::class.java).apply {
                action = ACTION_REFRESH_NOTIFICATION
            }
            try {
                appCtx.startService(intent)
            } catch (_: Throwable) {
            }
        }
    }
}
