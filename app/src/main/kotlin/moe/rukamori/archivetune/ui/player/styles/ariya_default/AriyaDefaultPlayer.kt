/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License
 */
package moe.rukamori.archivetune.ui.player.styles.ariya_default

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.StateFlow
import moe.rukamori.archivetune.ui.component.LikeBurstState
import moe.rukamori.archivetune.ui.player.player_0.FullPlayer
import moe.rukamori.archivetune.ui.player.player_0.PlayerCanvasState
import moe.rukamori.archivetune.ui.player.player_0.buttons.PlayerAction
import moe.rukamori.archivetune.ui.player.player_0.rememberPlayerCanvasState
import moe.rukamori.archivetune.ui.player.player_0.sett.PlayerMenuScreen
import moe.rukamori.archivetune.ui.state.PlayerUiState
import moe.rukamori.archivetune.ui.state.UpdateState

/**
 * Ariya Default Player Style
 *
 * Isolated presentation layer for Ariya's flagship full-screen player experience:
 * - Full-bleed artwork canvas integration
 * - Fluid gesture navigation and drawer physics
 * - Expandable queue & lyrics layers
 * - High-precision timeline and playback controls
 */
@Composable
fun AriyaDefaultPlayer(
    state: PlayerUiState,
    playbackProgress: StateFlow<Long>,
    slideOffset: () -> Float,
    onCollapseClick: () -> Unit,
    onAction: (PlayerAction) -> Unit,
    onSeek: (Float) -> Unit,
    onSeekStarted: () -> Unit,
    onOpenSettingsMenu: (PlayerMenuScreen) -> Unit,
    modifier: Modifier = Modifier,
    canvasState: PlayerCanvasState = rememberPlayerCanvasState(state.trackUrl, state.title, state.artist),
    onBackgroundStyleChanged: (Boolean) -> Unit = {},
    updateState: UpdateState = UpdateState.NoUpdate,
    onOpenQueue: () -> Unit = {},
    lyricsFractionProvider: () -> Float = { if (state.isLyricsVisible) 1f else 0f },
    queueFractionProvider: () -> Float = { 0f },
    isVisible: Boolean = true,
    likeBurst: LikeBurstState? = null,
    onBadgeClick: () -> Unit = {},
) {
    FullPlayer(
        state = state,
        canvasState = canvasState,
        playbackProgress = playbackProgress,
        updateState = updateState,
        slideOffset = slideOffset,
        onCollapseClick = onCollapseClick,
        onAction = onAction,
        onSeek = onSeek,
        onSeekStarted = onSeekStarted,
        onBackgroundStyleChanged = onBackgroundStyleChanged,
        onOpenSettingsMenu = onOpenSettingsMenu,
        onOpenQueue = onOpenQueue,
        lyricsFractionProvider = lyricsFractionProvider,
        queueFractionProvider = queueFractionProvider,
        isVisible = isVisible,
        likeBurst = likeBurst,
        onBadgeClick = onBadgeClick,
        modifier = modifier,
    )
}
