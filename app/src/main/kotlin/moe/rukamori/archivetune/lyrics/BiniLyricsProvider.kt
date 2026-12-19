/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.lyrics

import android.content.Context
import moe.rukamori.archivetune.bini.BiniLyrics
import moe.rukamori.archivetune.constants.EnableBiniKey
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.get

object BiniLyricsProvider : LyricsProvider {
    override val name = "Bini"

    override fun isEnabled(context: Context): Boolean = context.dataStore[EnableBiniKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> = BiniLyrics.getLyrics(title, artist, album, duration)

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
