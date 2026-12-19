package moe.rukamori.archivetune.download

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets

class AudioTagWriterTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `embedIntoFlac writes VorbisComment and PICTURE block preserving audio frames`() {
        val rawFrames = byteArrayOf(0xFF.toByte(), 0xF8.toByte(), 0x69, 0x10, 0x01, 0x02, 0x03, 0x04)
        val file = tempFolder.newFile("sample.flac")
        val initialFlac = ByteArrayOutputStream().apply {
            write("fLaC".toByteArray(StandardCharsets.US_ASCII))
            // Final STREAMINFO block (type 0, isLast = 1 -> 0x80, length 34)
            write(0x80)
            write(0x00)
            write(0x00)
            write(34)
            write(ByteArray(34) { 0x11 })
            write(rawFrames)
        }.toByteArray()
        file.writeBytes(initialFlac)

        val minimalPng = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
            0x08, 0x02, 0x00, 0x00, 0x00,
        )

        val writer = AudioTagWriter(OkHttpClient())
        val ok = writer.embedIntoFlac(
            audioFile = file,
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up",
            artworkBytes = minimalPng,
            lyrics = "[00:01.00] Waiting in a car",
            year = "2011",
        )
        assertTrue(ok)

        val tagged = file.readBytes()
        assertEquals("fLaC", String(tagged, 0, 4, StandardCharsets.US_ASCII))

        var offset = 4
        var vorbisComments: List<String> = emptyList()
        var sawPicture = false
        while (offset + 4 <= tagged.size) {
            val headerByte = tagged[offset].toInt() and 0xFF
            val isLast = (headerByte and 0x80) != 0
            val blockType = headerByte and 0x7F
            val len = ((tagged[offset + 1].toInt() and 0xFF) shl 16) or
                ((tagged[offset + 2].toInt() and 0xFF) shl 8) or
                (tagged[offset + 3].toInt() and 0xFF)
            val bodyStart = offset + 4
            if (blockType == 4) {
                vorbisComments = writer.parseVorbisComments(tagged.copyOfRange(bodyStart, bodyStart + len), 0)
            } else if (blockType == 6) {
                sawPicture = true
            }
            offset = bodyStart + len
            if (isLast) break
        }

        assertTrue(sawPicture)
        assertTrue(vorbisComments.contains("TITLE=Midnight City"))
        assertTrue(vorbisComments.contains("ARTIST=M83"))
        assertTrue(vorbisComments.contains("ALBUM=Hurry Up"))
        assertTrue(vorbisComments.contains("YEAR=2011"))
        assertTrue(vorbisComments.contains("LYRICS=[00:01.00] Waiting in a car"))
        assertEquals(rawFrames.toList(), tagged.copyOfRange(offset, tagged.size).toList())
    }

    @Test
    fun `buildId3v2Tag emits valid ID3v23 synchsafe header`() {
        val writer = AudioTagWriter(OkHttpClient())
        val tag = writer.buildId3v2Tag(
            title = "Song",
            artist = "Artist",
            album = "Album",
            artworkBytes = null,
            lyrics = "Hello",
            year = "2026",
        )
        assertTrue(tag.size > 10)
        assertEquals("ID3", String(tag, 0, 3, StandardCharsets.US_ASCII))
        assertEquals(3, tag[3].toInt())
        assertEquals(0, tag[4].toInt())
    }
}
