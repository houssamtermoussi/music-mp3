package com.musicmp3.app.download

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File

/**
 * Re-encodes audio to MP3 + ID3 tags. Samsung Music reliably indexes MP3;
 * webm/opus/m4a are often ignored in its track list.
 */
object Mp3Converter {
    fun convertToMp3(
        input: File,
        output: File,
        title: String,
        artist: String,
        album: String = "Music MP3"
    ): File {
        if (output.exists()) output.delete()

        val session = FFmpegKit.executeWithArguments(
            arrayOf(
                "-y",
                "-i", input.absolutePath,
                "-vn",
                "-codec:a", "libmp3lame",
                "-q:a", "2",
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

    private fun sanitizeTag(value: String): String =
        value.replace(Regex("[\\r\\n\"=]"), " ").trim().take(200).ifBlank { "Unknown" }
}
