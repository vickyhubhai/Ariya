/*
 * Ariya (2026) | by TerrorBhai & Astrix Team
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.about

import com.ariya.music.BuildConfig
import com.ariya.music.R
import moe.rukamori.archivetune.about.AboutContributor
import moe.rukamori.archivetune.about.AboutContributorCollection
import moe.rukamori.archivetune.about.AboutDependencyLicense
import moe.rukamori.archivetune.about.AboutDependencyLicenseCollection
import moe.rukamori.archivetune.about.AboutTranslationContributor
import moe.rukamori.archivetune.about.AboutTranslationContributorCollection
import moe.rukamori.archivetune.currentBuildHash

internal const val MaxDisplayedContributors = 20
internal const val ContributorsReadMoreUrl = "https://github.com/vickyhubhai/Ariya/graphs/contributors"
internal const val AriyaInstagramUrl = "https://www.instagram.com/_sleepy.vicky/"
internal const val AriyaWebsiteUrl = "https://ariyamusic.us.ci/"
internal const val AriyaPrivacyPolicyUrl = "https://ariyamusic.us.ci/privacy"

internal fun buildAboutUiModel(
    contributorsState: AboutContributorsUiState,
    dependencyLicensesState: AboutDependencyLicensesUiState,
    translationContributorsState: AboutTranslationContributorsUiState,
    isOverflowMenuExpanded: Boolean,
    activeDialog: AboutDialog,
): AboutUiModel = AboutUiModel(
    appNameResId = R.string.app_name,
    versionName = BuildConfig.VERSION_NAME,
    buildHash = currentBuildHash,
    buildVariant = if (BuildConfig.DEBUG) "DEBUG" else BuildConfig.ARCHITECTURE.uppercase(),
    primaryLinks = AboutLinkCollection.of(
        AboutLinkUiModel(
            id = "instagram",
            iconResId = R.drawable.instagram,
            labelResId = R.string.about_content_desc_instagram,
            url = AriyaInstagramUrl,
        ),
        AboutLinkUiModel(
            id = "website",
            iconResId = R.drawable.language,
            labelResId = R.string.visit_website,
            url = AriyaWebsiteUrl,
        ),
        AboutLinkUiModel(
            id = "privacy",
            iconResId = R.drawable.lock,
            labelResId = R.string.privacy,
            url = AriyaPrivacyPolicyUrl,
        ),
    ),
    leadDeveloper = TeamMember(
        avatarUrl = "https://avatars.githubusercontent.com/vickyhubhai",
        name = "TerrorBhai",
        positionResId = R.string.about_position_lead_dev,
        profileUrl = AriyaInstagramUrl,
        links = AboutLinkCollection.Empty,
    ),
    collaborators = TeamMemberCollection.of(
        TeamMember(
            avatarUrl = "https://avatars.githubusercontent.com/yashpnd4",
            name = "Yash",
            positionResId = R.string.about_position_developer,
            profileUrl = "https://github.com/yashpnd4",
            links = AboutLinkCollection.of(
                AboutLinkUiModel(
                    id = "github",
                    iconResId = R.drawable.ic_github,
                    labelResId = R.string.about_content_desc_github,
                    url = "https://github.com/yashpnd4",
                ),
            ),
        ),
    ),
    respecters = TeamMemberCollection.of(),
    contributorsState = contributorsState,
    contributorsReadMoreUrl = ContributorsReadMoreUrl,
    dependencyLicensesState = dependencyLicensesState,
    translationContributorsState = translationContributorsState,
    isOverflowMenuExpanded = isOverflowMenuExpanded,
    activeDialog = activeDialog,
)

internal fun AboutContributorCollection.toUiCollection(): AboutContributorUiCollection {
    val contributors = ArrayList<AboutContributorUiModel>(size)
    forEach { contributor ->
        contributors.add(contributor.toUiModel())
    }
    return AboutContributorUiCollection.from(contributors)
}

internal fun AboutContributor.toUiModel(): AboutContributorUiModel =
    AboutContributorUiModel(
        login = login,
        avatarUrl = avatarUrl,
        profileUrl = profileUrl,
        contributions = contributions,
    )

internal fun AboutTranslationContributorCollection.toUiCollection(): AboutTranslationContributorUiCollection {
    val contributors = ArrayList<AboutTranslationContributorUiModel>(size)
    for (index in 0 until size) {
        contributors.add(this[index].toUiModel())
    }
    return AboutTranslationContributorUiCollection.from(contributors)
}

internal fun AboutTranslationContributor.toUiModel(): AboutTranslationContributorUiModel =
    AboutTranslationContributorUiModel(
        language = language,
        contributors = contributors.joinToString().takeIf(String::isNotBlank),
    )

internal fun AboutDependencyLicenseCollection.toUiCollection(): AboutDependencyLicenseUiCollection {
    val licenses = ArrayList<AboutDependencyLicenseUiModel>(size)
    for (index in 0 until size) {
        licenses.add(this[index].toUiModel())
    }
    return AboutDependencyLicenseUiCollection.from(licenses)
}

internal fun AboutDependencyLicense.toUiModel(): AboutDependencyLicenseUiModel =
    AboutDependencyLicenseUiModel(name = name, version = version, licenses = licenses)




