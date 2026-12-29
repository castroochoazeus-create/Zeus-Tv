package com.zeus.tv.ui.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zeus.tv.repository.ServerConnectionInfo
import com.zeus.tv.update.UpdateCheckResult
import com.zeus.tv.update.UpdateInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class NotificationLevel {
    INFO,
    WARNING,
    ERROR
}

data class AppNotification(
    val title: String,
    val message: String,
    val level: NotificationLevel = NotificationLevel.INFO
)

internal fun buildServerNotifications(
    accountInfo: ServerConnectionInfo,
    dateFormatter: (Long) -> String = { timestampSeconds ->
        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
            .format(Date(timestampSeconds * 1_000L))
    },
    nowSeconds: Long = accountInfo.serverTimestampSeconds ?: (System.currentTimeMillis() / 1_000L)
): List<AppNotification> {
    val notifications = mutableListOf<AppNotification>()

    accountInfo.message?.let { message ->
        notifications += AppNotification(
            title = "Aviso del servidor",
            message = message
        )
    }

    val status = accountInfo.status?.trim().orEmpty()
    if (status.isNotBlank() && !status.equals("Active", ignoreCase = true)) {
        val level = if (
            status.equals("Expired", ignoreCase = true) ||
            status.equals("Banned", ignoreCase = true) ||
            status.equals("Disabled", ignoreCase = true)
        ) {
            NotificationLevel.ERROR
        } else {
            NotificationLevel.WARNING
        }
        notifications += AppNotification(
            title = "Estado de la cuenta",
            message = "El servidor indica que tu cuenta está en estado: $status.",
            level = level
        )
    }

    val expiration = accountInfo.expirationTimestampSeconds
    if (expiration != null && expiration > 0L) {
        val date = dateFormatter(expiration)
        if (expiration <= nowSeconds) {
            notifications += AppNotification(
                title = "Cuenta IPTV vencida",
                message = "Tu cuenta venció el $date.",
                level = NotificationLevel.ERROR
            )
        } else {
            val secondsLeft = expiration - nowSeconds
            val daysLeft = ((secondsLeft + 86_399L) / 86_400L).toInt()
            if (daysLeft <= 7) {
                val detail = if (daysLeft <= 1) "en menos de 24 horas" else "en $daysLeft días"
                notifications += AppNotification(
                    title = "Cuenta IPTV por vencer",
                    message = "Tu cuenta vence el $date ($detail).",
                    level = NotificationLevel.WARNING
                )
            } else {
                notifications += AppNotification(
                    title = "Cuenta IPTV activa",
                    message = "Tu cuenta vence el $date."
                )
            }
        }
    }

    val activeConnections = accountInfo.activeConnections
    val maximumConnections = accountInfo.maximumConnections
    if (
        activeConnections != null &&
        maximumConnections != null &&
        maximumConnections > 0 &&
        activeConnections >= maximumConnections
    ) {
        notifications += AppNotification(
            title = "Conexiones en uso",
            message = "Estás usando $activeConnections de $maximumConnections conexiones permitidas.",
            level = NotificationLevel.WARNING
        )
    }

    return notifications.sortedByDescending { it.level.ordinal }
}

@Composable
fun AppNotificationsDialog(
    currentVersionName: String,
    isM3uProfile: Boolean,
    serverNotifications: List<AppNotification>,
    isLoadingServer: Boolean,
    serverError: String?,
    updateCheckResult: UpdateCheckResult?,
    isCheckingUpdate: Boolean,
    isInstallingUpdate: Boolean,
    updateInstallMessage: String?,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onInstallUpdate: (UpdateInfo) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Notificaciones") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Servidor",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                when {
                    isM3uProfile -> Text(
                        "Este perfil usa una lista M3U, que no envía avisos de cuenta.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    isLoadingServer -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            "Cargando avisos del servidor…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    serverError != null -> Text(
                        serverError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                    serverNotifications.isEmpty() -> Text(
                        "No hay avisos del servidor.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    else -> serverNotifications.forEach { notification ->
                        NotificationCard(notification)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Aplicación",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                when {
                    isCheckingUpdate -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            "Buscando actualizaciones…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    updateCheckResult is UpdateCheckResult.UpdateAvailable -> {
                        val info = updateCheckResult.info
                        NotificationCard(
                            AppNotification(
                                title = "Nueva versión ${info.versionName} disponible",
                                message = info.releaseNotes.ifBlank {
                                    "Hay una actualización lista para instalar."
                                }
                            )
                        )
                        UpdateActionButton(
                            label = if (isInstallingUpdate) {
                                "Preparando actualización…"
                            } else {
                                "Actualizar ahora"
                            },
                            enabled = !isInstallingUpdate,
                            onClick = { onInstallUpdate(info) }
                        )
                    }
                    updateCheckResult is UpdateCheckResult.UpToDate -> Text(
                        "Zeus TV está actualizada (v$currentVersionName).",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    updateCheckResult is UpdateCheckResult.Failed -> Text(
                        "No se pudo comprobar si hay actualizaciones. Revisa la conexión e inténtalo de nuevo.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                    else -> Text(
                        "No se pudo comprobar si hay actualizaciones.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (updateInstallMessage != null) {
                    Text(
                        updateInstallMessage,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (serverError != null || updateCheckResult is UpdateCheckResult.Failed) {
                    TextButton(onClick = onRetry) {
                        Text("Reintentar")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

@Composable
private fun NotificationCard(notification: AppNotification) {
    val accent = when (notification.level) {
        NotificationLevel.INFO -> Color(0xFF38BDF8)
        NotificationLevel.WARNING -> Color(0xFFF59E0B)
        NotificationLevel.ERROR -> Color(0xFFEF4444)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(accent.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            notification.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            notification.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun UpdateActionButton(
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
        Text(label)
    }
}
