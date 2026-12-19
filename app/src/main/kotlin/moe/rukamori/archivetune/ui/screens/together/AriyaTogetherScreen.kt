/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Original Together UI/UX implementation
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.together

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.together.nostr.Member
import moe.rukamori.archivetune.together.nostr.RoomCode
import moe.rukamori.archivetune.together.nostr.RoomSession
import moe.rukamori.archivetune.together.nostr.SpeakMode
import moe.rukamori.archivetune.together.nostr.Together
import moe.rukamori.archivetune.ui.haptics.rememberYumaHaptics
import java.text.DateFormat
import java.util.Date
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val OPENING_MAX_MS = 5_000L
private const val OPENING_MIN_MS = 700L
private val SpeakingGreen = Color(0xFF4CAF50)
private val OrbitDotColors = listOf(Color(0xFF4FC3F7), Color(0xFFFFD54F), Color(0xFFF06292))

/**
 * Compatibility wrapper preserving the route symbol while delegating completely
 * to [AriyaTogetherScreen].
 */
@Composable
fun NostrTogetherScreen(
    onBack: () -> Unit,
    playerConnection: PlayerConnection? = null,
    code: String? = null,
) {
    LaunchedEffect(playerConnection) {
        if (playerConnection != null) Together.attach(playerConnection)
    }
    AriyaTogetherScreen(
        contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
        code = code,
        onBack = onBack,
    )
}

/**
 * Listen Together: start a room or type a friend's code to join one, then see
 * who is in it, what is playing, and chat — with live push-to-talk / call.
 */
@Composable
fun AriyaTogetherScreen(
    contentPadding: PaddingValues = PaddingValues(),
    code: String? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Together.init(context) }

    val room by Together.room.collectAsState()
    var joining by remember(code) { mutableStateOf(code?.let(RoomCode::parse)) }

    if (room != null && joining != null && room!!.code != joining && room!!.phase != Together.Phase.Ended) {
        FloatingDialog(
            onDismiss = { joining = null },
            title = { Text("Switch rooms?") },
            text = { Text("Joining ${joining!!.pretty} leaves ${room!!.code.pretty}.") },
            confirmButton = {
                SheetButton(
                    label = "Switch",
                    onClick = {
                        val next = joining
                        Together.leave()
                        joining = next
                    },
                )
            },
            dismissButton = {
                SheetButton(label = "Stay", tone = SheetTone.Subtle, onClick = { joining = null })
            },
        )
    }

    var openingHosting by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(openingHosting) {
        if (openingHosting == null) return@LaunchedEffect
        val deadline = System.currentTimeMillis() + OPENING_MAX_MS
        withTimeoutOrNull(OPENING_MIN_MS) {
            Together.room.collect { r ->
                if (r != null && (r.relays > 0 || r.phase == Together.Phase.Ended)) {
                    delay(180)
                    openingHosting = null
                }
            }
        }
        val left = (deadline - System.currentTimeMillis()).coerceAtLeast(0L)
        if (openingHosting != null && left > 0L) {
            withTimeoutOrNull(left) {
                Together.room.collect { r ->
                    if (r != null && (r.relays > 0 || r.phase == Together.Phase.Ended)) {
                        openingHosting = null
                    }
                }
            }
        }
        openingHosting = null
    }

    val stage = when {
        openingHosting != null -> 1
        room != null && (joining == null || room!!.code == joining) -> 2
        else -> 0
    }

    AnimatedContent(
        targetState = stage,
        transitionSpec = {
            (fadeIn(tween(240)) + expandVertically(tween(260))) togetherWith
                (fadeOut(tween(180)) + shrinkVertically(tween(200)))
        },
        label = "togetherStage",
    ) { s ->
        when (s) {
            1 -> Opening(hosting = openingHosting == true)
            2 -> RoomView(room!!, contentPadding, onBack)
            else -> StartRoom(
                contentPadding = contentPadding,
                initialCode = joining,
                onBack = onBack,
                onOpening = { hosting -> openingHosting = hosting },
            )
        }
    }
}

@Composable
private fun Opening(hosting: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.surface)
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(36.dp),
                    strokeWidth = 3.dp,
                )
                Text(
                    if (hosting) "Starting Ariya Together room…" else "Joining room…",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Connecting to relays",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun StartRoom(
    contentPadding: PaddingValues,
    initialCode: RoomCode? = null,
    onBack: () -> Unit,
    onOpening: (Boolean) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberYumaHaptics()
    val context = LocalContext.current
    var name by remember { mutableStateOf(Together.savedName.ifBlank { Build.MODEL ?: "" }) }
    var rawCode by remember(initialCode) { mutableStateOf(initialCode?.raw.orEmpty()) }
    var nameError by remember { mutableStateOf(false) }
    var codeShake by remember { mutableIntStateOf(0) }

    val parsedCode = remember(rawCode) { CodeEntry.code(rawCode) }
    val codeStarted = rawCode.isNotEmpty()
    val hasValidCode = parsedCode != null

    fun submit() {
        val clean = name.trim()
        if (clean.isEmpty()) {
            haptics.reject()
            nameError = true
            Toast.makeText(context, "Enter your name first", Toast.LENGTH_SHORT).show()
            return
        }
        if (codeStarted) {
            val target = parsedCode
            if (target == null) {
                haptics.reject()
                codeShake++
                Toast.makeText(context, "Enter the full 12-character room code", Toast.LENGTH_SHORT).show()
                return
            }
            haptics.confirm()
            if (Together.join(target, clean)) onOpening(false)
        } else {
            haptics.confirm()
            if (Together.create(clean) != null) onOpening(true)
        }
    }

    GlassPage(
        header = { haze ->
            PageHeader(
                title = "Ariya Together",
                haze = haze,
                leading = { GlassBackButton(onClick = onBack, haze = haze) },
            )
        },
    ) { pad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(top = pad.calculateTopPadding() + 8.dp)
                .padding(bottom = maxOf(pad.calculateBottomPadding(), contentPadding.calculateBottomPadding()) + 32.dp)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Hero()
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Listen with your friends in Ariya. Tap Start room when you’re ready.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(24.dp))

            NameField(
                name = name,
                error = nameError,
                onChange = {
                    name = it
                    if (nameError && it.isNotBlank()) nameError = false
                },
                onDone = { submit() },
            )

            Spacer(Modifier.height(14.dp))

            StartButton(
                joining = hasValidCode || codeStarted,
                readyToJoin = hasValidCode,
                enabled = name.isNotBlank() && (!codeStarted || hasValidCode),
                onClick = { submit() },
            )

            Spacer(Modifier.height(22.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Or join a friend’s room",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (codeStarted) {
                            Text(
                                "${rawCode.length}/12",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = if (hasValidCode) scheme.primary else scheme.onSurfaceVariant,
                            )
                        }
                    }
                    CodeField(
                        raw = rawCode,
                        onChange = { rawCode = it },
                        onGo = { submit() },
                        shake = codeShake,
                    )
                    Text(
                        "Paste an invite link anywhere above to fill the code automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            PrivacyNote()
        }
    }
}

@Composable
private fun Hero() {
    val scheme = MaterialTheme.colorScheme
    val disableAnimations = LocalAnimationsDisabled.current
    val pulse = if (!disableAnimations) {
        val t = rememberInfiniteTransition(label = "heroRings")
        t.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
            label = "ringT",
        ).value
    } else {
        0.35f
    }

    val orbit = if (!disableAnimations) {
        val t = rememberInfiniteTransition(label = "heroOrbit")
        t.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
            label = "orbitAngle",
        ).value
    } else {
        0.5f
    }

    Box(
        modifier = Modifier.size(144.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val minR = 30.dp.toPx()
            val maxR = size.minDimension / 2f - 6.dp.toPx()

            for (i in 0 until 3) {
                val p = (pulse + i / 3f) % 1f
                val r = minR + (maxR - minR) * p
                val alpha = (1f - p) * 0.32f
                drawCircle(
                    color = scheme.primary.copy(alpha = alpha),
                    radius = r,
                    center = c,
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }

            val orbitR = (minR + maxR) * 0.56f
            OrbitDotColors.forEachIndexed { idx, col ->
                val a = orbit + idx * ((2f * PI).toFloat() / 3f)
                val pos = Offset(c.x + cos(a) * orbitR, c.y + sin(a) * orbitR)
                drawCircle(color = col.copy(alpha = 0.25f), radius = 8.dp.toPx(), center = pos)
                drawCircle(color = col, radius = 4.2.dp.toPx(), center = pos)
            }
        }

        Surface(
            modifier = Modifier.size(60.dp),
            shape = CircleShape,
            color = scheme.primaryContainer,
            tonalElevation = 4.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Groups,
                    contentDescription = null,
                    tint = scheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
private fun NameField(
    name: String,
    error: Boolean,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    OutlinedTextField(
        value = name,
        onValueChange = { if (it.length <= 28) onChange(it) },
        singleLine = true,
        isError = error,
        label = { Text("Your name") },
        placeholder = { Text("Shown to friends in the room") },
        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = scheme.primary,
            unfocusedBorderColor = scheme.outlineVariant.copy(alpha = 0.7f),
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun StartButton(
    joining: Boolean,
    readyToJoin: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val label = when {
        joining && readyToJoin -> "Join room"
        joining -> "Enter 12-character code"
        else -> "Start a room"
    }
    val icon = if (joining) Icons.Rounded.PersonAdd else Icons.Rounded.Podcasts
    val corner by animateDpAsState(if (joining && !readyToJoin) 16.dp else 26.dp, label = "startShape")
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = RoundedCornerShape(corner),
    ) {
        Icon(icon, null, Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PrivacyNote() {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerLow.copy(alpha = 0.7f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                "No account or server needed. Messages, voice and playback sync are end-to-end encrypted with the room key.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun RoomView(
    r: Together.Room,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
) {
    val listState = rememberLazyListState()
    var showInvite by remember { mutableStateOf(false) }

    LaunchedEffect(r.chat.size) {
        if (r.chat.isNotEmpty()) {
            listState.animateScrollToItem(r.chat.lastIndex)
        }
    }

    if (showInvite) {
        InviteSheet(
            code = r.code,
            hosting = r.hosting,
            onDismiss = { showInvite = false },
        )
    }

    val live = r.phase == Together.Phase.Live
    val bottomExtra = contentPadding.calculateBottomPadding()

    GlassPage(
        header = { haze ->
            PageHeader(
                title = "Ariya Together",
                haze = haze,
                leading = { GlassBackButton(onClick = onBack, haze = haze) },
                trailing = {
                    GlassIconButton(
                        onClick = { showInvite = true },
                        haze = haze,
                        contentDescription = "Room QR and invite",
                    ) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = "Invite", modifier = Modifier.size(20.dp))
                    }
                },
            )
        },
        bottomBar = { haze ->
            if (r.phase != Together.Phase.Ended) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = maxOf(10.dp, bottomExtra + 8.dp)),
                ) {
                    RoomIsland(
                        r = r,
                        haze = haze,
                        live = live,
                    )
                }
            }
        },
    ) { pad ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = pad.calculateTopPadding() + 8.dp,
                bottom = 148.dp + bottomExtra,
                start = 16.dp,
                end = 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "codeCard") {
                CodeCard(r = r, onInvite = { showInvite = true })
            }

            if (r.nowPlaying != null || r.privateTrack || r.holding) {
                item(key = "nowPlaying") {
                    NowInRoom(r)
                }
            }

            if (r.hosting && r.pending.isNotEmpty()) {
                item(key = "pendingHeader") {
                    SectionHeader(title = "Waiting to join (${r.pending.size})")
                }
                items(r.pending, key = { "pending_${it.id}" }) { p ->
                    RequestRow(p)
                }
            }

            val speakRequests = if (r.hosting && r.speakMode == SpeakMode.APPROVED_ONLY) {
                r.members.filter { !it.host && it.speakRequested }
            } else {
                emptyList()
            }
            if (speakRequests.isNotEmpty()) {
                item(key = "speakReqHeader") {
                    SectionHeader(title = "Requests to speak (${speakRequests.size})")
                }
                items(speakRequests, key = { "speak_${it.id}" }) { m ->
                    SpeakRequestRow(m)
                }
            }

            if (r.members.isNotEmpty()) {
                item(key = "membersHeader") {
                    SectionHeader(title = "In the room (${r.members.size})")
                }
                item(key = "members") {
                    Members(r)
                }
            }

            item(key = "settings") {
                RoomSettings(r)
            }

            item(key = "chatHeader") {
                SectionHeader(title = "Chat")
            }

            if (r.chat.isEmpty()) {
                item(key = "chatEmpty") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Text(
                            if (live) {
                                "Say hi or hold the mic below to send a voice note."
                            } else {
                                "Chat opens once you’re connected to the room."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(r.chat, key = { "${it.fromId}_${it.at}_${it.text.hashCode()}_${it.voice?.id}" }) { line ->
                    ChatBubble(line)
                }
            }
        }
    }
}

@Composable
private fun CodeCard(r: Together.Room, onInvite: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    var confirmEnd by remember { mutableStateOf(false) }

    if (confirmEnd) {
        FloatingDialog(
            onDismiss = { confirmEnd = false },
            title = { Text("End the room?") },
            text = { Text("Everyone in it stops listening together.") },
            confirmButton = {
                SheetButton(
                    label = "End room",
                    tone = SheetTone.Danger,
                    onClick = {
                        confirmEnd = false
                        Together.leave()
                    },
                )
            },
            dismissButton = {
                SheetButton(label = "Cancel", tone = SheetTone.Subtle, onClick = { confirmEnd = false })
            },
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LiveStatus(r)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Room code",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        r.code.pretty,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                        ),
                        modifier = Modifier.clickable { copyCode(context, r.code) },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = onInvite,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Invite")
                    }
                    OutlinedButton(
                        onClick = {
                            if (r.hosting && r.phase != Together.Phase.Ended) confirmEnd = true else Together.leave()
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (r.hosting && r.phase != Together.Phase.Ended) scheme.error else scheme.onSurface,
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            when {
                                r.phase == Together.Phase.Ended -> "Close"
                                r.hosting -> "End"
                                else -> "Leave"
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveStatus(r: Together.Room) {
    val scheme = MaterialTheme.colorScheme
    val (text, pulsing) = when (r.phase) {
        Together.Phase.Connecting -> "Connecting…" to true
        Together.Phase.FindingHost -> "Looking for the host…" to true
        Together.Phase.Waiting -> "Waiting for ${r.hostName ?: "the host"} to let you in…" to true
        Together.Phase.Live -> (
            if (r.hosting) {
                "Live · ${r.members.size - 1} joined"
            } else {
                "In step with ${r.hostName ?: "the host"}"
            }
            ) to false
        Together.Phase.LostHost -> "Lost touch with the host. Still trying…" to true
        Together.Phase.Ended -> (r.endedReason ?: "The room has ended") to false
    }

    val live = r.phase == Together.Phase.Live
    val dotColor = when {
        live -> SpeakingGreen
        r.phase == Together.Phase.LostHost || r.phase == Together.Phase.Ended -> scheme.error
        else -> scheme.primary
    }

    val disableAnimations = LocalAnimationsDisabled.current
    val pulseAlpha = if (pulsing && !disableAnimations) {
        val t = rememberInfiniteTransition(label = "statusPulse")
        t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "dotA").value
    } else {
        1f
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(dotColor.copy(alpha = pulseAlpha)),
        )
        Text(
            text = text + if (r.relays > 0 && r.phase != Together.Phase.Ended) " · ${r.relays} relays" else "",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = if (r.phase == Together.Phase.Ended) scheme.error else scheme.onSurface,
        )
    }
}

@Composable
private fun NowInRoom(r: Together.Room) {
    val scheme = MaterialTheme.colorScheme
    val track = r.nowPlaying
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Artwork(
                url = track?.thumb,
                size = 56.dp,
                cornerRadius = 14.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    when {
                        r.holding -> "Paused while someone catches up"
                        r.privateTrack -> "Private track playing on host"
                        track != null && r.playing -> "Playing in room"
                        else -> "Paused in room"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (r.holding) scheme.error else scheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    track?.title ?: if (r.privateTrack) "Only on host device" else "Nothing queued",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (track != null && track.artist.isNotBlank()) {
                    Text(
                        listOfNotNull(track.artist.takeIf { it.isNotBlank() }, track.album?.takeIf { it.isNotBlank() })
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (r.playing && !r.holding) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = "Playing",
                    tint = scheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Members(r: Together.Room) {
    val scheme = MaterialTheme.colorScheme
    var selected by remember { mutableStateOf<Member?>(null) }
    var confirmRemove by remember { mutableStateOf<Member?>(null) }

    confirmRemove?.let { m ->
        FloatingDialog(
            onDismiss = { confirmRemove = null },
            title = { Text("Remove ${m.name}?") },
            text = { Text("They won’t be able to hear, chat, or follow this room anymore.") },
            confirmButton = {
                SheetButton(
                    label = "Remove",
                    tone = SheetTone.Danger,
                    onClick = {
                        Together.remove(m.id)
                        confirmRemove = null
                    },
                )
            },
            dismissButton = {
                SheetButton(label = "Cancel", tone = SheetTone.Subtle, onClick = { confirmRemove = null })
            },
        )
    }

    selected?.let { m ->
        if (r.hosting && !m.host) {
            val latest = r.members.firstOrNull { it.id == m.id } ?: m
            ModalBottomSheet(
                onDismissRequest = { selected = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = latest.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = memberStatusLabel(latest, r.speakMode, latest.id in r.talking),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))

                    if (latest.speakRequested && r.speakMode == SpeakMode.APPROVED_ONLY) {
                        SheetButton(
                            label = "Approve to speak",
                            onClick = {
                                Together.approveSpeaker(latest.id)
                                selected = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SheetButton(
                            label = "Reject speak request",
                            tone = SheetTone.Subtle,
                            onClick = {
                                Together.rejectSpeaker(latest.id)
                                selected = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else if (r.speakMode == SpeakMode.APPROVED_ONLY) {
                        if (latest.canSpeak) {
                            SheetButton(
                                label = "Revoke speaking permission",
                                tone = SheetTone.Subtle,
                                onClick = {
                                    Together.revokeSpeaker(latest.id)
                                    selected = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            SheetButton(
                                label = "Allow to speak",
                                onClick = {
                                    Together.approveSpeaker(latest.id)
                                    selected = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    SheetButton(
                        label = if (latest.hostMuted) "Unmute microphone" else "Mute microphone",
                        tone = SheetTone.Subtle,
                        onClick = {
                            Together.setGuestMuted(latest.id, !latest.hostMuted)
                            selected = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    SheetButton(
                        label = "Remove from room",
                        tone = SheetTone.Danger,
                        onClick = {
                            selected = null
                            confirmRemove = latest
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(r.members, key = { _, m -> m.id }) { _, m ->
            val talking = m.id in r.talking
            val scale = remember { Animatable(0.86f) }
            LaunchedEffect(m.id) {
                scale.animateTo(
                    1f,
                    spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                )
            }
            val statusText = memberStatusLabel(m, r.speakMode, talking)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (m.host) scheme.primaryContainer.copy(alpha = 0.55f) else scheme.surfaceContainerLow,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    }
                    .then(
                        if (talking) Modifier.border(1.5.dp, SpeakingGreen, RoundedCornerShape(18.dp)) else Modifier,
                    )
                    .clickable(enabled = r.hosting && !m.host) { selected = m },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (talking) SpeakingGreen else if (m.host) scheme.primary else scheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            m.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (talking || m.host) Color.White else scheme.onSecondaryContainer,
                        )
                    }
                    Column {
                        Text(
                            m.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                        Text(
                            statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                talking -> SpeakingGreen
                                m.host -> scheme.primary
                                m.speakRequested -> scheme.tertiary
                                m.hostMuted || m.muted -> scheme.error
                                else -> scheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private fun memberStatusLabel(m: Member, mode: SpeakMode, talking: Boolean): String = when {
    talking -> "Speaking"
    m.host && m.muted -> "Host · Muted"
    m.host -> "Host"
    m.hostMuted -> "Muted by host"
    m.muted -> "Microphone muted"
    m.speakRequested && mode == SpeakMode.APPROVED_ONLY -> "Requesting permission"
    mode == SpeakMode.HOST_ONLY -> "Listening only"
    mode == SpeakMode.APPROVED_ONLY && m.canSpeak -> "Approved speaker"
    mode == SpeakMode.APPROVED_ONLY -> "Listening only"
    else -> "Can speak"
}

@Composable
private fun SpeakRequestRow(m: Member) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.PanTool, null, tint = scheme.tertiary, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    m.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Wants to speak",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = { Together.rejectSpeaker(m.id) },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text("Reject")
            }
            Button(
                onClick = { Together.approveSpeaker(m.id) },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text("Approve")
            }
        }
    }
}

@Composable
private fun RequestRow(p: RoomSession.Pending) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.PersonAdd, null, tint = scheme.primary, modifier = Modifier.size(20.dp))
            Text(
                p.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            OutlinedButton(
                onClick = { Together.reject(p.id) },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text("Reject")
            }
            Button(
                onClick = { Together.approve(p.id) },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text("Let in")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoomSettings(r: Together.Room) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberYumaHaptics()
    var showSpeakSheet by remember { mutableStateOf(false) }

    if (showSpeakSheet && r.hosting) {
        ModalBottomSheet(
            onDismissRequest = { showSpeakSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Who can speak?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Controls who can broadcast live voice in this room.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))

                SpeakMode.entries.forEach { mode ->
                    val selected = r.speakMode == mode
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (selected) scheme.primaryContainer.copy(alpha = 0.55f) else scheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                haptics.click()
                                Together.setSpeakMode(mode)
                                showSpeakSheet = false
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = {
                                    haptics.click()
                                    Together.setSpeakMode(mode)
                                    showSpeakSheet = false
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (r.hosting) {
                ToggleRow(
                    icon = Icons.Rounded.Tune,
                    title = "Everyone can control playback",
                    subtitle = "Play, pause, skip and seek for the room",
                    checked = r.open,
                    onCheckedChange = { Together.setOpen(it) },
                )
                RowDivider()
                ToggleRow(
                    icon = Icons.Rounded.HowToReg,
                    title = "Ask before letting people in",
                    subtitle = "Approve friends when they enter your room code",
                    checked = r.askToJoin,
                    onCheckedChange = { Together.setAskToJoin(it) },
                )
                RowDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            haptics.click()
                            showSpeakSheet = true
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RecordVoiceOver,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Who can speak?",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = r.speakMode.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                    )
                }
            } else {
                val playNow by Together.picksPlayNow.collectAsState()
                ToggleRow(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    title = "Picking a song plays it now",
                    subtitle = if (playNow) "Switches the room to what you pick" else "Adds your pick to the room queue",
                    checked = playNow,
                    onCheckedChange = { Together.setPicksPlayNow(it) },
                )
            }
        }
    }
}

@Composable
private fun RoomIsland(
    r: Together.Room,
    haze: HazeState,
    live: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val haptics = rememberYumaHaptics()
    val recording by Together.recording.collectAsState()
    val inCall by Together.inCall.collectAsState()
    val callMuted by Together.callMuted.collectAsState()
    val speaking by Together.speaking.collectAsState()
    val talkMuted by Together.talkMuted.collectAsState()
    var expanded by remember { mutableStateOf(false) }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            Toast.makeText(context, "Microphone permission is needed for voice", Toast.LENGTH_SHORT).show()
        }
    }

    fun hasMicPermission(): Boolean {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        return granted
    }

    val ringColor by animateColorAsState(
        targetValue = when {
            recording -> scheme.error
            speaking || r.talking.isNotEmpty() -> SpeakingGreen
            else -> Color.Transparent
        },
        animationSpec = tween(220),
        label = "islandRing",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .roomGlass(
                hazeState = haze,
                shape = RoundedCornerShape(28.dp),
                tint = scheme.surfaceContainerHigh,
            )
            .then(
                if (ringColor != Color.Transparent) {
                    Modifier.border(1.5.dp, ringColor, RoundedCornerShape(28.dp))
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(240)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(200)) + fadeOut(tween(150)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            if (talkMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            null,
                            Modifier.size(18.dp),
                            tint = scheme.onSurfaceVariant,
                        )
                        Text("Hear live talk", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(
                        checked = !talkMuted,
                        onCheckedChange = { Together.setTalkMuted(!it) },
                    )
                }

                MessageBox(
                    live = live,
                    recording = recording,
                    canVoiceNote = r.localCanSpeak,
                    hasMicPermission = ::hasMicPermission,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Faces(members = r.members, talking = r.talking)

            val activeSpeakers = r.members.filter { it.id in r.talking }.joinToString(", ") { it.name }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    when {
                        !live -> "Reconnecting…"
                        recording -> "Recording voice…"
                        speaking -> "You are speaking"
                        activeSpeakers.isNotBlank() -> "$activeSpeakers speaking"
                        inCall -> if (callMuted) "In call (muted)" else "In voice call"
                        r.localHostMuted -> "Muted by host"
                        !r.localCanSpeak && r.speakMode == SpeakMode.APPROVED_ONLY ->
                            if (r.localSpeakRequested) "Speak request sent" else "Listening only"
                        !r.localCanSpeak -> "Host only · Listening"
                        else -> "${r.members.size} listening"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        !live -> "Waiting for connection…"
                        talkMuted && !inCall -> "Live audio muted locally"
                        !r.localCanSpeak ->
                            if (r.speakMode == SpeakMode.APPROVED_ONLY && !r.localHostMuted) {
                                "Tap hand to ask to speak"
                            } else {
                                "Only host can speak"
                            }
                        inCall -> if (callMuted) "Tap mic to unmute" else "Speaking live when you talk"
                        else -> "Tap phone to call · hold mic to talk"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            TalkButtons(
                r = r,
                live = live,
                inCall = inCall,
                callMuted = callMuted,
                hasMicPermission = ::hasMicPermission,
            )

            IconButton(
                onClick = {
                    haptics.click()
                    expanded = !expanded
                },
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    if (expanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.Add,
                    contentDescription = if (expanded) "Collapse chat" else "Open chat & voice note",
                )
            }
        }
    }
}

@Composable
private fun Faces(
    members: List<Member>,
    talking: Set<String>,
) {
    val scheme = MaterialTheme.colorScheme
    val shown = members.take(3)
    if (shown.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        shown.forEachIndexed { idx, m ->
            val isTalking = m.id in talking
            Box(
                modifier = Modifier
                    .offset(x = (-8 * idx).dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (isTalking) SpeakingGreen else if (m.host) scheme.primary else scheme.secondaryContainer)
                    .border(1.5.dp, scheme.surfaceContainerHigh, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    m.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isTalking || m.host) Color.White else scheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun TalkButtons(
    r: Together.Room,
    live: Boolean,
    inCall: Boolean,
    callMuted: Boolean,
    hasMicPermission: () -> Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberYumaHaptics()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!r.localCanSpeak) {
            if (live && r.speakMode == SpeakMode.APPROVED_ONLY && !r.localHostMuted) {
                FilledTonalButton(
                    onClick = {
                        haptics.click()
                        if (r.localSpeakRequested) Together.cancelSpeakRequest() else Together.requestToSpeak()
                    },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Rounded.PanTool, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (r.localSpeakRequested) "Asked" else "Speak", style = MaterialTheme.typography.labelMedium)
                }
            }
        } else if (inCall) {
            FilledTonalButton(
                onClick = {
                    haptics.click()
                    Together.setCallMuted(!callMuted)
                },
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    if (callMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                    contentDescription = if (callMuted) "Unmute call" else "Mute call",
                    modifier = Modifier.size(18.dp),
                )
            }
            FilledTonalButton(
                onClick = {
                    haptics.click()
                    Together.endCall()
                },
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.errorContainer,
                    contentColor = scheme.onErrorContainer,
                ),
                modifier = Modifier.size(40.dp),
            ) {
                Icon(Icons.Rounded.CallEnd, contentDescription = "End call", modifier = Modifier.size(18.dp))
            }
        } else {
            FilledTonalButton(
                onClick = {
                    haptics.click()
                    if (live && hasMicPermission()) Together.startCall()
                },
                enabled = live,
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(40.dp),
            ) {
                Icon(Icons.Rounded.Call, contentDescription = "Join voice call", modifier = Modifier.size(18.dp))
            }
            HoldToRecord(
                live = true,
                enabled = live,
                hasMicPermission = hasMicPermission,
            )
        }
    }
}

@Composable
private fun MessageBox(
    live: Boolean,
    recording: Boolean,
    canVoiceNote: Boolean,
    hasMicPermission: () -> Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    var text by remember { mutableStateOf("") }

    fun send() {
        val clean = text.trim()
        if (clean.isEmpty()) return
        Together.say(clean)
        text = ""
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { if (it.length <= 500) text = it },
            enabled = live,
            singleLine = true,
            placeholder = { Text(if (recording) "Release to send note…" else "Message the room") },
            shape = RoundedCornerShape(22.dp),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Send,
            ),
            keyboardActions = KeyboardActions(onSend = { send() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = scheme.primary,
                unfocusedBorderColor = scheme.outlineVariant.copy(alpha = 0.5f),
            ),
            modifier = Modifier.weight(1f),
        )
        if (text.isNotBlank() || !canVoiceNote) {
            FilledTonalButton(
                onClick = ::send,
                enabled = live && text.isNotBlank(),
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(44.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", modifier = Modifier.size(18.dp))
            }
        } else {
            HoldToRecord(
                live = false,
                enabled = live,
                hasMicPermission = hasMicPermission,
            )
        }
    }
}

@Composable
private fun HoldToRecord(
    live: Boolean,
    enabled: Boolean,
    hasMicPermission: () -> Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberYumaHaptics()
    val recording by Together.recording.collectAsState()
    val bg by animateColorAsState(
        targetValue = if (recording) scheme.errorContainer else scheme.primaryContainer,
        animationSpec = tween(160),
        label = "recBg",
    )
    val fg = if (recording) scheme.onErrorContainer else scheme.onPrimaryContainer

    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(if (enabled) bg else scheme.surfaceContainerHighest)
            .semantics {
                contentDescription = if (live) "Hold for live push-to-talk" else "Hold to send voice note"
            }
            .pointerInput(enabled, live) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        if (!hasMicPermission()) return@detectTapGestures
                        haptics.longPress()
                        if (!Together.startVoice(live)) return@detectTapGestures
                        tryAwaitRelease()
                        Together.stopVoice()
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (recording) Icons.Rounded.RadioButtonChecked else Icons.Rounded.Mic,
            contentDescription = null,
            tint = if (enabled) fg else scheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun ChatBubble(line: Together.ChatLine) {
    val scheme = MaterialTheme.colorScheme
    val timeText = remember(line.at) {
        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(line.at))
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (line.mine) Alignment.End else Alignment.Start,
    ) {
        if (!line.mine) {
            Text(
                line.from,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (line.mine) 18.dp else 6.dp,
                bottomEnd = if (line.mine) 6.dp else 18.dp,
            ),
            color = if (line.mine) scheme.primaryContainer else scheme.surfaceContainerHigh,
            modifier = Modifier.widthIn(max = 290.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (line.voice != null) {
                    VoiceBubble(clip = line.voice, mine = line.mine)
                } else {
                    Text(
                        line.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (line.mine) scheme.onPrimaryContainer else scheme.onSurface,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = (if (line.mine) scheme.onPrimaryContainer else scheme.onSurfaceVariant).copy(alpha = 0.7f),
                    modifier = Modifier.align(Alignment.End),
                )
            }
        }
    }
}

@Composable
private fun VoiceBubble(clip: Together.VoiceClip, mine: Boolean) {
    val playing by Together.playingClip.collectAsState()
    val active = playing == clip.id
    val scheme = MaterialTheme.colorScheme
    val fg = if (mine) scheme.onPrimaryContainer else scheme.onSurface
    val secs = ((clip.ms + 500L) / 1000L).coerceAtLeast(1L)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(
            onClick = { Together.playClip(clip) },
            enabled = clip.cfg != null && clip.frames.isNotEmpty(),
            modifier = Modifier.size(34.dp),
        ) {
            Icon(
                if (active) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = if (active) "Stop voice note" else "Play voice note",
                tint = fg,
            )
        }
        Text(
            "Voice · ${secs}s",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = fg,
        )
    }
}
