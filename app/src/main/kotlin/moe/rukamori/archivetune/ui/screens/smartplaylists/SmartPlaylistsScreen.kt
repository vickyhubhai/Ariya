/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Smart playlist screens adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.smartplaylists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.ariya.music.R
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.library.SmartMatch
import moe.rukamori.archivetune.library.SmartPlaylist
import moe.rukamori.archivetune.library.SmartRule
import moe.rukamori.archivetune.library.SmartRules
import moe.rukamori.archivetune.library.SmartSort
import moe.rukamori.archivetune.library.SmartSource
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playback.queues.ListQueue
import moe.rukamori.archivetune.ui.component.DefaultDialog
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.component.PreferenceEntry
import moe.rukamori.archivetune.ui.component.PreferenceGroup
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.screens.settings.components.YumaSettingsScaffold
import moe.rukamori.archivetune.ui.utils.backToMain
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartPlaylistsScreen(
    navController: NavController,
    viewModel: SmartPlaylistsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playerConnection = LocalPlayerConnection.current ?: return
    var editing by remember { mutableStateOf<SmartPlaylist?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<SmartPlaylistUiModel?>(null) }
    var deleting by remember { mutableStateOf<SmartPlaylist?>(null) }

    YumaSettingsScaffold(
        title = { Text(stringResource(R.string.smart_playlists_title)) },
        onBackClick = navController::navigateUp,
        onBackLongClick = navController::backToMain,
        actions = {
            IconButton(
                onClick = {
                    editing = null
                    showEditor = true
                },
                onLongClick = {},
            ) {
                Icon(painterResource(R.drawable.add), contentDescription = stringResource(R.string.smart_playlists_new))
            }
        },
    ) {
        PreferenceGroup(title = stringResource(R.string.smart_playlists_presets)) {
            uiState.presets.forEach { preset ->
                item {
                    PreferenceEntry(
                        title = { Text(preset.name) },
                        description = preset.rules.summary(),
                        icon = { Icon(painterResource(R.drawable.playlist_add), null) },
                        onClick = { viewModel.createFromPreset(preset) },
                    )
                }
            }
        }

        PreferenceGroup(title = stringResource(R.string.smart_playlists_mine)) {
            if (uiState.entries.isEmpty()) {
                item {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.smart_playlists_empty)) },
                        icon = { Icon(painterResource(R.drawable.auto_awesome), null) },
                    )
                }
            }
            uiState.entries.forEach { entry ->
                item {
                    PreferenceEntry(
                        title = { Text(entry.playlist.name) },
                        description =
                            entry.playlist.rules.summary() +
                                " · " + stringResource(R.string.smart_playlists_song_count, entry.songs.size),
                        icon = { Icon(painterResource(R.drawable.playlist_play), null) },
                        onClick = { detail = entry },
                        showChevron = true,
                    )
                }
            }
        }
    }

    detail?.let { entry ->
        SmartPlaylistDetailDialog(
            entry = entry,
            onPlay = { shuffle ->
                val items =
                    (if (shuffle) entry.songs.shuffled() else entry.songs)
                        .map { it.toMediaItem() }
                if (items.isNotEmpty()) {
                    playerConnection.playQueue(ListQueue(items = items))
                }
                detail = null
            },
            onEdit = {
                editing = entry.playlist
                detail = null
                showEditor = true
            },
            onDelete = {
                deleting = entry.playlist
                detail = null
            },
            onDismiss = { detail = null },
        )
    }

    deleting?.let { playlist ->
        DefaultDialog(
            onDismiss = { deleting = null },
            title = { Text(stringResource(R.string.smart_playlists_confirm_delete_title)) },
            buttons = {
                TextButton(onClick = { deleting = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
                TextButton(
                    onClick = {
                        viewModel.delete(playlist.id)
                        deleting = null
                    },
                ) {
                    Text(stringResource(R.string.smart_playlists_delete))
                }
            },
        ) {
            Text(
                text = stringResource(R.string.smart_playlists_confirm_delete_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showEditor) {
        SmartPlaylistEditorDialog(
            initial = editing,
            artists = uiState.artists,
            onDismiss = {
                showEditor = false
                editing = null
            },
            onSave = { playlist ->
                viewModel.save(playlist)
                showEditor = false
                editing = null
            },
        )
    }
}

@Composable
private fun SmartPlaylistDetailDialog(
    entry: SmartPlaylistUiModel,
    onPlay: (shuffle: Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    DefaultDialog(
        onDismiss = onDismiss,
        title = { Text(entry.playlist.name) },
        buttons = {
            TextButton(onClick = onEdit) { Text(stringResource(R.string.smart_playlists_edit)) }
            TextButton(onClick = onDelete) { Text(stringResource(R.string.smart_playlists_delete)) }
            TextButton(
                onClick = { onPlay(true) },
                enabled = entry.songs.isNotEmpty(),
            ) {
                Text(stringResource(R.string.smart_playlists_shuffle))
            }
            TextButton(
                onClick = { onPlay(false) },
                enabled = entry.songs.isNotEmpty(),
            ) {
                Text(stringResource(R.string.smart_playlists_play))
            }
        },
    ) {
        Text(
            text = entry.playlist.rules.summary(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.smart_playlists_song_count, entry.songs.size),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )
        LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
            items(entry.songs, key = { it.id }) { song ->
                SmartPlaylistSongRow(song)
            }
        }
    }
}

@Composable
private fun SmartPlaylistSongRow(song: MediaMetadata) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AsyncImage(
            model = song.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp)),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artists.joinToString(", ") { it.name },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmartPlaylistEditorDialog(
    initial: SmartPlaylist?,
    artists: List<String>,
    onDismiss: () -> Unit,
    onSave: (SmartPlaylist) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "New smart playlist") }
    var source by rememberSaveable { mutableStateOf(initial?.rules?.from ?: SmartSource.EVERYTHING) }
    var match by rememberSaveable { mutableStateOf(initial?.rules?.match ?: SmartMatch.ALL) }
    var sort by rememberSaveable { mutableStateOf(initial?.rules?.sort ?: SmartSort.MOST_PLAYED) }
    var limitText by rememberSaveable { mutableStateOf(initial?.rules?.limit?.toString().orEmpty()) }
    val conditions = remember { mutableStateListOf<SmartRule>().apply { addAll(initial?.rules?.conditions.orEmpty()) } }

    val rules =
        SmartRules(
            from = source,
            match = match,
            conditions = conditions.toList(),
            sort = sort,
            limit = limitText.toIntOrNull()?.takeIf { it > 0 },
        )

    DefaultDialog(
        onDismiss = onDismiss,
        title = { Text(if (initial == null) stringResource(R.string.smart_playlists_new) else stringResource(R.string.smart_playlists_edit)) },
        contentScrollable = true,
        buttons = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
            TextButton(
                onClick = {
                    onSave(
                        SmartPlaylist(
                            id = initial?.id ?: "smart-${UUID.randomUUID()}",
                            name = name.trim(),
                            rules = rules,
                            createdAt = initial?.createdAt ?: System.currentTimeMillis(),
                        ),
                    )
                },
                enabled = name.isNotBlank(),
            ) {
                Text(stringResource(R.string.smart_playlists_save))
            }
        },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.smart_playlists_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        EditorSection(stringResource(R.string.smart_playlists_source)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmartSource.entries.forEach { option ->
                    FilterChip(
                        selected = source == option,
                        onClick = { source = option },
                        label = { Text(option.label()) },
                    )
                }
            }
        }

        EditorSection(stringResource(R.string.smart_playlists_match)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmartMatch.entries.forEach { option ->
                    FilterChip(
                        selected = match == option,
                        onClick = { match = option },
                        label = { Text(option.label()) },
                    )
                }
            }
        }

        EditorSection(stringResource(R.string.smart_playlists_sort)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmartSort.entries.forEach { option ->
                    FilterChip(
                        selected = sort == option,
                        onClick = { sort = option },
                        label = { Text(option.label()) },
                    )
                }
            }
        }

        OutlinedTextField(
            value = limitText,
            onValueChange = { limitText = it.filter(Char::isDigit) },
            label = { Text(stringResource(R.string.smart_playlists_limit)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        EditorSection(stringResource(R.string.smart_playlists_conditions)) {
            conditions.forEachIndexed { index, rule ->
                SmartRuleEditor(
                    rule = rule,
                    artists = artists,
                    onChange = { conditions[index] = it },
                    onRemove = { conditions.removeAt(index) },
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = { conditions.add(SmartRule.Plays(3, 30)) },
                    label = { Text("+ Plays") },
                )
                AssistChip(
                    onClick = { conditions.add(SmartRule.NotPlayedFor(90)) },
                    label = { Text("+ Not played") },
                )
                AssistChip(
                    onClick = { conditions.add(SmartRule.NewWithin(30)) },
                    label = { Text("+ New") },
                )
                AssistChip(
                    onClick = { conditions.add(SmartRule.Liked) },
                    label = { Text("+ Liked") },
                )
                AssistChip(
                    onClick = { conditions.add(SmartRule.Downloaded) },
                    label = { Text("+ Downloaded") },
                )
                AssistChip(
                    onClick = { conditions.add(SmartRule.Lossless) },
                    label = { Text("+ Lossless") },
                )
                AssistChip(
                    onClick = { conditions.add(SmartRule.Artist("")) },
                    label = { Text("+ Artist") },
                )
            }
        }

        if (rules.contradictory) {
            Text(
                text = stringResource(R.string.smart_playlists_contradictory),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun EditorSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.labelLarge)
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmartRuleEditor(
    rule: SmartRule,
    artists: List<String>,
    onChange: (SmartRule) -> Unit,
    onRemove: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = rule.label(),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRemove) {
                Icon(painterResource(R.drawable.close), contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
        when (rule) {
            is SmartRule.Plays -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(
                        value = rule.atLeast,
                        label = "Times",
                        modifier = Modifier.weight(1f),
                        onChange = { onChange(rule.copy(atLeast = (it ?: 1).coerceAtLeast(1))) },
                    )
                    NumberField(
                        value = rule.withinDays,
                        label = "Within days",
                        modifier = Modifier.weight(1f),
                        onChange = { onChange(rule.copy(withinDays = it)) },
                    )
                }
            }
            is SmartRule.NotPlayedFor -> {
                NumberField(
                    value = rule.days,
                    label = "Days",
                    modifier = Modifier.fillMaxWidth(),
                    onChange = { onChange(rule.copy(days = it ?: rule.days)) },
                )
            }
            is SmartRule.NewWithin -> {
                NumberField(
                    value = rule.days,
                    label = "Days",
                    modifier = Modifier.fillMaxWidth(),
                    onChange = { onChange(rule.copy(days = it ?: rule.days)) },
                )
            }
            is SmartRule.Artist -> {
                OutlinedTextField(
                    value = rule.name,
                    onValueChange = { onChange(rule.copy(name = it)) },
                    label = { Text("Artist") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    artists.take(10).forEach { artist ->
                        AssistChip(
                            onClick = { onChange(rule.copy(name = artist)) },
                            label = { Text(artist, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            }
            SmartRule.Liked, SmartRule.Downloaded, SmartRule.Lossless -> Unit
        }
    }
}

@Composable
private fun NumberField(
    value: Int?,
    label: String,
    modifier: Modifier = Modifier,
    onChange: (Int?) -> Unit,
) {
    OutlinedTextField(
        value = value?.toString().orEmpty(),
        onValueChange = { text -> onChange(text.filter(Char::isDigit).toIntOrNull()) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

private fun SmartSource.label(): String =
    when (this) {
        SmartSource.EVERYTHING -> "Everything"
        SmartSource.HISTORY -> "History"
        SmartSource.LIKED -> "Liked"
        SmartSource.DOWNLOADS -> "Downloads"
    }

private fun SmartMatch.label(): String =
    when (this) {
        SmartMatch.ALL -> "All"
        SmartMatch.ANY -> "Any"
    }

private fun SmartSort.label(): String =
    when (this) {
        SmartSort.MOST_PLAYED -> "Most played"
        SmartSort.RECENTLY_PLAYED -> "Recently played"
        SmartSort.LONGEST_UNPLAYED -> "Longest unplayed"
        SmartSort.NEWEST -> "Newest"
        SmartSort.TITLE -> "Title"
        SmartSort.ARTIST -> "Artist"
        SmartSort.SHUFFLE -> "Shuffle"
    }

private fun SmartRule.label(): String =
    when (this) {
        is SmartRule.Plays -> "Played at least ${atLeast.coerceAtLeast(1)} times"
        is SmartRule.NotPlayedFor -> "Not played for $days days"
        is SmartRule.NewWithin -> "New within $days days"
        SmartRule.Liked -> "Liked"
        SmartRule.Downloaded -> "Downloaded"
        SmartRule.Lossless -> "Lossless"
        is SmartRule.Artist -> "Artist contains \"${name.ifBlank { "…" }}\""
    }

internal fun SmartRules.summary(): String =
    buildString {
        append(from.label())
        append(" · ")
        if (conditions.isEmpty()) {
            append("No conditions")
        } else {
            append(conditions.joinToString(" · ") { it.label() })
        }
        append(" · ")
        append(sort.label())
        limit?.let { append(" · up to ").append(it) }
    }
