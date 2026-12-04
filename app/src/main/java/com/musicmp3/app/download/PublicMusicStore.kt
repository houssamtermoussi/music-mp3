package com.musicmp3.app.download

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Publishes audio into shared Music storage so players like Samsung Music can index it.
 */
class PublicMusicStore(private val context: Context) {

    data class PublishedFile(
        /** content:// URI (API 29+) or absolute file path (older APIs). */
        val playbackUri: String,
        val absolutePath: String?
    )

    fun publish(
        sourceFile: File,
        title: String,
        artist: String,
        extension: String,
        durationMs: Long = 0L
    ): PublishedFile {
        val mime = mimeForExtension(extension)
        val displayName = uniqueDisplayName(sanitizeFileName(title), extension)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            publishViaMediaStore(sourceFile, displayName, mime, title, artist, durationMs)
        } else {
            publishViaPublicDir(sourceFile, displayName, mime)
        }
    }

    fun delete(playbackUriOrPath: String) {
        if (playbackUriOrPath.startsWith("content://")) {
            runCatching {
                context.contentResolver.delete(Uri.parse(playbackUriOrPath), null, null)
            }
        } else {
            runCatching { File(playbackUriOrPath).delete() }
        }
    }

    private fun publishViaMediaStore(
        sourceFile: File,
        displayName: String,
        mime: String,
        title: String,
        artist: String,
        durationMs: Long
    ): PublishedFile {
        val resolver = context.contentResolver
        // EXTERNAL_CONTENT_URI is what Samsung Music queries on primary storage.
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val now = System.currentTimeMillis() / 1000
        val relativePath = Environment.DIRECTORY_MUSIC + File.separator
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.MIME_TYPE, mime)
            put(MediaStore.Audio.Media.TITLE, title)
            put(MediaStore.Audio.Media.ARTIST, artist)
            put(MediaStore.Audio.Media.ALBUM, "Music MP3")
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            put(MediaStore.Audio.Media.IS_RINGTONE, 0)
            put(MediaStore.Audio.Media.IS_NOTIFICATION, 0)
            put(MediaStore.Audio.Media.IS_ALARM, 0)
            put(MediaStore.Audio.Media.IS_PODCAST, 0)
            put(MediaStore.Audio.Media.DATE_ADDED, now)
            put(MediaStore.Audio.Media.DATE_MODIFIED, now)
            if (durationMs > 0) {
                put(MediaStore.Audio.Media.DURATION, durationMs)
            }
            // Root Music/ — Samsung Music always scans this folder by default.
            put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }

        val uri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Impossible d’enregistrer dans la bibliothèque Musique.")

        try {
            resolver.openOutputStream(uri)?.use { output ->
                FileInputStream(sourceFile).use { input -> input.copyTo(output) }
            } ?: throw IllegalStateException("Impossible d’écrire le fichier audio.")

            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }

        val absolutePath = queryDataPath(uri)
            ?: File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                displayName
            ).absolutePath

        scanAndWait(absolutePath, mime)

        return PublishedFile(
            playbackUri = uri.toString(),
            absolutePath = absolutePath
        )
    }

    @Suppress("DEPRECATION")
    private fun publishViaPublicDir(
        sourceFile: File,
        displayName: String,
        mime: String
    ): PublishedFile {
        val musicRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
        musicRoot.mkdirs()
        var target = File(musicRoot, displayName)
        if (target.exists()) {
            val base = displayName.substringBeforeLast('.')
            val ext = displayName.substringAfterLast('.', "mp3")
            target = File(musicRoot, "${base}_${System.currentTimeMillis()}.$ext")
        }

        FileInputStream(sourceFile).use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        }

        scanAndWait(target.absolutePath, mime)

        return PublishedFile(
            playbackUri = target.absolutePath,
            absolutePath = target.absolutePath
        )
    }

    private fun scanAndWait(absolutePath: String, mime: String) {
        val latch = CountDownLatch(1)
        MediaScannerConnection.scanFile(
            context,
            arrayOf(absolutePath),
            arrayOf(mime)
        ) { _, _ -> latch.countDown() }
        // Don't block forever if scanner never callbacks on some OEMs.
        latch.await(3, TimeUnit.SECONDS)
    }

    private fun queryDataPath(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Audio.Media.DATA),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }

    companion object {
        fun mimeForExtension(ext: String): String = when (ext.lowercase()) {
            "mp3" -> "audio/mpeg"
            "m4a", "mp4", "aac" -> "audio/mp4"
            "ogg", "oga" -> "audio/ogg"
            "opus" -> "audio/opus"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "wma" -> "audio/x-ms-wma"
            "webm" -> "audio/webm"
            else -> "audio/mpeg"
        }

        fun sanitizeFileName(name: String): String {
            val cleaned = name
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(80)
            return cleaned.ifBlank { "track_${System.currentTimeMillis()}" }
        }

        private fun uniqueDisplayName(base: String, extension: String): String =
            "${base}_${System.currentTimeMillis()}.$extension"

        fun toPlaybackUri(stored: String): Uri =
            when {
                stored.startsWith("content://") || stored.startsWith("file://") -> Uri.parse(stored)
                else -> Uri.fromFile(File(stored))
            }
    }
}
