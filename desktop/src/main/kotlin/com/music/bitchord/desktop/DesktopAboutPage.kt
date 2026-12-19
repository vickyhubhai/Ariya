package com.music.bitchord.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import bitchord.desktopapp.generated.resources.Res
import bitchord.desktopapp.generated.resources.logo
import com.music.bitchord.ui.icons.AriyaIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource

/**
 * Settings → About, as Android has it: who built this, what it is built on, every link the phone's
 * page offers, and whether a newer release exists.
 *
 * The credits and links are the phone's own list ([DesktopAbout]); the contributors are whatever
 * GitHub reports right now, which is the only part of the page that is not known at build time.
 */
@Composable
internal fun DesktopAboutPage(onDismiss: () -> Unit, onOpenLicenses: () -> Unit) {
    DesktopSettingsPageFrame {
        AboutIdentityHeader()
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
        ) {
            item { AboutPrimaryLinks() }
            item { AboutUpdateGroup() }
            item {
                SettingsGroup(DesktopStrings["about_team", "Team"]) {
                    AboutTeamMemberRow(DesktopAbout.leadDeveloper)
                    DesktopAbout.collaborators.forEach { member ->
                        SettingsDivider()
                        AboutTeamMemberRow(member)
                    }
                }
            }
            item {
                SettingsGroup(DesktopStrings["about_respecter", "Respecter"]) {
                    DesktopAbout.respecters.forEachIndexed { index, member ->
                        if (index > 0) SettingsDivider()
                        AboutTeamMemberRow(member)
                    }
                }
            }
            item { AboutContributorsGroup() }
            item {
                SettingsGroup(DesktopStrings["about_legal", "Legal"]) {
                    SettingsNavigationRow(
                        DesktopStrings["privacy_policy", "Privacy policy"],
                        DesktopStrings["about_privacy_subtitle", "What is stored, and where it stays"],
                    ) { DesktopExternalLinks.open(DesktopAbout.PRIVACY_URL) }
                    SettingsNavigationRow(
                        DesktopStrings["about_license", "License"],
                        DesktopStrings["about_license_subtitle", "GPL-3.0, as the phone app"],
                    ) { DesktopExternalLinks.open(DesktopAbout.LICENSE_URL) }
                    SettingsNavigationRow(
                        DesktopStrings["about_changelog", "Changelog"],
                        DesktopStrings["about_changelog_subtitle", "What each release changed"],
                    ) { DesktopExternalLinks.open(DesktopAbout.CHANGELOG_URL) }
                    SettingsNavigationRow(
                        DesktopStrings["d_third_party_licenses", "Third-party licenses"],
                        DesktopStrings["about_licenses_subtitle", "Everything this build is assembled from"],
                    ) { onOpenLicenses() }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 18.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DesktopAccent,
                    contentColor = DesktopOnInk,
                ),
            ) { Text(DesktopStrings["done", "Done"]) }
        }
    }
}

/** The app's name, its logo, and the build this window is. */
@Composable
private fun AboutIdentityHeader() {
    val version = remember { DesktopPlatform.appVersion }
    val platform = when {
        DesktopPlatform.isWindows -> "Windows"
        DesktopPlatform.isMac -> "macOS"
        DesktopPlatform.isLinux -> "Linux"
        else -> "Desktop"
    }
    val arch = if (DesktopPlatform.isArm64) "arm64" else "x64"
    Row(
        Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(Res.drawable.logo),
            contentDescription = null,
            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)),
        )
        Spacer(Modifier.width(16.dp))
        Column {
            Text("Ariya", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "Version $version · $platform $arch",
                color = DesktopSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                System.getProperty("java.vendor").orEmpty() + " " + System.getProperty("java.version").orEmpty(),
                color = DesktopSecondary.copy(alpha = 0.75f),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun AboutPrimaryLinks() {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DesktopAbout.primaryLinks.forEach { link ->
            TextButton(onClick = { DesktopExternalLinks.open(link.url) }) {
                Text(link.label, color = DesktopAccent)
            }
        }
    }
}

/** Whether a newer release exists, asked on demand rather than every time the page opens. */
@Composable
private fun AboutUpdateGroup() {
    var attempt by remember { mutableStateOf(0) }
    val status by produceState<DesktopUpdateStatus>(DesktopUpdateStatus.Checking, attempt) {
        value = DesktopUpdateStatus.Checking
        val latest = DesktopUpdateChecker.latest()
        value = when {
            latest == null -> DesktopUpdateStatus.Unavailable
            DesktopUpdateChecker.isNewer(latest.version, DesktopUpdateChecker.currentVersion) ->
                DesktopUpdateStatus.Available(latest)
            else -> DesktopUpdateStatus.UpToDate(latest.version)
        }
    }
    SettingsGroup(DesktopStrings["about_updates", "Updates"]) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Text(
                when (val current = status) {
                    DesktopUpdateStatus.Checking -> DesktopStrings["about_checking", "Checking for updates…"]
                    DesktopUpdateStatus.Unavailable ->
                        DesktopStrings["about_update_unavailable", "Could not reach GitHub"]
                    is DesktopUpdateStatus.UpToDate ->
                        DesktopStrings["about_up_to_date", "Ariya is up to date"] + " (${current.version})"
                    is DesktopUpdateStatus.Available ->
                        DesktopStrings["about_update_available", "Version ${current.release.version} is available"]
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            val available = status as? DesktopUpdateStatus.Available
            val subtitle = if (available != null) {
                DesktopStrings["about_update_install", "The installer is offered the next time Ariya starts"]
            } else {
                DesktopStrings["about_current_version", "This build is ${DesktopUpdateChecker.currentVersion}"]
            }
            Text(subtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.size(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        if (available != null) {
                            DesktopExternalLinks.open(available.release.releaseUrl)
                        } else {
                            attempt++
                        }
                    },
                ) {
                    Text(
                        if (available != null) {
                            DesktopStrings["about_open_release", "Open release"]
                        } else {
                            DesktopStrings["about_check_again", "Check again"]
                        },
                        color = DesktopAccent,
                    )
                }
                TextButton(onClick = { DesktopExternalLinks.open(DesktopAbout.RELEASES_URL) }) {
                    Text(DesktopStrings["about_all_releases", "All releases"], color = DesktopAccent)
                }
            }
        }
    }
}

/** A credit: their face, their name, what they did, and the way to their profile. */
@Composable
private fun AboutTeamMemberRow(member: DesktopTeamMember) {
    Row(
        Modifier
            .fillMaxWidth()
            .desktopRowClickable { DesktopExternalLinks.open(member.profileUrl) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AboutAvatar(member.avatarUrl, member.name, size = 40.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(member.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                member.role,
                color = DesktopSecondary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(AriyaIcons.ChevronRight, null, tint = DesktopSecondary, modifier = Modifier.size(18.dp))
    }
}

/** GitHub's list, which is the only credit the app cannot know in advance. */
@Composable
private fun AboutContributorsGroup() {
    val result by produceState<Result<List<DesktopContributor>>?>(null) {
        value = DesktopContributorsRepository.load()
    }
    SettingsGroup(DesktopStrings["about_contributors", "Contributors"]) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            val loaded = result
            when {
                loaded == null -> Text(
                    DesktopStrings["about_contributors_loading", "Reading the repository's history…"],
                    color = DesktopSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                loaded.isFailure -> Text(
                    DesktopStrings["about_contributors_failed", "GitHub could not be read just now"],
                    color = DesktopSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                loaded.getOrNull().isNullOrEmpty() -> Text(
                    DesktopStrings["about_contributors_empty", "Nobody has been credited yet"],
                    color = DesktopSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                else -> {
                    val contributors = loaded.getOrDefault(emptyList())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        contributors.take(AVATARS_SHOWN).forEach { contributor ->
                            Box(Modifier.clickable {
                                DesktopExternalLinks.open(contributor.profileUrl)
                            }) {
                                AboutAvatar(contributor.avatarUrl, contributor.login, size = 34.dp)
                            }
                        }
                    }
                    if (contributors.size > AVATARS_SHOWN) {
                        Text(
                            "+ ${contributors.size - AVATARS_SHOWN} more",
                            color = DesktopSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            Spacer(Modifier.size(8.dp))
            TextButton(onClick = { DesktopExternalLinks.open(DesktopAbout.CONTRIBUTORS_URL) }) {
                Text(DesktopStrings["about_read_more", "See them all"], color = DesktopAccent)
            }
        }
    }
}

/** A round face, with the name's first letter standing in until it arrives. */
@Composable
private fun AboutAvatar(url: String, name: String, size: Dp) {
    val bitmap by produceState<ImageBitmap?>(null, url) {
        value = withContext(Dispatchers.IO) { DesktopArtworkCache.load(url) }
    }
    Box(
        Modifier.size(size).clip(CircleShape).background(DesktopSurfaceRaised),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                BitmapPainter(image),
                contentDescription = name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                name.take(1).uppercase(),
                color = DesktopSecondary,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/** What the update row is saying. */
private sealed interface DesktopUpdateStatus {
    data object Checking : DesktopUpdateStatus
    data object Unavailable : DesktopUpdateStatus
    data class UpToDate(val version: String) : DesktopUpdateStatus
    data class Available(val release: DesktopUpdateChecker.LatestRelease) : DesktopUpdateStatus
}

/** How many faces fit on one line before the page points at the full graph instead. */
private const val AVATARS_SHOWN = 14
