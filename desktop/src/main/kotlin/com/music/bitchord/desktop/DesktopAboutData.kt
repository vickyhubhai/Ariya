package com.music.bitchord.desktop

/** A person credited on the About page: who they are, what they did, and where to find them. */
internal data class DesktopTeamMember(
    val name: String,
    val role: String,
    val avatarUrl: String,
    val profileUrl: String,
)

/** One of the links beside the app's name. */
internal data class DesktopAboutLink(val label: String, val url: String)

/**
 * The credits, as Android's `AboutData` lists them.
 *
 * Kept in the desktop module rather than read from the phone's resources: the two apps credit the
 * same people, but the phone's page is a Compose screen with its own model objects, and nothing in
 * it can be loaded by a JVM process. This is the same list, spelled for this page.
 */
internal object DesktopAbout {

    const val REPO_URL = "https://github.com/vickyhubhai/Ariya"
    const val INSTAGRAM_URL = "https://www.instagram.com/_sleepy.vicky/"
    const val WEBSITE_URL = "https://ariyamusic.us.ci/"
    const val PRIVACY_URL = "https://ariyamusic.us.ci/privacy"
    const val DEVELOPER_URL = INSTAGRAM_URL
    const val RELEASES_URL = "$REPO_URL/releases"
    const val CONTRIBUTORS_URL = "$REPO_URL/graphs/contributors"
    const val LICENSE_URL = "$REPO_URL/blob/main/LICENSE"
    const val CHANGELOG_URL = "$REPO_URL/blob/main/CHANGELOG.md"
    private const val CONTRIBUTORS_API =
        "https://api.github.com/repos/vickyhubhai/Ariya/contributors"

    /** GitHub returns the list at 30 a page unless asked; the page shows at most [CONTRIBUTOR_LIMIT]. */
    const val CONTRIBUTORS_REQUEST = "$CONTRIBUTORS_API?per_page=100"

    val leadDeveloper = DesktopTeamMember(
        name = "TerrorBhai",
        role = "TerrorBhai & Astrix Team",
        avatarUrl = "https://avatars.githubusercontent.com/u/152867529?v=4",
        profileUrl = DEVELOPER_URL,
    )

    val collaborators = listOf(
        DesktopTeamMember(
            name = "Yash",
            role = "Developer",
            avatarUrl = "https://avatars.githubusercontent.com/yashpnd4",
            profileUrl = "https://github.com/yashpnd4",
        ),
    )

    val respecters = listOf(
        DesktopTeamMember(
            name = "MO AGAMY",
            role = "Base Framework | Metrolist",
            avatarUrl = "https://avatars.githubusercontent.com/u/80542861?v=4",
            profileUrl = "https://github.com/mostafaalagamy",
        ),
        DesktopTeamMember(
            name = "Zion Huang",
            role = "Creator of InnerTune · Foundation for Metrolist, Ariya, and other forks",
            avatarUrl = "https://avatars.githubusercontent.com/u/110614797?v=4",
            profileUrl = "https://github.com/z-huang",
        ),
    )

    /** Official Ariya links shown beside the app identity. */
    val primaryLinks = listOf(
        DesktopAboutLink("Instagram (@_sleepy.vicky)", INSTAGRAM_URL),
        DesktopAboutLink("Website", WEBSITE_URL),
        DesktopAboutLink("Privacy Policy", PRIVACY_URL),
    )
}

/** How many contributors the page shows before it points at the full graph instead. */
internal const val CONTRIBUTOR_LIMIT = 20
