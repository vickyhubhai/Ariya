/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Daily mixes section adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ariya.music.R
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.ui.settings.SettingsAnimations
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.YumaSegmentPosition
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard

fun LazyListScope.dailyMixesSection(
    mixes: List<LibraryDailyMixUiModel>,
    onPlayMix: (LibraryDailyMixUiModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (mixes.isEmpty()) return
    item(key = "daily_mixes") {
        DailyMixesSection(
            mixes = mixes,
            onPlayMix = onPlayMix,
            modifier = modifier,
        )
    }
}

@Composable
private fun DailyMixesSection(
    mixes: List<LibraryDailyMixUiModel>,
    onPlayMix: (LibraryDailyMixUiModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.daily_mixes_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier =
                Modifier.padding(
                    start = SettingsDimensions.ScreenHorizontalPadding,
                    top = 8.dp,
                    end = SettingsDimensions.ScreenHorizontalPadding,
                    bottom = 8.dp,
                ),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = SettingsDimensions.ScreenHorizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.ScreenHorizontalPadding),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(
                items = mixes,
                key = { mix -> mix.id },
                contentType = { "daily_mix" },
            ) { mix ->
                DailyMixCard(
                    mix = mix,
                    onPlay = { onPlayMix(mix) },
                )
            }
        }
    }
}

@Composable
private fun DailyMixCard(
    mix: LibraryDailyMixUiModel,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .width(200.dp)
                .yumaClickable(
                    pressedScale = SettingsAnimations.PressScale,
                    onClick = onPlay,
                )
                .yumaGlassCard(
                    shape = RoundedCornerShape(SettingsDimensions.LibrarySheetRadius),
                    position = YumaSegmentPosition.Single,
                )
                .padding(SettingsDimensions.ScreenHorizontalPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DailyMixArtwork(tracks = mix.tracks)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mix.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = mix.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.daily_mixes_song_count, mix.tracks.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(
                onClick = onPlay,
                colors =
                    IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.play),
                    contentDescription = mix.title,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun DailyMixArtwork(tracks: List<MediaMetadata>) {
    Column(
        modifier =
            Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(SettingsDimensions.LibrarySmallRadius)),
    ) {
        for (row in 0 until 2) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
            ) {
                for (column in 0 until 2) {
                    val artworkUrl = tracks.getOrNull(row * 2 + column)?.thumbnailUrl
                    if (artworkUrl != null) {
                        AsyncImage(
                            model = artworkUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .weight(1f),
                        )
                    } else {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .weight(1f)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                        )
                    }
                }
            }
        }
    }
}
