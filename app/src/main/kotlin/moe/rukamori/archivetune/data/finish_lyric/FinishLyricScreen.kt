/*
 * Ariya (2026) | by Vicky
 * Prism (2026) | Original work adapted from Prism
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.data.finish_lyric

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.ui.main.LocalDatabase
import kotlin.random.Random

private const val LOOK_AT = 40
private const val ENOUGH = 20

data class FinishLyricPool(
    val lyrics: List<FinishLyric.SongLyrics>,
    val songs: Map<String, Song>,
    val playable: Boolean,
)

internal object FinishLyricTags {
    const val CARD = "finish_lyric_card"
    const val LINE = "finish_lyric_line"
    const val RESULT = "finish_lyric_result"
    fun choice(i: Int) = "finish_lyric_choice_$i"
}

/**
 * Loads the listener's most played songs between [from] and [to] that have saved lyrics on the phone.
 */
suspend fun loadFinishLyricPool(
    database: MusicDatabase,
    from: Long,
    to: Long,
): FinishLyricPool = withContext(Dispatchers.IO) {
    val top: List<Song> = database.mostPlayedSongs(from, LOOK_AT * 2, 0, to).first()
    val lyricsList = ArrayList<FinishLyric.SongLyrics>()
    val songsMap = HashMap<String, Song>()
    for (song in top) {
        if (lyricsList.size >= ENOUGH) break
        val saved = database.getLyricsById(song.id)
        val raw = saved?.lyrics ?: continue
        val lines = raw.lines().filter { it.isNotBlank() }
        val usable = FinishLyric.usable(lines)
        if (usable.isEmpty()) continue
        val artistNames = song.artists.joinToString { it.name }
        lyricsList += FinishLyric.SongLyrics(song.id, song.title, artistNames, song.thumbnailUrl, lines)
        songsMap[song.id] = song
    }
    FinishLyricPool(lyricsList, songsMap, FinishLyric.canPlay(lyricsList))
}

/**
 * The card: nothing when [enabled] is off, while loading, or with too few songs for a round.
 */
@Composable
internal fun FinishLyricCardContent(
    enabled: Boolean,
    pool: FinishLyricPool?,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    if (!enabled || pool == null || !pool.playable) return
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surfaceContainerHigh)
            .clickable(onClickLabel = "Start", role = Role.Button, onClick = onOpen)
            .padding(16.dp)
            .testTag(FinishLyricTags.CARD),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = null,
            Modifier.size(32.dp),
            tint = scheme.primary,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Finish the Lyric", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Test your knowledge of your most played songs", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Default.PlayCircleOutline,
            contentDescription = null,
            Modifier.size(24.dp),
            tint = scheme.primary,
        )
    }
}

/**
 * The game: [FinishLyric.ROUND] lines one after another, four endings each, then the score with the round's songs.
 */
@Composable
fun FinishLyricGame(
    pool: FinishLyricPool,
    onClose: () -> Unit,
) {
    val start = rememberSaveable { System.nanoTime() }
    var roundNo by rememberSaveable { mutableIntStateOf(0) }
    val questions = remember(pool, start, roundNo) { FinishLyric.round(pool.lyrics, Random(start + roundNo)) }
    var index by rememberSaveable(roundNo) { mutableIntStateOf(0) }
    var picks by rememberSaveable(roundNo) { mutableStateOf(List<Int?>(questions.size) { null }) }
    var done by rememberSaveable(roundNo) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Finish the Lyric", Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
            )
            IconButton(onClick = onClose) {
                Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
            }
        }
        if (questions.isEmpty()) return@Column
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (done) {
                Result(questions, picks, onPlay = { i -> /* play handled by parent */ }, onAgain = { roundNo++ }, onClose = onClose)
                return@Column
            }
            val q = questions[index]
            val pick = picks[index]
            val rtl = FinishLyric.isRtl(q.prompt + q.answer)
            val direction = if (rtl) TextDirection.Rtl else TextDirection.Ltr
            Text(
                "Question ${index + 1} of ${questions.size}",
                style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant,
            )
            val gap = if (pick == null) "_____" else q.answer
            val sep = if (q.prompt.isNotEmpty() && FinishLyric.scriptOf(q.answer) != "CJK") " " else ""
            Text(
                q.prompt + sep + gap,
                Modifier.fillMaxWidth().testTag(FinishLyricTags.LINE).semantics {
                    if (pick == null) contentDescription = "Line: ${q.prompt}"
                },
                style = MaterialTheme.typography.headlineSmall.copy(textDirection = direction),
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.heightIn(min = 4.dp))
            q.choices.forEachIndexed { i, choice ->
                val right = i == q.answerIndex
                val state = when {
                    pick == null -> null
                    right -> "Right"
                    i == pick -> "Your pick"
                    else -> null
                }
                val (fill, ink, edge) = when {
                    pick != null && right -> Triple(scheme.primaryContainer, scheme.onPrimaryContainer, scheme.primary)
                    pick == i -> Triple(scheme.errorContainer, scheme.onErrorContainer, scheme.error)
                    else -> Triple(scheme.surfaceContainerHigh, scheme.onSurface, scheme.outlineVariant)
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(fill)
                        .border(1.dp, edge, RoundedCornerShape(16.dp))
                        .clickable(enabled = pick == null, role = Role.Button) {
                            picks = picks.toMutableList().also { it[index] = i }
                        }
                        .semantics { if (state != null) stateDescription = state }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag(FinishLyricTags.choice(i)),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(choice, style = MaterialTheme.typography.titleMedium.copy(textDirection = direction), color = ink)
                }
            }
            if (pick != null) {
                val right = pick == q.answerIndex
                Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    Text(
                        if (right) "Right!" else "Wrong — ${q.answer}",
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        color = if (right) scheme.primary else scheme.error,
                    )
                    Text(
                        "From ${q.song.title} by ${q.song.artist}",
                        style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                    )
                }
                val last = index == questions.lastIndex
                androidx.compose.material3.Button(onClick = { if (last) done = true else index++ }) {
                    Text(if (last) "See score" else "Next")
                }
            }
        }
    }
}

@Composable
private fun Result(
    questions: List<FinishLyric.Question>,
    picks: List<Int?>,
    onPlay: (Int) -> Unit,
    onAgain: () -> Unit,
    onClose: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val score = FinishLyric.score(questions, picks)
    Text(
        "Score: $score / ${questions.size}",
        Modifier.fillMaxWidth().testTag(FinishLyricTags.RESULT).semantics { heading(); liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
    )
    Text("Songs", style = MaterialTheme.typography.titleSmall, color = scheme.onSurfaceVariant)
    questions.forEachIndexed { i, q ->
        val right = picks.getOrNull(i) == q.answerIndex
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = "Play ${q.song.title}") { onPlay(i) }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Album,
                contentDescription = null,
                Modifier.size(48.dp),
                tint = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(q.song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                Text(q.song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            Icon(
                imageVector = if (right) Icons.Default.Check else Icons.Default.Close,
                contentDescription = if (right) "Right" else "Wrong — ${q.answer}",
                Modifier.size(20.dp), tint = if (right) scheme.primary else scheme.error,
            )
        }
    }
    androidx.compose.material3.Button(onClick = onAgain) { Text("Play again") }
    androidx.compose.material3.TextButton(onClick = onClose) { Text("Close") }
}

/**
 * Top-level screen: loads the pool from saved lyrics and shows the card or game.
 */
@Composable
fun FinishLyricScreen() {
    val database = LocalDatabase.current
    val enabled by remember { mutableStateOf(true) }

    val pool by produceState<FinishLyricPool?>(null, enabled) {
        value = null
        if (!enabled) return@produceState
        value = runCatching { loadFinishLyricPool(database, 0L, System.currentTimeMillis()) }.getOrNull()
    }

    var open by rememberSaveable { mutableStateOf(false) }
    FinishLyricCardContent(enabled, pool) { open = true }

    val p = pool
    if (open && p != null) {
        Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize()) {
                    FinishLyricGame(p, onClose = { open = false })
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Spacer(Modifier.weight(1f))
                        androidx.compose.material3.Button(onClick = { open = false }) { Text("Close") }
                    }
                }
            }
        }
    }
}
