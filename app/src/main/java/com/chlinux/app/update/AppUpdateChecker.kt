package com.chlinux.app.update

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseUpdateInfo(
    val latestTag: String,
    val releaseName: String,
    val releaseNotes: String,
    val releaseUrl: String,
    val apkDownloadUrl: String?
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
                val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "ChLinux-Android/$installedVersion")
                }
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    conn.disconnect()
                    return@withContext UpdateCheckResult.Error("GitHub API returned HTTP $code")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val json = JSONObject(body)
                val latestTag = json.optString("tag_name").trim()
                val releaseName = json.optString("name").trim().ifBlank { "ChLinux $latestTag" }
                val releaseNotes = json.optString("body").trim()
                val htmlUrl = json.optString("html_url", FALLBACK_RELEASES_URL)

                var apkUrl: String? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                            break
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
                            apkDownloadUrl = apkUrl
                        )
                    )
                } else {
                    UpdateCheckResult.UpToDate("v${installedVersion.trimStart('v', 'V')}")
                }
            } catch (t: Throwable) {
                UpdateCheckResult.Error("Update check failed: ${t.message ?: "Network error"}")
            }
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
