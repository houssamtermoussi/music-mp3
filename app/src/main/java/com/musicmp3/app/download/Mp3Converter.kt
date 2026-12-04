package com.musicmp3.app.download

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File

/**
 * Re-encodes audio to MP3 + ID3 tags. Samsung Music reliably indexes MP3;
 * webm/opus/m4a are often ignored in its track list.
 * Cover art is embedded as ID3 APIC so Samsung Music shows the icon.
 */
object Mp3Converter {
    fun convertToMp3(
        input: File,
        output: File,
        title: String,
        artist: String,
        album: String = "Music MP3",
        artworkFile: File? = null
    ): File {
        if (output.exists()) output.delete()

        // Already MP3: remux + ID3 only (no re-encode) — near-instant.
        val encoded = if (input.extension.equals("mp3", ignoreCase = true)) {
            remuxWithTags(input, output, title, artist, album)
        } else {
            encodeWithTags(input, output, title, artist, album)
        }

        artworkFile
            ?.takeIf { it.exists() && it.length() > 0 }
            ?.let { Id3CoverEmbedder.embedJpeg(encoded, it) }

        return encoded
    }

    private fun encodeWithTags(
        input: File,
        output: File,
        title: String,
        artist: String,
        album: String
    ): File {
        val session = FFmpegKit.executeWithArguments(
            arrayOf(
                "-y",
                "-i", input.absolutePath,
                "-vn",
                "-codec:a", "libmp3lame",
                // q:a 5 ≈ 130 kbps — good quality, much faster than q:a 2
                "-q:a", "5",
                "-compression_level", "0",
                "-threads", "0",
                "-metadata", "title=${sanitizeTag(title)}",
                "-metadata", "artist=${sanitizeTag(artist)}",
                "-metadata", "album=${sanitizeTag(album)}",
                "-id3v2_version", "3",
                output.absolutePath
            )
        )

        if (!ReturnCode.isSuccess(session.returnCode) || !output.exists() || output.length() < 1024) {
            output.delete()
            val detail = session.failStackTrace?.take(200)
                ?: session.output?.takeLast(200)
                ?: "code=${session.returnCode}"
            throw IllegalStateException("Conversion MP3 échouée: $detail")
        }
        return output
    }

    private fun remuxWithTags(
        input: File,
        output: File,
        title: String,
        artist: String,
        album: String
    ): File {
        val session = FFmpegKit.executeWithArguments(
            arrayOf(
                "-y",
                "-i", input.absolutePath,
                "-c", "copy",
                "-metadata", "title=${sanitizeTag(title)}",
                "-metadata", "artist=${sanitizeTag(artist)}",
                "-metadata", "album=${sanitizeTag(album)}",
                "-id3v2_version", "3",
                output.absolutePath
            )
        )

        if (ReturnCode.isSuccess(session.returnCode) && output.exists() && output.length() >= 1024) {
            return output
        }

        // Fallback: plain copy if remux fails (tags still set via MediaStore).
        output.delete()
        input.copyTo(output, overwrite = true)
        return output
    }

    private fun sanitizeTag(value: String): String =
        value.replace(Regex("[\\r\\n\"=]"), " ").trim().take(200).ifBlank { "Unknown" }
}
