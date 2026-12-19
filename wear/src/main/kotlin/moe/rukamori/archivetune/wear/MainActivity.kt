package moe.rukamori.archivetune.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WearAppRoot()
        }
    }
}

@Composable
fun WearAppRoot() {
    MaterialTheme {
        Surface {
            Text(text = "Ariya Wear OS")
        }
    }
}
