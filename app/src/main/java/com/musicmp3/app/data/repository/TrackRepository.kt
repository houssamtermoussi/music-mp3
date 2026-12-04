package com.musicmp3.app.data.repository

import android.content.Context
import com.musicmp3.app.data.db.TrackDao
import com.musicmp3.app.data.db.TrackEntity
import com.musicmp3.app.download.PublicMusicStore
import kotlinx.coroutines.flow.Flow
import java.io.File

class TrackRepository(
    private val context: Context,
    private val trackDao: TrackDao
) {
    private val publicMusicStore = PublicMusicStore(context)

    fun observeTracks(): Flow<List<TrackEntity>> = trackDao.observeAll()

    suspend fun getAll(): List<TrackEntity> = trackDao.getAll()

    suspend fun getById(id: Long): TrackEntity? = trackDao.getById(id)

    suspend fun insert(track: TrackEntity): Long = trackDao.insert(track)

    suspend fun delete(track: TrackEntity) {
        trackDao.delete(track)
        publicMusicStore.delete(track.filePath)
        track.artworkPath?.let { path -> runCatching { File(path).delete() } }
    }
}
