package com.zeus.tv.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String,
    val apkSizeBytes: Long
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: UpdateInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data object Failed : UpdateCheckResult
}

class UpdateChecker(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun checkForUpdate(
        context: Context,
        repoOwner: String,
        repoName: String
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://api.github.com/repos/$repoOwner/$repoName/releases/latest")
                .header("User-Agent", "ZeusTv-App")
                .header("Accept", "application/vnd.github+json")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext UpdateCheckResult.Failed
                val body = response.body?.string() ?: return@withContext UpdateCheckResult.Failed
                val release = runCatching {
                    json.decodeFromString(GitHubRelease.serializer(), body)
                }.getOrNull() ?: return@withContext UpdateCheckResult.Failed
                if (release.draft || release.prerelease) return@withContext UpdateCheckResult.UpToDate

                val currentVersion = currentVersionName(context) ?: return@withContext UpdateCheckResult.Failed
                if (!isNewerVersion(release.tagName, currentVersion)) {
                    return@withContext UpdateCheckResult.UpToDate
                }

                val apkAsset = release.assets.firstOrNull { asset ->
                    asset.name.endsWith(".apk", ignoreCase = true) &&
                        !asset.name.contains("debug", ignoreCase = true)
                } ?: release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    ?: return@withContext UpdateCheckResult.Failed

                val apkUrl = apkAsset.browserDownloadUrl.takeIf(String::isNotBlank)
                    ?: return@withContext UpdateCheckResult.Failed

                UpdateCheckResult.UpdateAvailable(
                    UpdateInfo(
                        versionName = release.tagName.trim().removePrefix("v").removePrefix("V"),
                        apkUrl = apkUrl,
                        releaseNotes = release.body.orEmpty(),
                        apkSizeBytes = apkAsset.size
                    )
                )
            }
        } catch (_: Exception) {
            UpdateCheckResult.Failed
        }
    }

    @Suppress("DEPRECATION")
    private fun currentVersionName(context: Context): String? {
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        return packageInfo.versionName?.trim()?.takeIf(String::isNotBlank)
    }

    internal fun isNewerVersion(candidate: String, current: String): Boolean {
        val candidateParts = parseVersion(candidate)
        val currentParts = parseVersion(current)
        if (candidateParts.isEmpty() || currentParts.isEmpty()) return false

        val size = maxOf(candidateParts.size, currentParts.size)
        for (index in 0 until size) {
            val candidatePart = candidateParts.getOrElse(index) { 0 }
            val currentPart = currentParts.getOrElse(index) { 0 }
            if (candidatePart != currentPart) return candidatePart > currentPart
        }
        return false
    }

    private fun parseVersion(version: String): List<Int> {
        val normalized = version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        if (normalized.isEmpty()) return emptyList()
        return normalized.split('.').map { part ->
            part.toIntOrNull() ?: return emptyList()
        }
    }
}
