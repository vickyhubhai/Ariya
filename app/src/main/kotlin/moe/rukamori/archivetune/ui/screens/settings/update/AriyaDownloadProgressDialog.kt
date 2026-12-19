/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ariya.music.R
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.utils.AppUpdateInstaller.DownloadStep
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AriyaDownloadProgressDialog(
    version: String?,
    downloadedBytes: Long = 0L,
    totalBytes: Long = 0L,
    progressFraction: Float? = null,
    step: DownloadStep = DownloadStep.DOWNLOADING,
    errorMessage: String? = null,
    onCancel: () -> Unit,
    onRetry: (() -> Unit)? = null,
    onInstallNow: (() -> Unit)? = null,
) {
    val isFailed = step == DownloadStep.COMPLETED && errorMessage != null || errorMessage != null
    val isComplete = step == DownloadStep.COMPLETED && errorMessage == null

    Dialog(
        onDismissRequest = {
            if (isFailed || isComplete) {
                onCancel()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = 280.dp, max = 340.dp)
                .padding(20.dp),
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                width = 1.dp,
                color = LocalYumaColors.current.settingsGlassBorder,
            ),
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // Top Header Section: Ariya Brand Logo & Title
                AriyaDownloadHeader(
                    version = version,
                )

                // Progress Animation Section: Circular Indicator with center stats
                AriyaCircularDownloadIndicator(
                    progressFraction = progressFraction,
                    downloadedBytes = downloadedBytes,
                    totalBytes = totalBytes,
                    step = step,
                    isFailed = isFailed,
                    isComplete = isComplete,
                )

                // Status Message Section: Dynamic status pill
                AriyaDownloadStatusPill(
                    step = step,
                    isFailed = isFailed,
                    isComplete = isComplete,
                    errorMessage = errorMessage,
                    progressFraction = progressFraction,
                )

                // Bottom Action Buttons
                AriyaDownloadActions(
                    isFailed = isFailed,
                    isComplete = isComplete,
                    onCancel = onCancel,
                    onRetry = onRetry,
                    onInstallNow = onInstallNow,
                )
            }
        }
    }
}

@Composable
private fun AriyaDownloadHeader(
    version: String?,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Ariya Logo Container with subtle glass ring and glow
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f))
                .border(
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ariya_logo),
                contentDescription = null,
                modifier = Modifier.size(36.dp),
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = stringResource(R.string.downloading_ariya),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )

        Text(
            text = version?.let { "Ariya v$it" } ?: stringResource(R.string.download_preparing_experience),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AriyaCircularDownloadIndicator(
    progressFraction: Float?,
    downloadedBytes: Long,
    totalBytes: Long,
    step: DownloadStep,
    isFailed: Boolean,
    isComplete: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 140.dp,
    strokeWidth: Dp = 8.dp,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    val errorColor = MaterialTheme.colorScheme.error

    val targetFraction = when {
        isFailed -> 0f
        isComplete -> 1f
        progressFraction != null -> progressFraction.coerceIn(0f, 1f)
        else -> 0f
    }

    val animatedProgress by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(
            dampingRatio = 0.85f,
            stiffness = 300f,
        ),
        label = "circularDownloadProgress",
    )

    val isIndeterminate = !isFailed && !isComplete && (progressFraction == null || step == DownloadStep.CONNECTING || step == DownloadStep.VERIFYING)

    val infiniteTransition = rememberInfiniteTransition(label = "indeterminateSpinner")
    val indeterminateRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "indeterminateRotation",
    )
    val indeterminateSweep by infiniteTransition.animateFloat(
        initialValue = 30f,
        targetValue = 270f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "indeterminateSweep",
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidthPx = strokeWidth.toPx()
            val arcSize = size.toPx() - strokeWidthPx
            val topLeftOffset = androidx.compose.ui.geometry.Offset(strokeWidthPx / 2f, strokeWidthPx / 2f)

            // Draw base track
            drawCircle(
                color = trackColor,
                style = Stroke(width = strokeWidthPx),
            )

            if (isFailed) {
                // Subtle error indicator arc
                drawCircle(
                    color = errorColor.copy(alpha = 0.25f),
                    style = Stroke(width = strokeWidthPx),
                )
            } else if (isIndeterminate) {
                // Indeterminate rotating sweep
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(primaryColor.copy(alpha = 0.2f), primaryColor, tertiaryColor),
                    ),
                    startAngle = indeterminateRotation - 90f,
                    sweepAngle = indeterminateSweep,
                    useCenter = false,
                    topLeft = topLeftOffset,
                    size = androidx.compose.ui.geometry.Size(arcSize, arcSize),
                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
                )
            } else {
                // Subtle soft glow underlay behind active progress arc
                drawArc(
                    color = primaryColor.copy(alpha = 0.18f),
                    startAngle = -90f,
                    sweepAngle = animatedProgress * 360f,
                    useCenter = false,
                    topLeft = topLeftOffset,
                    size = androidx.compose.ui.geometry.Size(arcSize, arcSize),
                    style = Stroke(width = strokeWidthPx * 1.5f, cap = StrokeCap.Round),
                )

                // Active determinate progress arc with gradient
                val gradientBrush = Brush.sweepGradient(
                    colors = listOf(primaryColor, tertiaryColor, primaryColor),
                )
                drawArc(
                    brush = gradientBrush,
                    startAngle = -90f,
                    sweepAngle = animatedProgress * 360f,
                    useCenter = false,
                    topLeft = topLeftOffset,
                    size = androidx.compose.ui.geometry.Size(arcSize, arcSize),
                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
                )
            }
        }

        // Center Content based on step and status
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when {
                isFailed -> {
                    Icon(
                        painter = painterResource(R.drawable.error),
                        contentDescription = null,
                        modifier = Modifier.size(34.dp),
                        tint = errorColor,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.download_status_failed),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = errorColor,
                    )
                }
                isComplete -> {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = CircleShape,
                        color = primaryColor.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.4f)),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.check),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = primaryColor,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "100%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor,
                    )
                }
                step == DownloadStep.CONNECTING -> {
                    Icon(
                        painter = painterResource(R.drawable.download),
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                        tint = primaryColor,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Connecting",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                step == DownloadStep.VERIFYING -> {
                    Icon(
                        painter = painterResource(R.drawable.security),
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                        tint = primaryColor,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Verifying",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> {
                    // Determinate Progress Percentage & Byte Counters
                    val percentInt = (animatedProgress * 100f).roundToInt().coerceIn(0, 100)
                    Text(
                        text = "$percentInt%",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        letterSpacing = (-0.5).sp,
                    )
                    if (totalBytes > 0L) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${formatByteSize(downloadedBytes)} / ${formatByteSize(totalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AriyaDownloadStatusPill(
    step: DownloadStep,
    isFailed: Boolean,
    isComplete: Boolean,
    errorMessage: String?,
    progressFraction: Float?,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error

    val dotColor by animateColorAsState(
        targetValue = when {
            isFailed -> errorColor
            isComplete -> primaryColor
            else -> primaryColor
        },
        label = "statusDotColor",
    )

    val statusText = when {
        isFailed -> errorMessage?.takeIf { it.isNotBlank() } ?: stringResource(R.string.download_status_failed)
        isComplete -> stringResource(R.string.download_status_complete)
        step == DownloadStep.CONNECTING -> stringResource(R.string.download_status_connecting)
        step == DownloadStep.VERIFYING -> stringResource(R.string.download_status_verifying)
        else -> {
            val percent = progressFraction?.let { (it * 100f).roundToInt().coerceIn(0, 100) }
            if (percent != null) {
                "${stringResource(R.string.download_status_downloading)} ($percent%)"
            } else {
                stringResource(R.string.download_status_downloading)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )

            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isFailed) errorColor else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun AriyaDownloadActions(
    isFailed: Boolean,
    isComplete: Boolean,
    onCancel: () -> Unit,
    onRetry: (() -> Unit)?,
    onInstallNow: (() -> Unit)?,
) {
    AnimatedContent(
        targetState = Pair(isFailed, isComplete),
        transitionSpec = {
            fadeIn(animationSpec = tween(220, delayMillis = 50)) +
                scaleIn(initialScale = 0.94f, animationSpec = tween(220, delayMillis = 50)) togetherWith
                fadeOut(animationSpec = tween(150)) +
                scaleOut(targetScale = 0.94f, animationSpec = tween(150))
        },
        label = "downloadActionsTransition",
    ) { (failed, complete) ->
        when {
            failed -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        ),
                    ) {
                        Text(
                            text = stringResource(android.R.string.cancel),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    if (onRetry != null) {
                        Button(
                            onClick = onRetry,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                            ),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.sync),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.download_action_retry),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
            complete -> {
                Button(
                    onClick = { onInstallNow?.invoke() ?: onCancel() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.check),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.download_action_install_now),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            else -> {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    ),
                ) {
                    Text(
                        text = stringResource(android.R.string.cancel),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Formats byte length into human-readable format e.g. "45.2 MB". */
fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt().coerceIn(0, units.size - 1)
    val value = bytes / Math.pow(1024.0, digitGroups.toDouble())
    return if (digitGroups == 0) "$bytes B" else String.format(Locale.US, "%.1f %s", value, units[digitGroups])
}
