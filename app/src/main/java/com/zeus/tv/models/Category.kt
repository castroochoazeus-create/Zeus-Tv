package com.zeus.tv.models

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Represents a category of channels in the IPTV system.
 */
@Entity(tableName = "categories")
@Serializable
data class Category(
    @PrimaryKey
    val categoryId: Long,

    val profileId: Long,

    val name: String,
    val order: Int = 0,

    val logo: String? = null
)