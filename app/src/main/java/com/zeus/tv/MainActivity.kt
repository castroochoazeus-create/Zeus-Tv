package com.zeus.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.edit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.zeus.tv.data.AppPreferences
import com.zeus.tv.repository.ZeusRepository
import com.zeus.tv.ui.profile.ProfileSelectionScreen
import com.zeus.tv.update.UpdateConfig
import com.zeus.tv.update.UpdateEffect
import com.zeus.tv.ui.theme.ZeusTvTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val preferences = getSharedPreferences(AppPreferences.PREFERENCES_NAME, MODE_PRIVATE)
        setContent {
            UpdateEffect(
                repoOwner = UpdateConfig.REPO_OWNER,
                repoName = UpdateConfig.REPO_NAME
            )
            var darkTheme by remember { mutableStateOf(AppPreferences.isDarkTheme(preferences)) }
            var userAgent by remember { mutableStateOf(AppPreferences.userAgent(preferences)) }
            val repository = remember(preferences) {
                ZeusRepository(ZeusTvApplication.database) {
                    AppPreferences.userAgent(preferences)
                }
            }

            ZeusTvTheme(darkTheme = darkTheme) {
                ProfileSelectionScreen(
                    repository = repository,
                    preferences = preferences,
                    userAgent = userAgent,
                    onUserAgentChanged = { updatedUserAgent ->
                        userAgent = updatedUserAgent
                        preferences.edit {
                            putString(AppPreferences.KEY_USER_AGENT, updatedUserAgent)
                        }
                    },
                    onAppearanceChanged = { useDarkTheme ->
                        darkTheme = useDarkTheme
                        preferences.edit {
                            putString(
                                AppPreferences.KEY_APPEARANCE,
                                if (useDarkTheme) AppPreferences.APPEARANCE_DARK else AppPreferences.APPEARANCE_LIGHT
                            )
                        }
                    }
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            finishAndRemoveTask()
        }
    }
}
