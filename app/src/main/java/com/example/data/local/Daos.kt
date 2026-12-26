package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CameraDao {
    @Query("SELECT * FROM cameras ORDER BY createdAtMs DESC")
    fun observeCameras(): Flow<List<CameraEntity>>

    @Query("SELECT * FROM cameras WHERE id = :id LIMIT 1")
    fun observeCameraById(id: Long): Flow<CameraEntity?>

    @Query("SELECT * FROM cameras WHERE id = :id LIMIT 1")
    suspend fun getCameraById(id: Long): CameraEntity?

    @Query("SELECT * FROM cameras")
    suspend fun getAllCamerasOnce(): List<CameraEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCamera(camera: CameraEntity): Long

    @Update
    suspend fun updateCamera(camera: CameraEntity)

    @Query("DELETE FROM cameras WHERE id = :id")
    suspend fun deleteCameraById(id: Long)

    @Query("UPDATE cameras SET lastSeenMs = :timestampMs, lastThumbnailPath = :thumbPath WHERE id = :id")
    suspend fun updateLastSeenAndThumb(id: Long, timestampMs: Long, thumbPath: String)

    @Query("UPDATE cameras SET lastSeenMs = :timestampMs WHERE id = :id")
    suspend fun updateLastSeen(id: Long, timestampMs: Long)

    @Query("UPDATE cameras SET irEnabled = :enabled WHERE id = :id")
    suspend fun updateIrState(id: Long, enabled: Boolean)

    @Query("UPDATE cameras SET ledEnabled = :enabled WHERE id = :id")
    suspend fun updateLedState(id: Long, enabled: Boolean)

    @Query("UPDATE cameras SET flipMode = :flipCode WHERE id = :id")
    suspend fun updateFlipState(id: Long, flipCode: Int)
}

@Dao
interface MediaDao {
    @Query("SELECT * FROM media_items ORDER BY createdAtMs DESC")
    fun observeAllMedia(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE cameraId = :cameraId ORDER BY createdAtMs DESC")
    fun observeMediaForCamera(cameraId: Long): Flow<List<MediaItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedia(item: MediaItemEntity): Long

    @Query("DELETE FROM media_items WHERE id = :id")
    suspend fun deleteMediaById(id: Long)

    @Query("DELETE FROM media_items")
    suspend fun deleteAllMedia()
}
