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
import androidx.core.content.ContextCompat
import com.chlinux.app.MainActivity
import com.chlinux.app.R
import com.chlinux.app.terminal.ChrootSessionManager
import com.chlinux.app.terminal.PtySession
import java.util.concurrent.ConcurrentHashMap

class ChrootTerminalService : Service() {

    private lateinit var notificationManager: NotificationManager
    private var foregroundNotifId: Int? = null
    private val activeNotifIds = ConcurrentHashMap<String, Int>()
    private val wakeLocks = ConcurrentHashMap<String, PowerManager.WakeLock>()

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_EXIT_SESSION -> {
                val sessionId = intent.getStringExtra(EXTRA_SESSION_ID)
                if (!sessionId.isNullOrBlank()) {
                    releaseWakeLock(sessionId)
                    ChrootSessionManager.closeSessionById(sessionId, notifyService = false)
                    cancelSessionNotification(sessionId)
                }
                syncAllNotificationsOrStop()
            }

            ACTION_TOGGLE_WAKELOCK -> {
                val sessionId = intent.getStringExtra(EXTRA_SESSION_ID)
                if (!sessionId.isNullOrBlank()) {
                    toggleWakeLock(sessionId)
                }
                syncAllNotificationsOrStop()
            }

            ACTION_SYNC_SESSIONS, null -> {
                syncAllNotificationsOrStop()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        wakeLocks.values.forEach { wl ->
            try {
                if (wl.isHeld) wl.release()
            } catch (_: Throwable) {
            }
        }
        wakeLocks.clear()
        ChrootSessionManager.updateWakeLockHolders(emptySet())
        activeNotifIds.values.forEach { id ->
            notificationManager.cancel(id)
        }
        activeNotifIds.clear()
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ChLinux Terminal Sessions",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active notifications per chroot terminal session with Exit and WakeLock actions"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun notifIdFor(sessionId: String): Int {
        return activeNotifIds.computeIfAbsent(sessionId) {
            BASE_NOTIF_ID + (sessionId.hashCode() and 0x0FFF)
        }
    }

    private fun toggleWakeLock(sessionId: String) {
        val existing = wakeLocks[sessionId]
        if (existing != null && existing.isHeld) {
            releaseWakeLock(sessionId)
        } else {
            acquireWakeLock(sessionId)
        }
    }

    private fun acquireWakeLock(sessionId: String) {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val existing = wakeLocks[sessionId]
            if (existing != null && existing.isHeld) return
            val wl = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "ChLinux:Session:$sessionId"
            ).apply {
                setReferenceCounted(false)
                acquire()
            }
            wakeLocks[sessionId] = wl
            ChrootSessionManager.updateWakeLockHolders(wakeLocks.keys.toSet())
        } catch (_: Throwable) {
        }
    }

    private fun releaseWakeLock(sessionId: String) {
        val wl = wakeLocks.remove(sessionId)
        if (wl != null) {
            try {
                if (wl.isHeld) wl.release()
            } catch (_: Throwable) {
            }
        }
        ChrootSessionManager.updateWakeLockHolders(wakeLocks.keys.toSet())
    }

    private fun cancelSessionNotification(sessionId: String) {
        val id = activeNotifIds.remove(sessionId) ?: return
        if (id != foregroundNotifId) {
            notificationManager.cancel(id)
        }
    }

    private fun syncAllNotificationsOrStop() {
        val runningSessions = ChrootSessionManager.runningSessions()
        val runningIds = runningSessions.map { it.sessionId }.toSet()

        wakeLocks.keys.toList().forEach { sid ->
            if (sid !in runningIds) {
                releaseWakeLock(sid)
            }
        }

        val staleEntries = activeNotifIds.entries.filter { it.key !in runningIds }
        for ((sid, notifId) in staleEntries) {
            activeNotifIds.remove(sid)
            if (notifId != foregroundNotifId) {
                notificationManager.cancel(notifId)
            }
        }

        if (runningSessions.isEmpty()) {
            foregroundNotifId = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            stopSelf()
            return
        }

        val anchorSession = runningSessions.firstOrNull { activeNotifIds[it.sessionId] == foregroundNotifId }
            ?: runningSessions.first()
        val anchorNotifId = notifIdFor(anchorSession.sessionId)
        val oldForegroundId = foregroundNotifId

        startForegroundCompat(anchorNotifId, buildSessionNotification(anchorSession))
        foregroundNotifId = anchorNotifId

        if (oldForegroundId != null && oldForegroundId != anchorNotifId && oldForegroundId !in activeNotifIds.values) {
            notificationManager.cancel(oldForegroundId)
        }

        for (session in runningSessions) {
            val id = notifIdFor(session.sessionId)
            if (id != anchorNotifId) {
                notificationManager.notify(id, buildSessionNotification(session))
            }
        }
    }

    private fun startForegroundCompat(id: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(id, notification)
        }
    }

    private fun buildSessionNotification(session: PtySession): Notification {
        val sid = session.sessionId
        val distro = session.distro
        val hasWakeLock = wakeLocks[sid]?.isHeld == true
        val reqCodeBase = (sid.hashCode() and 0x0FFF) * 10

        val openIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_TERMINAL
            putExtra(EXTRA_SESSION_ID, sid)
            putExtra(EXTRA_DISTRO_ID, distro.id)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            reqCodeBase + 1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val exitIntent = Intent(this, ChrootTerminalService::class.java).apply {
            action = ACTION_EXIT_SESSION
            putExtra(EXTRA_SESSION_ID, sid)
        }
        val exitPendingIntent = PendingIntent.getService(
            this,
            reqCodeBase + 2,
            exitIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wakeLockIntent = Intent(this, ChrootTerminalService::class.java).apply {
            action = ACTION_TOGGLE_WAKELOCK
            putExtra(EXTRA_SESSION_ID, sid)
        }
        val wakeLockPendingIntent = PendingIntent.getService(
            this,
            reqCodeBase + 3,
            wakeLockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wakeLockActionLabel = if (hasWakeLock) "Release WakeLock" else "Acquire WakeLock"
        val statusText = if (hasWakeLock) {
            "${distro.rootfsPath} • WakeLock Active"
        } else {
            "${distro.rootfsPath} • Chroot Running"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_terminal)
            .setContentTitle("ChLinux • ${distro.name} #${session.sessionIndex}")
            .setContentText(statusText)
            .setSubText(if (hasWakeLock) "WakeLock ON" else "Session #${session.sessionIndex}")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPendingIntent)
            .addAction(0, wakeLockActionLabel, wakeLockPendingIntent)
            .addAction(0, "Exit", exitPendingIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "chlinux_terminal_sessions"
        const val ACTION_SYNC_SESSIONS = "com.chlinux.app.action.SYNC_SESSIONS"
        const val ACTION_EXIT_SESSION = "com.chlinux.app.action.EXIT_SESSION"
        const val ACTION_TOGGLE_WAKELOCK = "com.chlinux.app.action.TOGGLE_WAKELOCK"
        const val ACTION_OPEN_TERMINAL = "com.chlinux.app.action.OPEN_TERMINAL"
        const val EXTRA_SESSION_ID = "extra_session_id"
        const val EXTRA_DISTRO_ID = "extra_distro_id"

        private const val BASE_NOTIF_ID = 4100

        fun sync(context: Context) {
            val appCtx = context.applicationContext
            val hasRunning = ChrootSessionManager.runningSessions().isNotEmpty()
            val intent = Intent(appCtx, ChrootTerminalService::class.java).apply {
                action = ACTION_SYNC_SESSIONS
            }
            try {
                if (hasRunning) {
                    ContextCompat.startForegroundService(appCtx, intent)
                } else {
                    appCtx.startService(intent)
                }
            } catch (_: Throwable) {
            }
        }

        fun toggleWakeLock(context: Context, sessionId: String) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, ChrootTerminalService::class.java).apply {
                action = ACTION_TOGGLE_WAKELOCK
                putExtra(EXTRA_SESSION_ID, sessionId)
            }
            try {
                ContextCompat.startForegroundService(appCtx, intent)
            } catch (_: Throwable) {
            }
        }
    }
}
