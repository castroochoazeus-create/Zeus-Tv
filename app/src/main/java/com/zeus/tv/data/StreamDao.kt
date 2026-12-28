package com.zeus.tv.data

import androidx.room.*
import com.zeus.tv.models.Stream
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for Stream entity.
 */
@Dao
interface StreamDao {

    @Query("SELECT * FROM streams WHERE profileId = :profileId ORDER BY title ASC")
    fun getStreamsByProfile(profileId: Long): Flow<List<Stream>>

    @Query("SELECT * FROM streams WHERE streamId = :streamId")
    suspend fun getStreamById(streamId: Long): Stream?

    @Query("SELECT * FROM streams WHERE profileId = :profileId")
    suspend fun getStreamsSnapshot(profileId: Long): List<Stream>

    @Query("""
        SELECT * FROM streams 
        WHERE profileId = :profileId 
        AND title LIKE '%' || :query || '%' 
        ORDER BY title ASC
    """)
    fun searchStreams(profileId: Long, query: String): Flow<List<Stream>>

    @Query("""
        SELECT * FROM streams 
        WHERE profileId = :profileId 
        AND categoryId = :categoryId 
        ORDER BY title ASC
    """)
    fun getStreamsByCategory(profileId: Long, categoryId: Long): Flow<List<Stream>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStream(stream: Stream)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStreams(streams: List<Stream>)

    @Update
    suspend fun updateStream(stream: Stream)

    @Delete
    suspend fun deleteStream(stream: Stream)

    @Query("DELETE FROM streams WHERE profileId = :profileId")
    suspend fun deleteStreamsByProfile(profileId: Long)

    @Query("DELETE FROM streams WHERE profileId = :profileId AND isLive = 1")
    suspend fun deleteLiveStreamsByProfile(profileId: Long)

    @Query("DELETE FROM streams")
    suspend fun deleteAllStreams()

    @Query("""
        UPDATE streams 
        SET lastWatched = :timestamp, position = :position 
        WHERE streamId = :streamId
    """)
    suspend fun updateWatchPosition(streamId: Long, timestamp: Long = System.currentTimeMillis(), position: Long = 0)
}