package com.desikcal.app.core.update

import com.desikcal.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

data class AppUpdateInfo(
    val latestVersion: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val releasePageUrl: String
)

/**
 * Checks GitHub Releases (100% free, no server needed) for a newer DesiKcal APK.
 */
@Singleton
class AppUpdateChecker @Inject constructor() {

    suspend fun checkForUpdate(): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        try {
            val apiUrl = "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest"
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DesiKcal-Android/${BuildConfig.VERSION_NAME}")
            }

            val code = conn.responseCode
            if (code == 404) {
                conn.disconnect()
                return@withContext Result.success(null)
            }
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext Result.failure(
                    IllegalStateException("Could not check updates (HTTP $code).")
                )
            }

            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()

            val json = JSONObject(body)
            val tagName = json.optString("tag_name").removePrefix("v").trim()
            if (tagName.isBlank()) {
                return@withContext Result.success(null)
            }

            if (!isNewerVersion(remote = tagName, current = BuildConfig.VERSION_NAME)) {
                return@withContext Result.success(null)
            }

            val releasePageUrl = json.optString(
                "html_url",
                "https://github.com/${BuildConfig.GITHUB_REPO}/releases/latest"
            )
            val assets = json.optJSONArray("assets") ?: JSONArray()
            var apkUrl = releasePageUrl
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url", releasePageUrl)
                    break
                }
            }

            val notes = json.optString("body").ifBlank {
                "A newer version of DesiKcal is available from GitHub."
            }

            Result.success(
                AppUpdateInfo(
                    latestVersion = tagName,
                    releaseNotes = notes,
                    downloadUrl = apkUrl,
                    releasePageUrl = releasePageUrl
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val cParts = current.split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }
}
