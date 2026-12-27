package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ArtworkDao {
    @Query("SELECT * FROM artworks ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ArtworkEntity>>

    @Query("SELECT * FROM artworks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ArtworkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(artwork: ArtworkEntity)

    @Query("UPDATE artworks SET drawingDurationMs = :durationMs, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateDrawingDuration(id: String, durationMs: Long, updatedAt: Long)

    @Query("DELETE FROM artworks WHERE id = :id")
    suspend fun deleteById(id: String)
}
