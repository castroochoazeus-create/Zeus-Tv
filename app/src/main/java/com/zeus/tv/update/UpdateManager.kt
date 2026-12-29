package com.zeus.tv.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private const val UPDATE_DATASTORE_NAME = "zeus_tv_update"
private const val UPDATE_CHECK_THROTTLE_MS = 6L * 60L * 60L * 1000L
private val LAST_CHECK_TIME_KEY = longPreferencesKey("last_check_time_ms")
private val LAST_CHECK_VERSION_KEY = stringPreferencesKey("last_check_version")
private val Context.updateDataStore: DataStore<Preferences> by preferencesDataStore(
    name = UPDATE_DATASTORE_NAME
)

enum class UpdateInstallResult {
    INSTALL_STARTED,
    PERMISSION_REQUIRED,
    DOWNLOAD_FAILED,
    INSTALL_FAILED
}

class UpdateManager(
    context: Context,
    private val repoOwner: String,
    private val repoName: String,
    private val updateChecker: UpdateChecker = UpdateChecker(),
    private val apkDownloader: ApkDownloader = ApkDownloader(),
    private val apkInstaller: ApkInstaller = ApkInstaller(),
    private val currentTimeMillis: () -> Long = System::currentTimeMillis
) {
    private val appContext: Context = context.applicationContext

    suspend fun checkForUpdate(): UpdateCheckResult =
        updateChecker.checkForUpdate(appContext, repoOwner, repoName)

    suspend fun checkAndNotifyIfUpdate(force: Boolean = false): Boolean {
        val now = currentTimeMillis()
        if (!force && !canCheckNow(now)) return false

        return when (val result = checkForUpdate()) {
            is UpdateCheckResult.UpdateAvailable -> {
                when (downloadAndInstall(result.info)) {
                    UpdateInstallResult.INSTALL_STARTED -> {
                        saveLastCheckTime(now)
                        true
                    }
                    UpdateInstallResult.PERMISSION_REQUIRED,
                    UpdateInstallResult.DOWNLOAD_FAILED,
                    UpdateInstallResult.INSTALL_FAILED -> false
                }
            }
            UpdateCheckResult.UpToDate -> {
                saveLastCheckTime(now)
                false
            }
            UpdateCheckResult.Failed -> false
        }
    }

    suspend fun downloadAndInstall(update: UpdateInfo): UpdateInstallResult {
        if (!apkInstaller.hasInstallPermission(appContext)) {
            return if (apkInstaller.requestInstallPermission(appContext)) {
                UpdateInstallResult.PERMISSION_REQUIRED
            } else {
                UpdateInstallResult.INSTALL_FAILED
            }
        }

        val apkFile = apkDownloader.download(appContext, update)
            ?: return UpdateInstallResult.DOWNLOAD_FAILED
        return if (apkInstaller.install(appContext, apkFile)) {
            UpdateInstallResult.INSTALL_STARTED
        } else {
            UpdateInstallResult.INSTALL_FAILED
        }
    }

    private suspend fun canCheckNow(now: Long): Boolean {
        val preferences = try {
            appContext.updateDataStore.data.first()
        } catch (_: Exception) {
            null
        }
        val lastCheck = preferences?.get(LAST_CHECK_TIME_KEY) ?: 0L
        val lastVersion = preferences?.get(LAST_CHECK_VERSION_KEY)
        if (!lastVersion.isNullOrBlank() && lastVersion != currentVersionName()) return true
        return lastCheck <= 0L || now < lastCheck || now - lastCheck >= UPDATE_CHECK_THROTTLE_MS
    }

    private suspend fun saveLastCheckTime(time: Long) {
        val versionName = currentVersionName()
        try {
            appContext.updateDataStore.edit { preferences ->
                preferences[LAST_CHECK_TIME_KEY] = time
                if (versionName.isNotBlank()) {
                    preferences[LAST_CHECK_VERSION_KEY] = versionName
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun currentVersionName(): String {
        return try {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.packageManager.getPackageInfo(
                    appContext.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            }
            packageInfo.versionName?.trim().orEmpty()
        } catch (_: Exception) {
            ""
        }
    }
}
