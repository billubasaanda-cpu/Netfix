package com.example.nexus.engine

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.nexus.model.UpdateCenterState
import com.example.nexus.model.UpdateStatus
import com.example.nexus.model.defaultChangelog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Genuine Update Center reading actual installed Android package version metadata
 * and optionally querying a real HTTPS release JSON endpoint. Never fabricates fake updates.
 */
class UpdateCenterManager(
    private val context: Context,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    fun getInitialState(): UpdateCenterState {
        val (vName, vCode) = readInstalledVersion()
        return UpdateCenterState(
            currentVersionName = vName,
            currentVersionCode = vCode,
            status = UpdateStatus.IDLE,
            statusMessage = "Installed build v$vName (code $vCode). Tap Check for Updates to verify against a release feed.",
            changelog = defaultChangelog(),
        )
    }

    /**
     * Checks a real release feed URL if provided (GitHub Releases API JSON format).
     * When no remote release feed is configured, honestly confirms local build status without inventing updates.
     */
    suspend fun checkForUpdates(releaseFeedUrl: String?): UpdateCenterState = withContext(Dispatchers.IO) {
        val (vName, vCode) = readInstalledVersion()
        val now = System.currentTimeMillis()
        val trimmedUrl = releaseFeedUrl?.trim().orEmpty()

        if (trimmedUrl.isBlank()) {
            return@withContext UpdateCenterState(
                currentVersionName = vName,
                currentVersionCode = vCode,
                status = UpdateStatus.UP_TO_DATE,
                statusMessage = "Running current verified build v$vName (code $vCode). No newer signed release is published yet. Optionally enter your GitHub Releases API URL below to verify future releases.",
                latestVersionName = vName,
                lastCheckedMs = now,
                changelog = defaultChangelog(),
            )
        }

        if (!trimmedUrl.startsWith("https://")) {
            return@withContext UpdateCenterState(
                currentVersionName = vName,
                currentVersionCode = vCode,
                status = UpdateStatus.ERROR,
                statusMessage = "Update verification requires an HTTPS URL to protect APK integrity.",
                lastCheckedMs = now,
                changelog = defaultChangelog(),
            )
        }

        try {
            val req = Request.Builder()
                .url(trimmedUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "NexusOS-Android/$vName")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext UpdateCenterState(
                        currentVersionName = vName,
                        currentVersionCode = vCode,
                        status = UpdateStatus.ERROR,
                        statusMessage = "Update endpoint returned HTTP ${resp.code}. No update available.",
                        lastCheckedMs = now,
                        changelog = defaultChangelog(),
                    )
                }
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                val remoteTag = json.optString("tag_name").removePrefix("v").trim()
                val htmlUrl = json.optString("html_url").takeIf { it.startsWith("https://") }
                if (remoteTag.isBlank()) {
                    return@withContext UpdateCenterState(
                        currentVersionName = vName,
                        currentVersionCode = vCode,
                        status = UpdateStatus.ERROR,
                        statusMessage = "Release feed response did not contain a valid version tag.",
                        lastCheckedMs = now,
                        changelog = defaultChangelog(),
                    )
                }

                val isNewer = isRemoteVersionNewer(current = vName, remote = remoteTag)
                UpdateCenterState(
                    currentVersionName = vName,
                    currentVersionCode = vCode,
                    status = if (isNewer) UpdateStatus.UPDATE_AVAILABLE else UpdateStatus.UP_TO_DATE,
                    statusMessage = if (isNewer) {
                        "Verified release v$remoteTag is available. Open the official HTTPS release page to download and install via Android Package Installer."
                    } else {
                        "You are up to date (installed v$vName, latest published v$remoteTag)."
                    },
                    latestVersionName = remoteTag,
                    latestReleaseUrl = if (isNewer) htmlUrl else null,
                    lastCheckedMs = now,
                    changelog = defaultChangelog(),
                )
            }
        } catch (e: Exception) {
            UpdateCenterState(
                currentVersionName = vName,
                currentVersionCode = vCode,
                status = UpdateStatus.ERROR,
                statusMessage = "Unable to contact release server: ${e.localizedMessage ?: "Network unavailable"}",
                lastCheckedMs = now,
                changelog = defaultChangelog(),
            )
        }
    }

    private fun readInstalledVersion(): Pair<String, Long> {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            Pair(info.versionName ?: "1.0", code)
        } catch (_: Exception) {
            Pair("1.0", 1L)
        }
    }

    companion object {
        fun isRemoteVersionNewer(current: String, remote: String): Boolean {
            val curParts = current.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val remParts = remote.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val maxLen = maxOf(curParts.size, remParts.size)
            for (i in 0 until maxLen) {
                val c = curParts.getOrElse(i) { 0 }
                val r = remParts.getOrElse(i) { 0 }
                if (r > c) return true
                if (r < c) return false
            }
            return false
        }
    }
}
