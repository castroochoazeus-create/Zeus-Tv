package com.zeus.tv.update

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun UpdateEffect(
    repoOwner: String,
    repoName: String,
    onUpdateAvailable: (UpdateInfo?) -> Unit = {}
) {
    val appContext = LocalContext.current.applicationContext
    val coroutineScope = rememberCoroutineScope()
    val updateManager = remember(appContext, repoOwner, repoName) {
        UpdateManager(
            context = appContext,
            repoOwner = repoOwner,
            repoName = repoName
        )
    }
    var availableUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var isInstallingUpdate by remember { mutableStateOf(false) }
    var updateInstallMessage by remember { mutableStateOf<String?>(null) }
    val currentOnUpdateAvailable by rememberUpdatedState(onUpdateAvailable)

    LaunchedEffect(updateManager) {
        try {
            val result = updateManager.checkForUpdateIfDue()
            if (result is UpdateCheckResult.UpdateAvailable) {
                availableUpdate = result.info
                showUpdateDialog = true
                currentOnUpdateAvailable(result.info)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
        }
    }

    val update = availableUpdate
    if (showUpdateDialog && update != null) {
        UpdateAvailableDialog(
            update = update,
            isInstalling = isInstallingUpdate,
            installMessage = updateInstallMessage,
            onDismiss = {
                if (!isInstallingUpdate) {
                    showUpdateDialog = false
                }
            },
            onInstall = {
                coroutineScope.launch {
                    isInstallingUpdate = true
                    updateInstallMessage = null
                    try {
                        when (updateManager.downloadAndInstall(update)) {
                            UpdateInstallResult.INSTALL_STARTED -> {
                                updateInstallMessage = "Abriendo el instalador del sistema…"
                            }
                            UpdateInstallResult.PERMISSION_REQUIRED -> {
                                updateInstallMessage = "Activa \"Instalar apps desconocidas\" para Zeus TV y vuelve a pulsar Actualizar ahora."
                            }
                            UpdateInstallResult.DOWNLOAD_FAILED -> {
                                updateInstallMessage = "No se pudo descargar la actualización."
                            }
                            UpdateInstallResult.INSTALL_FAILED -> {
                                updateInstallMessage = "No se pudo iniciar la instalación."
                            }
                        }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        updateInstallMessage = "No se pudo iniciar la actualización."
                    } finally {
                        isInstallingUpdate = false
                    }
                }
            }
        )
    }
}

@Composable
private fun UpdateAvailableDialog(
    update: UpdateInfo,
    isInstalling: Boolean,
    installMessage: String?,
    onDismiss: () -> Unit,
    onInstall: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva actualización disponible") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "La versión ${update.versionName} de Zeus TV está disponible.",
                    style = MaterialTheme.typography.bodyMedium
                )
                val notes = update.releaseNotes.trim()
                if (notes.isNotEmpty()) {
                    Text(
                        notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                UpdateNowButton(
                    label = if (isInstalling) "Preparando actualización…" else "Actualizar ahora",
                    enabled = !isInstalling,
                    onClick = onInstall
                )
                if (installMessage != null) {
                    Text(
                        installMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isInstalling
            ) {
                Text("Más tarde")
            }
        }
    )
}

@Composable
private fun UpdateNowButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFF1E6AFF),
            contentColor = Color.White
        ),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .then(
                if (isFocused) {
                    Modifier.border(2.dp, Color.White, RoundedCornerShape(50))
                } else {
                    Modifier
                }
            )
    ) {
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}
