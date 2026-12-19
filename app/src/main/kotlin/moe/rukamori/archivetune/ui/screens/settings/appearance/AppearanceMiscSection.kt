/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ariya.music.R
import moe.rukamori.archivetune.constants.LibraryFilter
import moe.rukamori.archivetune.constants.LyricsAnimationStyle
import moe.rukamori.archivetune.constants.QuickPicksDisplayMode
import moe.rukamori.archivetune.constants.ScreenOrientation
import moe.rukamori.archivetune.ui.component.EnumListPreference
import moe.rukamori.archivetune.ui.component.ListPreference
import moe.rukamori.archivetune.ui.component.PreferenceEntry
import moe.rukamori.archivetune.ui.component.PreferenceGroup
import moe.rukamori.archivetune.ui.component.SwitchPreference
import moe.rukamori.archivetune.ui.screens.settings.appearance.AppIconDialog

@Composable
fun AppearanceMiscSection(
    state: AppearanceUiState,
    actions: AppearanceUiActions,
    modifier: Modifier = Modifier,
) {
    AppearanceMiscSection(
        quickPicksDisplayMode = state.quickPicksDisplayMode,
        onQuickPicksDisplayModeChange = actions.onQuickPicksDisplayModeChange,
        onNavigateQuickPicksMode = actions.onNavigateQuickPicksMode,
        lyricsAnimationStyle = state.lyricsAnimationStyle,
        onLyricsAnimationStyleChange = actions.onLyricsAnimationStyleChange,
        onNavigateLyricsAnimationStyle = actions.onNavigateLyricsAnimationStyle,
        defaultOpenTab = state.defaultOpenTab,
        onDefaultOpenTabChange = actions.onDefaultOpenTabChange,
        defaultChip = state.defaultChip,
        onDefaultChipChange = actions.onDefaultChipChange,
        showHomeCategoryChips = state.showHomeCategoryChips,
        onShowHomeCategoryChipsChange = actions.onShowHomeCategoryChipsChange,
        showTagsInLibrary = state.showTagsInLibrary,
        onShowTagsInLibraryChange = actions.onShowTagsInLibraryChange,
        swipeToSong = state.swipeToSong,
        onSwipeToSongChange = actions.onSwipeToSongChange,
        marqueeEnabled = state.marqueeEnabled,
        onMarqueeEnabledChange = actions.onMarqueeEnabledChange,
        screenOrientation = state.screenOrientation,
        onScreenOrientationChange = actions.onScreenOrientationChange,
        modifier = modifier,
    )
}

@Composable
fun AppearanceMiscSection(
    quickPicksDisplayMode: QuickPicksDisplayMode,
    onQuickPicksDisplayModeChange: (QuickPicksDisplayMode) -> Unit = {},
    onNavigateQuickPicksMode: () -> Unit = {},
    lyricsAnimationStyle: LyricsAnimationStyle = LyricsAnimationStyle.FLUID,
    onLyricsAnimationStyleChange: (LyricsAnimationStyle) -> Unit = {},
    onNavigateLyricsAnimationStyle: () -> Unit = {},
    defaultOpenTab: NavigationTab = NavigationTab.HOME,
    onDefaultOpenTabChange: (NavigationTab) -> Unit = {},
    defaultChip: LibraryFilter = LibraryFilter.LIBRARY,
    onDefaultChipChange: (LibraryFilter) -> Unit = {},
    showHomeCategoryChips: Boolean = true,
    onShowHomeCategoryChipsChange: (Boolean) -> Unit = {},
    showTagsInLibrary: Boolean = true,
    onShowTagsInLibraryChange: (Boolean) -> Unit = {},
    swipeToSong: Boolean = false,
    onSwipeToSongChange: (Boolean) -> Unit = {},
    marqueeEnabled: Boolean = true,
    onMarqueeEnabledChange: (Boolean) -> Unit = {},
    screenOrientation: ScreenOrientation = ScreenOrientation.AUTO,
    onScreenOrientationChange: (ScreenOrientation) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showAppIconDialog by remember { mutableStateOf(false) }

    if (showAppIconDialog) {
        AppIconDialog(onDismissRequest = { showAppIconDialog = false })
    }

    PreferenceGroup(
        title = stringResource(R.string.misc),
        modifier = modifier,
    ) {
        // 1. Quick Picks Display Mode
        item {
            val qpBadgeText = when (quickPicksDisplayMode) {
                QuickPicksDisplayMode.HERO -> stringResource(R.string.quick_picks_display_mode_hero)
                QuickPicksDisplayMode.CARD -> stringResource(R.string.quick_picks_display_mode_card)
                QuickPicksDisplayMode.LIST -> stringResource(R.string.quick_picks_display_mode_list)
                QuickPicksDisplayMode.AURORA -> stringResource(R.string.quick_picks_display_mode_aurora)
            }
            PreferenceEntry(
                title = { Text(stringResource(R.string.quick_picks_display_mode)) },
                description = "Choose how music recommendations appear",
                icon = { Icon(painterResource(R.drawable.grid_view), null, modifier = Modifier.size(24.dp)) },
                onClick = onNavigateQuickPicksMode,
                trailingContent = {
                    SelectionPillWithChevron(text = qpBadgeText)
                },
            )
        }

        // 2. Lyrics Animation Style
        item {
            val lyricsBadgeText = when (lyricsAnimationStyle) {
                LyricsAnimationStyle.FLUID -> stringResource(R.string.lyrics_animation_style_fluid)
                LyricsAnimationStyle.GLOW -> stringResource(R.string.lyrics_animation_style_glow)
                LyricsAnimationStyle.FADE -> stringResource(R.string.lyrics_animation_style_fade)
                LyricsAnimationStyle.BOUNCE -> stringResource(R.string.lyrics_animation_style_bounce)
                LyricsAnimationStyle.KARAOKE -> stringResource(R.string.lyrics_animation_style_karaoke)
                LyricsAnimationStyle.ZOOM -> stringResource(R.string.lyrics_animation_style_zoom)
                else -> lyricsAnimationStyle.name.lowercase().replaceFirstChar { it.uppercase() }
            }
            PreferenceEntry(
                title = { Text(stringResource(R.string.lyrics_animation_style)) },
                description = "Choose how synchronized lyrics animate",
                icon = { Icon(painterResource(R.drawable.lyrics), null, modifier = Modifier.size(24.dp)) },
                onClick = onNavigateLyricsAnimationStyle,
                trailingContent = {
                    SelectionPillWithChevron(text = lyricsBadgeText)
                },
            )
        }

        // 5. Dynamic App Icon Switcher
        item {
            PreferenceEntry(
                title = { Text(stringResource(R.string.app_icon)) },
                description = stringResource(R.string.app_icon_description),
                icon = { Icon(painterResource(R.drawable.ariya_logo_monochrome), null, modifier = Modifier.size(24.dp)) },
                onClick = { showAppIconDialog = true },
            )
        }

        item {
            EnumListPreference(
                title = { Text(stringResource(R.string.default_open_tab)) },
                icon = { Icon(painterResource(R.drawable.nav_bar), null, modifier = Modifier.size(24.dp)) },
                selectedValue = defaultOpenTab,
                onValueSelected = onDefaultOpenTabChange,
                valueText = {
                    when (it) {
                        NavigationTab.HOME -> stringResource(R.string.home)
                        NavigationTab.SEARCH -> stringResource(R.string.search)
                        NavigationTab.MOODANDGENRES -> stringResource(R.string.mood_and_genres)
                        NavigationTab.LIBRARY -> stringResource(R.string.filter_library)
                    }
                },
            )
        }

        item {
            ListPreference(
                title = { Text(stringResource(R.string.default_lib_chips)) },
                icon = { Icon(painterResource(R.drawable.tab), null, modifier = Modifier.size(24.dp)) },
                selectedValue = defaultChip,
                values =
                    listOf(
                        LibraryFilter.LIBRARY,
                        LibraryFilter.PLAYLISTS,
                        LibraryFilter.SONGS,
                        LibraryFilter.ALBUMS,
                        LibraryFilter.ARTISTS,
                    ),
                valueText = {
                    when (it) {
                        LibraryFilter.SONGS -> stringResource(R.string.songs)
                        LibraryFilter.ARTISTS -> stringResource(R.string.artists)
                        LibraryFilter.ALBUMS -> stringResource(R.string.albums)
                        LibraryFilter.PLAYLISTS -> stringResource(R.string.playlists)
                        LibraryFilter.SPOTIFY -> stringResource(R.string.spotify_playlists)
                        LibraryFilter.LIBRARY -> stringResource(R.string.filter_library)
                    }
                },
                onValueSelected = onDefaultChipChange,
            )
        }

        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.show_home_category_chips)) },
                description = stringResource(R.string.show_home_category_chips_desc),
                icon = { Icon(painterResource(R.drawable.ic_home_outline), null, modifier = Modifier.size(24.dp)) },
                checked = showHomeCategoryChips,
                onCheckedChange = onShowHomeCategoryChipsChange,
            )
        }

        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.show_tags_in_library)) },
                description = stringResource(R.string.show_tags_in_library_desc),
                icon = { Icon(painterResource(R.drawable.filter_alt), null, modifier = Modifier.size(24.dp)) },
                checked = showTagsInLibrary,
                onCheckedChange = onShowTagsInLibraryChange,
            )
        }

        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.swipe_song_to_add)) },
                icon = { Icon(painterResource(R.drawable.swipe), null, modifier = Modifier.size(24.dp)) },
                checked = swipeToSong,
                onCheckedChange = onSwipeToSongChange,
            )
        }

        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.marquee_enabled)) },
                description = stringResource(R.string.marquee_enabled_desc),
                icon = { Icon(painterResource(R.drawable.text_fields), null, modifier = Modifier.size(24.dp)) },
                checked = marqueeEnabled,
                onCheckedChange = onMarqueeEnabledChange,
            )
        }

        item {
            EnumListPreference(
                title = { Text(stringResource(R.string.screen_orientation)) },
                icon = { Icon(Icons.Rounded.ScreenRotation, null, modifier = Modifier.size(24.dp)) },
                selectedValue = screenOrientation,
                onValueSelected = onScreenOrientationChange,
                valueText = {
                    when (it) {
                        ScreenOrientation.AUTO -> stringResource(R.string.screen_orientation_auto)
                        ScreenOrientation.PORTRAIT -> stringResource(R.string.screen_orientation_portrait)
                        ScreenOrientation.LANDSCAPE -> stringResource(R.string.screen_orientation_landscape)
                    }
                },
            )
        }
    }
}

@Composable
private fun SelectionPillWithChevron(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_arrow_right),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        )
    }
}
