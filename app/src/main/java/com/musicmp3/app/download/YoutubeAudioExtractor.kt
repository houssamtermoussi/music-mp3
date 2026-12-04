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
        // Prefer progressive HTTP (faster single-file download) and formats that convert quickly.
        val progressive = streams.filter {
            it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
        }
        val progressiveFriendly = progressive.filter { isLibraryFriendly(it.format) }
        val libraryFriendly = streams.filter { isLibraryFriendly(it.format) }

        val best = progressiveFriendly.maxWithOrNull(audioComparator)
            ?: libraryFriendly.maxWithOrNull(audioComparator)
            ?: progressive.maxWithOrNull(audioComparator)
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

    /**
     * Prefer MP3 (no re-encode), then M4A. Cap around 160 kbps: smaller download + faster convert.
     */
    private val audioComparator = compareByDescending<AudioStream> { formatPriority(it.format) }
        .thenByDescending { bitrateScore(it.averageBitrate) }

    private fun isLibraryFriendly(format: MediaFormat?): Boolean = when (format) {
        MediaFormat.M4A, MediaFormat.MP3 -> true
        else -> false
    }

    private fun formatPriority(format: MediaFormat?): Int = when (format) {
        MediaFormat.MP3 -> 5 // already MP3 → skip lame encode
        MediaFormat.M4A -> 4
        MediaFormat.OGG -> 2
        MediaFormat.WEBMA_OPUS, MediaFormat.OPUS, MediaFormat.WEBMA -> 1
        else -> 0
    }

    /** Prefer ~128–160 kbps; penalize very high bitrates that only slow download/convert. */
    private fun bitrateScore(bitrate: Int): Int {
        if (bitrate <= 0) return 0
        // NewPipe may report bps or kbps depending on stream metadata.
        val bps = if (bitrate < 1_000) bitrate * 1_000 else bitrate
        val target = 160_000
        return target - kotlin.math.abs(bps - target)
    }

    private fun extensionFor(stream: AudioStream): String = when (stream.format) {
        MediaFormat.M4A -> "m4a"
        MediaFormat.MP3 -> "mp3"
        MediaFormat.OGG -> "ogg"
        MediaFormat.WEBMA, MediaFormat.WEBMA_OPUS, MediaFormat.OPUS -> "webm"
        else -> "m4a"
    }
}
