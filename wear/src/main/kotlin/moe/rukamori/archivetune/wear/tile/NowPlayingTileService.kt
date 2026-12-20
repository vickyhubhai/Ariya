package moe.rukamori.archivetune.wear.tile

import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.TaskStackBuilder
import androidx.wear.tiles.TileService
import androidx.wear.tiles.RequestBuilders.ResourcesRequest
import androidx.wear.tiles.RequestBuilders.TileRequest
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileBuilders.Tile.Builder as TileBuilder
import androidx.wear.tiles.TimelineBuilders.Timeline
import androidx.wear.tiles.TimelineBuilders.Timeline.Builder as TimelineBuilder
import androidx.wear.tiles.TimelineBuilders.TimelineEntry
import androidx.wear.tiles.TimelineBuilders.TimelineEntry.Builder as TimelineEntryBuilder
import androidx.wear.tiles.LayoutElementBuilders.Layout
import androidx.wear.tiles.LayoutElementBuilders.Layout.Builder as LayoutBuilder
import androidx.wear.tiles.LayoutElementBuilders.Box
import androidx.wear.tiles.LayoutElementBuilders.Box.Builder as BoxBuilder
import androidx.wear.tiles.LayoutElementBuilders.Text
import androidx.wear.tiles.LayoutElementBuilders.Text.Builder as TextBuilder
import androidx.wear.tiles.DimensionBuilders
import androidx.wear.tiles.ResourceBuilders.Resources
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.wear.MainActivity
import moe.rukamori.archivetune.wear.sync.WearPlaybackState
import moe.rukamori.archivetune.wear.sync.WearPrefs

class NowPlayingTileService : TileService() {
    private val json = Json { ignoreUnknownKeys = true }

    override fun onTileRequest(requestParams: TileRequest): ListenableFuture<Tile> {
        val state = WearPrefs.get(this@NowPlayingTileService).loadPlaybackState()
        return Futures.immediateFuture(buildTile(state))
    }

    override fun onResourcesRequest(requestParams: ResourcesRequest): ListenableFuture<Resources> {
        return Futures.immediateFuture(
            androidx.wear.tiles.ResourceBuilders.Resources.Builder().build()
        )
    }

    private fun buildTile(state: WearPlaybackState?): Tile {
        val connected = state?.connectionStatus == "connected"
        val title = state?.title ?: "No track"
        val artist = state?.artist ?: ""

        val text = if (connected) "$title — $artist" else "Ariya"
        val subtitle = if (connected && artist.isNotBlank()) artist else "Waiting for phone..."

        val intent = Intent(this@NowPlayingTileService, MainActivity::class.java)
        val stackBuilder = TaskStackBuilder.create(this@NowPlayingTileService)
        stackBuilder.addNextIntentWithParentStack(intent)
        stackBuilder.addNextIntent(intent)
        val pendingIntent = stackBuilder.getPendingIntent(
            0, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val layout = LayoutBuilder()
            .setRoot(
                BoxBuilder()
                    .setWidth(DimensionBuilders.expand())
                    .setHeight(DimensionBuilders.expand())
                    .addContent(
                        TextBuilder()
                            .setText(text)
                            .build()
                    )
                    .addContent(
                        TextBuilder()
                            .setText(subtitle)
                            .build()
                    )
                    .build()
            )
            .build()

        return TileBuilder()
            .setResourcesVersion("1")
            .setTimeline(
                TimelineBuilder()
                    .addTimelineEntry(
                        TimelineEntryBuilder()
                            .setLayout(layout)
                            .build()
                    )
                    .build()
            )
            .build()
    }
}
