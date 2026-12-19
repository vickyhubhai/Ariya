/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 *
 * Adapted from OpenTune's lyric-video share sheet (ui/share/LyricCard.kt).
 */
package moe.rukamori.archivetune.ui.component.lyrics

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.ariya.music.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shares the picked synced lines as a short video: the words sung in time over
 * the cover's colours, with the song itself under it when it can be read.
 * The preview loop draws the same frames the encoder will.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LyricsVideoDialog(
    timedLines: List<VideoLyricLine>,
    title: String,
    artist: String,
    coverUrl: String?,
    audioUri: Uri?,
    audioFilePath: String?,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spanned = remember(timedLines) { LyricVideo.span(timedLines) }

    var cover by remember { mutableStateOf<Bitmap?>(null) }
    var coverDone by remember { mutableStateOf(false) }
    LaunchedEffect(coverUrl) {
        cover = null
        coverDone = false
        cover = withContext(Dispatchers.IO) {
            runCatching {
                if (coverUrl.isNullOrBlank()) return@runCatching null
                val loader = ImageLoader(context)
                val request = ImageRequest.Builder(context).data(coverUrl).allowHardware(false).build()
                loader.execute(request).image?.toBitmap()
            }.getOrNull()
        }
        coverDone = true
    }

    var cardLayout by remember { mutableStateOf(false) }
    var showLogo by remember { mutableStateOf(true) }
    var withSong by remember { mutableStateOf(true) }
    val canIncludeSong = audioUri != null || audioFilePath != null

    val logo = remember(context) {
        runCatching {
            context.packageManager.getApplicationIcon(context.packageName).let { drawable ->
                val size = 192
                val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, size, size)
                drawable.draw(canvas)
                bitmap
            }
        }.getOrNull()
    }

    val video = remember(spanned, cover, coverDone, cardLayout, showLogo, logo) {
        if (spanned.isEmpty() || !coverDone) null
        else LyricVideo(
            spanned, cover, null, title, artist,
            if (cardLayout) LyricVideo.Layout.CARD else LyricVideo.Layout.STORY,
            showLogo, logo,
        )
    }

    var making by remember { mutableStateOf<Float?>(null) }
    var frame by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(video) {
        frame = null
        val v = video ?: return@LaunchedEffect
        withContext(Dispatchers.Default) {
            val scale = 1 / 3f
            val bitmaps = List(2) {
                Bitmap.createBitmap((v.width * scale).toInt(), (v.height * scale).toInt(), Bitmap.Config.ARGB_8888)
            }
            val began = System.nanoTime()
            var n = 0
            while (true) {
                if (making != null) { delay(200); continue }
                val t = ((System.nanoTime() - began) / 1_000_000) % v.lengthMs
                val b = bitmaps[n++ % 2]
                val c = Canvas(b)
                c.scale(scale, scale)
                v.draw(c, t)
                frame = b.asImageBitmap()
                delay(33)
            }
        }
    }

    var made by remember { mutableStateOf<File?>(null) }
    LaunchedEffect(video, withSong) { made = null }

    fun makeVideo(then: (File) -> Unit) {
        made?.let { return then(it) }
        if (spanned.isEmpty() || making != null) return
        val lines = spanned
        making = 0f
        scope.launch {
            val result = runCatching {
                val make = {
                    LyricVideo(
                        lines, cover, null, title, artist,
                        if (cardLayout) LyricVideo.Layout.CARD else LyricVideo.Layout.STORY,
                        showLogo, logo,
                    )
                }
                val startMs = LyricVideo.startOf(lines)
                val lengthMs = LyricVideo.lengthOf(lines)
                val includeAudio = withSong && canIncludeSong
                val audio = if (includeAudio) {
                    async(Dispatchers.IO) {
                        runCatching {
                            when {
                                audioUri != null -> LyricVideoEncoder.audioUri(context, audioUri, startMs, startMs + lengthMs)
                                audioFilePath != null -> LyricVideoEncoder.audio(audioFilePath, startMs, startMs + lengthMs)
                                else -> null
                            }
                        }.getOrNull()
                    }
                } else null
                val file = freshVideoFile(context)
                val thread = java.util.concurrent.Executors.newSingleThreadExecutor()
                try {
                    withContext(thread.asCoroutineDispatcher()) {
                        LyricVideoEncoder.encode(make, audio, file) { p -> making = p }
                    }
                } finally {
                    thread.shutdown()
                }
                if (includeAudio && audio?.await() == null) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, R.string.video_no_audio, Toast.LENGTH_LONG).show()
                    }
                }
                file
            }
            making = null
            result.onSuccess { made = it; then(it) }
                .onFailure {
                    if (it !is kotlinx.coroutines.CancellationException) {
                        Toast.makeText(context, R.string.video_failed, Toast.LENGTH_LONG).show()
                    }
                }
        }
    }

    BasicAlertDialog(onDismissRequest = onDismissRequest) {
        Card(
            shape = RoundedCornerShape(28.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.padding(16.dp).fillMaxWidth(0.9f),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(R.string.share_as_video),
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (making != null) {
                        stringResource(R.string.making_video, ((making ?: 0f) * 100).toInt())
                    } else {
                        stringResource(R.string.lyric_video_subtitle)
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val shown = frame
                    if (shown != null) {
                        Image(
                            bitmap = shown,
                            contentDescription = stringResource(R.string.lyric_video_preview),
                            modifier = Modifier.width(170.dp).aspectRatio(LyricVideo.WIDTH / LyricVideo.HEIGHT.toFloat()).clip(RoundedCornerShape(16.dp)),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = { cardLayout = !cardLayout },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(if (cardLayout) R.string.make_it_a_story else R.string.make_it_a_card))
                }
                ToggleRow(
                    label = stringResource(R.string.show_logo),
                    checked = showLogo,
                    onCheckedChange = { showLogo = it },
                )
                if (canIncludeSong) {
                    ToggleRow(
                        label = stringResource(R.string.include_song),
                        checked = withSong,
                        onCheckedChange = { withSong = it },
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            makeVideo { file ->
                                scope.launch {
                                    val saved = runCatching { saveVideoFile(context, file) }.isSuccess
                                    Toast.makeText(
                                        context,
                                        if (saved) R.string.video_saved else R.string.video_failed,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    if (saved) onDismissRequest()
                                }
                            }
                        },
                        enabled = video != null && making == null,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.save))
                    }
                    Button(
                        onClick = {
                            makeVideo { file -> shareVideoFile(context, file, title) }
                        },
                        enabled = video != null && making == null,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.share))
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun freshVideoFile(context: Context): File {
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    return File(dir, "Ariya-lyrics-${System.currentTimeMillis()}.mp4")
}

private fun shareVideoFile(context: Context, file: File, label: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", file)
    val send = Intent(Intent.ACTION_SEND).setType("video/mp4")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(label, uri)
    context.startActivity(Intent.createChooser(send, null))
}

private suspend fun saveVideoFile(context: Context, file: File): Uri = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        values.put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Ariya")
        values.put(MediaStore.Video.Media.IS_PENDING, 1)
        val uri = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: error("Couldn't add the video")
        try {
            resolver.openOutputStream(uri)?.use { o -> file.inputStream().use { it.copyTo(o) } } ?: error("Couldn't write the video")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        uri
    } else {
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Ariya").apply { mkdirs() }
        val target = File(dir, file.name)
        file.copyTo(target, overwrite = true)
        @Suppress("DEPRECATION")
        values.put(MediaStore.Video.Media.DATA, target.absolutePath)
        resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: Uri.fromFile(target)
    }
}
