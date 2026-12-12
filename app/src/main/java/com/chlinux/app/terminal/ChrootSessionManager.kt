package com.chlinux.app.terminal

import android.content.Context
import com.chlinux.app.distro.InstalledDistro
import com.chlinux.app.service.ChrootTerminalService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

object ChrootSessionManager {
    private val lock = Any()
    private val sessionList = mutableListOf<PtySession>()
    private val distroCounters = mutableMapOf<String, Int>()
    private val globalSeq = AtomicInteger(0)

    @Volatile
    private var appContext: Context? = null

    private val _sessions = MutableStateFlow<List<PtySession>>(emptyList())
    val sessions: StateFlow<List<PtySession>> = _sessions.asStateFlow()

    private val _wakeLockHolders = MutableStateFlow<Set<String>>(emptySet())
    val wakeLockHolders: StateFlow<Set<String>> = _wakeLockHolders.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun updateWakeLockHolders(sessionIds: Set<String>) {
        _wakeLockHolders.value = sessionIds
    }

    private fun publishAndSync() {
        val snapshot = synchronized(lock) { sessionList.toList() }
        _sessions.value = snapshot
        appContext?.let { ChrootTerminalService.sync(it) }
    }

    /**
     * Returns an existing running session for [distro], or creates a new one if none exists.
     */
    fun getOrCreateSessionForDistro(distro: InstalledDistro): PtySession {
        synchronized(lock) {
            val existing = sessionList.firstOrNull { it.distro.id == distro.id && it.isRunning.value }
            if (existing != null) return existing
        }
        return createNewSession(distro)
    }

    /**
     * Always creates a brand new multi-session tab for [distro].
     */
    fun createNewSession(distro: InstalledDistro): PtySession {
        val ctx = appContext
        val scrollback = ctx?.let { TerminalPrefs.getScrollbackLines(it) }
            ?: TerminalPrefs.DEFAULT_SCROLLBACK_LINES
        val autoWakeLock = ctx?.let { TerminalPrefs.getAutoAcquireWakeLock(it) } ?: false

        val created = synchronized(lock) {
            val nextIdx = (distroCounters[distro.id] ?: 0) + 1
            distroCounters[distro.id] = nextIdx
            val sid = "${distro.id}-${globalSeq.incrementAndGet()}"
            val session = PtySession(
                sessionId = sid,
                sessionIndex = nextIdx,
                distro = distro,
                maxScrollback = scrollback,
                onStateChanged = { publishAndSync() },
                onSessionExited = { exitedId -> removeExitedSession(exitedId) }
            )
            sessionList.add(session)
            session
        }
        publishAndSync()
        if (autoWakeLock && ctx != null) {
            ChrootTerminalService.toggleWakeLock(ctx, created.sessionId)
        }
        return created
    }

    private fun removeExitedSession(sessionId: String) {
        val removed = synchronized(lock) {
            val idx = sessionList.indexOfFirst { it.sessionId == sessionId }
            if (idx >= 0) sessionList.removeAt(idx) else null
        }
        if (removed != null) {
            publishAndSync()
        }
    }

    fun closeSessionById(sessionId: String, notifyService: Boolean = true) {
        val removed = synchronized(lock) {
            val idx = sessionList.indexOfFirst { it.sessionId == sessionId }
            if (idx >= 0) sessionList.removeAt(idx) else null
        }
        removed?.close()
        val snapshot = synchronized(lock) { sessionList.toList() }
        _sessions.value = snapshot
        if (notifyService) {
            appContext?.let { ChrootTerminalService.sync(it) }
        }
    }

    /**
     * Closes ALL active sessions belonging to [distroId] (used before unmounting/deleting a distro).
     */
    fun closeSessionsForDistro(distroId: String) {
        val toClose = synchronized(lock) {
            val matching = sessionList.filter { it.distro.id == distroId }
            sessionList.removeAll { it.distro.id == distroId }
            matching
        }
        toClose.forEach { it.close() }
        publishAndSync()
    }

    /**
     * Closes ALL active sessions across all distros and host root shells.
     */
    fun closeAllSessions() {
        val toClose = synchronized(lock) {
            val all = sessionList.toList()
            sessionList.clear()
            all
        }
        toClose.forEach { it.close() }
        publishAndSync()
    }

    fun findSessionById(sessionId: String): PtySession? {
        return synchronized(lock) {
            sessionList.firstOrNull { it.sessionId == sessionId }
        }
    }

    fun runningSessions(): List<PtySession> {
        return synchronized(lock) {
            sessionList.filter { it.isRunning.value }
        }
    }

    fun activeDistroIds(): Set<String> {
        return synchronized(lock) {
            sessionList.filter { it.isRunning.value }.map { it.distro.id }.toSet()
        }
    }
}
