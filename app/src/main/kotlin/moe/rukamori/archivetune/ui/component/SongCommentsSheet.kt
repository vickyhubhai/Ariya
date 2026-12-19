/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Comments UI adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ariya.music.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.metadata.SongCommentsRepository
import moe.rukamori.archivetune.ui.theme.LocalArchiveTuneFontFamily
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaGlassCard

private class ReplyBranchState(
    initialNextToken: String?,
) {
    val items = mutableStateListOf<SongCommentsRepository.Comment>()
    var nextToken by mutableStateOf(initialNextToken)
    var loading by mutableStateOf(false)
    var expanded by mutableStateOf(true)
}

@Composable
fun SongCommentsContent(
    videoId: String,
    title: String,
    artist: String,
    thumbnailUrl: String?,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val cached = remember(videoId) { SongCommentsRepository.getCached(videoId) }

    var thread by remember(videoId) { mutableStateOf(cached?.thread) }
    var loading by remember(videoId) { mutableStateOf(cached == null) }
    var failed by remember(videoId) { mutableStateOf(false) }
    var retryToken by remember { mutableIntStateOf(0) }
    val comments =
        remember(videoId) {
            mutableStateListOf<SongCommentsRepository.Comment>().apply {
                cached?.let { addAll(it.comments) }
            }
        }
    var nextToken by remember(videoId) { mutableStateOf(cached?.nextToken) }
    var loadingMore by remember(videoId) { mutableStateOf(false) }
    val replyBranches = remember(videoId) { mutableStateMapOf<String, ReplyBranchState>() }

    LaunchedEffect(videoId, retryToken) {
        if (retryToken == 0 && cached != null) return@LaunchedEffect
        loading = true
        failed = false
        try {
            val loadedThread = SongCommentsRepository.open(videoId)
            thread = loadedThread
            if (loadedThread == null) {
                failed = true
            } else {
                val firstToken = loadedThread.firstToken
                if (firstToken != null) {
                    val page = SongCommentsRepository.fetchPage(firstToken)
                    if (page == null) {
                        failed = true
                    } else {
                        comments.clear()
                        comments.addAll(page.comments)
                        nextToken = page.nextToken
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            failed = true
        }
        loading = false
    }

    DisposableEffect(videoId) {
        onDispose {
            val currentThread = thread ?: return@onDispose
            if (comments.isNotEmpty() || currentThread.turnedOff) {
                SongCommentsRepository.putCached(
                    videoId,
                    SongCommentsRepository.CachedThreadState(
                        thread = currentThread,
                        comments = comments.toList(),
                        nextToken = nextToken,
                    ),
                )
            }
        }
    }

    fun loadReplies(comment: SongCommentsRepository.Comment) {
        val branch = replyBranches.getOrPut(comment.id) { ReplyBranchState(comment.repliesToken) }
        if (branch.items.isNotEmpty() && !branch.loading) {
            branch.expanded = !branch.expanded
            return
        }
        val token = branch.nextToken ?: return
        if (branch.loading) return
        branch.expanded = true
        branch.loading = true
        scope.launch {
            val page = SongCommentsRepository.fetchPage(token)
            if (page != null) {
                val seen = branch.items.mapTo(HashSet()) { it.id }
                branch.items.addAll(page.comments.filter { it.id !in seen })
                branch.nextToken = page.nextToken
            }
            branch.loading = false
        }
    }

    fun loadMore() {
        val token = nextToken ?: return
        if (loadingMore) return
        loadingMore = true
        scope.launch {
            try {
                SongCommentsRepository.fetchPage(token)?.let { page ->
                    val seen = comments.mapTo(HashSet()) { it.id }
                    comments.addAll(page.comments.filter { it.id !in seen })
                    nextToken = page.nextToken
                }
            } finally {
                loadingMore = false
            }
        }
    }

    val listState = rememberLazyListState()

    LazyColumn(
        state = listState,
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "comments_header") {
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
                            .size(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title.ifBlank { stringResource(R.string.song_comments) },
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = LocalArchiveTuneFontFamily.current,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (artist.isNotBlank()) {
                        Text(
                            text = artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (thread?.fromVideo == true) {
                        Text(
                            text = stringResource(R.string.song_comments_from_video),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        when {
            loading -> {
                item(key = "comments_loading") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                    }
                }
            }

            failed -> {
                item(key = "comments_error") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.song_comments_error),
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

            thread?.turnedOff == true -> {
                item(key = "comments_turned_off") {
                    Text(
                        text = stringResource(R.string.song_comments_turned_off),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    )
                }
            }

            comments.isEmpty() -> {
                item(key = "comments_empty") {
                    Text(
                        text = stringResource(R.string.song_comments_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    )
                }
            }

            else -> {
                items(
                    items = comments,
                    key = { it.id },
                ) { comment ->
                    val branch = replyBranches[comment.id]
                    CommentItemCard(
                        comment = comment,
                        replyBranch = branch,
                        onToggleReplies = { loadReplies(comment) },
                    )
                }

                if (nextToken != null) {
                    item(key = "comments_load_more") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (loadingMore) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            } else {
                                TextButton(onClick = ::loadMore) {
                                    Text(stringResource(R.string.song_comments_load_more))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentItemCard(
    comment: SongCommentsRepository.Comment,
    replyBranch: ReplyBranchState?,
    onToggleReplies: () -> Unit,
) {
    val colors = LocalYumaColors.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .yumaGlassCard(
                    shape = shape,
                    backgroundColor = colors.glassBackground,
                    borderColor = colors.glassBorder,
                )
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            AsyncImage(
                model = comment.avatarUrl,
                contentDescription = comment.author,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = comment.author.ifBlank { "Listener" },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (comment.byCreator) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                        ) {
                            Text(
                                text = stringResource(R.string.song_comments_creator_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                    comment.published?.let { pub ->
                        Text(
                            text = "· $pub",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Text(
                    text = comment.text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = LocalArchiveTuneFontFamily.current,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    comment.likes?.let { likes ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.favorite_border),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = likes,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    val replyCount = comment.repliesCount
                    if (comment.repliesToken != null && !replyCount.isNullOrBlank()) {
                        val isOpen = replyBranch?.expanded == true && replyBranch.items.isNotEmpty()
                        Text(
                            text =
                                if (isOpen) {
                                    stringResource(R.string.song_comments_hide_replies)
                                } else {
                                    stringResource(R.string.song_comments_view_replies, replyCount)
                                },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(onClick = onToggleReplies),
                        )
                    }
                }
            }
        }

        if (replyBranch != null && replyBranch.expanded) {
            if (replyBranch.loading && replyBranch.items.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }
            Column(
                modifier = Modifier.padding(start = 36.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                replyBranch.items.forEach { reply ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                        AsyncImage(
                            model = reply.avatarUrl,
                            contentDescription = reply.author,
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text =
                                    listOfNotNull(reply.author.takeIf { it.isNotBlank() }, reply.published)
                                        .joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = reply.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}
