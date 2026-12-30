package com.zeus.tv.update

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException

@Composable
fun UpdateEffect(repoOwner: String, repoName: String) {
    val appContext = LocalContext.current.applicationContext
    val updateManager = remember(appContext, repoOwner, repoName) {
        UpdateManager(
            context = appContext,
            repoOwner = repoOwner,
            repoName = repoName
        )
    }

    LaunchedEffect(updateManager) {
        try {
            updateManager.checkAndNotifyIfUpdate()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
        }
    }
}
