/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Credits UI adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ariya.music.R
import kotlinx.coroutines.CancellationException
import moe.rukamori.archivetune.metadata.CreditPerson
import moe.rukamori.archivetune.metadata.SongCredits
import moe.rukamori.archivetune.metadata.SongCreditsRepository
import timber.log.Timber
import moe.rukamori.archivetune.ui.theme.LocalArchiveTuneFontFamily
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaGlassCard

@Composable
fun SongCreditsContent(
    videoId: String,
    title: String,
    artist: String,
    thumbnailUrl: String?,
    preloadedDescription: String? = null,
    modifier: Modifier = Modifier,
) {
    val initialCached =
        remember(videoId, preloadedDescription) {
            if (preloadedDescription.isNullOrBlank()) SongCreditsRepository.peekCached(videoId) else null
        }
    var credits by remember(videoId, preloadedDescription) { mutableStateOf(initialCached) }
    var loading by remember(videoId, preloadedDescription) { mutableStateOf(initialCached == null) }
    var failed by remember(videoId, preloadedDescription) { mutableStateOf(false) }
    var retryToken by remember(videoId) { mutableIntStateOf(0) }

    LaunchedEffect(videoId, preloadedDescription, retryToken) {
        if (retryToken == 0 && initialCached != null && preloadedDescription.isNullOrBlank()) {
            credits = initialCached
            loading = false
            failed = false
            return@LaunchedEffect
        }
        loading = true
        failed = false
        try {
            credits =
                SongCreditsRepository.lookup(
                    videoId = videoId,
                    preloadedDescription = preloadedDescription,
                    forceRefresh = retryToken > 0,
                )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Timber.tag("SongCreditsSheet").w(e, "Failed to load credits for %s", videoId)
            failed = true
        }
        loading = false
    }

    LazyColumn(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "credits_header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title.ifBlank { stringResource(R.string.song_credits) },
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = LocalArchiveTuneFontFamily.current,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (artist.isNotBlank()) {
                        Text(
                            text = artist,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = LocalArchiveTuneFontFamily.current,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        val data = credits
        when {
            loading -> {
                item(key = "credits_loading") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                    }
                }
            }

            failed -> {
                item(key = "credits_error") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.song_credits_error),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Button(onClick = { retryToken++ }) {
                            Text(stringResource(R.string.retry_button))
                        }
                    }
                }
            }

            data == null || data.isEmpty -> {
                item(key = "credits_empty") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.song_credits_empty),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.song_credits_empty_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            else -> {
                if (data.performers.isNotEmpty()) {
                    item(key = "credits_performers") {
                        CreditsGroupCard(
                            title = stringResource(R.string.song_credits_performers),
                            people = data.performers,
                        )
                    }
                }
                if (data.composition.isNotEmpty()) {
                    item(key = "credits_composition") {
                        CreditsGroupCard(
                            title = stringResource(R.string.song_credits_composition),
                            people = data.composition,
                        )
                    }
                }
                if (data.production.isNotEmpty()) {
                    item(key = "credits_production") {
                        CreditsGroupCard(
                            title = stringResource(R.string.song_credits_production),
                            people = data.production,
                        )
                    }
                }
                if (data.released != null || data.copyright != null || data.label != null) {
                    item(key = "credits_footer") {
                        val releasedText = data.released?.let { stringResource(R.string.song_credits_released, it) }
                        val labelText = data.label?.let { stringResource(R.string.song_credits_label, it) }
                        val footerLines = listOfNotNull(releasedText, data.copyright, labelText)
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            footerLines.forEach { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreditsGroupCard(
    title: String,
    people: List<CreditPerson>,
) {
    val colors = LocalYumaColors.current
    val shape = RoundedCornerShape(18.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontFamily = LocalArchiveTuneFontFamily.current,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .yumaGlassCard(
                        shape = shape,
                        backgroundColor = colors.glassBackground,
                        borderColor = colors.glassBorder,
                    ),
        ) {
            people.forEachIndexed { index, person ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    )
                }
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) {}
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = person.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontFamily = LocalArchiveTuneFontFamily.current,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = person.roles.joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = LocalArchiveTuneFontFamily.current,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
