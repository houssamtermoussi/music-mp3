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

        val streams = extractor.audioStreams.filter { it.isUrl }
        // Prefer formats Samsung Music / most players index (m4a/mp3) over webm/opus.
        val libraryFriendly = streams.filter { isLibraryFriendly(it.format) }
        val progressiveFriendly = libraryFriendly.filter {
            it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
        }
        val progressiveAny = streams.filter {
            it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
        }

        val best = progressiveFriendly.maxWithOrNull(audioComparator)
            ?: libraryFriendly.maxWithOrNull(audioComparator)
            ?: progressiveAny.maxWithOrNull(audioComparator)
            ?: streams.maxWithOrNull(audioComparator)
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

    /** Format first (Samsung Music ignores most webm/opus), then bitrate. */
    private val audioComparator = compareByDescending<AudioStream> { formatPriority(it.format) }
        .thenByDescending { it.averageBitrate }

    private fun isLibraryFriendly(format: MediaFormat?): Boolean = when (format) {
        MediaFormat.M4A, MediaFormat.MP3 -> true
        else -> false
    }

    private fun formatPriority(format: MediaFormat?): Int = when (format) {
        MediaFormat.M4A -> 4
        MediaFormat.MP3 -> 3
        MediaFormat.OGG -> 2
        MediaFormat.WEBMA_OPUS, MediaFormat.OPUS, MediaFormat.WEBMA -> 1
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
