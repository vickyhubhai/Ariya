package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The About page's contributor list is GitHub's answer, not a hand-written one: anything the parser
 * lets through is shown as a person who worked on the app, so the rules it applies — no bots, no
 * blank logins, a cap, and a working profile link for everyone — are what keep the page honest.
 */
class DesktopContributorsTest {

    @Test
    fun `contributors are read with what the page draws`() {
        val contributors = parseContributors(PAGE)
        assertEquals(listOf("terrorbhai", "mikooochi"), contributors.map { it.login })

        val first = contributors.first()
        assertEquals("https://avatars.githubusercontent.com/u/1?v=4", first.avatarUrl)
        assertEquals("https://github.com/terrorbhai", first.profileUrl)
        assertEquals(812, first.contributions)
    }

    @Test
    fun `bots are dropped whether they say so in their type or their login`() {
        val logins = parseContributors(PAGE).map { it.login }
        assertTrue("dependabot[bot]" !in logins)
        assertTrue("ci-runner" !in logins)
    }

    @Test
    fun `a contributor without a profile link still gets one`() {
        val contributor = parseContributors(PAGE).single { it.login == "mikooochi" }
        assertEquals("https://github.com/mikooochi", contributor.profileUrl)
    }

    @Test
    fun `a contributor without a count or an avatar is still listed`() {
        val contributor = parseContributors("""[{"login":"quiet"}]""").single()
        assertEquals(0, contributor.contributions)
        assertEquals("", contributor.avatarUrl)
    }

    @Test
    fun `entries that are not contributors are skipped`() {
        val contributors = parseContributors(
            """[1, "someone", null, {"login":"   "}, {"login":null}, {}, {"login":"real"}]""",
        )
        assertEquals(listOf("real"), contributors.map { it.login })
    }

    @Test
    fun `an unreadable answer produces no rows rather than an exception`() {
        listOf("", "not json", "null", "{}", "\"hello\"", "<html>rate limited</html>").forEach {
            assertTrue(parseContributors(it).isEmpty(), "'$it' should parse to nothing")
        }
    }

    @Test
    fun `the list stops at the page's limit`() {
        val body = (1..(CONTRIBUTOR_LIMIT + 5)).joinToString(prefix = "[", postfix = "]") { index ->
            """{"login":"dev$index","avatar_url":"https://example.invalid/$index.png","contributions":$index}"""
        }
        val contributors = parseContributors(body)
        assertEquals(CONTRIBUTOR_LIMIT, contributors.size)
        assertEquals("dev1", contributors.first().login)
        assertEquals("dev$CONTRIBUTOR_LIMIT", contributors.last().login)
    }

    @Test
    fun `the contributor list comes from the API rather than from the source`() {
        assertTrue(DesktopAbout.CONTRIBUTORS_REQUEST.startsWith("https://api.github.com/"))
        assertTrue(DesktopAbout.CONTRIBUTORS_REQUEST.endsWith("?per_page=100"))
    }

    @Test
    fun `every link the page offers is one a browser can open`() {
        val links = DesktopAbout.primaryLinks.map { it.url } +
            listOf(
                DesktopAbout.REPO_URL,
                DesktopAbout.DEVELOPER_URL,
                DesktopAbout.RELEASES_URL,
                DesktopAbout.CONTRIBUTORS_URL,
                DesktopAbout.PRIVACY_URL,
                DesktopAbout.LICENSE_URL,
                DesktopAbout.CHANGELOG_URL,
            )
        links.forEach { url ->
            assertTrue(url.startsWith("https://"), "$url is not an https link")
        }
        assertTrue(DesktopAbout.primaryLinks.isNotEmpty())
    }

    @Test
    fun `the credits keep the people Android credits`() {
        assertEquals("TerrorBhai", DesktopAbout.leadDeveloper.name)
        assertEquals("TerrorBhai & Astrix Team", DesktopAbout.leadDeveloper.role)
        assertTrue(DesktopAbout.collaborators.isNotEmpty())
        assertTrue(DesktopAbout.respecters.any { it.role.contains("Metrolist") })
        assertTrue(DesktopAbout.respecters.any { it.role.contains("InnerTune") })
        // Everyone is reachable, and reachable over https.
        (DesktopAbout.collaborators + DesktopAbout.respecters + DesktopAbout.leadDeveloper).forEach {
            assertTrue(it.profileUrl.startsWith("https://"), "${it.name} has no profile link")
            assertTrue(it.avatarUrl.startsWith("https://"), "${it.name} has no avatar")
        }
    }

    private companion object {
        /** A trimmed GitHub answer: one real account, two bots, and one entry with no link. */
        val PAGE = """
            [
              {"login":"terrorbhai","avatar_url":"https://avatars.githubusercontent.com/u/1?v=4","html_url":"https://github.com/terrorbhai","type":"User","contributions":812},
              {"login":"dependabot[bot]","avatar_url":"https://avatars.githubusercontent.com/u/2?v=4","html_url":"https://github.com/apps/dependabot","type":"Bot","contributions":140},
              {"login":"ci-runner","avatar_url":"https://avatars.githubusercontent.com/u/3?v=4","html_url":"https://github.com/ci-runner","type":"Bot","contributions":7},
              {"login":"mikooochi","avatar_url":"https://avatars.githubusercontent.com/u/4?v=4","type":"User","contributions":64}
            ]
        """.trimIndent()
    }
}
