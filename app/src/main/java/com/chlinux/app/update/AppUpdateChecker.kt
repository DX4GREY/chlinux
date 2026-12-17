package com.chlinux.app.update

import android.content.Context
import com.chlinux.app.root.RootManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

data class ReleaseUpdateInfo(
    val latestTag: String,
    val releaseName: String,
    val releaseNotes: String,
    val releaseUrl: String,
    val apkDownloadUrl: String?,
    val sha256Url: String? = null
)

sealed class UpdateCheckResult {
    data class UpToDate(val currentTag: String) : UpdateCheckResult()
    data class UpdateAvailable(val info: ReleaseUpdateInfo) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object AppUpdateChecker {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/DX4GREY/chlinux/releases/latest"
    private const val FALLBACK_RELEASES_URL = "https://github.com/DX4GREY/chlinux/releases"

    fun getInstalledVersionName(context: Context): String {
        return runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "2.3.0" }
    }

    suspend fun checkForUpdate(installedVersion: String): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            try {
                val conn = openFollowingRedirects(LATEST_RELEASE_API, "ChLinux-Android/$installedVersion", acceptJson = true)
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val json = JSONObject(body)
                val latestTag = json.optString("tag_name").trim()
                val releaseName = json.optString("name").trim().ifBlank { "ChLinux $latestTag" }
                val releaseNotes = json.optString("body").trim()
                val htmlUrl = json.optString("html_url", FALLBACK_RELEASES_URL)

                var apkUrl: String? = null
                var shaUrl: String? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        val dl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                        if (apkUrl == null && name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = dl
                        } else if (shaUrl == null && name.endsWith(".sha256", ignoreCase = true)) {
                            shaUrl = dl
                        }
                    }
                }

                if (latestTag.isBlank()) {
                    return@withContext UpdateCheckResult.Error("No release tag found.")
                }

                if (compareSemVer(latestTag, installedVersion) > 0) {
                    UpdateCheckResult.UpdateAvailable(
                        ReleaseUpdateInfo(
                            latestTag = latestTag,
                            releaseName = releaseName,
                            releaseNotes = releaseNotes,
                            releaseUrl = htmlUrl,
                            apkDownloadUrl = apkUrl,
                            sha256Url = shaUrl
                        )
                    )
                } else {
                    UpdateCheckResult.UpToDate("v${installedVersion.trimStart('v', 'V')}")
                }
            } catch (t: Throwable) {
                UpdateCheckResult.Error("Update check failed: ${t.message ?: "Network error"}")
            }
        }

    /**
     * Downloads the release APK, verifies its SHA-256 checksum if published, and installs it
     * directly via root `pm install -r` (leaving all chroot distros intact).
     */
    suspend fun downloadAndInstallUpdate(
        context: Context,
        info: ReleaseUpdateInfo,
        onProgress: (stage: String, fraction: Float?) -> Unit
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val apkUrl = info.apkDownloadUrl
            ?: return@withContext false to "No APK asset attached to ${info.latestTag}"

        val apkFile = File(context.cacheDir, "chlinux-update-${info.latestTag}.apk")
        try {
            onProgress("Downloading ${info.latestTag}...", 0f)
            val conn = openFollowingRedirects(apkUrl, "ChLinux-Updater/${info.latestTag}")
            val total = conn.contentLengthLong
            var downloaded = 0L
            var lastEmit = 0L

            BufferedInputStream(conn.inputStream, 65536).use { inp ->
                FileOutputStream(apkFile).use { out ->
                    val buf = ByteArray(32768)
                    while (true) {
                        val n = inp.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        downloaded += n
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 120L) {
                            lastEmit = now
                            val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
                            val dlMb = String.format(Locale.US, "%.1f MB", downloaded / (1024.0 * 1024.0))
                            val totStr = if (total > 0L) " / ${String.format(Locale.US, "%.1f MB", total / (1024.0 * 1024.0))}" else ""
                            onProgress("Downloading $dlMb$totStr...", frac)
                        }
                    }
                    out.flush()
                }
            }
            conn.disconnect()

            // Verify SHA-256 checksum if .sha256 file is published in the GitHub release
            if (!info.sha256Url.isNullOrBlank()) {
                onProgress("Verifying SHA-256 checksum...", null)
                val expectedRaw = runCatching {
                    val sConn = openFollowingRedirects(info.sha256Url, "ChLinux-Updater")
                    sConn.inputStream.bufferedReader().use { it.readText() }.also { sConn.disconnect() }
                }.getOrNull().orEmpty()
                val expectedHash = expectedRaw.trim().split(Regex("\\s+")).firstOrNull()?.lowercase(Locale.US)
                if (!expectedHash.isNullOrBlank() && expectedHash.length == 64) {
                    val actualHash = computeSha256Hex(apkFile)
                    if (actualHash != expectedHash) {
                        return@withContext false to "SHA-256 checksum mismatch! Aborted for safety."
                    }
                }
            }

            onProgress("Installing ${info.latestTag} via root...", null)
            val tmpPath = "/data/local/tmp/chlinux-update.apk"
            val installCmd = """
                cp '${apkFile.absolutePath}' '$tmpPath' && chmod 644 '$tmpPath' && pm install -r '$tmpPath'
                rc=${'$'}?
                rm -f '$tmpPath'
                if [ "${'$'}rc" -eq 0 ]; then
                    cmd package compile -m speed -f com.chlinux.app >/dev/null 2>&1 || true
                fi
                exit "${'$'}rc"
            """.trimIndent()

            val res = RootManager.exec(installCmd, timeoutMs = 120_000L)
            if (res.isSuccess) {
                true to "Updated to ${info.latestTag} successfully!"
            } else {
                false to "Install failed: ${res.combinedOutput.take(220)}"
            }
        } catch (t: Throwable) {
            false to "Update failed: ${t.message ?: t::class.java.simpleName}"
        } finally {
            apkFile.delete()
        }
    }

    private fun openFollowingRedirects(
        urlStr: String,
        userAgent: String,
        acceptJson: Boolean = false,
        maxRedirects: Int = 6
    ): HttpURLConnection {
        var current = urlStr
        repeat(maxRedirects) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 12_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", userAgent)
                if (acceptJson) setRequestProperty("Accept", "application/vnd.github+json")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw RuntimeException("Redirect missing Location")
                current = URL(URL(current), loc).toString()
            } else {
                if (code !in 200..299) {
                    conn.disconnect()
                    throw RuntimeException("HTTP $code")
                }
                return conn
            }
        }
        throw RuntimeException("Too many redirects")
    }

    private fun computeSha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(32768)
            while (true) {
                val n = fis.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { String.format(Locale.US, "%02x", it.toInt() and 0xFF) }
    }

    fun compareSemVer(a: String, b: String): Int {
        val pa = a.trimStart('v', 'V').substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val pb = b.trimStart('v', 'V').substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(pa.size, pb.size)
        for (i in 0 until maxLen) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
