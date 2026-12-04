package com.musicmp3.app.download

import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Embeds a JPEG as ID3v2.3 APIC (front cover) so players like Samsung Music show artwork.
 * Works without FFmpeg image codecs (ffmpeg-kit-audio has none).
 */
object Id3CoverEmbedder {

    fun embedJpeg(mp3File: File, jpegFile: File): Boolean {
        if (!mp3File.exists() || !jpegFile.exists() || jpegFile.length() == 0L) return false
        return try {
            val jpeg = jpegFile.readBytes()
            val mp3 = mp3File.readBytes()
            val out = insertApic(mp3, jpeg) ?: return false
            mp3File.writeBytes(out)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun insertApic(mp3: ByteArray, jpeg: ByteArray): ByteArray? {
        val apic = buildApicFrame(jpeg)
        val (tagBody, audioStart) = if (hasId3v2(mp3)) {
            val headerSize = 10
            val tagSize = synchsafeToInt(mp3, 6)
            val end = headerSize + tagSize
            if (end > mp3.size) return null
            stripApicFrames(mp3.copyOfRange(headerSize, end)) to end
        } else {
            ByteArray(0) to 0
        }

        val newBody = tagBody + apic
        val header = buildId3Header(newBody.size)
        val audio = mp3.copyOfRange(audioStart, mp3.size)
        return header + newBody + audio
    }

    private fun hasId3v2(mp3: ByteArray): Boolean =
        mp3.size >= 10 &&
            mp3[0] == 'I'.code.toByte() &&
            mp3[1] == 'D'.code.toByte() &&
            mp3[2] == '3'.code.toByte()

    /** Remove existing APIC frames from an ID3v2.3 body (non-synchsafe frame sizes). */
    private fun stripApicFrames(body: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(body.size)
        var i = 0
        while (i + 10 <= body.size) {
            val id0 = body[i].toInt() and 0xFF
            if (id0 == 0) break // padding
            val frameId = String(body, i, 4, Charsets.ISO_8859_1)
            val frameSize = (
                ((body[i + 4].toInt() and 0xFF) shl 24) or
                    ((body[i + 5].toInt() and 0xFF) shl 16) or
                    ((body[i + 6].toInt() and 0xFF) shl 8) or
                    (body[i + 7].toInt() and 0xFF)
                )
            if (frameSize < 0 || i + 10 + frameSize > body.size) break
            val total = 10 + frameSize
            if (frameId != "APIC") {
                out.write(body, i, total)
            }
            i += total
        }
        return out.toByteArray()
    }

    private fun buildApicFrame(jpeg: ByteArray): ByteArray {
        val mime = "image/jpeg".toByteArray(Charsets.ISO_8859_1)
        // encoding(1) + mime + \0 + picType(1) + description\0 + data
        val payloadSize = 1 + mime.size + 1 + 1 + 1 + jpeg.size
        val frame = ByteArray(10 + payloadSize)
        frame[0] = 'A'.code.toByte()
        frame[1] = 'P'.code.toByte()
        frame[2] = 'I'.code.toByte()
        frame[3] = 'C'.code.toByte()
        writeInt32(frame, 4, payloadSize)
        // flags = 0
        var o = 10
        frame[o++] = 0 // ISO-8859-1
        mime.copyInto(frame, o)
        o += mime.size
        frame[o++] = 0
        frame[o++] = 3 // Cover (front)
        frame[o++] = 0 // empty description
        jpeg.copyInto(frame, o)
        return frame
    }

    private fun buildId3Header(bodySize: Int): ByteArray {
        val header = ByteArray(10)
        header[0] = 'I'.code.toByte()
        header[1] = 'D'.code.toByte()
        header[2] = '3'.code.toByte()
        header[3] = 3 // v2.3.0
        header[4] = 0
        header[5] = 0 // flags
        writeSynchsafe(header, 6, bodySize)
        return header
    }

    private fun writeInt32(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 24) and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 3] = (value and 0xFF).toByte()
    }

    private fun writeSynchsafe(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 21) and 0x7F).toByte()
        buf[offset + 1] = ((value ushr 14) and 0x7F).toByte()
        buf[offset + 2] = ((value ushr 7) and 0x7F).toByte()
        buf[offset + 3] = (value and 0x7F).toByte()
    }

    private fun synchsafeToInt(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0x7F) shl 21) or
            ((buf[offset + 1].toInt() and 0x7F) shl 14) or
            ((buf[offset + 2].toInt() and 0x7F) shl 7) or
            (buf[offset + 3].toInt() and 0x7F)
}
