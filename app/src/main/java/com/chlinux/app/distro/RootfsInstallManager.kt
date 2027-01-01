package com.chlinux.app.distro

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.core.content.ContextCompat
import com.chlinux.app.service.RootfsInstallService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

class InstallCancelToken {
    private val cancelled = AtomicBoolean(false)
    private val lock = Any()
    private val abortActions = mutableListOf<() -> Unit>()

    val isCancelled: Boolean
        get() = cancelled.get()

    fun throwIfCancelled() {
        if (cancelled.get()) {
            throw CancellationException("Installation cancelled by user")
        }
    }

    fun registerAbort(action: () -> Unit): () -> Unit {
        val runImmediately: Boolean
        synchronized(lock) {
            if (cancelled.get()) {
                runImmediately = true
            } else {
                runImmediately = false
                abortActions.add(action)
            }
        }
        if (runImmediately) {
            runAbortSafely(action)
            return {}
        }
        return {
            synchronized(lock) {
                abortActions.remove(action)
            }
        }
    }

    fun cancel() {
        if (!cancelled.compareAndSet(false, true)) return
        val actions = synchronized(lock) {
            val copy = abortActions.toList()
            abortActions.clear()
            copy
        }
        if (actions.isEmpty()) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Thread {
                actions.forEach { runAbortSafely(it) }
            }.apply {
                isDaemon = true
                name = "ChLinux-InstallCancel"
                start()
            }
        } else {
            actions.forEach { runAbortSafely(it) }
        }
    }

    private fun runAbortSafely(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Thread {
                try {
                    action()
                } catch (_: Throwable) {
                }
            }.apply {
                isDaemon = true
                name = "ChLinux-InstallAbort"
                start()
            }
        } else {
            try {
                action()
            } catch (_: Throwable) {
            }
        }
    }
}

sealed class RootfsInstallRequest {
    abstract val displayName: String

    data class Catalog(
        val item: DistroCatalogItem,
        val customName: String
    ) : RootfsInstallRequest() {
        override val displayName: String
            get() = customName.trim().ifBlank { item.name }
    }

    data class ContentUri(
        val uri: Uri,
        val fileNameHint: String,
        val customName: String
    ) : RootfsInstallRequest() {
        override val displayName: String
            get() = customName.trim().ifBlank {
                stripArchiveSuffix(fileNameHint).ifBlank { "Custom Linux" }
            }
    }

    data class LocalOrUrl(
        val sourcePathOrUrl: String,
        val customName: String
    ) : RootfsInstallRequest() {
        override val displayName: String
            get() = customName.trim().ifBlank { "Custom Linux" }
    }

    companion object {
        fun stripArchiveSuffix(fileName: String): String {
            return fileName.trim()
                .removeSuffix(".tar.zst")
                .removeSuffix(".tar.xz")
                .removeSuffix(".tar.gz")
                .removeSuffix(".tar.bz2")
                .removeSuffix(".tgz")
                .removeSuffix(".txz")
                .removeSuffix(".tzst")
                .removeSuffix(".tar")
        }
    }
}

enum class InstallBannerMode {
    NONE,
    RUNNING,
    ERROR
}

object RootfsInstallManager {
    private val lock = Any()

    private val _progress = MutableStateFlow<InstallProgress?>(null)
    val progress: StateFlow<InstallProgress?> = _progress.asStateFlow()

    private val _bannerMode = MutableStateFlow(InstallBannerMode.NONE)
    val bannerMode: StateFlow<InstallBannerMode> = _bannerMode.asStateFlow()

    private val _completedDistro = MutableStateFlow<InstalledDistro?>(null)
    val completedDistro: StateFlow<InstalledDistro?> = _completedDistro.asStateFlow()

    private var pendingRequest: RootfsInstallRequest? = null
    private var activeCancelToken: InstallCancelToken? = null
    private var running = false

    fun isRunning(): Boolean = synchronized(lock) { running }

    fun startCatalogInstall(
        context: Context,
        item: DistroCatalogItem,
        customName: String
    ): Boolean {
        return startInstall(context, RootfsInstallRequest.Catalog(item, customName))
    }

    fun startContentUriInstall(
        context: Context,
        uri: Uri,
        fileNameHint: String,
        customName: String
    ): Boolean {
        return startInstall(context, RootfsInstallRequest.ContentUri(uri, fileNameHint, customName))
    }

    fun startLocalOrUrlInstall(
        context: Context,
        sourcePathOrUrl: String,
        customName: String
    ): Boolean {
        return startInstall(context, RootfsInstallRequest.LocalOrUrl(sourcePathOrUrl, customName))
    }

    private fun startInstall(context: Context, request: RootfsInstallRequest): Boolean {
        val token = InstallCancelToken()
        val initialProgress = when (request) {
            is RootfsInstallRequest.Catalog -> InstallProgress(
                stage = "Starting Installation",
                detail = "Preparing ${request.displayName}...",
                progress = null,
                logLines = listOf("-> Starting installation of ${request.displayName}"),
                targetName = request.displayName
            )

            is RootfsInstallRequest.ContentUri -> InstallProgress(
                stage = "Starting Import",
                detail = request.fileNameHint.ifBlank { request.displayName },
                progress = null,
                logLines = listOf("-> Starting custom rootfs import: ${request.fileNameHint.ifBlank { request.displayName }}"),
                targetName = request.displayName
            )

            is RootfsInstallRequest.LocalOrUrl -> InstallProgress(
                stage = "Starting Import",
                detail = request.sourcePathOrUrl.trim(),
                progress = null,
                logLines = listOf("-> Starting custom rootfs import: ${request.sourcePathOrUrl.trim()}"),
                targetName = request.displayName
            )
        }

        synchronized(lock) {
            if (running) return false
            running = true
            pendingRequest = request
            activeCancelToken = token
        }
        _completedDistro.value = null
        _progress.value = initialProgress
        _bannerMode.value = InstallBannerMode.RUNNING

        val appCtx = context.applicationContext
        val intent = Intent(appCtx, RootfsInstallService::class.java).apply {
            action = RootfsInstallService.ACTION_START_INSTALL
            if (request is RootfsInstallRequest.ContentUri) {
                data = request.uri
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        return try {
            ContextCompat.startForegroundService(appCtx, intent)
            true
        } catch (t: Throwable) {
            synchronized(lock) {
                if (activeCancelToken === token) {
                    pendingRequest = null
                    activeCancelToken = null
                    running = false
                }
            }
            val errMsg = t.message ?: t::class.java.simpleName
            _progress.value = initialProgress.copy(
                stage = "Installation Failed",
                detail = "Failed to start background service: $errMsg",
                progress = null,
                logLines = initialProgress.logLines + "!! ERROR: Failed to start background service: $errMsg",
                isError = true
            )
            _bannerMode.value = InstallBannerMode.ERROR
            false
        }
    }

    fun consumePendingRequest(): Pair<RootfsInstallRequest, InstallCancelToken>? {
        return synchronized(lock) {
            val req = pendingRequest ?: return@synchronized null
            val token = activeCancelToken ?: InstallCancelToken().also { activeCancelToken = it }
            pendingRequest = null
            req to token
        }
    }

    fun updateProgress(progress: InstallProgress) {
        _progress.value = progress
        _bannerMode.value = when {
            progress.isRunning -> InstallBannerMode.RUNNING
            progress.isError -> InstallBannerMode.ERROR
            else -> InstallBannerMode.NONE
        }
        if (progress.isComplete && progress.installedDistro != null) {
            _completedDistro.value = progress.installedDistro
        }
    }

    fun consumeCompletedDistro() {
        _completedDistro.value = null
    }

    fun markFinishedIfMatching(token: InstallCancelToken) {
        synchronized(lock) {
            if (activeCancelToken === token) {
                pendingRequest = null
                activeCancelToken = null
                running = false
            }
        }
    }

    fun cancelInstall(context: Context) {
        val token = synchronized(lock) { activeCancelToken }
        token?.cancel()

        val current = _progress.value
        if (current != null && current.isRunning) {
            _progress.value = current.copy(
                stage = "Cancelling...",
                detail = "Stopping download and cleaning up..."
            )
        }

        val appCtx = context.applicationContext
        val intent = Intent(appCtx, RootfsInstallService::class.java).apply {
            action = RootfsInstallService.ACTION_CANCEL_INSTALL
        }
        try {
            appCtx.startService(intent)
        } catch (_: Throwable) {
        }
    }

    fun clearIfFinished() {
        val current = _progress.value
        if (current != null && !current.isRunning) {
            _progress.value = null
            _bannerMode.value = InstallBannerMode.NONE
        }
    }
}
