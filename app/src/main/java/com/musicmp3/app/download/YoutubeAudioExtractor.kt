package com.musicmp3.app.download

import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod

data class YoutubeResolvedAudio(
    val streamUrl: String,
    val extension: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val thumbnailUrl: String?
)

/**
 * Resolves a YouTube watch / youtu.be / music.youtube.com URL to a downloadable audio stream.
 */
object YoutubeAudioExtractor {
    @Volatile
    private var initialized = false

    private fun ensureInitialized() {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                NewPipe.init(ExtractorHttpDownloader())
                initialized = true
            }
        }
    }

    fun resolve(pageUrl: String): YoutubeResolvedAudio {
        ensureInitialized()
        val extractor = ServiceList.YouTube.getStreamExtractor(pageUrl)
        extractor.fetchPage()

        val streams = extractor.audioStreams
        val progressive = streams.filter {
            it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
        }
        val candidates = progressive.ifEmpty { streams.filter { it.isUrl } }
        val best = candidates.maxWithOrNull(audioComparator)
            ?: throw IllegalStateException("Aucun flux audio trouvé pour cette vidéo YouTube.")

        val title = extractor.name.takeIf { it.isNotBlank() } ?: "Titre inconnu"
        val artist = extractor.uploaderName.takeIf { it.isNotBlank() } ?: "Artiste inconnu"
        val durationMs = (extractor.length.takeIf { it > 0 } ?: 0L) * 1000L
        val thumbnailUrl = extractor.thumbnails
            .maxByOrNull { img ->
                val h = img.height.coerceAtLeast(0)
                val w = img.width.coerceAtLeast(0)
                h * w
            }
            ?.url
            ?.takeIf { it.isNotBlank() }

        return YoutubeResolvedAudio(
            streamUrl = best.content,
            extension = extensionFor(best),
            title = title,
            artist = artist,
            durationMs = durationMs,
            thumbnailUrl = thumbnailUrl
        )
    }

    private val audioComparator = compareByDescending<AudioStream> { it.averageBitrate }
        .thenByDescending { formatPriority(it.format) }

    private fun formatPriority(format: MediaFormat?): Int = when (format) {
        MediaFormat.M4A -> 3
        MediaFormat.MP3 -> 2
        MediaFormat.WEBMA_OPUS, MediaFormat.OPUS, MediaFormat.WEBMA -> 1
        MediaFormat.OGG -> 1
        else -> 0
    }

    private fun extensionFor(stream: AudioStream): String = when (stream.format) {
        MediaFormat.M4A -> "m4a"
        MediaFormat.MP3 -> "mp3"
        MediaFormat.OGG -> "ogg"
        MediaFormat.WEBMA, MediaFormat.WEBMA_OPUS, MediaFormat.OPUS -> "webm"
        else -> "m4a"
    }
}
