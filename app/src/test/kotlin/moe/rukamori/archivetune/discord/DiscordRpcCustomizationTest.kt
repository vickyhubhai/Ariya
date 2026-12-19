/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.discord

import androidx.datastore.preferences.core.mutablePreferencesOf
import moe.rukamori.archivetune.constants.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscordRpcCustomizationTest {
    private val track =
        DiscordRpcTrack(
            title = "Song",
            artist = "Artist",
            album = "Album",
            durationSeconds = 215,
            playlist = "Mix",
            appName = "Ariya",
        )

    @Test
    fun defaultTemplate_usesTitleArtistAlbumAndArtistHover() {
        val fields =
            DiscordRpcEngine.resolveTextFields(
                customization = DiscordRpcCustomization(),
                track = track,
            )

        assertEquals("Ariya", fields.name)
        assertEquals("Song", fields.details)
        assertEquals("Artist", fields.state)
        assertEquals("Album", fields.largeText)
        assertEquals("Artist", fields.smallText)
    }

    @Test
    fun displayToggles_hideDisabledFields() {
        val fields =
            DiscordRpcEngine.resolveTextFields(
                customization =
                    DiscordRpcCustomization(
                        showTitle = false,
                        showArtist = false,
                        showAlbum = false,
                    ),
                track = track,
            )

        assertEquals("Ariya", fields.details)
        assertNull(fields.state)
        assertNull(fields.largeText)
        assertNull(fields.smallText)
    }

    @Test
    fun minimalTemplate_showsTitleOnly() {
        val fields =
            DiscordRpcEngine.resolveTextFields(
                customization = DiscordRpcCustomization(template = DiscordRpcTemplate.MINIMAL.key),
                track = track,
            )

        assertEquals("Song", fields.details)
        assertNull(fields.state)
        assertEquals("Song", fields.largeText)
        assertNull(fields.smallText)
    }

    @Test
    fun detailedTemplate_combinesArtistAlbumAndDuration() {
        val fields =
            DiscordRpcEngine.resolveTextFields(
                customization = DiscordRpcCustomization(template = DiscordRpcTemplate.DETAILED.key),
                track = track,
            )

        assertEquals("Song", fields.details)
        assertEquals("Artist · Album · 3:35", fields.state)
    }

    @Test
    fun aestheticTemplate_usesCustomAestheticFields() {
        val fields =
            DiscordRpcEngine.resolveTextFields(
                customization =
                    DiscordRpcCustomization(
                        template = DiscordRpcTemplate.AESTHETIC.key,
                        aestheticTitleTemplate = "♪ {title}",
                        aestheticStateTemplate = "on {album}",
                    ),
                track = track,
            )

        assertEquals("♪ Song", fields.details)
        assertEquals("on Album", fields.state)
    }

    @Test
    fun customTemplate_resolvesPlaceholders() {
        val fields =
            DiscordRpcEngine.resolveTextFields(
                customization =
                    DiscordRpcCustomization(
                        template = DiscordRpcTemplate.CUSTOM.key,
                        customTitleTemplate = "{title} on {app}",
                        customDetailsTemplate = "{title} · {album} · {duration}",
                        customStateTemplate = "from {playlist}",
                        customLargeTextTemplate = "{artist} — {album}",
                        customSmallTextTemplate = "{duration}",
                    ),
                track = track,
            )

        assertEquals("Song on Ariya", fields.name)
        assertEquals("Song · Album · 3:35", fields.details)
        assertEquals("from Mix", fields.state)
        assertEquals("Artist — Album", fields.largeText)
        assertEquals("3:35", fields.smallText)
    }

    @Test
    fun customTemplate_blankFieldsFallBackToLegacySources() {
        val fields =
            DiscordRpcEngine.resolveTextFields(
                customization =
                    DiscordRpcCustomization(
                        template = DiscordRpcTemplate.CUSTOM.key,
                        nameSource = "APP",
                        detailsSource = "SONG",
                        stateSource = "ARTIST",
                        largeTextSource = "album",
                        smallImageType = "artist",
                    ),
                track = track,
            )

        assertEquals("Ariya", fields.name)
        assertEquals("Song", fields.details)
        assertEquals("Artist", fields.state)
        assertEquals("Album", fields.largeText)
        assertEquals("Artist on Ariya", fields.smallText)
    }

    @Test
    fun formatTemplate_cleansEmptyAndRepeatedSeparators() {
        val values = mapOf("title" to "Song", "artist" to "", "album" to " Album ")

        assertEquals("Song", DiscordRpcEngine.formatTemplate("{title} · {artist}", values))
        assertEquals("Song", DiscordRpcEngine.formatTemplate("{title} ({artist})", values))
        assertEquals("Song", DiscordRpcEngine.formatTemplate("{title} · · · {artist}", values))
        assertEquals("Album", DiscordRpcEngine.formatTemplate("{album}", values))
    }

    @Test
    fun formatTemplate_fallsBackWhenTemplateIsBlankOrEmpty() {
        val values = mapOf("title" to "Song")

        assertEquals("Fallback", DiscordRpcEngine.formatTemplate("", values, fallback = "Fallback"))
        assertEquals("Default", DiscordRpcEngine.formatTemplate("{artist}", values, fallback = "Default"))
    }

    @Test
    fun pausedOverrides_replaceDetailsStateAndHoverText() {
        val fields =
            DiscordRpcEngine.resolveTextFields(
                customization =
                    DiscordRpcCustomization(
                        pausedDetailsTemplate = "Paused — {title}",
                        pausedStateTemplate = "by {artist}",
                        pausedSmallTextTemplate = "Paused by user",
                    ),
                track = track,
                isPaused = true,
                pausedLabel = "Paused",
            )

        assertEquals("Paused — Song", fields.details)
        assertEquals("by Artist", fields.state)
        assertEquals("Paused by user", fields.smallText)
        assertEquals("Album", fields.largeText)
    }

    @Test
    fun pausedWithoutOverrides_usesPausedLabelHover() {
        val fields =
            DiscordRpcEngine.resolveTextFields(
                customization = DiscordRpcCustomization(),
                track = track,
                isPaused = true,
                pausedLabel = "Paused",
            )

        assertEquals("Song", fields.details)
        assertEquals("Paused", fields.smallText)
    }

    @Test
    fun idleFields_resolveAppPlaylistAndHidePlaylistToggle() {
        val shown =
            DiscordRpcEngine.resolveIdleFields(
                customization = DiscordRpcCustomization(idleDetailsTemplate = "Idle on {app} · {playlist}"),
                appName = "Ariya",
                playlist = "Mix",
            )
        val hidden =
            DiscordRpcEngine.resolveIdleFields(
                customization =
                    DiscordRpcCustomization(
                        showPlaylist = false,
                        idleDetailsTemplate = "Idle · {playlist}",
                    ),
                appName = "Ariya",
                playlist = "Mix",
            )

        assertEquals("Idle on Ariya · Mix", shown.details)
        assertEquals("Ariya", shown.state)
        assertEquals("Idle", hidden.details)
    }

    @Test
    fun buildTimestamps_clampsPositionAndHonoursToggles() {
        val base =
            DiscordRpcEngine.buildTimestamps(
                customization = DiscordRpcCustomization(),
                durationSeconds = 200,
                positionMs = 50_000L,
                nowMs = 1_000_000L,
                isPaused = false,
            )
        assertEquals(950L, base.startEpochSeconds)
        assertEquals(1150L, base.endEpochSeconds)

        val clamped =
            DiscordRpcEngine.buildTimestamps(
                customization = DiscordRpcCustomization(),
                durationSeconds = 200,
                positionMs = 500_000L,
                nowMs = 1_000_000L,
                isPaused = false,
            )
        assertEquals(800L, clamped.startEpochSeconds)
        assertEquals(1000L, clamped.endEpochSeconds)

        val noEnd =
            DiscordRpcEngine.buildTimestamps(
                customization = DiscordRpcCustomization(showDuration = false),
                durationSeconds = 200,
                positionMs = 50_000L,
                nowMs = 1_000_000L,
                isPaused = false,
            )
        assertEquals(950L, noEnd.startEpochSeconds)
        assertNull(noEnd.endEpochSeconds)

        val paused =
            DiscordRpcEngine.buildTimestamps(
                customization = DiscordRpcCustomization(),
                durationSeconds = 200,
                positionMs = 50_000L,
                nowMs = 1_000_000L,
                isPaused = true,
            )
        assertNull(paused.startEpochSeconds)
        assertNull(paused.endEpochSeconds)

        val timestampsOff =
            DiscordRpcEngine.buildTimestamps(
                customization = DiscordRpcCustomization(showTimestamp = false),
                durationSeconds = 200,
                positionMs = 50_000L,
                nowMs = 1_000_000L,
                isPaused = false,
            )
        assertNull(timestampsOff.startEpochSeconds)
        assertNull(timestampsOff.endEpochSeconds)
    }

    @Test
    fun resolveApplicationId_fallsBackForInvalidValues() {
        assertEquals(123L, DiscordRpcEngine.resolveApplicationId(" 123 ", 42L))
        assertEquals(42L, DiscordRpcEngine.resolveApplicationId("", 42L))
        assertEquals(42L, DiscordRpcEngine.resolveApplicationId(null, 42L))
        assertEquals(42L, DiscordRpcEngine.resolveApplicationId("0", 42L))
        assertEquals(42L, DiscordRpcEngine.resolveApplicationId("-7", 42L))
        assertEquals(42L, DiscordRpcEngine.resolveApplicationId("not-a-number", 42L))
        assertEquals(42L, DiscordRpcEngine.resolveApplicationId("99999999999999999999999", 42L))
    }

    @Test
    fun resolveUpdateIntervalSeconds_clampsToDiscordSafeRange() {
        assertEquals(15, DiscordRpcEngine.resolveUpdateIntervalSeconds(null))
        assertEquals(15, DiscordRpcEngine.resolveUpdateIntervalSeconds(""))
        assertEquals(15, DiscordRpcEngine.resolveUpdateIntervalSeconds("abc"))
        assertEquals(15, DiscordRpcEngine.resolveUpdateIntervalSeconds("1"))
        assertEquals(15, DiscordRpcEngine.resolveUpdateIntervalSeconds("15"))
        assertEquals(45, DiscordRpcEngine.resolveUpdateIntervalSeconds(" 45 "))
        assertEquals(300, DiscordRpcEngine.resolveUpdateIntervalSeconds("999"))
    }

    @Test
    fun resolveImageSource_usesSelectionThenFallback() {
        assertEquals(
            "thumb",
            DiscordRpcEngine.resolveImageSource(
                imageType = "thumbnail",
                customUrl = "",
                customAssetId = "",
                thumbnailUrl = "thumb",
                artistUrl = "artist",
                fallback = "appicon",
                appIconUrl = "icon",
            ),
        )
        assertEquals(
            "icon",
            DiscordRpcEngine.resolveImageSource(
                imageType = "thumbnail",
                customUrl = "",
                customAssetId = "",
                thumbnailUrl = null,
                artistUrl = "artist",
                fallback = "appicon",
                appIconUrl = "icon",
            ),
        )
        assertEquals(
            "artist",
            DiscordRpcEngine.resolveImageSource(
                imageType = "appicon",
                customUrl = "",
                customAssetId = "",
                thumbnailUrl = null,
                artistUrl = "artist",
                fallback = "artist",
                appIconUrl = null,
            ),
        )
        assertEquals(
            "https://example.com/art.png",
            DiscordRpcEngine.resolveImageSource(
                imageType = "custom",
                customUrl = "example.com/art.png",
                customAssetId = "",
                thumbnailUrl = "thumb",
                artistUrl = "artist",
                fallback = "none",
                appIconUrl = "icon",
            ),
        )
        assertEquals(
            "asset_override",
            DiscordRpcEngine.resolveImageSource(
                imageType = "appicon",
                customUrl = "",
                customAssetId = "asset_override",
                thumbnailUrl = "thumb",
                artistUrl = "artist",
                fallback = "none",
                appIconUrl = "icon",
            ),
        )
        assertNull(
            DiscordRpcEngine.resolveImageSource(
                imageType = "dontshow",
                customUrl = "",
                customAssetId = "asset_override",
                thumbnailUrl = "thumb",
                artistUrl = "artist",
                fallback = "appicon",
                appIconUrl = "icon",
            ),
        )
        assertNull(
            DiscordRpcEngine.resolveImageSource(
                imageType = "thumbnail",
                customUrl = "",
                customAssetId = "",
                thumbnailUrl = null,
                artistUrl = null,
                fallback = "none",
                appIconUrl = "icon",
            ),
        )
    }

    @Test
    fun activitySignature_ignoresTimestampsWhenRequestedAndDetectsChanges() {
        val base =
            DiscordPresenceActivity(
                applicationId = 42L,
                name = "Ariya",
                type = DiscordActivityType.Listening,
                details = "Song",
                state = "Artist",
                assets = DiscordPresenceAssets(largeImage = "thumb", largeText = "Album"),
                timestamps = DiscordPresenceTimestamps(100L, 300L),
            )
        val shifted = base.copy(timestamps = DiscordPresenceTimestamps(1000L, 1200L))
        val changed = base.copy(details = "Other Song")

        assertEquals(
            DiscordRpcEngine.activitySignature(base, includeTimestamps = false),
            DiscordRpcEngine.activitySignature(shifted, includeTimestamps = false),
        )
        assertNotEquals(
            DiscordRpcEngine.activitySignature(base, includeTimestamps = true),
            DiscordRpcEngine.activitySignature(shifted, includeTimestamps = true),
        )
        assertNotEquals(
            DiscordRpcEngine.activitySignature(base, includeTimestamps = false),
            DiscordRpcEngine.activitySignature(changed, includeTimestamps = false),
        )
    }

    @Test
    fun updateGate_dedupesThrottlesAndAllowsForceTrackAndSeek() {
        val gate = DiscordRpcUpdateGate()
        assertTrue(gate.shouldSend("sig", 1_000L, false, false, 0L, 15_000L))
        gate.markSent("sig", 1_000L, false, 0L)

        assertFalse(gate.shouldSend("sig", 2_000L, false, false, 1_000L, 15_000L))
        assertTrue(gate.shouldSend("sig", 1_000L, false, true, 1_000L, 15_000L))
        assertTrue(gate.shouldSend("other", 2_000L, false, false, 1_000L, 15_000L))
        assertTrue(gate.shouldSend("sig", 1_000L, true, false, 1_000L, 15_000L))
        assertTrue(gate.shouldSend("sig", 6_000L, false, false, 1_000L, 15_000L))
        assertFalse(gate.shouldSend("sig", 3_500L, false, false, 1_000L, 15_000L))
        assertTrue(gate.shouldSend("sig", 1_000L, false, false, 15_000L, 15_000L))
        gate.reset()
        assertTrue(gate.shouldSend("sig", 1_000L, false, false, 15_000L, 15_000L))
    }

    @Test
    fun preferencesMapping_readsDefaultsAndCustomValues() {
        val defaults = mutablePreferencesOf().toDiscordRpcCustomization()
        assertEquals(DiscordRpcTemplate.DEFAULT.key, defaults.template)
        assertEquals(DiscordRpcEngine.MIN_UPDATE_INTERVAL_SECONDS, defaults.updateIntervalSeconds)
        assertEquals(DiscordArtworkFallback.APP_ICON.key, defaults.artworkFallback)
        assertTrue(defaults.autoConnectOnLaunch)

        val prefs =
            mutablePreferencesOf(
                DiscordRpcTemplateKey to "not-a-template",
                DiscordRpcShowArtistKey to false,
                DiscordRpcUpdateIntervalKey to "999",
                DiscordRpcRefreshModeKey to "interval",
                DiscordRpcArtworkFallbackKey to "invalid",
                DiscordRpcCustomApplicationIdKey to "12345",
                DiscordRpcDisconnectOnStopKey to false,
            )
        val mapped = prefs.toDiscordRpcCustomization()
        assertEquals(DiscordRpcTemplate.DEFAULT.key, mapped.template)
        assertFalse(mapped.showArtist)
        assertEquals(300, mapped.updateIntervalSeconds)
        assertEquals(DiscordRpcRefreshMode.INTERVAL.key, mapped.refreshMode)
        assertEquals(DiscordArtworkFallback.APP_ICON.key, mapped.artworkFallback)
        assertEquals("12345", mapped.customApplicationId)
        assertFalse(mapped.disconnectOnStop)
    }

    @Test
    fun tokenExpiryCheck_handlesMissingFutureAndPastTimestamps() {
        assertFalse(DiscordOAuthRepository.isTokenExpired(0L, nowMillis = 10_000L))
        assertFalse(DiscordOAuthRepository.isTokenExpired(20_000L, nowMillis = 10_000L))
        assertTrue(DiscordOAuthRepository.isTokenExpired(10_000L, nowMillis = 10_000L))
        assertTrue(DiscordOAuthRepository.isTokenExpired(5_000L, nowMillis = 10_000L))
    }
}
