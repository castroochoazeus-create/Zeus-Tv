package com.zeus.tv.models

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Represents a streaming channel in the IPTV system.
 */
@Entity(tableName = "streams")
@Serializable
data class Stream(
    @PrimaryKey
    val streamId: Long,

    val profileId: Long,
    val categoryId: Long,

    val title: String,
    val thumbnail: String? = null,
    val streamUrl: String,
    val duration: Int? = null,

    val epgEnabled: Boolean = false,
    val password: String? = null,

    val logo: String? = null,
    val rating: Float? = null,

    val lastWatched: Long = 0,
    val position: Long = 0,

    val isLive: Boolean = false,
    val isMovie: Boolean = false,
    val isSeries: Boolean = false
) {
    /**
     * Extract video format from stream URL
     */
    val format: VideoFormat
        get() {
            return when {
                streamUrl.endsWith(".m3u8", ignoreCase = true) -> VideoFormat.HLS
                streamUrl.contains(".mpd", ignoreCase = true) -> VideoFormat.DASH
                streamUrl.contains(".smoothmanifest", ignoreCase = true) -> VideoFormat.SMOOTH_STREAMING
                streamUrl.contains(".flv", ignoreCase = true) -> VideoFormat.FLV
                streamUrl.contains(".mp4", ignoreCase = true) -> VideoFormat.MP4
                else -> VideoFormat.HLS
            }
        }
}

/**
 * Video format enumeration for streaming protocols
 */
enum class VideoFormat {
    HLS,
    DASH,
    SMOOTH_STREAMING,
    FLV,
    MP4,
    RTSP
}