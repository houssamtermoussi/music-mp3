package com.musicmp3.app.download

import android.content.Context
import android.net.Uri
import com.musicmp3.app.data.db.TrackEntity
import com.musicmp3.app.data.repository.TrackRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed class DownloadResult {
    data class Success(val track: TrackEntity) : DownloadResult()
    data class Error(val message: String) : DownloadResult()
}

class MusicDownloader(
    private val context: Context,
    private val trackRepository: TrackRepository
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val metadataExtractor = MetadataExtractor(context)
    private val publicMusicStore = PublicMusicStore(context)

    suspend fun downloadFromSharedText(text: String): DownloadResult = withContext(Dispatchers.IO) {
        val url = AudioUrlUtils.extractUrl(text)
            ?: return@withContext DownloadResult.Error("Aucun lien trouvé dans le texte partagé.")
        downloadFromUrl(url)
    }

    suspend fun downloadFromUrl(url: String): DownloadResult = withContext(Dispatchers.IO) {
        if (AudioUrlUtils.isYouTubeUrl(url)) {
            return@withContext downloadFromYoutube(url)
        }

        if (AudioUrlUtils.isBlockedStreamingHost(url)) {
            return@withContext DownloadResult.Error(
                "Cette plateforme de streaming (Spotify, Deezer, etc.) n’est pas supportée. " +
                    "Utilisez un lien YouTube ou un fichier audio direct (.mp3, .m4a…)."
            )
        }

        try {
            downloadDirectAudio(url, userAgent = "MusicMP3/1.0 (Android)")
        } catch (e: Exception) {
            DownloadResult.Error(e.message ?: "Téléchargement échoué")
        }
    }

    private suspend fun downloadFromYoutube(pageUrl: String): DownloadResult {
        return try {
            val resolved = YoutubeAudioExtractor.resolve(pageUrl)
            val tempFile = File(context.cacheDir, "dl_${UUID.randomUUID()}.${resolved.extension}")

            try {
                // Download audio + artwork in parallel; use YouTube meta (skip slow MediaMetadataRetriever).
                val artworkPath = coroutineScope {
                    val artJob = async {
                        resolved.thumbnailUrl?.let { downloadArtwork(it) }
                    }
                    downloadYoutubeStream(resolved.streamUrl, tempFile)
                    artJob.await()
                }

                if (tempFile.length() < 1024) {
                    return DownloadResult.Error("Fichier audio YouTube trop petit ou invalide.")
                }

                val title = resolved.title
                val artist = resolved.artist
                val durationMs = resolved.durationMs
                val published = publishAsMp3(tempFile, title, artist, durationMs, artworkPath)
                val track = TrackEntity(
                    title = title,
                    artist = artist,
                    durationMs = durationMs,
                    filePath = published.playbackUri,
                    artworkPath = artworkPath,
                    sourceUrl = pageUrl
                )
                val id = trackRepository.insert(track)
                DownloadResult.Success(track.copy(id = id))
            } finally {
                tempFile.delete()
            }
        } catch (e: Exception) {
            DownloadResult.Error(
                e.message?.takeIf { it.isNotBlank() }
                    ?: "Impossible d’extraire l’audio YouTube"
            )
        }
    }

    private fun downloadYoutubeStream(streamUrl: String, dest: File) {
        val request = Request.Builder()
            .url(streamUrl)
            .header("User-Agent", ExtractorHttpDownloader.USER_AGENT)
            .header("Accept", "*/*")
            .header("Referer", "https://www.youtube.com/")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Erreur HTTP ${response.code} (flux YouTube)")
            }
            val body = response.body ?: throw IllegalStateException("Réponse vide")
            body.byteStream().use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
        }
    }

    private suspend fun downloadDirectAudio(url: String, userAgent: String): DownloadResult {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                return DownloadResult.Error("Erreur HTTP ${response.code}")
            }

            val body = response.body ?: return DownloadResult.Error("Réponse vide")
            val contentType = body.contentType()?.toString()
            val finalUrl = response.request.url.toString()

            val hasAudioExt = AudioUrlUtils.guessExtension(finalUrl, contentType).let {
                it in setOf("mp3", "m4a", "aac", "ogg", "oga", "opus", "flac", "wav", "wma", "webm")
            }
            if (!AudioUrlUtils.isAudioContentType(contentType) && !hasAudioExt) {
                return DownloadResult.Error(
                    "Ce lien ne pointe pas vers un fichier audio. " +
                        "Content-Type: ${contentType ?: "inconnu"}"
                )
            }

            val ext = AudioUrlUtils.guessExtension(finalUrl, contentType)
            val tempFile = File(context.cacheDir, "dl_${UUID.randomUUID()}.$ext")

            try {
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output)
                    }
                }

                if (tempFile.length() < 1024) {
                    return DownloadResult.Error("Fichier trop petit ou invalide.")
                }

                val fallbackTitle = Uri.parse(finalUrl).lastPathSegment
                    ?.substringBeforeLast('.')
                    ?.replace('_', ' ')
                    ?.replace('-', ' ')
                    ?.takeIf { it.isNotBlank() }
                    ?: "Titre inconnu"

                val meta = metadataExtractor.extract(tempFile, fallbackTitle)
                val published = publishAsMp3(
                    tempFile,
                    meta.title,
                    meta.artist,
                    meta.durationMs,
                    meta.artworkPath
                )
                val track = TrackEntity(
                    title = meta.title,
                    artist = meta.artist,
                    durationMs = meta.durationMs,
                    filePath = published.playbackUri,
                    artworkPath = meta.artworkPath,
                    sourceUrl = url
                )
                val id = trackRepository.insert(track)
                return DownloadResult.Success(track.copy(id = id))
            } finally {
                tempFile.delete()
            }
        }
    }

    /**
     * Always publish as MP3 into public Music/ — required for Samsung Music track list.
     * Artwork is embedded in the MP3 (ID3 APIC) so Samsung Music shows the cover.
     */
    private fun publishAsMp3(
        sourceFile: File,
        title: String,
        artist: String,
        durationMs: Long,
        artworkPath: String? = null
    ): PublicMusicStore.PublishedFile {
        val mp3File = File(context.cacheDir, "mp3_${UUID.randomUUID()}.mp3")
        return try {
            val artworkFile = artworkPath?.let { File(it) }?.takeIf { it.exists() }
            val encoded = Mp3Converter.convertToMp3(
                sourceFile,
                mp3File,
                title,
                artist,
                artworkFile = artworkFile
            )
            val duration = durationMs.takeIf { it > 0 }
                ?: metadataExtractor.extract(encoded, title).durationMs
            publicMusicStore.publish(
                sourceFile = encoded,
                title = title,
                artist = artist,
                extension = "mp3",
                durationMs = duration
            )
        } finally {
            mp3File.delete()
        }
    }

    private fun downloadArtwork(url: String): String? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", ExtractorHttpDownloader.USER_AGENT)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body ?: return null
                val artDir = File(context.filesDir, "artwork").apply { mkdirs() }
                val outFile = File(artDir, "${UUID.randomUUID()}.jpg")
                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                }
                outFile.takeIf { it.length() > 0 }?.absolutePath
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun importFromContentUri(uri: Uri, displayName: String?): DownloadResult =
        withContext(Dispatchers.IO) {
            try {
                val ext = displayName?.substringAfterLast('.', "mp3")
                    ?.takeIf { it.length in 2..5 }
                    ?: "mp3"
                val tempFile = File(context.cacheDir, "import_${UUID.randomUUID()}.$ext")

                try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                    } ?: return@withContext DownloadResult.Error("Impossible de lire le fichier partagé.")

                    val fallback = displayName?.substringBeforeLast('.')
                        ?.takeIf { it.isNotBlank() }
                        ?: "Titre inconnu"
                    val meta = metadataExtractor.extract(tempFile, fallback)
                    val published = publishAsMp3(
                        tempFile,
                        meta.title,
                        meta.artist,
                        meta.durationMs,
                        meta.artworkPath
                    )
                    val track = TrackEntity(
                        title = meta.title,
                        artist = meta.artist,
                        durationMs = meta.durationMs,
                        filePath = published.playbackUri,
                        artworkPath = meta.artworkPath,
                        sourceUrl = uri.toString()
                    )
                    val id = trackRepository.insert(track)
                    DownloadResult.Success(track.copy(id = id))
                } finally {
                    tempFile.delete()
                }
            } catch (e: Exception) {
                DownloadResult.Error(e.message ?: "Import échoué")
            }
        }
}
