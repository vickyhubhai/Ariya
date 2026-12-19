package com.music.bitchord.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/**
 * The `SHA256SUMS.txt` a release publishes and the hash it claims for one of its own files.
 *
 * The format is the one `sha256sum` itself writes: the digest, whitespace, an optional `*` for
 * binary mode, then the file name. Lines the updater cannot read are skipped rather than guessed
 * at; a missing name is a failure to install, not a reason to trust the download.
 */
internal object DesktopUpdateChecksums {

    private val line = Regex("""^([0-9a-fA-F]{64})\s+\*?(.+)$""")

    fun parse(text: String): Map<String, String> = buildMap {
        text.lineSequence().forEach { raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith('#')) return@forEach
            val match = line.matchEntire(trimmed) ?: return@forEach
            val name = match.groupValues[2].trim()
            if (name.isNotEmpty()) put(name, match.groupValues[1].lowercase())
        }
    }

    fun expected(text: String, assetName: String): String? = parse(text)[assetName]

    /** The lowercase hex digest of the file's actual bytes. */
    fun sha256(file: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(file).buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read > 0) digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
