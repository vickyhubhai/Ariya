/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Resume-after-other-apps decision adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.playback.audio

internal object ResumeAfterOthers {
    const val QUIET_MS = 1_500L
    const val WINDOW_MS = 10 * 60_000L

    enum class Decision {
        RESUME,
        WAIT,
        FORGET,
    }

    fun decide(
        enabled: Boolean,
        pausedAt: Long,
        now: Long,
        playing: Boolean,
        otherAudioPlaying: Boolean,
        inCall: Boolean,
    ): Decision = when {
        pausedAt == 0L || !enabled || playing -> Decision.FORGET
        now - pausedAt > WINDOW_MS -> Decision.FORGET
        otherAudioPlaying || inCall -> Decision.WAIT
        else -> Decision.RESUME
    }
}
