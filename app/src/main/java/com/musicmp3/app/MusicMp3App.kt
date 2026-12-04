package com.musicmp3.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.musicmp3.app.data.AppContainer
import com.musicmp3.app.data.DefaultAppContainer

class MusicMp3App : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(this)
        createPlaybackChannel()
    }

    private fun createPlaybackChannel() {
        val channel = NotificationChannel(
            PLAYBACK_CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        const val PLAYBACK_CHANNEL_ID = "music_playback"
    }
}
