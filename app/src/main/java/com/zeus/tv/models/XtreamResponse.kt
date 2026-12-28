package com.zeus.tv.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Represents the Xtream Codes server status and authentication response
 */
@Serializable
data class XtreamResponse(
    @SerialName("status")
    val status: String,

    @SerialName("message")
    val message: String? = null,

    @SerialName("auth")
    val auth: AuthResponse? = null,

    @SerialName("user_info")
    val userInfo: UserInfo? = null
)

/**
 * Authentication response from Xtream Codes server
 */
@Serializable
data class AuthResponse(
    @SerialName("token")
    val token: String? = null,

    @SerialName("expiration")
    val expiration: Long? = null,

    @SerialName("permissions")
    val permissions: Permissions? = null
)

/**
 * User information from Xtream Codes server
 */
@Serializable
data class UserInfo(
    @SerialName("username")
    val username: String,

    @SerialName("password")
    val password: String? = null,

    @SerialName("email")
    val email: String? = null,

    @SerialName("timezone")
    val timezone: String? = null,

    @SerialName("surface_id")
    val surfaceId: Int? = null,

    @SerialName("expiration_date")
    val expirationDate: String? = null,

    @SerialName("is_owner")
    val isOwner: Boolean = false,

    @SerialName("is_staff")
    val isStaff: Boolean = false,

    @SerialName("balance")
    val balance: Float? = null,

    @SerialName("max_connections")
    val maxConnections: Int = 1,

    @SerialName("active_connections")
    val activeConnections: Int = 0,

    @SerialName("allowed_output_types")
    val allowedOutputTypes: List<String> = emptyList()
)

/**
 * Permissions granted to the user
 */
@Serializable
data class Permissions(
    @SerialName("allow_multiview")
    val allowMultiview: Boolean = false,

    @SerialName("allow_recording")
    val allowRecording: Boolean = false,

    @SerialName("allow_timeshift")
    val allowTimeshift: Boolean = false,

    @SerialName("allow_vod")
    val allowVod: Boolean = false,

    @SerialName("allow_pvr")
    val allowPvr: Boolean = false
)

/**
 * Live stream response from Xtream Codes
 */
@Serializable
data class LiveStreamResponse(
    @SerialName("stream_id")
    val streamId: Long,

    @SerialName("title")
    val title: String,

    @SerialName("logo")
    val logo: String? = null,

    @SerialName("thumbnail")
    val thumbnail: String? = null,

    @SerialName("container")
    val container: String? = null,

    @SerialName("video_codec")
    val videoCodec: String? = null,

    @SerialName("audio_codec")
    val audioCodec: String? = null,

    @SerialName("banner")
    val banner: String? = null,

    @SerialName("genre")
    val genre: String? = null,

    @SerialName("duration")
    val duration: Int? = null,

    @SerialName("rating")
    val rating: Float? = null
)