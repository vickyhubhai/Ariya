/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.onboarding.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.ariya.music.R
import moe.rukamori.archivetune.innertube.models.ArtistItem
import moe.rukamori.archivetune.onboarding.OnboardingArtistsViewModel
import moe.rukamori.archivetune.onboarding.OnboardingUiState
import moe.rukamori.archivetune.ui.component.YouTubeGridItem
import moe.rukamori.archivetune.ui.screens.onboarding.components.ExpressivePageHeader
import moe.rukamori.archivetune.ui.screens.onboarding.components.OnboardingContentMaxWidth
import moe.rukamori.archivetune.ui.screens.onboarding.components.OnboardingPagePadding
import moe.rukamori.archivetune.ui.theme.LocalArchiveTuneFontFamily
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaGlassCard

@Composable
internal fun ArtistsPage(
    uiState: OnboardingUiState,
    pageIndex: Int,
    viewModel: OnboardingArtistsViewModel = hiltViewModel(),
) {
    val page = uiState.pages[pageIndex]
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val keyboardController = LocalSoftwareKeyboardController.current
    val selectedCount = state.selectedIds.size

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 112.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = OnboardingPagePadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(
            key = page.id.name,
            contentType = "header",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                ExpressivePageHeader(
                    iconResId = page.iconResId,
                    titleResId = page.titleResId,
                    subtitleResId = page.subtitleResId,
                )
            }
        }

        item(
            key = "artist_search",
            contentType = "search",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    modifier =
                        Modifier
                            .widthIn(max = OnboardingContentMaxWidth)
                            .fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.onboarding_artists_search_hint)) },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.search),
                            contentDescription = null,
                        )
                    },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    viewModel.onQueryChange("")
                                    keyboardController?.hide()
                                },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.close),
                                    contentDescription = null,
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                )
            }
        }

        if (selectedCount > 0) {
            item(
                key = "artist_selected_count",
                contentType = "selected_count",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                PickedArtistsStrip(
                    selectedCount = selectedCount,
                    pickedArtists = state.pickedArtists,
                    expanding = state.expandingArtistId != null,
                )
            }
        }

        if ((state.loading || state.searching) && state.artists.isEmpty()) {
            item(
                key = "artist_loading",
                contentType = "loading",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
        }

        items(
            items = state.artists,
            key = { artist -> artist.id },
        ) { artist ->
            val similarSource = state.similarSourceByArtistId[artist.id]
            ArtistPickCard(
                artist = artist,
                selected = artist.id in state.selectedIds,
                similarFrom = similarSource,
                onToggle = { viewModel.toggle(artist) },
            )
        }

        if (!state.loading && !state.searching && state.artists.isEmpty()) {
            item(
                key = "artist_empty",
                contentType = "empty",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text =
                            if (state.query.isNotBlank()) {
                                stringResource(R.string.onboarding_artists_empty, state.query.trim())
                            } else {
                                stringResource(R.string.onboarding_artists_load_failed)
                            },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (state.query.isBlank()) {
                        TextButton(onClick = viewModel::loadPopular) {
                            Text(stringResource(R.string.onboarding_artists_retry))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickedArtistsStrip(
    selectedCount: Int,
    pickedArtists: List<ArtistItem>,
    expanding: Boolean,
) {
    val colors = LocalYumaColors.current
    val visibleFaces = pickedArtists.take(5)
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier
                    .widthIn(max = OnboardingContentMaxWidth)
                    .fillMaxWidth()
                    .yumaGlassCard(
                        shape = RoundedCornerShape(18.dp),
                        backgroundColor = colors.glassBackground,
                        borderColor = colors.glassBorder,
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (visibleFaces.isNotEmpty()) {
                val overlapWidth = (32 + (visibleFaces.size - 1) * 18).dp
                Box(modifier = Modifier.width(overlapWidth)) {
                    visibleFaces.forEachIndexed { index, artist ->
                        AsyncImage(
                            model = artist.thumbnail,
                            contentDescription = artist.title,
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .offset(x = (index * 18).dp)
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.onboarding_artists_selected, selectedCount),
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = LocalArchiveTuneFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.onboarding_artists_picked_hint),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = LocalArchiveTuneFontFamily.current,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (expanding) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
            }
        }
    }
}

@Composable
private fun ArtistPickCard(
    artist: ArtistItem,
    selected: Boolean,
    similarFrom: String?,
    onToggle: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    } else {
                        Color.Transparent
                    },
                )
                .clickable(onClick = onToggle),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YouTubeGridItem(
            item = artist,
            fillMaxWidth = true,
            badges = {
                if (selected) {
                    Icon(
                        painter = painterResource(R.drawable.check),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier =
                            Modifier
                                .size(18.dp)
                                .background(MaterialTheme.colorScheme.surface, CircleShape)
                                .padding(2.dp),
                    )
                }
            },
        )
        if (!similarFrom.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_artists_similar_to, similarFrom),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}
