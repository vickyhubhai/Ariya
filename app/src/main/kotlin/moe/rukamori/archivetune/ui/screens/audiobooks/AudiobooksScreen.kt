/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
@file:OptIn(ExperimentalMaterial3Api::class)

package moe.rukamori.archivetune.ui.screens.audiobooks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.ariya.music.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.audiobooks.AudiobookChapter
import moe.rukamori.archivetune.audiobooks.AudiobookItem
import moe.rukamori.archivetune.audiobooks.AudiobookPageData
import moe.rukamori.archivetune.audiobooks.AudiobooksRepository
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.ListQueue
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.theme.LocalArchiveTuneFontFamily
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import javax.inject.Inject

data class AudiobooksUiState(
    val query: String = "",
    val books: List<AudiobookItem> = emptyList(),
    val activeBook: AudiobookPageData? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class AudiobooksViewModel
    @Inject
    constructor(
        private val repository: AudiobooksRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(AudiobooksUiState())
        val uiState = _uiState.asStateFlow()

        private var job: Job? = null

        init {
            search(null)
        }

        fun onQueryChange(query: String) {
            _uiState.update { it.copy(query = query, activeBook = null, error = null) }
            search(query.trim().takeIf { it.isNotEmpty() }, debounced = true)
        }

        fun search(
            query: String?,
            debounced: Boolean = false,
        ) {
            job?.cancel()
            job =
                viewModelScope.launch {
                    if (debounced) delay(350L)
                    _uiState.update { it.copy(loading = true, error = null) }
                    try {
                        val list = repository.search(query)
                        _uiState.update { it.copy(books = list, loading = false) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        _uiState.update { it.copy(loading = false, error = e.message ?: "Unable to load audiobooks") }
                    }
                }
        }

        fun openBook(book: AudiobookItem) {
            job?.cancel()
            job =
                viewModelScope.launch {
                    _uiState.update { it.copy(loading = true, error = null) }
                    try {
                        val page = repository.loadBook(book.id)
                        _uiState.update { it.copy(activeBook = page, loading = false) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        _uiState.update { it.copy(loading = false, error = e.message ?: "Unable to load book") }
                    }
                }
        }

        fun closeBook() {
            _uiState.update { it.copy(activeBook = null, error = null) }
        }

        fun playChapter(
            book: AudiobookItem,
            chapters: List<AudiobookChapter>,
            index: Int,
            playerConnection: PlayerConnection,
        ) {
            val chapter = chapters.getOrNull(index) ?: return
            repository.markChapterPlayed(chapter, book)
            val items = chapters.map { repository.toMediaItem(it, book) }
            playerConnection.playQueue(
                ListQueue(
                    title = book.title,
                    items = items,
                    startIndex = index.coerceIn(0, items.lastIndex),
                ),
            )
        }
    }

@Composable
fun AudiobooksScreen(
    navController: NavController,
    viewModel: AudiobooksViewModel = hiltViewModel(),
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalYumaColors.current
    val bottomInset = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.activeBook?.book?.title ?: stringResource(R.string.audiobooks_title),
                        fontFamily = LocalArchiveTuneFontFamily.current,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (state.activeBook != null) {
                                viewModel.closeBook()
                            } else {
                                navController.navigateUp()
                            }
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = stringResource(R.string.back_button_desc),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomInset + 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val active = state.activeBook
            if (active == null) {
                item(key = "audiobooks_search") {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = viewModel::onQueryChange,
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.audiobooks_search_hint)) },
                        leadingIcon = { Icon(painterResource(R.drawable.search), contentDescription = null) },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onQueryChange("") }) {
                                    Icon(painterResource(R.drawable.close), contentDescription = null)
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                item(key = "audiobook_header") {
                    val shape = RoundedCornerShape(18.dp)
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .yumaGlassCard(shape = shape, backgroundColor = colors.glassBackground, borderColor = colors.glassBorder)
                                .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AsyncImage(
                                model = active.book.coverUrl,
                                contentDescription = active.book.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(active.book.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(active.book.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                active.book.runtime?.let { rt ->
                                    Text(rt, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                        active.description?.let { desc ->
                            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            when {
                state.loading -> {
                    item(key = "audiobooks_loading") {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }

                state.error != null -> {
                    item(key = "audiobooks_error") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                            Button(onClick = { viewModel.search(state.query.takeIf { it.isNotBlank() }) }) {
                                Text(stringResource(R.string.retry_button))
                            }
                        }
                    }
                }

                active != null -> {
                    itemsIndexed(active.chapters, key = { index, ch -> "${ch.id}_$index" }) { index, chapter ->
                        val shape = RoundedCornerShape(16.dp)
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .clickable {
                                        viewModel.playChapter(active.book, active.chapters, index, playerConnection)
                                    }
                                    .yumaGlassCard(shape = shape, backgroundColor = colors.glassBackground, borderColor = colors.glassBorder)
                                    .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(chapter.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (chapter.durationMs > 0L) {
                                    val mins = chapter.durationMs / 60_000L
                                    val secs = (chapter.durationMs / 1000L) % 60L
                                    Text("%d:%02d".format(mins, secs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(painterResource(R.drawable.play), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                else -> {
                    items(state.books, key = { it.id }) { book ->
                        val shape = RoundedCornerShape(16.dp)
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .clickable { viewModel.openBook(book) }
                                    .yumaGlassCard(shape = shape, backgroundColor = colors.glassBackground, borderColor = colors.glassBorder)
                                    .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = book.coverUrl,
                                contentDescription = book.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(book.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = listOfNotNull(book.author, book.runtime).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
