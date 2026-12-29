package com.zeus.tv.update

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private const val UPDATE_DATASTORE_NAME = "zeus_tv_update"
private const val UPDATE_CHECK_THROTTLE_MS = 6L * 60L * 60L * 1000L
private val LAST_CHECK_TIME_KEY = longPreferencesKey("last_check_time_ms")
private val Context.updateDataStore: DataStore<Preferences> by preferencesDataStore(
    name = UPDATE_DATASTORE_NAME
)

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

    suspend fun checkAndNotifyIfUpdate(force: Boolean = false): Boolean {
        val now = currentTimeMillis()
        if (!force && !canCheckNow(now)) return false

        val update = updateChecker.checkForUpdate(appContext, repoOwner, repoName)
        if (update == null) {
            saveLastCheckTime(now)
            return false
        }

        if (!apkInstaller.hasInstallPermission(appContext)) {
            apkInstaller.requestInstallPermission(appContext)
            return false
        }

        val apkFile = apkDownloader.download(appContext, update)
        if (apkFile == null) {
            saveLastCheckTime(now)
            return false
        }

        val installStarted = apkInstaller.install(appContext, apkFile)
        saveLastCheckTime(now)
        return installStarted
    }

    private suspend fun canCheckNow(now: Long): Boolean {
        val lastCheck = try {
            appContext.updateDataStore.data.first()[LAST_CHECK_TIME_KEY] ?: 0L
        } catch (_: Exception) {
            0L
        }
        return lastCheck <= 0L || now < lastCheck || now - lastCheck >= UPDATE_CHECK_THROTTLE_MS
    }

    private suspend fun saveLastCheckTime(time: Long) {
        try {
            appContext.updateDataStore.edit { preferences ->
                preferences[LAST_CHECK_TIME_KEY] = time
            }
        } catch (_: Exception) {
        }
    }
}
