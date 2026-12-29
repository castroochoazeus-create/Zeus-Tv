package com.zeus.tv.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String,
    val name: String? = null,
    val body: String? = null,
    val assets: List<GitHubAsset> = emptyList(),
    val draft: Boolean = false,
    val prerelease: Boolean = false
)

@Serializable
data class GitHubAsset(
    val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
    val size: Long = 0L
)

object UpdateConfig {
    const val REPO_OWNER = "castroochoazeus-create"
    const val REPO_NAME = "zeus-tv"
}
