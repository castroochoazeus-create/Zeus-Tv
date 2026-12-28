package com.zeus.tv.data

import androidx.room.*
import com.zeus.tv.models.Profile
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for Profile entity.
 */
@Dao
interface ProfileDao {

    @Query("SELECT * FROM profiles ORDER BY lastUsed DESC, createdAt DESC")
    fun getAllProfiles(): Flow<List<Profile>>

    @Query("SELECT * FROM profiles WHERE id = :profileId")
    suspend fun getProfileById(profileId: Long): Profile?

    @Query("SELECT * FROM profiles WHERE isActive = 1 ORDER BY lastUsed DESC, createdAt DESC LIMIT 1")
    suspend fun getActiveProfile(): Profile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: Profile): Long

    @Update
    suspend fun updateProfile(profile: Profile)

    @Delete
    suspend fun deleteProfile(profile: Profile)

    @Query("DELETE FROM profiles")
    suspend fun deleteAllProfiles()

    @Query(
        "UPDATE profiles SET " +
            "isActive = CASE WHEN id = :profileId THEN 1 ELSE 0 END, " +
            "lastUsed = CASE WHEN id = :profileId THEN :timestamp ELSE lastUsed END"
    )
    suspend fun markProfileAsActive(profileId: Long, timestamp: Long = System.currentTimeMillis())

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun getProfileCount(): Int
}