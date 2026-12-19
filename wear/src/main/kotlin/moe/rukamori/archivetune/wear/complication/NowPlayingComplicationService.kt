package moe.rukamori.archivetune.wear.complication

import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationText
import androidx.wear.watchface.complications.data.SourceUpdateRequest
import androidx.wear.watchface.complications.ktx.ComplicationProviderService
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.wear.sync.WearPlaybackState
import moe.rukamori.archivetune.wear.sync.WearPrefs

class NowPlayingComplicationService : ComplicationProviderService() {
    private val tag = "NowPlayingComplicationService"
    private val json = Json { ignoreUnknownKeys = true }

    override fun onCreate() {
        super.onCreate()
    }

    override fun onComplicationActivated(
        complicationId: Int,
        dataSource: String,
        complicationType: Int
    ) {
        super.onComplicationActivated(complicationId, dataSource, complicationType)
        sendCurrentData(complicationId)
    }

    override fun onComplicationDeactivated(complicationId: Int) {
        super.onComplicationDeactivated(complicationId)
    }

    override fun onComplicationDataRequest(
        complicationId: Int,
        type: Int,
        sourceUpdateRequest: SourceUpdateRequest
    ): ComplicationData? {
        val state = WearPrefs.get(this@NowPlayingComplicationService).loadPlaybackState()
        return buildComplicationData(state, type)
    }

    private fun buildComplicationData(state: WearPlaybackState?, type: Int): ComplicationData? {
        if (state == null || state.connectionStatus != "connected") {
            return ComplicationData.Builder(ComplicationData.TYPE_NO_DATA)
                .setTitle(ComplicationText.PLAIN_TEXT("Ariya"))
                .build()
        }

        val title = state.trackTitle ?: "No track"
        val artist = state.trackArtist ?: ""

        return when (type) {
            ComplicationData.TYPE_SHORT_TEXT -> ComplicationData.Builder(ComplicationData.TYPE_SHORT_TEXT)
                .setShortText(ComplicationText.PLAIN_TEXT(title))
                .setTitle(ComplicationText.PLAIN_TEXT("Ariya"))
                .build()
            ComplicationData.TYPE_LONG_TEXT -> ComplicationData.Builder(ComplicationData.TYPE_LONG_TEXT)
                .setLongText(ComplicationText.PLAIN_TEXT("$title - $artist"))
                .setTitle(ComplicationText.PLAIN_TEXT("Ariya"))
                .build()
            ComplicationData.TYPE_SMALL_IMAGE -> ComplicationData.Builder(ComplicationData.TYPE_SMALL_IMAGE)
                .setShortText(ComplicationText.PLAIN_TEXT(title.take(5)))
                .setTitle(ComplicationText.PLAIN_TEXT("Ariya"))
                .build()
            else -> ComplicationData.Builder(ComplicationData.TYPE_SHORT_TEXT)
                .setShortText(ComplicationText.PLAIN_TEXT(title))
                .setTitle(ComplicationText.PLAIN_TEXT("Ariya"))
                .build()
        }
    }
}
