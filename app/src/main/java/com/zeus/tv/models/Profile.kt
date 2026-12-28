package com.zeus.tv.models

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Represents a user profile for IPTV configuration.
 * Each profile contains connection settings for Xtream Codes or M3U/M3U8 sources.
 */
@Entity(tableName = "profiles")
@Serializable
data class Profile(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val name: String,
    val username: String,
    val password: String,
    val serverUrl: String,
    val providerId: String? = null,
    val iconUrl: String? = null,

    // Connection status
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val lastUsed: Long = 0
) {
    /**
     * Returns true if this is an Xtream Codes profile
     */
    val isXtreamCodes: Boolean
        get() = !providerId.isNullOrBlank()

    /**
     * Returns true if this is an M3U/M3U8 profile (URL based)
     */
    val isM3U: Boolean
        get() = providerId.isNullOrBlank() && serverUrl.trim().startsWith("http", ignoreCase = true)
}