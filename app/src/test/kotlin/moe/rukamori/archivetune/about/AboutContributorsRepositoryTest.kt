package moe.rukamori.archivetune.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AboutContributorsRepositoryTest {

    @Test
    fun parseGitHubContributorsJson_parsesSingleContributorFromRepoPayload() {
        val json = """
            [
              {
                "login": "MuwMx",
                "id": 138480557,
                "avatar_url": "https://avatars.githubusercontent.com/u/138480557?v=4",
                "html_url": "https://github.com/MuwMx",
                "type": "User",
                "contributions": 7
              }
            ]
        """.trimIndent()

        val result = parseGitHubContributorsJson(json)

        assertEquals(1, result.size)
        val contributor = result[0]
        assertEquals("MuwMx", contributor.login)
        assertEquals("https://avatars.githubusercontent.com/u/138480557?v=4", contributor.avatarUrl)
        assertEquals("https://github.com/MuwMx", contributor.profileUrl)
        assertEquals(7, contributor.contributions)
    }

    @Test
    fun parseGitHubContributorsJson_sortsDescendingFiltersBotsAndDeduplicates() {
        val json = """
            [
              {"login":"alice","type":"User","avatar_url":"https://avatars.example/alice","html_url":"https://github.com/alice","contributions":3},
              {"login":"dependabot[bot]","type":"Bot","avatar_url":"https://avatars.example/bot","html_url":"https://github.com/dependabot","contributions":50},
              {"login":"renovate","type":"Bot","avatar_url":"https://avatars.example/renovate","html_url":"https://github.com/renovate","contributions":20},
              {"login":"MuwMx","type":"User","avatar_url":"https://avatars.example/muwmx","html_url":"https://github.com/MuwMx","contributions":7},
              {"login":"muwmx","type":"User","avatar_url":"https://avatars.example/muwmx","html_url":"https://github.com/MuwMx","contributions":12}
            ]
        """.trimIndent()

        val result = parseGitHubContributorsJson(json)

        assertEquals(2, result.size)
        assertEquals("muwmx", result[0].login)
        assertEquals(12, result[0].contributions)
        assertEquals("alice", result[1].login)
        assertEquals(3, result[1].contributions)
    }

    @Test
    fun parseGitHubContributorsJson_buildsFallbackProfileUrlWhenMissing() {
        val json = """
            [
              {"login":"octocat","type":"User","avatar_url":"","html_url":"","contributions":1}
            ]
        """.trimIndent()

        val result = parseGitHubContributorsJson(json)

        assertEquals(1, result.size)
        assertEquals("https://github.com/octocat", result[0].profileUrl)
        assertEquals(1, result[0].contributions)
    }

    @Test
    fun parseGitHubContributorsJson_handlesEmptyAndMalformedJson() {
        assertTrue(parseGitHubContributorsJson("[]").isEmpty)
        assertTrue(parseGitHubContributorsJson("not-json").isEmpty)
        assertTrue(parseGitHubContributorsJson("").isEmpty)
    }

    @Test
    fun encodeAndParseCache_roundTripsContributorsAccurately() {
        val original = listOf(
            AboutContributor(
                login = "MuwMx",
                avatarUrl = "https://avatars.githubusercontent.com/u/138480557?v=4",
                profileUrl = "https://github.com/MuwMx",
                contributions = 7,
            ),
            AboutContributor(
                login = "alice",
                avatarUrl = "https://avatars.example/alice",
                profileUrl = "https://github.com/alice",
                contributions = 2,
            ),
        )

        val encoded = encodeGitHubContributorsCache(original)
        val decoded = parseGitHubContributorsJson(encoded)

        assertEquals(2, decoded.size)
        assertEquals(original, decoded.toList())
    }

    @Test
    fun hasNextGitHubPage_detectsRelNextCorrectly() {
        val withNext =
            """<https://api.github.com/repositories/1/contributors?per_page=100&page=2>; rel="next", <https://api.github.com/repositories/1/contributors?per_page=100&page=4>; rel="last""""
        val lastPage =
            """<https://api.github.com/repositories/1/contributors?per_page=100&page=1>; rel="prev", <https://api.github.com/repositories/1/contributors?per_page=100&page=1>; rel="first""""

        assertTrue(hasNextGitHubPage(withNext))
        assertFalse(hasNextGitHubPage(lastPage))
        assertFalse(hasNextGitHubPage(null))
        assertFalse(hasNextGitHubPage(""))
    }
}
