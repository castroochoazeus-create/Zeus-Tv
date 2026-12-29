package com.zeus.tv.ui.catalog

import com.zeus.tv.repository.ServerConnectionInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerNotificationsTest {

    @Test
    fun serverMessage_isShown() {
        val notifications = buildServerNotifications(
            accountInfo = ServerConnectionInfo(
                expirationTimestampSeconds = null,
                activeConnections = 0,
                maximumConnections = 2,
                status = "Active",
                message = "Mantenimiento el lunes"
            ),
            nowSeconds = 1_700_000_000L
        )

        assertEquals(1, notifications.size)
        assertEquals("Aviso del servidor", notifications.single().title)
        assertEquals("Mantenimiento el lunes", notifications.single().message)
    }

    @Test
    fun expiringAccount_isWarning() {
        val now = 1_700_000_000L
        val notifications = buildServerNotifications(
            accountInfo = ServerConnectionInfo(
                expirationTimestampSeconds = now + 2L * 86_400L,
                activeConnections = 0,
                maximumConnections = 1,
                status = "Active",
                serverTimestampSeconds = now
            ),
            dateFormatter = { "10/01/2027" },
            nowSeconds = now
        )

        val expiration = notifications.single()
        assertEquals("Cuenta IPTV por vencer", expiration.title)
        assertEquals(NotificationLevel.WARNING, expiration.level)
        assertTrue(expiration.message.contains("10/01/2027"))
    }

    @Test
    fun expiredOrDisabledAccount_isError() {
        val now = 1_700_000_000L
        val notifications = buildServerNotifications(
            accountInfo = ServerConnectionInfo(
                expirationTimestampSeconds = now - 60L,
                activeConnections = 0,
                maximumConnections = 1,
                status = "Disabled",
                serverTimestampSeconds = now
            ),
            dateFormatter = { "01/01/2027" },
            nowSeconds = now
        )

        assertEquals(2, notifications.size)
        assertTrue(notifications.all { it.level == NotificationLevel.ERROR })
        assertTrue(notifications.any { it.title == "Estado de la cuenta" })
        assertTrue(notifications.any { it.title == "Cuenta IPTV vencida" })
    }

    @Test
    fun activeAccountFarFromExpiry_isInfo() {
        val now = 1_700_000_000L
        val notifications = buildServerNotifications(
            accountInfo = ServerConnectionInfo(
                expirationTimestampSeconds = now + 30L * 86_400L,
                activeConnections = 0,
                maximumConnections = 2,
                status = "Active",
                serverTimestampSeconds = now
            ),
            dateFormatter = { "07/02/2027" },
            nowSeconds = now
        )

        val expiration = notifications.single()
        assertEquals("Cuenta IPTV activa", expiration.title)
        assertEquals(NotificationLevel.INFO, expiration.level)
    }

    @Test
    fun fullConnections_isWarning() {
        val notifications = buildServerNotifications(
            accountInfo = ServerConnectionInfo(
                expirationTimestampSeconds = null,
                activeConnections = 2,
                maximumConnections = 2,
                status = "Active"
            ),
            nowSeconds = 1_700_000_000L
        )

        val connections = notifications.single()
        assertEquals("Conexiones en uso", connections.title)
        assertEquals(NotificationLevel.WARNING, connections.level)
    }
}
