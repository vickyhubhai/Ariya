/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package moe.rukamori.archivetune.ui.menu.equalizer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ariya.music.R
import moe.rukamori.archivetune.autoeq.AutoEqBrowseFailure
import moe.rukamori.archivetune.autoeq.AutoEqBrowseState
import moe.rukamori.archivetune.autoeq.AutoEqCacheInfo
import moe.rukamori.archivetune.autoeq.AutoEqEntry
import moe.rukamori.archivetune.autoeq.AutoEqFormFactor
import moe.rukamori.archivetune.autoeq.AutoEqViewModel

/**
 * Browsing the AutoEq database: search, the states a search can honestly be in, a preview of the
 * curve before it is applied, and the way in for a profile the listener pasted themselves.
 *
 * Nothing here touches the player. Applying is a write to the preference store, which is the only
 * door the playback service listens at.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AutoEqBrowserDialog(
    viewModel: AutoEqViewModel,
    onDismiss: () -> Unit,
) {
    val state by viewModel.browse.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val cache by viewModel.cache.collectAsStateWithLifecycle()
    var showImportDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.startBrowsing()
        viewModel.refreshCacheInfo()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.auto_eq_browser_title),
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = null,
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                viewModel.refreshIndex()
                                viewModel.refreshCacheInfo()
                            },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_refresh),
                                contentDescription = stringResource(R.string.auto_eq_refresh_catalogue),
                            )
                        }
                    },
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            scrolledContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                )

                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.auto_eq_search_hint)) },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.search),
                            contentDescription = null,
                        )
                    },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(
                                    painter = painterResource(R.drawable.close),
                                    contentDescription = stringResource(R.string.clear),
                                )
                            }
                        }
                    },
                    shape = MaterialTheme.shapes.large,
                )

                Spacer(Modifier.height(8.dp))

                if (state.servedFromCache) {
                    AutoEqNotice(
                        icon = R.drawable.cached,
                        text = stringResource(R.string.auto_eq_stale_cache, state.indexCount),
                        tone = AutoEqNoticeTone.Info,
                        modifier = BROWSER_NOTICE_PADDING,
                    )
                }

                state.actionFailure?.let { reason ->
                    AutoEqNotice(
                        icon = R.drawable.error,
                        text = stringResource(R.string.auto_eq_action_failed, reason),
                        tone = AutoEqNoticeTone.Problem,
                        modifier = BROWSER_NOTICE_PADDING,
                    )
                }

                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                ) {
                    val preview = state.preview
                    val indexFailure = state.failure
                    when {
                        preview != null || state.isPreviewLoading || state.previewFailure != null ->
                            AutoEqPreviewPanel(
                                state = state,
                                appliedName = selection.profile?.name,
                                onBack = viewModel::closePreview,
                                onApply = viewModel::applyPreview,
                            )

                        state.isSearching && state.results.isEmpty() ->
                            AutoEqCentredState(
                                text = stringResource(R.string.auto_eq_loading_catalogue),
                            )

                        indexFailure != null ->
                            AutoEqFailureState(
                                failure = indexFailure,
                                isBusy = state.isSearching,
                                onRetry = viewModel::refreshIndex,
                            )

                        state.results.isEmpty() ->
                            AutoEqCentredState(
                                text =
                                    if (state.query.isNotBlank()) {
                                        stringResource(R.string.auto_eq_no_results, state.query)
                                    } else {
                                        stringResource(R.string.auto_eq_search_idle)
                                    },
                                action = {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        FilledTonalButton(onClick = { showImportDialog = true }) {
                                            Text(text = stringResource(R.string.auto_eq_import_text))
                                        }
                                        AutoEqCacheFootnote(cache = cache)
                                    }
                                },
                            )

                        else ->
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(
                                    items = state.results,
                                    key = { it.encodedPath },
                                    contentType = { "auto_eq_entry" },
                                ) { entry ->
                                    AutoEqEntryRow(
                                        entry = entry,
                                        isApplied = entry.name == selection.profile?.name,
                                        onClick = { viewModel.openPreview(entry) },
                                    )
                                }
                                item(contentType = "auto_eq_footer") {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.auto_eq_result_count, state.results.size, state.indexCount),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        AutoEqCacheFootnote(cache = cache)
                                        Spacer(Modifier.height(8.dp))
                                        TextButton(onClick = { showImportDialog = true }) {
                                            Text(text = stringResource(R.string.auto_eq_import_text))
                                        }
                                    }
                                }
                            }
                    }
                }
            }
        }
    }

    if (showImportDialog) {
        AutoEqImportDialog(
            onDismiss = { showImportDialog = false },
            onSubmit = { name, text ->
                viewModel.applyImportedText(name, text)
                showImportDialog = false
                onDismiss()
            },
        )
    }
}

/** Notices sit inside the browser's own insets, which the shared notice component knows nothing about. */
private val BROWSER_NOTICE_PADDING = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)

@Composable
private fun AutoEqEntryRow(
    entry: AutoEqEntry,
    isApplied: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(8.dp))

        Surface(
            shape = CircleShape,
            color =
                if (isApplied) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
        ) {
            Text(
                text =
                    stringResource(
                        if (entry.formFactor == AutoEqFormFactor.IN_EAR) R.string.auto_eq_in_ear else R.string.auto_eq_over_ear,
                    ),
                style = MaterialTheme.typography.labelSmall,
                color =
                    if (isApplied) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun AutoEqPreviewPanel(
    state: AutoEqBrowseState,
    appliedName: String?,
    onBack: () -> Unit,
    onApply: () -> Unit,
) {
    val preview = state.preview
    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.arrow_back),
                    contentDescription = stringResource(R.string.auto_eq_back_to_results),
                )
            }
            Text(
                text = preview?.entry?.name ?: state.query,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (state.isPreviewLoading) {
            AutoEqCentredState(text = stringResource(R.string.auto_eq_reading_profile))
            return@Column
        }

        val failure = state.previewFailure
        if (preview == null && failure != null) {
            AutoEqCentredState(
                text = stringResource(R.string.auto_eq_profile_failed, failure),
                action = {
                    OutlinedButton(onClick = onBack) {
                        Text(text = stringResource(R.string.auto_eq_back_to_results))
                    }
                },
            )
            return@Column
        }

        val profile = preview?.profile ?: return@Column
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = profile.entry.subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // The lab's own curve goes behind the correction it produced, so the listener can see
            // what was measured as well as what will play.
            AutoEqResponseChart(
                eq = profile.eq,
                measurement = preview.measurement,
            )

            Text(
                text =
                    stringResource(
                        R.string.auto_eq_summary,
                        profile.eq.bands.size,
                        "%.1f".format(profile.eq.preamp),
                    ),
                style = MaterialTheme.typography.bodyMedium,
            )

            if (profile.problems.isNotEmpty()) {
                AutoEqProblemPanel(profile.problems)
            }

            // The lab's text is cached the moment it is read, so the row below is a fact about this
            // device rather than a promise about the next flight mode.
            Text(
                text = stringResource(if (preview.cached) R.string.auto_eq_saved_offline else R.string.auto_eq_fetch_offline_failed),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(onClick = onBack) {
                    Text(text = stringResource(R.string.auto_eq_back_to_results))
                }
                FilledTonalButton(
                    onClick = onApply,
                    enabled = !state.isWorking && !profile.isFlat,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text =
                            stringResource(
                                if (state.isWorking) R.string.auto_eq_applying else R.string.auto_eq_apply,
                            ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (profile.isFlat) {
                Text(
                    text = stringResource(R.string.auto_eq_flat_profile),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (appliedName == profile.entry.name) {
                Text(
                    text = stringResource(R.string.auto_eq_already_applied),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun AutoEqFailureState(
    failure: AutoEqBrowseFailure,
    isBusy: Boolean,
    onRetry: () -> Unit,
) {
    AutoEqCentredState(
        text =
            stringResource(
                if (failure == AutoEqBrowseFailure.Network) R.string.auto_eq_network_error else R.string.auto_eq_index_empty,
            ),
        action = {
            if (isBusy) {
                CircularWavyProgressIndicator(modifier = Modifier.size(36.dp))
            } else {
                FilledTonalButton(onClick = onRetry) {
                    Text(text = stringResource(R.string.auto_eq_refresh_catalogue))
                }
            }
        },
    )
}

@Composable
private fun AutoEqCentredState(
    text: String,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        modifier = Modifier.fillMaxSize().padding(32.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        action?.invoke()
    }
}

@Composable
private fun AutoEqCacheFootnote(cache: AutoEqCacheInfo) {
    Text(
        text =
            when {
                cache.isLoading -> stringResource(R.string.auto_eq_cache_counting)
                cache.sizeBytes <= 0L -> stringResource(R.string.auto_eq_cache_empty)
                else -> stringResource(R.string.auto_eq_cache_size, formatAutoEqBytes(cache.sizeBytes))
            },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Pasting a `ParametricEQ.txt` the listener got from anywhere else, kept offline.
 *
 * Also opened straight from the equalizer screen, so a pasted curve does not require a search first.
 */
@Composable
internal fun AutoEqImportDialog(
    onDismiss: () -> Unit,
    onSubmit: (name: String, text: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }

    // The gate is a filter count rather than a keyword: a paste with only a Preamp line would be
    // accepted by a "contains Filter" test and still leave the listener with a silent curve.
    val filterLines = text.lines().count { it.trim().startsWith("Filter", ignoreCase = true) }
    val looksUsable = filterLines > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.auto_eq_import_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 420.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.auto_eq_import_name)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(text = stringResource(R.string.auto_eq_import_body)) },
                    minLines = 4,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (text.isNotBlank() && !looksUsable) {
                    Text(
                        text = stringResource(R.string.auto_eq_import_no_filters),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(name.trim(), text.trim()) },
                enabled = looksUsable,
            ) {
                Text(text = stringResource(R.string.auto_eq_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
    )
}

/** Kilobytes and megabytes, the way a listener reads a download size. */
internal fun formatAutoEqBytes(bytes: Long): String =
    when {
        bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
        bytes >= 1_024L -> "%.0f KB".format(bytes / 1_024.0)
        else -> "$bytes B"
    }
