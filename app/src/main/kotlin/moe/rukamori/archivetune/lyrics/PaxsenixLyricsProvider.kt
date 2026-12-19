/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.lyrics

import android.content.Context
import moe.rukamori.archivetune.constants.EnablePaxsenixKey
import moe.rukamori.archivetune.constants.PaxsenixApiKey
import moe.rukamori.archivetune.paxsenix.PaxSenix
import moe.rukamori.archivetune.utils.PreferenceStore
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.get

/**
 * PaxSenix fronts Musixmatch, Spotify and lrcget behind one bearer key that the
 * *user* gets from the PaxSenix service. There is no shared or scraped key: with
 * nothing configured this provider stays out of the way and says so.
 */
object PaxsenixLyricsProvider : LyricsProvider {
    override val name = "PaxSenix"

    override fun isEnabled(context: Context): Boolean =
        (context.dataStore[EnablePaxsenixKey] ?: true) &&
        hasKey(context)

    fun hasKey(context: Context): Boolean =
        context.dataStore[PaxsenixApiKey].orEmpty().isNotBlank()

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> {
        // Read every call rather than caching: a key typed in Settings has to
        // work without restarting the app. PreferenceStore mirrors the DataStore
        // from app start, which is how the other Context-less objects read prefs.
        PaxSenix.setApiKey(PreferenceStore.get(PaxsenixApiKey))
        return PaxSenix.getLyrics(title, artist, duration)
    }

    override suspend fun getAllLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
        callback: (String) -> Unit,
    ) {
        getLyrics(id, title, artist, album, duration).onSuccess(callback)
    }
}
