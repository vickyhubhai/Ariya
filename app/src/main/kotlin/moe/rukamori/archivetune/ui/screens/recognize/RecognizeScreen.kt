/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.recognize

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.ariya.music.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.models.toMediaMetadata
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.YouTubeQueue
import moe.rukamori.archivetune.recognize.RecognizedSong
import moe.rukamori.archivetune.recognize.Recognizer
import moe.rukamori.archivetune.ui.haptics.rememberYumaHaptics
import kotlin.math.sin

private enum class RecognizeStage {
    READY,
    LISTENING,
    FOUND,
    MISSED,
    FAILED,
}

@Composable
fun RecognizeScreen(
    onBack: () -> Unit,
    playerConnection: PlayerConnection,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = rememberYumaHaptics()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        Recognizer.init(context)
    }

    val state by Recognizer.state.collectAsState()
    val history by Recognizer.history.collectAsState()
    var permissionDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        permissionDenied = !isGranted
        if (isGranted) {
            Recognizer.start(context)
        }
    }

    fun startListening() {
        haptics.click()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            Recognizer.start(context)
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            Recognizer.cancel()
        }
    }

    val stage = when (state) {
        Recognizer.State.Idle -> RecognizeStage.READY
        is Recognizer.State.Listening -> RecognizeStage.LISTENING
        is Recognizer.State.Found -> RecognizeStage.FOUND
        Recognizer.State.NotFound -> RecognizeStage.MISSED
        is Recognizer.State.Failed -> RecognizeStage.FAILED
    }

    val accent = MaterialTheme.colorScheme.primary

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 80.dp),
    ) {
        // Top App Bar
        item(key = "top_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.recognize_song),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Animated Central Orb Stage
        item(key = "orb_stage") {
            AnimatedContent(
                targetState = stage,
                transitionSpec = {
                    fadeIn(tween(350)) + scaleIn(spring(0.7f, 300f)) togetherWith fadeOut(tween(200))
                },
                label = "recognize_stage",
                contentAlignment = Alignment.Center,
            ) { targetStage ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp, bottom = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when (targetStage) {
                        RecognizeStage.FOUND -> {
                            val foundSong = (state as? Recognizer.State.Found)?.song
                            if (foundSong != null) {
                                FoundSongCard(
                                    song = foundSong,
                                    onPlay = {
                                        scope.launch(Dispatchers.IO) {
                                            val search = runCatching {
                                                YouTube.search("${foundSong.title} ${foundSong.artist}", YouTube.SearchFilter.FILTER_SONG).getOrNull()
                                            }.getOrNull()
                                            val match = search?.items?.filterIsInstance<SongItem>()?.firstOrNull()
                                            if (match != null) {
                                                withContext(Dispatchers.Main) {
                                                    playerConnection.playQueue(YouTubeQueue.radio(match.toMediaMetadata()))
                                                }
                                            }
                                        }
                                    },
                                    onListenAgain = { startListening() },
                                )
                            }
                        }

                        else -> {
                            val isListening = targetStage == RecognizeStage.LISTENING
                            val level = (state as? Recognizer.State.Listening)?.level ?: 0f

                            RecognizeOrb(
                                isListening = isListening,
                                audioLevel = level,
                                onClick = {
                                    if (isListening) Recognizer.cancel() else startListening()
                                },
                                modifier = Modifier.size(260.dp),
                            )

                            Spacer(modifier = Modifier.height(20.dp))

                            Text(
                                text = when {
                                    isListening -> stringResource(R.string.recognize_listening)
                                    targetStage == RecognizeStage.MISSED -> stringResource(R.string.recognize_no_match)
                                    targetStage == RecognizeStage.FAILED -> (state as? Recognizer.State.Failed)?.reason ?: "Recognition failed"
                                    permissionDenied -> "Microphone permission is required to identify songs"
                                    else -> "Tap the orb to identify songs playing nearby"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                                color = if (targetStage == RecognizeStage.MISSED || targetStage == RecognizeStage.FAILED) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.padding(horizontal = 32.dp),
                            )

                            if (targetStage == RecognizeStage.MISSED || targetStage == RecognizeStage.FAILED) {
                                Spacer(modifier = Modifier.height(12.dp))
                                FilledTonalButton(onClick = { startListening() }) {
                                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Try Again")
                                }
                            } else if (isListening) {
                                Spacer(modifier = Modifier.height(12.dp))
                                TextButton(onClick = { Recognizer.cancel() }) {
                                    Text("Cancel")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recognition History
        if (history.isNotEmpty()) {
            item(key = "history_header") {
                Text(
                    text = "Identified History",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }

            items(history, key = { "${it.foundAt}_${it.title}" }) { song ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            scope.launch(Dispatchers.IO) {
                                val search = runCatching {
                                    YouTube.search("${song.title} ${song.artist}", YouTube.SearchFilter.FILTER_SONG).getOrNull()
                                }.getOrNull()
                                val match = search?.items?.filterIsInstance<SongItem>()?.firstOrNull()
                                if (match != null) {
                                    withContext(Dispatchers.Main) {
                                        playerConnection.playQueue(YouTubeQueue.radio(match.toMediaMetadata()))
                                    }
                                }
                            }
                        }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(song.coverUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = song.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    IconButton(onClick = { Recognizer.forget(song) }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecognizeOrb(
    isListening: Boolean,
    audioLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.15f else 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orbPulse",
    )

    Box(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            if (isListening) {
                // Expanding ambient audio ripple waves
                drawCircle(
                    color = accent.copy(alpha = 0.12f + audioLevel * 0.2f),
                    radius = r * (0.85f + 0.15f * pulseScale + audioLevel * 0.1f),
                )
                drawCircle(
                    color = accent.copy(alpha = 0.22f + audioLevel * 0.25f),
                    radius = r * (0.75f + 0.1f * pulseScale),
                )
            } else {
                drawCircle(
                    color = accent.copy(alpha = 0.1f),
                    radius = r * 0.85f,
                )
            }
        }

        // Center Button Orb
        Surface(
            modifier = Modifier
                .size(130.dp)
                .shadow(24.dp, CircleShape, spotColor = accent, ambientColor = accent),
            shape = CircleShape,
            color = accent,
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.mic),
                    contentDescription = "Listen",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(54.dp),
                )
            }
        }
    }
}

@Composable
private fun FoundSongCard(
    song: RecognizedSong,
    onPlay: () -> Unit,
    onListenAgain: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary

    Surface(
        modifier = Modifier
            .fillMaxWidth(0.88f)
            .clip(RoundedCornerShape(24.dp))
            .border(1.5.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(24.dp)),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(song.coverUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(160.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .shadow(16.dp, RoundedCornerShape(16.dp)),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = song.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalButton(
                    onClick = onListenAgain,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Identify Another")
                }

                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play")
                }
            }
        }
    }
}
