/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.playback.discord

import moe.rukamori.archivetune.playback.discord.*

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.constants.DiscordRpcAutoConnectOnMusicStartKey
import moe.rukamori.archivetune.constants.DiscordRpcDisconnectOnStopKey
import moe.rukamori.archivetune.constants.EnableDiscordRPCKey
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.discord.DiscordIpcPresenceClient
import moe.rukamori.archivetune.discord.DiscordRpcStatus
import moe.rukamori.archivetune.discord.discordRpcCustomization
import moe.rukamori.archivetune.playback.discord.DiscordPresenceDecision
import moe.rukamori.archivetune.playback.discord.DiscordPresenceResolution
import moe.rukamori.archivetune.playback.discord.DiscordPresenceSnapshot
import moe.rukamori.archivetune.playback.discord.HiddenReason
import moe.rukamori.archivetune.playback.MusicService
import moe.rukamori.archivetune.playback.host.ensureDiscordSyncFresh
import moe.rukamori.archivetune.ui.screens.settings.DiscordPresenceManager
import moe.rukamori.archivetune.utils.get
import timber.log.Timber

internal class DiscordPresenceApplier(
    private val service: MusicService,
    private val holdController: DiscordHoldController = DiscordHoldController(service),
) {
    suspend fun applyDiscordPresenceDecision(
        request: DiscordSyncRequest,
        resolution: DiscordPresenceResolution,
        token: String,
        song: Song?,
    ): Boolean {
        service.ensureDiscordSyncFresh(request.epoch)

        val decision = resolution.decision
        val managerRunning = DiscordPresenceManager.isRunning()
        val isTerminalHidden =
            decision is DiscordPresenceDecision.Hidden &&
                (
                    decision.reason == HiddenReason.Disabled ||
                        decision.reason == HiddenReason.NoToken ||
                        decision.reason == HiddenReason.ServiceStopping
                )
        val autoConnectAllowed =
            isTerminalHidden ||
                managerRunning ||
                request.reason == "manual_refresh" ||
                service.dataStore.get(DiscordRpcAutoConnectOnMusicStartKey, true)
        if (!autoConnectAllowed) {
            Timber.tag(DiscordConstants.DISCORD_SYNC_TAG).d(
                "skipped sync because auto-connect is off and presence manager is stopped reason=%s",
                request.reason,
            )
            return true
        }
        Timber.tag(DiscordConstants.DISCORD_SYNC_TAG).d(
            "apply decision epoch=%d decision=%s tokenPresent=%s songId=%s",
            request.epoch,
            decision,
            token.isNotBlank() || !service.lastPresenceToken.isNullOrBlank(),
            song?.song?.id,
        )
        return when (decision) {
            is DiscordPresenceDecision.Hidden -> {
                holdController.clearDiscordHoldState()
                when (decision.reason) {
                    HiddenReason.NoSong,
                    HiddenReason.PausedByPreference,
                    HiddenReason.PausedByNotificationDismiss,
                    HiddenReason.NoStablePlaybackYet,
                    HiddenReason.PlaybackStalled,
                    -> {
                        service.ensureDiscordSyncFresh(request.epoch)
                        val customization = service.discordRpcCustomization()
                        val idleReason =
                            decision.reason == HiddenReason.NoSong ||
                                decision.reason == HiddenReason.PlaybackStalled
                        val localIpcAvailable =
                            DiscordIpcPresenceClient.isAvailable(service) || DiscordIpcPresenceClient.isConnected
                        val showIdle =
                            idleReason &&
                                !customization.hideWhenIdle &&
                                (token.isNotBlank() || localIpcAvailable) &&
                                service.dataStore.get(EnableDiscordRPCKey, true)
                        if (showIdle) {
                            val shown =
                                DiscordPresenceManager.showIdleNow(
                                    context = service,
                                    token = token,
                                    playlistTitle = service.queueTitle.orEmpty(),
                                    force = request.force,
                                )
                            if (shown) {
                                service.lastPresenceToken = token
                                Timber.tag(DiscordConstants.DISCORD_SYNC_TAG).d(
                                    "idle Discord presence shown reason=%s",
                                    decision.reason,
                                )
                                return true
                            }
                        }
                        val hadVisiblePresence = service.lastPresenceToken != null
                        val cleared =
                            DiscordPresenceManager.clearNow(
                                context = service,
                                token = token.takeIf { it.isNotBlank() } ?: service.lastPresenceToken,
                            )
                        if (!cleared) {
                            Timber.tag(DiscordConstants.DISCORD_SYNC_TAG).d(
                                "clear skipped or failed for hidden reason=%s",
                                decision.reason,
                            )
                        }
                        val disconnectOnStop =
                            decision.reason == HiddenReason.NoSong &&
                                hadVisiblePresence &&
                                customization.hideWhenIdle &&
                                customization.disconnectOnStop &&
                                service.dataStore.get(DiscordRpcDisconnectOnStopKey, true)
                        if (disconnectOnStop) {
                            service.ensureDiscordSyncFresh(request.epoch)
                            DiscordPresenceManager.stop()
                            service.lastPresenceToken = null
                        }
                        cleared
                    }

                    HiddenReason.Disabled,
                    HiddenReason.ServiceStopping,
                    -> {
                        val clearToken = token.takeIf { it.isNotBlank() } ?: service.lastPresenceToken
                        service.ensureDiscordSyncFresh(request.epoch)
                        val cleared = DiscordPresenceManager.clearNow(context = service, token = clearToken)
                        if (!cleared) {
                            Timber.tag(DiscordConstants.DISCORD_SYNC_TAG).d(
                                "terminal clear skipped or failed for hidden reason=%s",
                                decision.reason,
                            )
                        }
                        service.ensureDiscordSyncFresh(request.epoch)
                        DiscordPresenceManager.stop()
                        service.lastPresenceToken = null
                        true
                    }

                    HiddenReason.NoToken -> {
                        val clearToken = token.takeIf { it.isNotBlank() } ?: service.lastPresenceToken
                        service.ensureDiscordSyncFresh(request.epoch)
                        val cleared =
                            if (clearToken.isNullOrBlank()) {
                                Timber.tag(DiscordConstants.DISCORD_SYNC_TAG).v(
                                    "no token or local IPC available for terminal clear",
                                )
                                false
                            } else {
                                DiscordPresenceManager.clearNow(context = service, token = clearToken)
                            }
                        service.ensureDiscordSyncFresh(request.epoch)
                        DiscordPresenceManager.stop()
                        service.lastPresenceToken = null
                        DiscordRpcStatus.disconnected()
                        cleared
                    }
                }
            }

            is DiscordPresenceDecision.Visible -> {
                holdController.clearDiscordHoldState()
                service.ensureDiscordSyncFresh(request.epoch)
                val snapshot = buildDiscordPresenceSnapshot(song, decision.isPaused) ?: return false
                service.ensureDiscordSyncFresh(request.epoch)
                val updated =
                    DiscordPresenceManager.updateNow(
                        context = service,
                        token = token,
                        song = snapshot.song,
                        positionMs = snapshot.positionMs,
                        isPaused = snapshot.isPaused,
                        isMusicVideo = service.currentMediaMetadata.value?.isMusicVideo ?: false,
                        playlistTitle = service.queueTitle.orEmpty(),
                        force = request.force,
                    )
                if (!updated) {
                    Timber.tag(DiscordConstants.DISCORD_SYNC_TAG).d(
                        "visible update failed songId=%s paused=%s",
                        decision.songId,
                        decision.isPaused,
                    )
                    false
                } else {
                    if (token.isNotBlank()) {
                        service.lastPresenceToken = token
                    } else {
                        service.lastPresenceToken = ""
                    }
                    holdController.markLastAppliedVisiblePresence(decision)
                    true
                }
            }

            is DiscordPresenceDecision.Hold -> {
                holdController.updateActiveDiscordHoldState(resolution.nextHoldState)
                true
            }
        }
    }

    suspend fun buildDiscordPresenceSnapshot(
        song: Song?,
        isPaused: Boolean,
    ): DiscordPresenceSnapshot? {
        val resolvedSong = song ?: return null
        val positionMs = withContext(Dispatchers.Main.immediate) { service.player.currentPosition }
        return DiscordPresenceSnapshot(
            song = resolvedSong,
            positionMs = positionMs,
            isPaused = isPaused,
        )
    }
}




