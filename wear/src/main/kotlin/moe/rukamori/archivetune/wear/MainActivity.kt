package moe.rukamori.archivetune.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import moe.rukamori.archivetune.wear.sync.WearControlAction
import moe.rukamori.archivetune.wear.sync.WearPrefs
import moe.rukamori.archivetune.wear.sync.WearPlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val scope = CoroutineScope(Dispatchers.Main.immediate + Job())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WearAppRoot(scope)
        }
    }

    private fun CoroutineScope.sync(action: WearControlAction) {
        launch {
            moe.rukamori.archivetune.wear.sync.WearSyncManager.get(this@MainActivity)
                .sendControlCommand(action)
        }
    }
}

@Composable
fun WearAppRoot(scope: CoroutineScope) {
    val prefs = WearPrefs(LocalContext.current)
    var playbackState by prefs.loadPlaybackState()?.let { mutableStateOf(it) } ?: mutableStateOf(
        moe.rukamori.archivetune.wear.sync.WearPlaybackState()
    )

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
                    Text(text = playbackState.trackTitle ?: "No track", style = MaterialTheme.typography.headlineSmall)
                    Text(text = playbackState.trackArtist ?: "", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${playbackState.positionMs / 1000}s / ${playbackState.durationMs / 1000}s",
                        style = MaterialTheme.typography.labelMedium
                    )

                    Row(
                        modifier = Modifier.padding(top = 16.dp),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = { scope.sync(WearControlAction.PREVIOUS) }) {
                            IconButton(onClick = { scope.sync(WearControlAction.PREVIOUS) }) {
                                androidx.compose.material3.Icon(
                                    imageVector = androidx.compose.material.icons.filled.NavigateBefore,
                                    contentDescription = "Previous"
                                )
                            }
                        }
                        Button(onClick = { scope.sync(WearControlAction.PLAY_PAUSE) }) {
                            IconButton(onClick = { scope.sync(WearControlAction.PLAY_PAUSE) }) {
                                androidx.compose.material3.Icon(
                                    imageVector = if (playbackState.isPlaying) {
                                        androidx.compose.material.icons.filled.Pause
                                    } else {
                                        androidx.compose.material.icons.filled.PlayArrow
                                    },
                                    contentDescription = if (playbackState.isPlaying) "Pause" else "Play"
                                )
                            }
                        }
                        Button(onClick = { scope.sync(WearControlAction.NEXT) }) {
                            IconButton(onClick = { scope.sync(WearControlAction.NEXT) }) {
                                androidx.compose.material3.Icon(
                                    imageVector = androidx.compose.material.icons.filled.NavigateNext,
                                    contentDescription = "Next"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
