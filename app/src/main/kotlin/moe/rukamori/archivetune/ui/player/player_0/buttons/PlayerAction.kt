package moe.rukamori.archivetune.ui.player.player_0.buttons

sealed interface PlayerAction {
    // Ð’Ð¾ÑÐ¿Ñ€Ð¾Ð¸Ð·Ð²ÐµÐ´ÐµÐ½Ð¸Ðµ
    object PlayPause : PlayerAction

    // Ð’Ð¿ÐµÑ€Ñ‘Ð´ (Ð·Ð°ÐºÑ€Ñ‹Ð²Ð°ÐµÑ‚ Ð¸ Next, Ð¸ SkipNext)
    object Next : PlayerAction
    object SkipNext : PlayerAction

    // ÐÐ°Ð·Ð°Ð´ (Ð·Ð°ÐºÑ€Ñ‹Ð²Ð°ÐµÑ‚ Ð¸ Previous, Ð¸ SkipPrevious)
    data class Previous(val forceSkip: Boolean = false) : PlayerAction
    object SkipPrevious : PlayerAction

    // Ð›Ð°Ð¹ÐºÐ¸
    object Like : PlayerAction
    object ToggleLike : PlayerAction

    // Ð›Ð¸Ñ€Ð¸ÐºÐ°
    object Lyrics : PlayerAction
    object ToggleLyrics : PlayerAction
    object SearchLyrics : PlayerAction
    object ForceRefresh : PlayerAction
    object DeleteLyrics : PlayerAction
    object ToggleAutoDownload : PlayerAction
    data class ApplyLyrics(val songId: String, val lyrics: String) : PlayerAction

    // Ð¢Ð°Ð¹Ð¼ÐµÑ€ ÑÐ½Ð°
    data class StartSleepTimer(val minutes: Int) : PlayerAction
    object StopSleepTimer : PlayerAction
    data class AdjustSleepTimer(val minutes: Int) : PlayerAction
    // Ð£Ð¿Ñ€Ð°Ð²Ð»ÐµÐ½Ð¸Ðµ Ð¾Ñ‡ÐµÑ€ÐµÐ´ÑŒÑŽ Ð¸ Ñ„Ð¸Ñ‡Ð¸
    object Shuffle : PlayerAction
    object Repeat : PlayerAction
    object Share : PlayerAction
    data object ToggleAutoMix : PlayerAction
    data object ClearQueue : PlayerAction
    data object ClearUpNext : PlayerAction
    data object UndoClearUpNext : PlayerAction
    data object ShuffleQueue : PlayerAction
    data class PlayQueueItem(val windowUid: Any) : PlayerAction
    data class RemoveQueueItem(val windowUid: Any) : PlayerAction
    data class MoveQueueItem(val fromUid: Any, val toUid: Any) : PlayerAction
    // ÐŸÐµÑ€ÐµÐ¼Ð¾Ñ‚ÐºÐ° Ñ‚Ñ€ÐµÐºÐ°
    data class SeekTo(val positionMs: Long) : PlayerAction
    object Rewind10 : PlayerAction
    object FastForward30 : PlayerAction

    // Ð”Ð¾Ð¿Ð¾Ð»Ð½Ð¸Ñ‚ÐµÐ»ÑŒÐ½Ñ‹Ðµ Ñ„ÑƒÐ½ÐºÑ†Ð¸Ð¸ Ð»Ð¸Ñ€Ð¸ÐºÐ¸ (ÑÐ¼ÐµÑ‰ÐµÐ½Ð¸Ðµ, Ñ€ÐµÐ´Ð°ÐºÑ‚Ð¸Ñ€Ð¾Ð²Ð°Ð½Ð¸Ðµ, Ð¿ÐµÑ€ÐµÐ²Ð¾Ð´)
    object PrepareLyricsEdit : PlayerAction
    data class SetLyricsSyncOffset(val offsetMs: Int) : PlayerAction
    data class UpdateLyricsEditText(val text: String) : PlayerAction
    data class UpdateTranslateLanguage(val langCode: String) : PlayerAction
    data class SaveLyrics(val text: String) : PlayerAction
    data class TranslateLyrics(val langCode: String, val useAi: Boolean) : PlayerAction

    // ÐÐ°Ð²Ð¸Ð³Ð°Ñ†Ð¸Ñ Ð¿Ð¾ Ð¼ÐµÑ‚Ð°Ð´Ð°Ð½Ð½Ñ‹Ð¼ Ð¸ Ñ„ÑƒÐ½ÐºÑ†Ð¸Ð¸ Ð¿Ð»ÐµÐµÑ€Ð°
    object OpenAlbum : PlayerAction
    object OpenArtist : PlayerAction
    object StartRadio : PlayerAction
    object AddToPlaylist : PlayerAction
    object TogglePin : PlayerAction

    // Ð”Ð¾Ð¿Ð¾Ð»Ð½Ð¸Ñ‚ÐµÐ»ÑŒÐ½Ñ‹Ðµ Ð´ÐµÐ¹ÑÑ‚Ð²Ð¸Ñ Ñ Ñ‚Ñ€ÐµÐºÐ¾Ð¼
    object DownloadTrack : PlayerAction
    object ShowDetails : PlayerAction
    object OpenEqualizer : PlayerAction
    object OpenRemixSheet : PlayerAction
    object OpenOtherVersions : PlayerAction
    object OpenPlaybackSpeed : PlayerAction
    object ToggleCodecInfo : PlayerAction
    object ToggleAlbumCoverGlow : PlayerAction
    object ToggleLiveBackground : PlayerAction

    data class UpdateColors(val vibrant: Int, val darkMuted: Int, val gradient: Int) : PlayerAction

    object Dismiss : PlayerAction
}

enum class LyricsMenuScreen { MAIN, EDIT, TRANSLATE, SYNC_OFFSET, PROVIDERS}

