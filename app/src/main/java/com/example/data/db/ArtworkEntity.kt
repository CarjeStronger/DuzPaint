package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "artworks")
data class ArtworkEntity(
    @PrimaryKey val id: String,
    val title: String,
    val width: Int,
    val height: Int,
    val backgroundStyle: String,
    val layerCount: Int,
    val strokeCount: Int,
    val thumbnailPath: String,
    val createdAt: Long,
    val updatedAt: Long,
    val drawingDurationMs: Long = 0L
)
