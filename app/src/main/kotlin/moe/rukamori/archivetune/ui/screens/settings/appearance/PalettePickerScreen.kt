/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import com.ariya.music.R
import moe.rukamori.archivetune.constants.CustomThemeColorKey
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.screens.settings.components.YumaSettingsScaffold
import moe.rukamori.archivetune.ui.theme.ThemePreviews
import moe.rukamori.archivetune.ui.theme.TestThemeWrapper
import moe.rukamori.archivetune.ui.utils.backToMain
import moe.rukamori.archivetune.utils.rememberPreference
import androidx.navigation.compose.rememberNavController

// ÐžÑÑ‚Ð°Ð²Ð»ÑÐµÐ¼ Ñ‚Ð¾Ð»ÑŒÐºÐ¾ Ð±Ð°Ð·Ð¾Ð²Ñ‹Ðµ ÑÐ¾Ñ‡Ð½Ñ‹Ðµ Ð°ÐºÑ†ÐµÐ½Ñ‚Ñ‹ Ð´Ð»Ñ Ñ„Ð¾Ð»Ð±ÑÐºÐ° Ð¿Ñ€Ð¸Ð»Ð¾Ð¶ÐµÐ½Ð¸Ñ
val TargetAccentColors = listOf(
    Color(0xFFED5564), // Ð”ÐµÑ„Ð¾Ð»Ñ‚Ð½Ñ‹Ð¹ ÐºÑ€Ð°ÑÐ½Ñ‹Ð¹ Yuma
    Color(0xFF4A90D9), // Ð¡Ð¸Ð½Ð¸Ð¹
    Color(0xFF1DB954), // Ð—ÐµÐ»Ñ‘Ð½Ñ‹Ð¹
    Color(0xFF9B59B6), // ÐŸÑƒÑ€Ð¿ÑƒÑ€Ð½Ñ‹Ð¹
    Color(0xFFE67E22), // ÐžÑ€Ð°Ð½Ð¶ÐµÐ²Ñ‹Ð¹
    Color(0xFF1ABC9C), // Ð‘Ð¸Ñ€ÑŽÐ·Ð¾Ð²Ñ‹Ð¹
    Color(0xFF708090), // Ð¡Ð»ÐµÐ¹Ñ‚
    Color(0xFFFF69B4)  // Ð Ð¾Ð·Ð¾Ð²Ñ‹Ð¹
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PalettePickerScreen(navController: NavController) {
    val (customThemeColor, onCustomThemeColorChange) = rememberPreference(
        CustomThemeColorKey,
        defaultValue = "#ED5564"
    )

    YumaSettingsScaffold(
        title = { Text(stringResource(R.string.color_palette)) },
        onBackClick = navController::navigateUp,
        onBackLongClick = navController::backToMain,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
        ) {
            Text(
                text = "Ð’Ñ‹Ð±ÐµÑ€Ð¸Ñ‚Ðµ Ð±Ð°Ð·Ð¾Ð²Ñ‹Ð¹ Ñ†Ð²ÐµÑ‚ Ð¿Ñ€Ð¸Ð»Ð¾Ð¶ÐµÐ½Ð¸Ñ (Ð¸ÑÐ¿Ð¾Ð»ÑŒÐ·ÑƒÐµÑ‚ÑÑ, ÐºÐ¾Ð³Ð´Ð° Ð½ÐµÑ‚ Ð¾Ð±Ð»Ð¾Ð¶ÐºÐ¸ Ñ‚Ñ€ÐµÐºÐ°):",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp)
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                TargetAccentColors.chunked(4).forEach { rowColors ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        rowColors.forEach { color ->
                            val hexString = String.format("#%06X", 0xFFFFFF and color.toArgb())
                            val isSelected = customThemeColor == hexString || (customThemeColor == "default" && hexString == "#ED5564")

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        onCustomThemeColorChange(hexString)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Icon(
                                        painter = painterResource(R.drawable.check),
                                        contentDescription = null,
                                        tint = if (color.red * 0.2126 + color.green * 0.7152 + color.blue * 0.0722 > 0.5) Color.Black else Color.White,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// Ð—Ð°Ð³Ð»ÑƒÑˆÐºÐ° ÑÐºÑ€Ð°Ð½Ð° ÑÐ¾Ð·Ð´Ð°Ð½Ð¸Ñ Ñ‚ÐµÐ¼Ñ‹, Ñ‡Ñ‚Ð¾Ð±Ñ‹ Ð½Ðµ Ð»Ð¾Ð¼Ð°Ñ‚ÑŒ Ð³Ñ€Ð°Ñ„ Ð½Ð°Ð²Ð¸Ð³Ð°Ñ†Ð¸Ð¸ Ð² MainActivity
@Composable
fun ThemeCreatorScreen(navController: NavController) {
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        Toast.makeText(context, "Ð˜ÑÐ¿Ð¾Ð»ÑŒÐ·ÑƒÐµÑ‚ÑÑ Ð°Ð²Ñ‚Ð¾Ð¼Ð°Ñ‚Ð¸Ñ‡ÐµÑÐºÐ¸Ð¹ Monet-Ð´Ð²Ð¸Ð¶Ð¾Ðº Ð®Ð¼Ñ‹", Toast.LENGTH_SHORT).show()
        navController.navigateUp()
    }
    Box(modifier = Modifier.fillMaxSize())
}

@ThemePreviews
@Composable
private fun PalettePickerScreenPreview() {
    TestThemeWrapper {
        PalettePickerScreen(navController = rememberNavController())
    }
}



