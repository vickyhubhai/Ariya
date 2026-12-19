/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by Ac Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.lyrics

import android.content.Context
import moe.rukamori.archivetune.constants.EnableGeniusLyricsKey
import moe.rukamori.archivetune.genius.Genius
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.get

object GeniusLyricsProvider : LyricsProvider {
    override val name = "Genius"

    override fun isEnabled(context: Context): Boolean =
        context.dataStore[EnableGeniusLyricsKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = Genius.getLyrics(title, artist)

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
