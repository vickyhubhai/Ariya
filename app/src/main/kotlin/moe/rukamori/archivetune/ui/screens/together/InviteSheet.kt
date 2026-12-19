/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Original Together UI implementation
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.together

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import moe.rukamori.archivetune.together.nostr.RoomCode

/**
 * Shown when someone taps Invite: a code to read out loud or copy, a QR code
 * for a friend sitting next to them to scan, and the system share sheet for
 * sending the invite link.
 */
@Composable
internal fun InviteSheet(
    code: RoomCode,
    hosting: Boolean,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current

    FloatingCard(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (hosting) "Invite to your room" else "Room invite",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Have a friend scan this or enter the code in Ariya Together.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(20.dp))

            // Quiet zone and high contrast so camera readers catch it in dim light.
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White)
                    .padding(16.dp),
            ) {
                QrCode(
                    data = code.link,
                    modifier = Modifier.size(196.dp),
                )
            }

            Spacer(Modifier.height(18.dp))

            Text(
                code.pretty,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                ),
            )

            Spacer(Modifier.height(10.dp))

            CopyPill(
                onClick = { copyCode(context, code, toast = false) },
            )

            Spacer(Modifier.height(20.dp))

            SheetButton(
                label = "Share link",
                icon = Icons.Rounded.Share,
                onClick = { shareRoom(context, code); onDismiss() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CopyPill(onClick: () -> Unit) {
    var copied by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (copied) scheme.primaryContainer else scheme.surfaceContainerHighest,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(role = Role.Button) {
                copied = true
                onClick()
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                null,
                Modifier.size(15.dp),
                tint = if (copied) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            )
            Text(
                if (copied) "Copied" else "Copy code",
                style = MaterialTheme.typography.labelLarge,
                color = if (copied) scheme.onPrimaryContainer else scheme.onSurface,
            )
        }
    }
}

private val QR_HINTS = mapOf(
    EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
    EncodeHintType.MARGIN to 0,
)

/** Crisp QR code drawn module by module onto a white background. */
@Composable
internal fun QrCode(data: String, modifier: Modifier = Modifier) {
    val modules = remember(data) { qrModules(data) }
    Canvas(modifier = modifier) {
        val n = modules.width
        if (n == 0) return@Canvas
        val cell = minOf(size.width, size.height) / n
        val padX = (size.width - cell * n) / 2f
        val padY = (size.height - cell * n) / 2f
        for (y in 0 until n) {
            for (x in 0 until n) {
                if (modules.get(x, y)) {
                    drawRect(
                        color = Color(0xFF111111),
                        topLeft = Offset(padX + x * cell, padY + y * cell),
                        size = Size(cell + 0.4f, cell + 0.4f),
                    )
                }
            }
        }
    }
}

internal fun qrModules(data: String): com.google.zxing.common.BitMatrix {
    val writer = QRCodeWriter()
    val matrix = writer.encode(data, BarcodeFormat.QR_CODE, 0, 0, QR_HINTS)
    if (readBack(matrix) == data) return matrix
    for (mask in 0..7) {
        val candidate = writer.encode(
            data,
            BarcodeFormat.QR_CODE,
            0,
            0,
            QR_HINTS + (EncodeHintType.QR_MASK_PATTERN to mask),
        )
        if (readBack(candidate) == data) return candidate
    }
    return matrix
}

private fun readBack(matrix: com.google.zxing.common.BitMatrix): String? = runCatching {
    val side = matrix.width
    val pad = 4
    val w = side + pad * 2
    val pixels = IntArray(w * w) { 0xFFFFFFFF.toInt() }
    for (y in 0 until side) {
        for (x in 0 until side) {
            if (matrix.get(x, y)) pixels[(y + pad) * w + (x + pad)] = 0xFF000000.toInt()
        }
    }
    val bmp = com.google.zxing.BinaryBitmap(
        com.google.zxing.common.HybridBinarizer(com.google.zxing.RGBLuminanceSource(w, w, pixels)),
    )
    com.google.zxing.qrcode.QRCodeReader().decode(bmp).text
}.getOrNull()

internal fun shareRoom(context: Context, code: RoomCode) {
    val text = "Listen with me on Ariya\n\n${code.link}\n\nCode: ${code.pretty}"
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "Share Ariya Together room"))
}

internal fun copyCode(context: Context, code: RoomCode, toast: Boolean = true) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Ariya room", code.pretty))
    if (toast) Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
}
