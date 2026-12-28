package com.zeus.tv.data

import androidx.room.Database
import androidx.room.RoomDatabase
import com.zeus.tv.models.Profile
import com.zeus.tv.models.Stream
import com.zeus.tv.models.Category

/**
 * Main Room database for Zeus TV application.
 * Contains tables for profiles, streams, and categories.
 */
@Database(
    entities = [Profile::class, Stream::class, Category::class],
    version = 1,
    exportSchema = true
)
abstract class ZeusDatabase : RoomDatabase() {

    abstract fun profileDao(): ProfileDao
    abstract fun streamDao(): StreamDao
    abstract fun categoryDao(): CategoryDao

    companion object {
        const val DATABASE_NAME = "zeus_tv.db"
    }
}