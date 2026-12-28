package com.zeus.tv.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Represents a single entry in an M3U playlist
 */
@Serializable
data class M3UEntry(
    @SerialName("tvg-id")
    val tvgId: String? = null,

    @SerialName("tvg-name")
    val tvgName: String? = null,

    @SerialName("tvg-logo")
    val tvgLogo: String? = null,

    @SerialName("tvg-url")
    val tvgUrl: String? = null,

    @SerialName("group-title")
    val groupTitle: String? = null,

    @SerialName("name")
    val name: String,

    @SerialName("url")
    val url: String,

    @SerialName("duration")
    val duration: Float? = null,

    @SerialName("tvg-shift")
    val tvgShift: Int? = null,

    @SerialName("logo")
    val logo: String? = null,

    // Additional metadata
    val streamId: Long = System.currentTimeMillis(),
    val lastWatched: Long = 0,
    val position: Long = 0
)