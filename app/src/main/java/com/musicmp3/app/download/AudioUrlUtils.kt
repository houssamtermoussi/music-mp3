package com.musicmp3.app.download

import java.net.URI
import java.util.Locale

object AudioUrlUtils {
    private val audioExtensions = setOf("mp3", "m4a", "aac", "ogg", "oga", "opus", "flac", "wav", "wma", "webm")

    private val youtubeHosts = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "youtu.be",
        "music.youtube.com",
        "www.youtu.be"
    )

    /** Hosts that stream DRM / licensed catalogs — not supported for download (except YouTube). */
    private val blockedHosts = setOf(
        "spotify.com", "open.spotify.com",
        "deezer.com", "www.deezer.com",
        "music.apple.com", "itunes.apple.com",
        "tidal.com", "listen.tidal.com",
        "soundcloud.com", "on.soundcloud.com"
    )

    fun extractUrl(text: String): String? {
        val regex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
        return regex.find(text.trim())?.value?.trimEnd('.', ',', ')', ']', '"', '\'')
    }

    fun isYouTubeUrl(url: String): Boolean {
        val host = runCatching { URI(url).host?.lowercase(Locale.US) }.getOrNull() ?: return false
        return youtubeHosts.any { host == it || host.endsWith(".$it") } ||
            host.endsWith("youtube.com")
    }

    fun isLikelyDirectAudioUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        if (isYouTubeUrl(url)) return true
        if (blockedHosts.any { host == it || host.endsWith(".$it") }) return false

        val path = uri.path?.lowercase(Locale.US).orEmpty()
        val ext = path.substringAfterLast('.', missingDelimiterValue = "")
        if (ext in audioExtensions) return true

        // Some CDNs omit extension but set content-type; allow http(s) and validate on download.
        return uri.scheme.equals("http", true) || uri.scheme.equals("https", true)
    }

    fun isBlockedStreamingHost(url: String): Boolean {
        if (isYouTubeUrl(url)) return false
        val host = runCatching { URI(url).host?.lowercase(Locale.US) }.getOrNull() ?: return false
        return blockedHosts.any { host == it || host.endsWith(".$it") }
    }

    fun guessExtension(url: String, contentType: String?): String {
        val pathExt = runCatching {
            URI(url).path?.substringAfterLast('.')?.lowercase(Locale.US)
        }.getOrNull()
        if (pathExt != null && pathExt in audioExtensions) return pathExt

        return when {
            contentType == null -> "mp3"
            contentType.contains("mpeg") || contentType.contains("mp3") -> "mp3"
            contentType.contains("mp4") || contentType.contains("m4a") || contentType.contains("aac") -> "m4a"
            contentType.contains("webm") -> "webm"
            contentType.contains("ogg") || contentType.contains("opus") -> "ogg"
            contentType.contains("flac") -> "flac"
            contentType.contains("wav") -> "wav"
            else -> "mp3"
        }
    }

    fun isAudioContentType(contentType: String?): Boolean {
        if (contentType.isNullOrBlank()) return false
        val ct = contentType.lowercase(Locale.US)
        return ct.startsWith("audio/") ||
            ct.contains("mpeg") ||
            ct.contains("mp4") ||
            ct.contains("webm") ||
            ct.contains("ogg") ||
            ct.contains("flac") ||
            ct.contains("wav") ||
            ct == "application/octet-stream"
    }
}
