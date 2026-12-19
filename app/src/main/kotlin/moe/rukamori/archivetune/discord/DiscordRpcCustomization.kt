/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.discord

import java.util.Locale

enum class DiscordRpcTemplate(val key: String) {
    DEFAULT("DEFAULT"),
    MINIMAL("MINIMAL"),
    DETAILED("DETAILED"),
    AESTHETIC("AESTHETIC"),
    CUSTOM("CUSTOM"),
    ;

    companion object {
        fun fromKey(key: String?): DiscordRpcTemplate =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: DEFAULT
    }
}

enum class DiscordRpcRefreshMode(val key: String) {
    EVENT_DRIVEN("events"),
    INTERVAL("interval"),
    ;

    companion object {
        fun fromKey(value: String?): DiscordRpcRefreshMode =
            entries.firstOrNull { it.key.equals(value?.trim(), ignoreCase = true) } ?: EVENT_DRIVEN
    }
}

enum class DiscordArtworkFallback(val key: String) {
    APP_ICON("appicon"),
    ARTIST("artist"),
    NONE("none"),
    ;

    companion object {
        fun fromKey(value: String?): DiscordArtworkFallback =
            entries.firstOrNull { it.key.equals(value?.trim(), ignoreCase = true) } ?: APP_ICON
    }
}

data class DiscordRpcCustomization(
    val template: String = DiscordRpcTemplate.DEFAULT.key,
    val showWhenPaused: Boolean = false,
    val showTitle: Boolean = true,
    val showArtist: Boolean = true,
    val showAlbum: Boolean = true,
    val showPlaylist: Boolean = true,
    val showTimestamp: Boolean = true,
    val showDuration: Boolean = true,
    val customTitleTemplate: String = "",
    val customDetailsTemplate: String = "",
    val customStateTemplate: String = "",
    val customLargeTextTemplate: String = "",
    val customSmallTextTemplate: String = "",
    val aestheticTitleTemplate: String = DiscordRpcEngine.DEFAULT_AESTHETIC_TITLE,
    val aestheticStateTemplate: String = DiscordRpcEngine.DEFAULT_AESTHETIC_STATE,
    val pausedDetailsTemplate: String = "",
    val pausedStateTemplate: String = "",
    val pausedSmallTextTemplate: String = "",
    val idleDetailsTemplate: String = DiscordRpcEngine.DEFAULT_IDLE_DETAILS,
    val idleStateTemplate: String = DiscordRpcEngine.DEFAULT_IDLE_STATE,
    val hideWhenIdle: Boolean = true,
    val refreshMode: String = DiscordRpcRefreshMode.EVENT_DRIVEN.key,
    val updateIntervalSeconds: Int = DiscordRpcEngine.MIN_UPDATE_INTERVAL_SECONDS,
    val artworkFallback: String = DiscordArtworkFallback.APP_ICON.key,
    val largeImageType: String = "thumbnail",
    val largeImageCustomUrl: String = "",
    val largeImageAssetId: String = "",
    val smallImageType: String = "artist",
    val smallImageCustomUrl: String = "",
    val smallImageAssetId: String = "",
    val largeTextSource: String = "album",
    val largeTextCustom: String = "",
    val nameSource: String = "APP",
    val detailsSource: String = "SONG",
    val stateSource: String = "ARTIST",
    val activityType: String = "LISTENING",
    val platform: String = "android",
    val presenceStatus: String = "online",
    val customApplicationId: String = "",
    val autoConnectOnLaunch: Boolean = true,
    val autoConnectOnMusicStart: Boolean = true,
    val disconnectOnStop: Boolean = true,
)

data class DiscordRpcTrack(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationSeconds: Int = 0,
    val playlist: String = "",
    val appName: String = DiscordRpcEngine.DEFAULT_APP_NAME,
)

data class DiscordRpcTextFields(
    val name: String,
    val details: String?,
    val state: String?,
    val largeText: String?,
    val smallText: String?,
)

object DiscordRpcEngine {
    const val DEFAULT_APP_NAME = "Ariya"
    const val APP_ICON_URL =
        "https://raw.githubusercontent.com/vickyhubhai/Ariya/main/assets/ic_launcher.webp"
    const val SEEK_TOLERANCE_MS = 3_000L
    const val DEFAULT_AESTHETIC_TITLE = "✦ {title}"
    const val DEFAULT_AESTHETIC_STATE = "♪ {artist}"
    const val DEFAULT_IDLE_DETAILS = "Idle"
    const val DEFAULT_IDLE_STATE = "{app}"
    const val MIN_UPDATE_INTERVAL_SECONDS = 15
    const val MAX_UPDATE_INTERVAL_SECONDS = 300

    val PLACEHOLDERS = listOf("{title}", "{artist}", "{album}", "{duration}", "{playlist}", "{app}")

    private val placeholderRegex = Regex("\\{(title|artist|album|duration|playlist|app)\\}", RegexOption.IGNORE_CASE)
    private val whitespaceRegex = Regex("\\s+")
    private val emptyBracketsRegex = Regex("\\(\\s*\\)|\\[\\s*\\]|\\{\\s*\\}")
    private val repeatedSeparatorRegex = Regex("(?:\\s*[·•|]\\s*){2,}")
    private val spacedSeparatorRegex = Regex("\\s*([·•|])\\s*")
    private val edgeSeparators = charArrayOf('·', '•', '|', '—', '–', '-', ',', ':', ';', ' ')

    fun formatDuration(seconds: Int): String {
        if (seconds <= 0) return ""
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, secs)
        }
    }

    fun formatTemplate(
        pattern: String?,
        values: Map<String, String>,
        fallback: String? = null,
        maxLength: Int = 128,
    ): String? {
        val raw = pattern?.trim().orEmpty()
        if (raw.isEmpty()) return cleanDiscordText(fallback, maxLength)
        val replaced =
            placeholderRegex.replace(raw) { match ->
                values[match.groupValues[1].lowercase(Locale.US)].orEmpty()
            }
        return cleanDiscordText(replaced, maxLength) ?: cleanDiscordText(fallback, maxLength)
    }

    fun cleanDiscordText(
        text: String?,
        maxLength: Int = 128,
    ): String? {
        var value = text?.replace(whitespaceRegex, " ")?.trim().orEmpty()
        if (value.isEmpty()) return null
        value = value.replace(emptyBracketsRegex, "")
        value = value.replace(repeatedSeparatorRegex, " · ")
        value = value.replace(spacedSeparatorRegex, " $1 ")
        value = value.trim().trim(*edgeSeparators)
        value = value.replace(whitespaceRegex, " ").trim()
        if (value.isEmpty()) return null
        return value.take(maxLength)
    }

    fun placeholderValues(
        customization: DiscordRpcCustomization,
        track: DiscordRpcTrack,
    ): Map<String, String> {
        val appName = track.appName.trim().ifBlank { DEFAULT_APP_NAME }
        val durationSeconds = track.durationSeconds.coerceAtLeast(0)
        return mapOf(
            "title" to if (customization.showTitle) track.title.trim() else "",
            "artist" to if (customization.showArtist) track.artist.trim() else "",
            "album" to if (customization.showAlbum) track.album.trim() else "",
            "duration" to
                if (customization.showDuration && durationSeconds > 0) {
                    formatDuration(durationSeconds)
                } else {
                    ""
                },
            "playlist" to if (customization.showPlaylist) track.playlist.trim() else "",
            "app" to appName,
        )
    }

    fun resolveTextFields(
        customization: DiscordRpcCustomization,
        track: DiscordRpcTrack,
        isPaused: Boolean = false,
        pausedLabel: String = "Paused",
    ): DiscordRpcTextFields {
        val template = DiscordRpcTemplate.fromKey(customization.template)
        val values = placeholderValues(customization, track)
        val appName = values["app"] ?: DEFAULT_APP_NAME

        fun formatted(
            pattern: String?,
            fallback: String? = null,
        ): String? = formatTemplate(pattern, values, fallback)

        val base =
            when (template) {
                DiscordRpcTemplate.DEFAULT -> {
                    DiscordRpcTextFields(
                        name = appName,
                        details = normalizedRequired(formatted("{title}"), appName),
                        state = normalizedOptional(formatted("{artist}")),
                        largeText = normalizedOptional(formatted("{album}")),
                        smallText = normalizedOptional(formatted("{artist}")),
                    )
                }

                DiscordRpcTemplate.MINIMAL -> {
                    DiscordRpcTextFields(
                        name = appName,
                        details = normalizedRequired(formatted("{title}"), appName),
                        state = null,
                        largeText = normalizedOptional(formatted("{title}")),
                        smallText = null,
                    )
                }

                DiscordRpcTemplate.DETAILED -> {
                    DiscordRpcTextFields(
                        name = appName,
                        details = normalizedRequired(formatted("{title}"), appName),
                        state = normalizedOptional(formatted("{artist} · {album} · {duration}")),
                        largeText = normalizedOptional(formatted("{album}")),
                        smallText = normalizedOptional(formatted("{artist}")),
                    )
                }

                DiscordRpcTemplate.AESTHETIC -> {
                    val aestheticTitle =
                        customization.aestheticTitleTemplate.ifBlank { DEFAULT_AESTHETIC_TITLE }
                    val aestheticState =
                        customization.aestheticStateTemplate.ifBlank { DEFAULT_AESTHETIC_STATE }
                    DiscordRpcTextFields(
                        name = appName,
                        details =
                            normalizedRequired(
                                formatted(aestheticTitle) ?: formatted("{title}"),
                                appName,
                            ),
                        state = normalizedOptional(formatted(aestheticState) ?: formatted("{artist}")),
                        largeText = normalizedOptional(formatted("{album}")),
                        smallText = normalizedOptional(formatted("{artist}")),
                    )
                }

                DiscordRpcTemplate.CUSTOM -> {
                    val customName = formatted(customization.customTitleTemplate)
                    val legacyName = legacySource(customization.nameSource, values, appName)
                    val name = normalizedRequired(customName ?: legacyName, appName)

                    val customDetails = formatted(customization.customDetailsTemplate)
                    val legacyDetails = legacySource(customization.detailsSource, values, appName)
                    val details = normalizedRequired(customDetails ?: legacyDetails, appName)

                    val customState = formatted(customization.customStateTemplate)
                    val legacyState = legacySource(customization.stateSource, values, appName)
                    val state = normalizedOptional(customState ?: legacyState)

                    val largeText = resolveLegacyLargeText(customization, values, appName)
                    val smallText = resolveLegacySmallText(customization, values, appName)

                    DiscordRpcTextFields(
                        name = name,
                        details = details,
                        state = state,
                        largeText = largeText,
                        smallText = smallText,
                    )
                }
            }

        if (!isPaused) return base

        val pausedDetails = formatted(customization.pausedDetailsTemplate)
        val pausedState = formatted(customization.pausedStateTemplate)
        val pausedHover =
            if (customization.pausedSmallTextTemplate.isNotBlank()) {
                formatted(customization.pausedSmallTextTemplate)
            } else {
                cleanDiscordText(pausedLabel)
            }
        return base.copy(
            details = normalizedRequired(pausedDetails ?: base.details, appName),
            state = normalizedOptional(pausedState) ?: base.state,
            smallText = normalizedOptional(pausedHover) ?: normalizedOptional(cleanDiscordText(pausedLabel)),
        )
    }

    fun resolveIdleFields(
        customization: DiscordRpcCustomization,
        appName: String,
        playlist: String = "",
    ): DiscordRpcTextFields {
        val effectiveApp = appName.trim().ifBlank { DEFAULT_APP_NAME }
        val values =
            mapOf(
                "title" to "",
                "artist" to "",
                "album" to "",
                "duration" to "",
                "playlist" to if (customization.showPlaylist) playlist.trim() else "",
                "app" to effectiveApp,
            )
        val details =
            normalizedRequired(
                formatTemplate(customization.idleDetailsTemplate, values),
                effectiveApp,
            )
        val state =
            normalizedOptional(
                formatTemplate(customization.idleStateTemplate, values),
            )
        return DiscordRpcTextFields(
            name = effectiveApp,
            details = details,
            state = state,
            largeText = effectiveApp,
            smallText = null,
        )
    }

    fun buildTimestamps(
        customization: DiscordRpcCustomization,
        durationSeconds: Int,
        positionMs: Long,
        nowMs: Long,
        isPaused: Boolean,
    ): DiscordPresenceTimestamps {
        if (isPaused || !customization.showTimestamp) return DiscordPresenceTimestamps()
        val durationMs = durationSeconds.coerceAtLeast(0).toLong() * 1000L
        var position = positionMs.coerceAtLeast(0L)
        if (durationMs > 0L) position = position.coerceAtMost(durationMs)
        val startMs = nowMs - position
        val startSeconds = startMs / 1000L
        val endSeconds =
            if (customization.showDuration && durationMs > 0L) {
                (startMs + durationMs) / 1000L
            } else {
                null
            }
        return DiscordPresenceTimestamps(
            startEpochSeconds = startSeconds,
            endEpochSeconds = endSeconds,
        )
    }

    fun resolveApplicationId(
        raw: String?,
        defaultId: Long,
    ): Long {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return defaultId
        val parsed = cleaned.toLongOrNull() ?: return defaultId
        return if (parsed > 0L) parsed else defaultId
    }

    fun resolveUpdateIntervalSeconds(raw: String?): Int {
        val parsed = raw?.trim()?.toIntOrNull() ?: return MIN_UPDATE_INTERVAL_SECONDS
        return parsed.coerceIn(MIN_UPDATE_INTERVAL_SECONDS, MAX_UPDATE_INTERVAL_SECONDS)
    }

    fun resolveImageSource(
        imageType: String,
        customUrl: String?,
        customAssetId: String?,
        thumbnailUrl: String?,
        artistUrl: String?,
        fallback: String,
        appIconUrl: String?,
    ): String? {
        val type = imageType.trim().lowercase(Locale.US)
        if (type == "dontshow" || type == "none") return null
        val thumb = thumbnailUrl?.trim()?.takeIf { it.isNotEmpty() }
        val artist = artistUrl?.trim()?.takeIf { it.isNotEmpty() }
        val appIcon = appIconUrl?.trim()?.takeIf { it.isNotEmpty() }
        customAssetId?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val direct =
            when (type) {
                "thumbnail", "song", "album" -> thumb
                "artist" -> artist ?: thumb
                "appicon" -> appIcon
                "custom", "custom_asset" -> normalizeImageUrl(customUrl)
                else -> thumb
            }
        if (!direct.isNullOrBlank()) return direct
        return when (DiscordArtworkFallback.fromKey(fallback)) {
            DiscordArtworkFallback.APP_ICON -> appIcon
            DiscordArtworkFallback.ARTIST -> artist ?: appIcon
            DiscordArtworkFallback.NONE -> null
        }
    }

    fun activitySignature(
        activity: DiscordPresenceActivity,
        includeTimestamps: Boolean = true,
    ): String =
        buildString {
            append(activity.applicationId).append('|')
            append(activity.name.orEmpty()).append('|')
            append(activity.type.nativeValue).append('|')
            append(activity.details.orEmpty()).append('|')
            append(activity.state.orEmpty()).append('|')
            append(activity.detailsUrl.orEmpty()).append('|')
            append(activity.stateUrl.orEmpty()).append('|')
            append(activity.assets.largeImage.orEmpty()).append('|')
            append(activity.assets.largeText.orEmpty()).append('|')
            append(activity.assets.largeUrl.orEmpty()).append('|')
            append(activity.assets.smallImage.orEmpty()).append('|')
            append(activity.assets.smallText.orEmpty()).append('|')
            append(activity.assets.smallUrl.orEmpty()).append('|')
            if (includeTimestamps) {
                append(activity.timestamps.startEpochSeconds).append('|')
                append(activity.timestamps.endEpochSeconds).append('|')
            }
            activity.buttons.forEach { button ->
                append(button.label).append('=').append(button.url).append(';')
            }
            append('|').append(activity.statusDisplayType.nativeValue)
            append('|').append(activity.supportedPlatforms)
            append('|').append(activity.onlineStatus.nativeValue)
        }

    private fun normalizedRequired(
        value: String?,
        fallback: String,
    ): String {
        val cleaned = cleanDiscordText(value)
        if (cleaned != null && cleaned.length >= 2) return cleaned
        return cleanDiscordText(fallback)?.takeIf { it.length >= 2 } ?: DEFAULT_APP_NAME
    }

    private fun normalizedOptional(value: String?): String? {
        val cleaned = cleanDiscordText(value) ?: return null
        return cleaned.takeIf { it.length >= 2 }
    }

    private fun legacySource(
        source: String,
        values: Map<String, String>,
        appName: String,
    ): String? =
        when (source.trim().uppercase(Locale.US)) {
            "ARTIST" -> values["artist"]
            "ALBUM" -> values["album"]
            "SONG" -> values["title"]
            "APP" -> appName
            else -> values["title"]?.takeIf { it.isNotBlank() }
        }

    private fun resolveLegacyLargeText(
        customization: DiscordRpcCustomization,
        values: Map<String, String>,
        appName: String,
    ): String? {
        if (customization.customLargeTextTemplate.isNotBlank()) {
            return normalizedOptional(formatTemplate(customization.customLargeTextTemplate, values))
        }
        return normalizedOptional(
            when (customization.largeTextSource.trim().lowercase(Locale.US)) {
                "song" -> values["title"]
                "artist" -> values["artist"]
                "album" -> values["album"]
                "app" -> appName
                "custom" -> trimToNull(customization.largeTextCustom)
                "dontshow", "none" -> null
                else -> values["album"]
            },
        )
    }

    private fun resolveLegacySmallText(
        customization: DiscordRpcCustomization,
        values: Map<String, String>,
        appName: String,
    ): String? {
        if (customization.customSmallTextTemplate.isNotBlank()) {
            return normalizedOptional(formatTemplate(customization.customSmallTextTemplate, values))
        }
        if (customization.smallImageType.lowercase(Locale.US) in setOf("dontshow", "none")) {
            return null
        }
        val base =
            when (customization.smallImageType.trim().lowercase(Locale.US)) {
                "song" -> values["title"]
                "artist" -> values["artist"]
                "thumbnail", "album" -> values["album"]
                "appicon", "app" -> appName
                else -> values["artist"]
            }?.takeIf { it.isNotBlank() } ?: return null
        return normalizedOptional("$base on $appName")
    }

    private fun trimToNull(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() }

    private fun normalizeImageUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("mp:", ignoreCase = true)
        ) {
            return trimmed
        }
        if (trimmed.contains('.') && !trimmed.contains(' ')) return "https://$trimmed"
        return trimmed
    }
}
