/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.together

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import moe.rukamori.archivetune.together.nostr.SpeakMode
import moe.rukamori.archivetune.together.nostr.Together
import moe.rukamori.archivetune.ui.haptics.rememberYumaHaptics
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

private val FloatingLiveGreen = Color(0xFF4CAF50)
private val FloatingWarnAmber = Color(0xFFFFB300)

/**
 * Single persistent in-app Ariya Together overlay mounted at root navigation level.
 * Survives navigation across Home, Search, Library, Music Player, Settings, and Account
 * without recreating audio sessions or WebSocket subscriptions.
 */
@Composable
fun FloatingTogetherOverlay(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    val room by Together.room.collectAsState()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route.orEmpty()
    val onTogetherScreen = currentRoute.startsWith("settings/music_together") || currentRoute.startsWith("together")

    val activeRoom = room
    val visible = activeRoom != null && activeRoom.phase != Together.Phase.Ended && !onTogetherScreen

    var expanded by rememberSaveable { mutableStateOf(false) }

    val activeCode = activeRoom?.code
    LaunchedEffect(activeCode) {
        if (activeCode == null) expanded = false
    }

    if (!visible || activeRoom == null) return

    val context = LocalContext.current
    val haptics = rememberYumaHaptics()
    val inCall by Together.inCall.collectAsState()
    val callMuted by Together.callMuted.collectAsState()
    val speaking by Together.speaking.collectAsState()
    val talkMuted by Together.talkMuted.collectAsState()

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            Together.startCall()
        } else {
            Toast.makeText(context, "Microphone permission denied. Chat still works.", Toast.LENGTH_SHORT).show()
        }
    }

    fun requestMicAndJoinCall() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            Together.startCall()
        } else {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .zIndex(35f),
    ) {
        val density = LocalDensity.current
        val maxW = with(density) { maxWidth.toPx() }
        val maxH = with(density) { maxHeight.toPx() }
        val pillReserveW = with(density) { 260.dp.toPx() }
        val pillReserveH = with(density) { 120.dp.toPx() }
        var offsetX by rememberSaveable { mutableFloatStateOf(16f) }
        var offsetY by rememberSaveable { mutableFloatStateOf(0f) }

        val defaultTopPx = with(density) { (safeInsets.calculateTopPadding() + 68.dp).toPx() }
        LaunchedEffect(maxH) {
            if (offsetY == 0f) {
                offsetY = defaultTopPx
            }
        }

        AnimatedVisibility(
            visible = !expanded,
            enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.92f),
            exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.92f),
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = offsetX.coerceIn(12f, (maxW - pillReserveW).coerceAtLeast(12f)).roundToInt(),
                        y = offsetY.coerceIn(defaultTopPx * 0.5f, (maxH - pillReserveH).coerceAtLeast(defaultTopPx)).roundToInt(),
                    )
                }
                .pointerInput(maxW, maxH) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(12f, (maxW - pillReserveW).coerceAtLeast(12f))
                        offsetY = (offsetY + dragAmount.y).coerceIn(16f, (maxH - pillReserveH).coerceAtLeast(16f))
                    }
                },
        ) {
            CollapsedTogetherPill(
                room = activeRoom,
                inCall = inCall,
                callMuted = callMuted,
                speaking = speaking,
                onExpand = {
                    haptics.click()
                    expanded = true
                },
                onMicToggle = {
                    haptics.click()
                    if (inCall) {
                        Together.setCallMuted(!callMuted)
                    } else if (activeRoom.localCanSpeak) {
                        requestMicAndJoinCall()
                    } else if (activeRoom.speakMode == SpeakMode.APPROVED_ONLY && !activeRoom.localHostMuted) {
                        if (activeRoom.localSpeakRequested) {
                            Together.cancelSpeakRequest()
                        } else {
                            Together.requestToSpeak()
                        }
                    }
                },
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(200)) + scaleIn(tween(200), initialScale = 0.96f),
            exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.96f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(safeInsets)
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            ExpandedTogetherPanel(
                room = activeRoom,
                inCall = inCall,
                callMuted = callMuted,
                speaking = speaking,
                talkMuted = talkMuted,
                onMinimize = {
                    haptics.click()
                    expanded = false
                },
                onOpenRoom = {
                    haptics.click()
                    expanded = false
                    navController.navigate("together") {
                        launchSingleTop = true
                    }
                },
                onJoinCall = ::requestMicAndJoinCall,
            )
        }
    }
}

@Composable
private fun CollapsedTogetherPill(
    room: Together.Room,
    inCall: Boolean,
    callMuted: Boolean,
    speaking: Boolean,
    onExpand: () -> Unit,
    onMicToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val live = room.phase == Together.Phase.Live
    val reconnecting = room.phase == Together.Phase.LostHost || room.phase == Together.Phase.Connecting || room.phase == Together.Phase.FindingHost
    val dotColor = when {
        speaking || room.talking.isNotEmpty() -> FloatingLiveGreen
        live -> FloatingLiveGreen.copy(alpha = 0.85f)
        reconnecting -> FloatingWarnAmber
        else -> scheme.error
    }
    val borderColor by animateColorAsState(
        targetValue = if (speaking || room.talking.isNotEmpty()) FloatingLiveGreen.copy(alpha = 0.7f) else scheme.outlineVariant.copy(alpha = 0.45f),
        animationSpec = tween(200),
        label = "floatingPillBorder",
    )

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = scheme.surfaceContainerHigh.copy(alpha = 0.90f),
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onExpand),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )

            Column(modifier = Modifier.widthIn(max = 148.dp)) {
                Text(
                    text = "Ariya Together",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append("${room.members.size}")
                        append(" · ")
                        append(
                            when {
                                !live -> "Reconnecting"
                                speaking -> "Speaking"
                                room.talking.isNotEmpty() -> "Talking"
                                inCall && callMuted -> "Mic muted"
                                inCall -> "In call"
                                !room.localCanSpeak -> "Listening"
                                else -> "Live"
                            },
                        )
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (live) {
                val showRequest = !room.localCanSpeak && room.speakMode == SpeakMode.APPROVED_ONLY && !room.localHostMuted
                val canAct = room.localCanSpeak || showRequest
                FilledTonalIconButton(
                    onClick = onMicToggle,
                    enabled = canAct,
                    modifier = Modifier.size(32.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = when {
                            inCall && !callMuted -> scheme.primaryContainer
                            inCall && callMuted -> scheme.errorContainer
                            room.localSpeakRequested -> scheme.tertiaryContainer
                            else -> scheme.surfaceContainerHighest
                        },
                    ),
                ) {
                    Icon(
                        imageVector = when {
                            inCall && callMuted -> Icons.Rounded.MicOff
                            inCall -> Icons.Rounded.Mic
                            room.localCanSpeak -> Icons.Rounded.Call
                            showRequest -> Icons.Rounded.PanTool
                            else -> Icons.Rounded.Lock
                        },
                        contentDescription = "Voice status",
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            IconButton(
                onClick = onExpand,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInFull,
                    contentDescription = "Expand Ariya Together",
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
private fun ExpandedTogetherPanel(
    room: Together.Room,
    inCall: Boolean,
    callMuted: Boolean,
    speaking: Boolean,
    talkMuted: Boolean,
    onMinimize: () -> Unit,
    onOpenRoom: () -> Unit,
    onJoinCall: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberYumaHaptics()
    val live = room.phase == Together.Phase.Live
    val listState = rememberLazyListState()
    var message by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(room.chat.size) {
        if (room.chat.isNotEmpty()) {
            listState.animateScrollToItem(room.chat.lastIndex)
        }
    }

    fun sendChat() {
        val clean = message.trim()
        if (clean.isEmpty()) return
        Together.say(clean)
        message = ""
    }

    val panelBg = Brush.verticalGradient(
        listOf(
            scheme.surfaceContainerHigh.copy(alpha = 0.94f),
            scheme.surfaceContainer.copy(alpha = 0.90f),
        ),
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
            .heightIn(max = 500.dp),
        shape = RoundedCornerShape(26.dp),
        color = Color.Transparent,
        shadowElevation = 16.dp,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(panelBg)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Groups,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Ariya Together",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (room.hosting) scheme.primaryContainer else scheme.secondaryContainer,
                        ) {
                            Text(
                                text = if (room.hosting) "Host" else "Participant",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                color = if (room.hosting) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append(room.code.pretty)
                            append(" · ${room.members.size} in room")
                            append(" · ")
                            append(
                                when (room.phase) {
                                    Together.Phase.Live -> "Live (${room.relays} relays)"
                                    Together.Phase.LostHost -> "Reconnecting…"
                                    Together.Phase.Waiting -> "Waiting for approval…"
                                    else -> "Connecting…"
                                },
                            )
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(onClick = onOpenRoom, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open full room", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onMinimize, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Minimize", modifier = Modifier.size(20.dp))
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = scheme.outlineVariant.copy(alpha = 0.3f))

            // Voice Controls Strip
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = scheme.surfaceContainerHighest.copy(alpha = 0.65f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val activeSpeakers = room.members.filter { it.id in room.talking }.joinToString(", ") { it.name }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    !live -> "Voice waiting for connection…"
                                    speaking -> "You are speaking"
                                    activeSpeakers.isNotBlank() -> "$activeSpeakers speaking"
                                    inCall && callMuted -> "Call connected (mic muted)"
                                    inCall -> "Call connected (mic open)"
                                    room.localHostMuted -> "Muted by host"
                                    !room.localCanSpeak && room.speakMode == SpeakMode.HOST_ONLY -> "Host-only speaking mode"
                                    !room.localCanSpeak -> "Host approval needed to speak"
                                    else -> "Voice ready · tap Join call"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (speaking || activeSpeakers.isNotBlank()) FloatingLiveGreen else scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (room.localCanSpeak) {
                            if (inCall) {
                                FilledTonalButton(
                                    onClick = {
                                        haptics.click()
                                        Together.setCallMuted(!callMuted)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Icon(
                                        if (callMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                        null,
                                        Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (callMuted) "Unmute" else "Mute", style = MaterialTheme.typography.labelMedium)
                                }
                                IconButton(
                                    onClick = {
                                        haptics.click()
                                        Together.endCall()
                                    },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(Icons.Rounded.CallEnd, contentDescription = "Leave call", tint = scheme.error, modifier = Modifier.size(18.dp))
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = {
                                        haptics.click()
                                        onJoinCall()
                                    },
                                    enabled = live,
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Icon(Icons.Rounded.Call, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Join call", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        } else if (room.speakMode == SpeakMode.APPROVED_ONLY && !room.localHostMuted && live) {
                            FilledTonalButton(
                                onClick = {
                                    haptics.click()
                                    if (room.localSpeakRequested) Together.cancelSpeakRequest() else Together.requestToSpeak()
                                },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Rounded.PanTool, null, Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (room.localSpeakRequested) "Requested" else "Ask to speak",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                if (talkMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                null,
                                Modifier.size(16.dp),
                                tint = scheme.onSurfaceVariant,
                            )
                            Text(
                                "Hear live talk",
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = !talkMuted,
                            onCheckedChange = { Together.setTalkMuted(!it) },
                        )
                    }
                }
            }

            // Live Chat List
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(min = 120.dp, max = 220.dp),
            ) {
                if (room.chat.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Rounded.ChatBubbleOutline, null, tint = scheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(22.dp))
                            Text(
                                "No messages yet — say hi to the room",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(room.chat, key = { "${it.fromId}_${it.at}_${it.text.hashCode()}_${it.voice?.id}" }) { line ->
                            FloatingChatRow(line = line, isHostMessage = room.members.any { it.id == line.fromId && it.host })
                        }
                    }
                }
            }

            // Text Chat Input (always independent from mic/speaking permissions)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = message,
                    onValueChange = { if (it.length <= 500) message = it },
                    singleLine = true,
                    enabled = room.phase != Together.Phase.Ended,
                    placeholder = { Text("Message everyone…", style = MaterialTheme.typography.bodySmall) },
                    shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send,
                    ),
                    keyboardActions = KeyboardActions(onSend = { sendChat() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = scheme.primary,
                        unfocusedBorderColor = scheme.outlineVariant.copy(alpha = 0.5f),
                    ),
                    modifier = Modifier.weight(1f),
                )
                FilledTonalIconButton(
                    onClick = ::sendChat,
                    enabled = message.isNotBlank() && room.phase != Together.Phase.Ended,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun FloatingChatRow(line: Together.ChatLine, isHostMessage: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val playingClip by Together.playingClip.collectAsState()
    val timeText = remember(line.at) { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(line.at)) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (line.mine) Alignment.End else Alignment.Start,
    ) {
        if (!line.mine) {
            Text(
                text = if (isHostMessage) "${line.from} (Host)" else line.from,
                style = MaterialTheme.typography.labelSmall,
                color = if (isHostMessage) scheme.primary else scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (line.mine) 14.dp else 4.dp,
                bottomEnd = if (line.mine) 4.dp else 14.dp,
            ),
            color = if (line.mine) scheme.primaryContainer else scheme.surfaceContainerHighest,
            modifier = Modifier.widthIn(max = 280.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (line.voice != null) {
                    val active = playingClip == line.voice.id
                    IconButton(
                        onClick = { Together.playClip(line.voice) },
                        enabled = line.voice.cfg != null && line.voice.frames.isNotEmpty(),
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(if (active) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, Modifier.size(16.dp))
                    }
                    Text(
                        "Voice · ${((line.voice.ms + 500L) / 1000L).coerceAtLeast(1L)}s",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                    )
                } else {
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (line.mine) scheme.onPrimaryContainer else scheme.onSurface,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = (if (line.mine) scheme.onPrimaryContainer else scheme.onSurfaceVariant).copy(alpha = 0.65f),
                )
            }
        }
    }
}
