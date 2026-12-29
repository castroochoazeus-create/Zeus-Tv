package com.zeus.tv.update

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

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
        updateManager.checkAndNotifyIfUpdate()
    }
}
