package com.musicmp3.app.download

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import java.io.File
import java.io.FileOutputStream

data class TrackMetadata(
    val title: String,
    val artist: String,
    val durationMs: Long,
    val artworkPath: String?
)

class MetadataExtractor(private val context: Context) {
    fun extract(audioFile: File, fallbackTitle: String): TrackMetadata {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(audioFile.absolutePath)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
                ?: fallbackTitle
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                    ?.takeIf { it.isNotBlank() }
                ?: "Artiste inconnu"
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?: 0L
            val artworkPath = extractArtwork(retriever, audioFile.nameWithoutExtension)
            TrackMetadata(title, artist, durationMs, artworkPath)
        } catch (_: Exception) {
            TrackMetadata(fallbackTitle, "Artiste inconnu", 0L, null)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractArtwork(retriever: MediaMetadataRetriever, baseName: String): String? {
        val picture = retriever.embeddedPicture ?: return null
        val bitmap = BitmapFactory.decodeByteArray(picture, 0, picture.size) ?: return null
        val artDir = File(context.filesDir, "artwork").apply { mkdirs() }
        val outFile = File(artDir, "$baseName.jpg")
        return try {
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos)
            }
            outFile.absolutePath
        } catch (_: Exception) {
            null
        } finally {
            bitmap.recycle()
        }
    }
}
