package com.musicmp3.app.data

import android.content.Context
import com.musicmp3.app.data.db.MusicDatabase
import com.musicmp3.app.data.repository.TrackRepository
import com.musicmp3.app.download.MusicDownloader

interface AppContainer {
    val trackRepository: TrackRepository
    val musicDownloader: MusicDownloader
}

class DefaultAppContainer(context: Context) : AppContainer {
    private val database = MusicDatabase.getInstance(context)

    override val trackRepository: TrackRepository by lazy {
        TrackRepository(context.applicationContext, database.trackDao())
    }

    override val musicDownloader: MusicDownloader by lazy {
        MusicDownloader(context.applicationContext, trackRepository)
    }
}
