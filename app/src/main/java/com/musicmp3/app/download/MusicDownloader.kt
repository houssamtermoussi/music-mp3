package com.musicmp3.app.download

import android.content.Context
import android.net.Uri
import com.musicmp3.app.data.db.TrackEntity
import com.musicmp3.app.data.repository.TrackRepository
import kotlinx.coroutines.Dispatchers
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

    suspend fun downloadFromSharedText(text: String): DownloadResult = withContext(Dispatchers.IO) {
        val url = AudioUrlUtils.extractUrl(text)
            ?: return@withContext DownloadResult.Error("Aucun lien trouvé dans le texte partagé.")
        downloadFromUrl(url)
    }

    suspend fun downloadFromUrl(url: String): DownloadResult = withContext(Dispatchers.IO) {
        if (AudioUrlUtils.isBlockedStreamingHost(url)) {
            return@withContext DownloadResult.Error(
                "Les plateformes de streaming (YouTube, Spotify, etc.) ne sont pas supportées. " +
                    "Utilisez un lien direct vers un fichier audio (.mp3, .m4a…)."
            )
        }

        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "MusicMP3/1.0 (Android)")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext DownloadResult.Error("Erreur HTTP ${response.code}")
                }

                val body = response.body ?: return@withContext DownloadResult.Error("Réponse vide")
                val contentType = body.contentType()?.toString()
                val finalUrl = response.request.url.toString()

                val hasAudioExt = AudioUrlUtils.guessExtension(finalUrl, contentType).let {
                    it in setOf("mp3", "m4a", "aac", "ogg", "oga", "opus", "flac", "wav", "wma")
                }
                if (!AudioUrlUtils.isAudioContentType(contentType) && !hasAudioExt) {
                    return@withContext DownloadResult.Error(
                        "Ce lien ne pointe pas vers un fichier audio. " +
                            "Content-Type: ${contentType ?: "inconnu"}"
                    )
                }

                val ext = AudioUrlUtils.guessExtension(finalUrl, contentType)
                val musicDir = File(context.filesDir, "music").apply { mkdirs() }
                val fileName = "${UUID.randomUUID()}.$ext"
                val outFile = File(musicDir, fileName)

                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                }

                if (outFile.length() < 1024) {
                    outFile.delete()
                    return@withContext DownloadResult.Error("Fichier trop petit ou invalide.")
                }

                val fallbackTitle = Uri.parse(finalUrl).lastPathSegment
                    ?.substringBeforeLast('.')
                    ?.replace('_', ' ')
                    ?.replace('-', ' ')
                    ?.takeIf { it.isNotBlank() }
                    ?: "Titre inconnu"

                val meta = metadataExtractor.extract(outFile, fallbackTitle)
                val track = TrackEntity(
                    title = meta.title,
                    artist = meta.artist,
                    durationMs = meta.durationMs,
                    filePath = outFile.absolutePath,
                    artworkPath = meta.artworkPath,
                    sourceUrl = url
                )
                val id = trackRepository.insert(track)
                DownloadResult.Success(track.copy(id = id))
            }
        } catch (e: Exception) {
            DownloadResult.Error(e.message ?: "Téléchargement échoué")
        }
    }

    suspend fun importFromContentUri(uri: Uri, displayName: String?): DownloadResult =
        withContext(Dispatchers.IO) {
            try {
                val musicDir = File(context.filesDir, "music").apply { mkdirs() }
                val ext = displayName?.substringAfterLast('.', "mp3")
                    ?.takeIf { it.length in 2..5 }
                    ?: "mp3"
                val outFile = File(musicDir, "${UUID.randomUUID()}.$ext")

                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                } ?: return@withContext DownloadResult.Error("Impossible de lire le fichier partagé.")

                val fallback = displayName?.substringBeforeLast('.')
                    ?.takeIf { it.isNotBlank() }
                    ?: "Titre inconnu"
                val meta = metadataExtractor.extract(outFile, fallback)
                val track = TrackEntity(
                    title = meta.title,
                    artist = meta.artist,
                    durationMs = meta.durationMs,
                    filePath = outFile.absolutePath,
                    artworkPath = meta.artworkPath,
                    sourceUrl = uri.toString()
                )
                val id = trackRepository.insert(track)
                DownloadResult.Success(track.copy(id = id))
            } catch (e: Exception) {
                DownloadResult.Error(e.message ?: "Import échoué")
            }
        }
}
