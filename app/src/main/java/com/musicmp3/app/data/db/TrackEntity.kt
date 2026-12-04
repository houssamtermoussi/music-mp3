package com.musicmp3.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val filePath: String,
    val artworkPath: String?,
    val sourceUrl: String?,
    val addedAt: Long = System.currentTimeMillis()
)
