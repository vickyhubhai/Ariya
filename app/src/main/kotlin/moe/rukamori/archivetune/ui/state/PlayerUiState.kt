package moe.rukamori.archivetune.ui.state
import com.ariya.music.R

import android.graphics.Color
import android.graphics.drawable.Drawable
import moe.rukamori.archivetune.lyrics.model.LyricsEntry
import moe.rukamori.archivetune.lyrics.language.LyricsRomanizationPreferences
import moe.rukamori.archivetune.audiodsp.TrackAnalysisResult
import moe.rukamori.archivetune.playback.TransitionMarker
import androidx.compose.runtime.Immutable
/**
 * Ð•Ð´Ð¸Ð½Ñ‹Ð¹ Ð¸ÑÑ‚Ð¾Ñ‡Ð½Ð¸Ðº Ð¿Ñ€Ð°Ð²Ð´Ñ‹ (State) Ð´Ð»Ñ Ð²ÑÐµÐ³Ð¾ Ð¸Ð½Ñ‚ÐµÑ€Ñ„ÐµÐ¹ÑÐ° Spot.
 * ÐžÐ¿Ð¸ÑÑ‹Ð²Ð°ÐµÑ‚ Ñ‚ÐµÐºÑƒÑ‰Ð¸Ð¹ Ð²Ð¸Ð·ÑƒÐ°Ð»ÑŒÐ½Ñ‹Ð¹ ÑÐ½Ð¸Ð¼Ð¾Ðº ÑÐºÑ€Ð°Ð½Ð° Ð² Ð»ÑŽÐ±ÑƒÑŽ Ð¼Ð¸Ð»Ð»Ð¸ÑÐµÐºÑƒÐ½Ð´Ñƒ Ð²Ñ€ÐµÐ¼ÐµÐ½Ð¸.
 */
@Immutable
data class PlayerUiState(
    // ÐœÐµÑ‚Ð°Ð´Ð°Ð½Ð½Ñ‹Ðµ Ñ‚ÐµÐºÑƒÑ‰ÐµÐ³Ð¾ Ñ‚Ñ€ÐµÐºÐ°
    val title: String = "Ariya",
    val artist: String = "Playback...",
    val album: String? = null,
    val queueTitle: String? = null,
    val coverUrl: String = "",
    val trackUrl: String = "",

    // Ð¡Ñ‚Ð°Ñ‚ÑƒÑÑ‹ Ð¿Ð»ÐµÐµÑ€Ð°
    val isPlaying: Boolean = false,
    val isReady: Boolean = false,
    val isLiked: Boolean = false,
    val durationMs: Long = 0L,

    // Ð¡Ð¾ÑÑ‚Ð¾ÑÐ½Ð¸Ðµ Ð»Ð¸Ñ€Ð¸ÐºÐ¸
    val lyricsList: List<LyricsEntry> = emptyList(),
    val lyricsRomanizationPrefs: LyricsRomanizationPreferences? = null,
    val currentLineIndex: Int = -1,
    val isSynced: Boolean = false,
    val isLyricsVisible: Boolean = false,
    val isQueueVisible: Boolean = false,
    val isRefreshingLyrics: Boolean = false,
    val isLoadingLyrics: Boolean = false,
    val lyricsError: String? = null,
    val lyricsProviderName: String? = null,
    val isLyricsUserSelected: Boolean = false,

    // Ð”Ð¸Ð½Ð°Ð¼Ð¸Ñ‡ÐµÑÐºÐ°Ñ Ð¿Ð°Ð»Ð¸Ñ‚Ñ€Ð° Ñ†Ð²ÐµÑ‚Ð¾Ð² (Material You)
    val vibrantColor: Int = Color.WHITE,
    val darkMutedColor: Int = Color.parseColor("#282828"), // Ð¦Ð²ÐµÑ‚ Ñ‚Ð°Ð±Ð»ÐµÑ‚ÐºÐ¸ Ð¼Ð¸Ð½Ð¸-Ð¿Ð»ÐµÐµÑ€Ð° Ð¸ ÑˆÐ°Ð¿ÐºÐ¸ Ð»Ð¸Ñ€Ð¸ÐºÐ¸
    val gradientColor: Int = Color.parseColor("#121212"),   // Ð’ÐµÑ€Ñ…Ð½Ð¸Ð¹ Ñ†Ð²ÐµÑ‚ Ð³Ñ€Ð°Ð´Ð¸ÐµÐ½Ñ‚Ð° Ð±Ð¾Ð»ÑŒÑˆÐ¾Ð³Ð¾ Ð¿ÑƒÐ»ÑŒÑ‚Ð°

    val isBlurBackgroundEnabled: Boolean = false,
    val isAutoDownloadEnabled: Boolean = false,
    val isAutoMixEnabled: Boolean = false,
    val shouldShowWelcome: Boolean = false,
    val shuffleState: String = "off",
    val repeatState: String = "off",

    val sleepTimerRemainingSeconds: Int? = null,

    val placeholderResId: Int = com.ariya.music.R.drawable.about_splash,

    val isLoading: Boolean = false,
    val isEpisode: Boolean = false,
    val upNextUndoCount: Int = 0,
    val isConnectActive: Boolean = false,

    // Ð¡Ð¼ÐµÑ‰ÐµÐ½Ð¸Ðµ Ñ‚Ð°Ð¹Ð¼Ð¸Ð½Ð³Ð¾Ð² Ð¸ ÑÐ¾ÑÑ‚Ð¾ÑÐ½Ð¸Ðµ Ð¼ÐµÐ½ÑŽ Ð»Ð¸Ñ€Ð¸ÐºÐ¸
    val lyricsSyncOffset: Int = 0,
    val lyricsEditText: String = "",
    val lyricsTranslateLanguage: String = "",
    val isAiTranslating: Boolean = false,
    val isStandardTranslating: Boolean = false,
    val aiTranslationError: String? = null,

    val isImmersiveEnabled: Boolean = false,
    val showCodecInfo: Boolean = false,
    val isAlbumCoverGlowEnabled: Boolean = false,
    val isLiveBackgroundEnabled: Boolean = false,
    val codecInfo: String = "",
    val coverDrawable: android.graphics.drawable.Drawable? = null,
    val isSheetCollapseRequested: Boolean = false,
    val trackAnalysis: TrackAnalysisResult? = null,
    val transitionMarker: TransitionMarker? = null,
    val isMixing: Boolean = false,
    val playbackError: androidx.media3.common.PlaybackException? = null,
)


