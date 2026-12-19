/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)

package moe.rukamori.archivetune.ui.component.lyrics

import android.app.Activity
import android.net.Uri
import android.view.WindowManager
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.constants.AppLanguageKey
import moe.rukamori.archivetune.constants.LyricsAnimationStyle
import moe.rukamori.archivetune.constants.SYSTEM_DEFAULT
import moe.rukamori.archivetune.ui.ParsedLyricsState
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.component.shareLyricsAsText
import moe.rukamori.archivetune.utils.rememberPreference

val LocalParsedLyrics = staticCompositionLocalOf<StateFlow<ParsedLyricsState>?> { null }

@Composable
fun LyricsEnhanced(
    sliderPositionProvider: () -> Long?,
    lyricsSyncOffset: Int,
    modifier: Modifier = Modifier,
    textColorOverride: Color? = null,
    lyricsLineBlurOverride: Boolean? = null,
    isReadyToParse: Boolean = true,
    isLyricsVisible: Boolean = true,
    lazyListState: LazyListState? = null,
    bottomOverlayPadding: Dp = 0.dp,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val player = playerConnection.player
    val context = LocalContext.current
    val animationsDisabled = LocalAnimationsDisabled.current

    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val playbackParameters by playerConnection.playbackParameters.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()

    val styleState = rememberLyricsStyleState(
        textColorOverride = textColorOverride,
        lyricsLineBlurOverride = lyricsLineBlurOverride,
    )

    var showShareDialog by remember { mutableStateOf(false) }
    var shareDialogData by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var showShareImageDialog by remember { mutableStateOf(false) }

    val parsedLyricsFlow = LocalParsedLyrics.current
    val fallbackParsedLyrics = remember { MutableStateFlow(ParsedLyricsState()) }
    val parsedLyricsState by (parsedLyricsFlow ?: fallbackParsedLyrics).collectAsStateWithLifecycle()
    val currentTrackId = mediaMetadata?.id.orEmpty()
    val isMatchingTrack = parsedLyricsState.trackId == currentTrackId || parsedLyricsState.trackId.isEmpty()
    val lyrics = if (isMatchingTrack) parsedLyricsState.rawLyrics else null
    val showTranslations = styleState.showLyricsTranslation
    val lyricsSessionKey =
        remember(currentTrackId, lyrics) {
            currentTrackId to lyrics
        }

    val isSynced = isMatchingTrack && parsedLyricsState.isSynced
    val isTtmlFormat = isMatchingTrack && parsedLyricsState.isTtmlFormat
    val isParsing = !isMatchingTrack || parsedLyricsState.isParsing
    val lyricsEntries = if (isMatchingTrack) parsedLyricsState.entries else emptyList()
    val songwriters = if (isMatchingTrack) parsedLyricsState.writers else emptyList()

    var romanizedLines by remember(lyricsSessionKey) { mutableStateOf<Map<Int, List<String?>>>(emptyMap()) }

    LyricsRomanizationEffect(
        lyricsEntries = lyricsEntries,
        isTtmlFormat = isTtmlFormat,
        romanizationPreferences = styleState.romanizationPreferences,
        isReadyToParse = isReadyToParse,
        onRomanizationMap = { map ->
            romanizedLines = map
        },
    )

    val defaultListState = key(lyricsSessionKey) { rememberLazyListState() }
    val listState = lazyListState ?: defaultListState

    val timingState =
        rememberLyricsTimingState(
            player = player,
            lyricsSessionKey = lyricsSessionKey,
            listState = listState,
        )

    val (appLanguage) = rememberPreference(AppLanguageKey, defaultValue = SYSTEM_DEFAULT)
    val targetLanguageTag =
        remember(context, appLanguage) {
            appLanguage
                .takeIf { it != SYSTEM_DEFAULT && it.isNotBlank() }
                ?: context.resources.configuration.locales
                    .takeUnless { it.isEmpty }
                    ?.get(0)
                    ?.toLanguageTag()
        }

    val yumaDocument =
        remember(
            lyricsEntries,
            songwriters,
            styleState.romanizationPreferences,
            romanizedLines,
            targetLanguageTag,
        ) {
            lyricsEntries.toYumaLyricsDocument(
                romanizationPreferences = styleState.romanizationPreferences,
                romanizedLines = romanizedLines,
                songwriters = songwriters,
                targetLanguageTag = targetLanguageTag,
            )
        }

    val selectionState =
        rememberLyricsSelectionState(
            context = context,
            mediaMetadata = mediaMetadata,
            lyricsEntries = lyricsEntries,
            isSynced = isSynced,
            showTranslations = showTranslations,
            yumaDocument = yumaDocument,
            onShareLyrics = { data ->
                shareDialogData = data
                showShareDialog = true
            },
        )

    val yumaTokens =
        remember(styleState.lyricsAnimationStyle) {
            styleState.lyricsAnimationStyle.toYumaLyricsTokens()
        }

    val yumaStyle =
        remember(
            styleState.lyricsTextSize,
            styleState.lyricsLineBlur,
            styleState.lyricsAnimationStyle,
            isReadyToParse,
            showTranslations,
            styleState.showLyricsRomanization,
            styleState.romanizationPreferences.isEnabled,
            styleState.textColor,
            styleState.lyricsFontFamily,
            styleState.lyricsLineSpacing,
            isTtmlFormat,
            yumaTokens,
        ) {
            YumaLyricsStyle(
                textScale = (styleState.lyricsTextSize / 26f).coerceIn(0.6f, 1.5f),
                alignment = if (isTtmlFormat) YumaLyricsAlignment.AutoByAgent else YumaLyricsAlignment.Start,
                blurEnabled = styleState.lyricsLineBlur && isReadyToParse && styleState.lyricsAnimationStyle != LyricsAnimationStyle.NONE,
                showTranslation = showTranslations,
                showRomanization = styleState.showLyricsRomanization && styleState.romanizationPreferences.isEnabled,
                textColor = styleState.textColor,
                fontFamily = styleState.lyricsFontFamily,
                lineSpacingMultiplier = styleState.lyricsLineSpacing,
                tokens = yumaTokens,
            )
        }

    val yumaPositionState = rememberYumaLyricsPositionMs(
        currentPositionProvider = { sliderPositionProvider() ?: player.currentPosition },
        isPlaying = isPlaying && isReadyToParse && isLyricsVisible,
        isWordSynced = yumaDocument.isWordSynced,
        playbackSpeed = playbackParameters.speed,
        syncOffsetMs = lyricsSyncOffset,
        sessionKey = lyricsSessionKey,
        animationsDisabled = animationsDisabled,
        timingTokens = yumaStyle.tokens.timing,
    )

    val activity = context as? Activity
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LyricsDisplayView(
        lyrics = lyrics,
        isParsing = isParsing,
        lyricsSessionKey = lyricsSessionKey,
        isSynced = isSynced,
        plainLyrics = selectionState.plainLyrics,
        listState = listState,
        selectedLineKeySet = selectionState.selectedLineKeySet,
        textColor = styleState.textColor,
        normalTextStyle = styleState.normalTextStyle,
        onPlainLineClicked = selectionState.onPlainLineClicked,
        onPlainLinePressed = selectionState.onPlainLinePressed,
        yumaDocument = yumaDocument,
        yumaPositionMsProvider = { yumaPositionState.value },
        yumaStyle = yumaStyle,
        autoScrollEnabled = styleState.lyricsScroll,
        onYumaSeek = { positionMs ->
            if (styleState.lyricsClick) {
                timingState.seekTo(positionMs)
            }
        },
        onYumaLineLongPress = selectionState.onYumaLinePressed,
        bottomOverlayPadding = bottomOverlayPadding,
        modifier = modifier,
    )

    if (selectionState.isSelectionModeActive && selectionState.selectionLines.isNotEmpty()) {
        LyricsSelectionBottomSheet(
            lines = selectionState.selectionLines,
            selectedLineKeys = selectionState.selectedLineKeySet,
            onToggleLine = selectionState.toggleSelectedLine,
            onDismissRequest = selectionState.dismissSelection,
            onShareSelected = selectionState.shareSelectedLyrics,
        )
    }

    // Timed lines for the lyric-video share: the picked texts matched, in order,
    // against the synced entries (word timing carried where the source has it).
    val videoTimedLines =
        remember(shareDialogData, lyricsEntries, isSynced) {
            if (!isSynced) {
                emptyList()
            } else {
                val texts =
                    shareDialogData?.first?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
                val sorted = lyricsEntries.sortedBy { it.time }
                val picked = mutableListOf<VideoLyricLine>()
                var from = 0
                for (text in texts) {
                    val idx = (from until sorted.size).firstOrNull { sorted[it].text.trim() == text } ?: continue
                    val entry = sorted[idx]
                    val end = entry.durationMs.takeIf { it > 0 } ?: sorted.getOrNull(idx + 1)?.time ?: 0L
                    picked +=
                        VideoLyricLine(
                            startMs = entry.time,
                            endMs = end,
                            text = entry.text.trim(),
                            words =
                                entry.words.orEmpty()
                                    .filter { !it.isBackground }
                                    .map {
                                        VideoLyricWord(
                                            startMs = (it.startTime * 1000).toLong(),
                                            endMs = (it.endTime * 1000).toLong(),
                                            text = it.text,
                                        )
                                    },
                        )
                    from = idx + 1
                }
                LyricVideo.span(picked)
            }
        }
    val videoAudioUri =
        remember(mediaMetadata?.id) {
            mediaMetadata?.id?.takeIf { it.startsWith("content://") }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        }

    LyricsShareChoiceDialog(
        showShareDialog = showShareDialog,
        onDismissShareDialog = { showShareDialog = false },
        showShareImageDialog = showShareImageDialog,
        onDismissShareImageDialog = { showShareImageDialog = false },
        shareDialogData = shareDialogData,
        mediaMetadata = mediaMetadata,
        videoLines = videoTimedLines,
        audioUri = videoAudioUri,
        onShareText = { payload ->
            shareLyricsAsText(
                context = context,
                payload = payload,
                songId = mediaMetadata?.id,
            )
        },
        onOpenShareImage = { data ->
            shareDialogData = data
            showShareImageDialog = true
        },
    )
}

private fun LyricsAnimationStyle.toYumaLyricsTokens(): YumaLyricsTokens = when (this) {
    LyricsAnimationStyle.NONE -> YumaLyricsTokens(
        timing = TimingTokens(
            swipeLeadRatio = 0f,
            swipeDurationRatio = 0.05f,
            glowRatio = 0f,
            glowMinSec = 0f,
            exitFadeSec = 0.1f,
            lineFadeSec = 0.08f,
            lineStaggerSec = 0f,
        ),
        motion = MotionTokens(
            restScale = 1f,
            activeScale = 1f,
            scaleSecs = 0.01f,
            opacityTransitionSecs = 0.05f,
            blurTransitionSecs = 0f,
            scrollBaseSecs = 0.35f,
            letterWave = LetterWaveTokens(enabled = false),
            wobble = WobbleTokens(enabled = false),
        ),
    )
    LyricsAnimationStyle.FADE -> YumaLyricsTokens(
        timing = TimingTokens(
            glowRatio = 0f,
            glowMinSec = 0f,
            lineStaggerSec = 0.02f,
        ),
        motion = MotionTokens(
            restScale = 0.98f,
            activeScale = 1f,
            opacityTransitionSecs = 0.25f,
            letterWave = LetterWaveTokens(enabled = false),
            wobble = WobbleTokens(enabled = false),
        ),
        visual = VisualTokens(dimAlpha = 0.25f, glowAlpha = 0f, longGlowAlpha = 0f),
    )
    LyricsAnimationStyle.GLOW -> YumaLyricsTokens(
        visual = VisualTokens(glowAlpha = 0.8f, longGlowAlpha = 0.75f),
    )
    LyricsAnimationStyle.SLIDE -> YumaLyricsTokens(
        motion = MotionTokens(
            letterWave = LetterWaveTokens(enabled = false),
            wobble = WobbleTokens(enabled = false),
        ),
        visual = VisualTokens(glowAlpha = 0.25f, longGlowAlpha = 0.25f),
    )
    LyricsAnimationStyle.KARAOKE -> YumaLyricsTokens(
        motion = MotionTokens(
            letterWave = LetterWaveTokens(enabled = false),
            wobble = WobbleTokens(enabled = true),
        ),
        visual = VisualTokens(glowAlpha = 0.35f, longGlowAlpha = 0.35f),
    )
    LyricsAnimationStyle.BOUNCE -> YumaLyricsTokens(
        motion = MotionTokens(
            restScale = 0.94f,
            activeScale = 1.03f,
            wordBounce = WordBounceTokens(liftEm = 0.06f, scale = 1.06f, secs = 0.32f, spring = true),
        ),
    )
    // OpenTune's "Focus zoom": a big current line, the rest shrunk and dimmed
    // (pair with the line-blur toggle for the full blurred-away look).
    LyricsAnimationStyle.ZOOM -> YumaLyricsTokens(
        motion = MotionTokens(
            restScale = 0.82f,
            activeScale = 1.16f,
            scaleSecs = 0.45f,
            opacityTransitionSecs = 0.35f,
            blurTransitionSecs = 0.4f,
            letterWave = LetterWaveTokens(enabled = false),
            wobble = WobbleTokens(enabled = false),
        ),
        visual = VisualTokens(dimAlpha = 0.18f),
    )
    LyricsAnimationStyle.APPLE, LyricsAnimationStyle.FLUID -> YumaLyricsTokens.Default
}
