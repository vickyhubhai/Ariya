package moe.rukamori.archivetune.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import moe.rukamori.archivetune.wear.sync.WearControlAction
import moe.rukamori.archivetune.wear.sync.WearPrefs
import moe.rukamori.archivetune.wear.sync.WearPlaybackState
import moe.rukamori.archivetune.wear.sync.WearSyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val scope = CoroutineScope(Dispatchers.Main.immediate + Job())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WearAppRoot(this@MainActivity, scope)
        }
    }

    fun sync(action: WearControlAction) {
        scope.launch {
            WearSyncManager.get(this@MainActivity).sendControlCommand(action)
        }
    }
}

@Composable
fun WearAppRoot(activity: MainActivity, scope: CoroutineScope) {
    val prefs = WearPrefs(activity)
    var playbackState by mutableStateOf(prefs.loadPlaybackState() ?: WearPlaybackState())

    MaterialTheme {
        Surface {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
            ) {
                if (playbackState.connectionStatus != "connected") {
                    Text(text = "Ariya Wear OS")
                    Text(text = "Waiting for phone...", style = MaterialTheme.typography.bodyMedium)
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                } else {
                    Text(text = playbackState.title ?: "No track", style = MaterialTheme.typography.headlineSmall)
                    Text(text = playbackState.artist ?: "", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${playbackState.positionMs / 1000}s / ${playbackState.durationMs / 1000}s",
                        style = MaterialTheme.typography.labelMedium
                    )

                    Row(
                        modifier = Modifier.padding(top = 16.dp),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = { activity.sync(WearControlAction.PREVIOUS) }) {
                            Text(text = "⏮")
                        }
                        Button(onClick = { activity.sync(WearControlAction.PLAY_PAUSE) }) {
                            Text(text = if (playbackState.isPlaying) "⏸" else "▶")
                        }
                        Button(onClick = { activity.sync(WearControlAction.NEXT) }) {
                            Text(text = "⏭")
                        }
                    }
                }
            }
        }
    }
}
