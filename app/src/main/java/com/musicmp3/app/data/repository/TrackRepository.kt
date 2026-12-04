package com.musicmp3.app.data.repository

import com.musicmp3.app.data.db.TrackDao
import com.musicmp3.app.data.db.TrackEntity
import kotlinx.coroutines.flow.Flow
import java.io.File

class TrackRepository(private val trackDao: TrackDao) {
    fun observeTracks(): Flow<List<TrackEntity>> = trackDao.observeAll()

    suspend fun getAll(): List<TrackEntity> = trackDao.getAll()

    suspend fun getById(id: Long): TrackEntity? = trackDao.getById(id)

    suspend fun insert(track: TrackEntity): Long = trackDao.insert(track)

    suspend fun delete(track: TrackEntity) {
        trackDao.delete(track)
        runCatching { File(track.filePath).delete() }
        track.artworkPath?.let { path -> runCatching { File(path).delete() } }
    }
}
