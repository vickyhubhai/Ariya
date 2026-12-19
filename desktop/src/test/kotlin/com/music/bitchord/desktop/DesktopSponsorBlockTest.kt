/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopSponsorBlockTest {
    @Test
    fun `normalizeApiUrl accepts https endpoints and rejects insecure schemes`() {
        assertEquals("https://sponsor.ajay.app", DesktopSponsorBlock.normalizeApiUrl("  "))
        assertEquals("https://sb.example.org", DesktopSponsorBlock.normalizeApiUrl("https://sb.example.org/"))
        assertNull(DesktopSponsorBlock.normalizeApiUrl("http://sponsor.ajay.app"))
        assertNull(DesktopSponsorBlock.normalizeApiUrl("https://sponsor.ajay.app?foo=bar"))
    }

    @Test
    fun `parseAndFilterSegments merges overlapping skip segments for target video`() {
        val json = """
            [
              {"videoID":"other123","segments":[{"segment":[1.0,9.0],"category":"sponsor","actionType":"skip"}]},
              {"videoID":"vid42","segments":[
                {"segment":[10.0,15.0],"category":"sponsor","actionType":"skip"},
                {"segment":[15.1,22.0],"category":"selfpromo","actionType":"skip"},
                {"segment":[30.0,35.0],"category":"intro","actionType":"mute"},
                {"segment":[40.0,45.0],"category":"outro","actionType":"skip"}
              ]}
            ]
        """.trimIndent()

        val parsed = DesktopSponsorBlock.parseAndFilterSegments(
            body = json,
            videoId = "vid42",
            allowedCategories = setOf("sponsor", "selfpromo", "intro", "outro"),
        )
        assertEquals(
            listOf(
                DesktopSponsorSegment(10_000L, 22_000L),
                DesktopSponsorSegment(40_000L, 45_000L),
            ),
            parsed,
        )
    }

    @Test
    fun `nextSkipTargetMs triggers once inside segment and ignores already skipped segments`() {
        val seg = DesktopSponsorSegment(5_000L, 18_000L)
        val segments = listOf(seg)

        assertNull(DesktopSponsorBlock.nextSkipTargetMs(segments, 4_900L, emptySet()))
        val hit = DesktopSponsorBlock.nextSkipTargetMs(segments, 5_100L, emptySet())
        assertTrue(hit != null && hit.second == 18_000L)
        assertNull(DesktopSponsorBlock.nextSkipTargetMs(segments, 7_000L, setOf(seg)))
    }
}
