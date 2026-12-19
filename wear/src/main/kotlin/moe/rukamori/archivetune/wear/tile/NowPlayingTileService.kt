package moe.rukamori.archivetune.wear.tile

import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.wear.tiles.Tile
import androidx.wear.tiles.TileService
import androidx.wear.tiles.builders.Button
import androidx.wear.tiles.builders.DeviceParameters
import androidx.wear.tiles.builders.Tile as TileBuilder
import androidx.wear.tiles.builders.Timeline
import androidx.wear.tiles.material.Builders as Material
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.wear.sync.WearPlaybackState
import moe.rukamori.archivetune.wear.sync.WearPrefs

class NowPlayingTileService : TileService() {
    private val tag = "NowPlayingTileService"
    private val json = Json { ignoreUnknownKeys = true }

    override fun onTileRequest(requestParams: androidx.wear.tiles.TileRequest): Tile {
        val state = WearPrefs.get(this@NowPlayingTileService).loadPlaybackState()
        return buildTile(state)
    }

    override fun onResourcesRequest(requestParams: androidx.wear.tiles.ResourcesRequest): androidx.wear.tiles.ResourcesResponse {
        return androidx.wear.tiles.ResourcesResponse.Builder().build()
    }

    private fun buildTile(state: WearPlaybackState?): Tile {
        val connected = state?.connectionStatus == "connected"
        val title = state?.trackTitle ?: "No track"
        val artist = state?.trackArtist ?: ""
        val playing = state?.isPlaying ?: false

        return TileBuilder()
            .setResourcesVersion("1")
            .setState(buildStateBundle(connected, title, artist, playing))
            .build()
    }

    private fun buildStateBundle(connected: Boolean, title: String, artist: String, playing: Boolean): Bundle {
        val bundle = Bundle()
        bundle.putBoolean("connected", connected)
        bundle.putString("title", title)
        bundle.putString("artist", artist)
        bundle.putBoolean("playing", playing)
        return bundle
    }
}
