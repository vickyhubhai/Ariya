/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.localmedia

import java.util.Locale

object SupportedLocalAudio {
    private val supportedExtensions =
        setOf(
            "aac",
            "aif",
            "aifc",
            "aiff",
            "amr",
            "dff",
            "dsd",
            "dsf",
            "flac",
            "m4a",
            "m4b",
            "m4p",
            "mid",
            "mka",
            "mp3",
            "mp4",
            "oga",
            "ogg",
            "opus",
            "wav",
            "weba",
            "webm",
            "3ga",
            "3gp",
        )

    private val blockedExtensions =
        setOf(
            "ape",
            "cue",
            "midi",
            "iso",
            "tta",
            "wv",
            "wvc",
        )

    private val supportedMimeTypes =
        setOf(
            "audio/aac",
            "audio/aac-adts",
            "audio/aiff",
            "audio/amr",
            "audio/amr-wb",
            "audio/dff",
            "audio/dsd",
            "audio/dsf",
            "audio/flac",
            "audio/mp4",
            "audio/mpeg",
            "audio/ogg",
            "audio/opus",
            "audio/wav",
            "audio/wave",
            "audio/webm",
            "audio/x-aac",
            "audio/x-aiff",
            "audio/x-dff",
            "audio/x-dsf",
            "audio/x-flac",
            "audio/x-m4a",
            "audio/x-mka",
            "audio/x-matroska",
            "audio/x-mpeg",
            "audio/x-wav",
            "application/ogg",
            "application/x-dff",
            "application/x-dsf",
            "video/mp4",
            "video/webm",
            "video/3gpp",
        )

    fun isSupported(
        displayName: String?,
        mimeType: String?,
    ): Boolean {
        val extension =
            displayName
                ?.substringAfterLast('.', missingDelimiterValue = "")
                ?.lowercase(Locale.ROOT)
                .orEmpty()

        if (extension in blockedExtensions) return false
        if (extension in supportedExtensions) return true

        val normalizedMime =
            mimeType
                ?.substringBefore(';')
                ?.trim()
                ?.lowercase(Locale.ROOT)
                .orEmpty()

        return normalizedMime in supportedMimeTypes
    }

    fun isSupportedMimeType(mimeType: String?): Boolean {
        val normalizedMime =
            mimeType
                ?.substringBefore(';')
                ?.trim()
                ?.lowercase(Locale.ROOT)
                .orEmpty()

        return normalizedMime in supportedMimeTypes || normalizedMime == "audio/*"
    }
}




