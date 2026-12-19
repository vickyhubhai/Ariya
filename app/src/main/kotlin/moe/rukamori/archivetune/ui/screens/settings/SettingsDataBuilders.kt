/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import com.ariya.music.BuildConfig
import com.ariya.music.R

@Composable
fun buildSettingsGroups(
    navController: NavController,
    isAndroid12OrLater: Boolean,
    hasUpdate: Boolean,
    context: Context,
): List<SettingsGroup> =
    buildList {
        // Ð“Ñ€ÑƒÐ¿Ð¿Ð° 1: Ð£Ñ‡Ñ‘Ñ‚Ð½Ð°Ñ Ð·Ð°Ð¿Ð¸ÑÑŒ Ð¸ Ð¸Ð½Ñ‚ÐµÐ³Ñ€Ð°Ñ†Ð¸Ð¸ (2 ÑÐ»ÐµÐ¼ÐµÐ½Ñ‚Ð°)
        add(
            SettingsGroup(
                title = stringResource(R.string.settings_section_account),
                items =
                    listOf(
                        SettingsItem(
                            key = "account",
                            icon = painterResource(R.drawable.account),
                            title = stringResource(R.string.account),
                            subtitle = stringResource(R.string.settings_account_subtitle),
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = { navController.navigate("settings/account") },
                        ),
                        SettingsItem(
                            key = "ai_integration",
                            icon = painterResource(R.drawable.ai),
                            title = stringResource(R.string.ai_integration),
                            subtitle = stringResource(R.string.ai_integration_desc),
                            accentColor = MaterialTheme.colorScheme.secondary,
                            onClick = { navController.navigate("settings/ai_integration") },
                        ),
                    ),
            ),
        )

        // Ð“Ñ€ÑƒÐ¿Ð¿Ð° 2: Ð˜Ð½Ñ‚ÐµÑ€Ñ„ÐµÐ¹Ñ Ð¸ Ð²Ð½ÐµÑˆÐ½Ð¸Ð¹ Ð²Ð¸Ð´ (3 ÑÐ»ÐµÐ¼ÐµÐ½Ñ‚Ð°)
        add(
            SettingsGroup(
                title = stringResource(R.string.settings_section_appearance),
                items =
                    listOf(
                        SettingsItem(
                            key = "appearance",
                            icon = painterResource(R.drawable.ic_palette),
                            title = stringResource(R.string.appearance),
                            subtitle = stringResource(R.string.settings_appearance_subtitle),
                            accentColor = MaterialTheme.colorScheme.secondary,
                            onClick = { navController.navigate("settings/appearance") },
                        ),
                        SettingsItem(
                            key = "lyrics",
                            icon = painterResource(R.drawable.lyrics),
                            title = stringResource(R.string.lyrics),
                            subtitle = stringResource(R.string.settings_lyrics_subtitle),
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = { navController.navigate("settings/lyrics") },
                        ),
                        SettingsItem(
                            key = "stats",
                            icon = painterResource(R.drawable.stats),
                            title = stringResource(R.string.settings_stats_title),
                            subtitle = stringResource(R.string.settings_stats_subtitle),
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            onClick = { navController.navigate("stats") },
                        ),
                    ),
            ),
        )

        // Ð“Ñ€ÑƒÐ¿Ð¿Ð° 3: Ð’Ð¾ÑÐ¿Ñ€Ð¾Ð¸Ð·Ð²ÐµÐ´ÐµÐ½Ð¸Ðµ Ð¸ Ð¼ÐµÐ´Ð¸Ð°Ñ‚ÐµÐºÐ° (4 ÑÐ»ÐµÐ¼ÐµÐ½Ñ‚Ð°)
        add(
            SettingsGroup(
                title = stringResource(R.string.settings_section_player_content),
                items =
                    listOf(
                        SettingsItem(
                            key = "player",
                            icon = painterResource(R.drawable.play),
                            title = stringResource(R.string.player_and_audio),
                            subtitle = stringResource(R.string.settings_player_subtitle),
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = { navController.navigate("settings/player") },
                        ),
                        SettingsItem(
                            key = "content",
                            icon = painterResource(R.drawable.language),
                            title = stringResource(R.string.content),
                            subtitle = stringResource(R.string.settings_content_subtitle),
                            accentColor = MaterialTheme.colorScheme.secondary,
                            onClick = { navController.navigate("settings/content") },
                        ),
                        SettingsItem(
                            key = "storage",
                            icon = painterResource(R.drawable.storage),
                            title = stringResource(R.string.storage),
                            subtitle = stringResource(R.string.settings_storage_subtitle),
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            onClick = { navController.navigate("settings/storage") },
                        ),
                        SettingsItem(
                            key = "backup_restore",
                            icon = painterResource(R.drawable.backup),
                            title = stringResource(R.string.backup_restore),
                            subtitle = stringResource(R.string.settings_backup_restore_subtitle),
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = { navController.navigate("settings/backup_restore") },
                        ),
                    ),
            ),
        )

        // Ð“Ñ€ÑƒÐ¿Ð¿Ð° 4: Ð¡ÐµÑ‚ÑŒ Ð¸ ÑÐµÑ€Ð²Ð¸ÑÑ‹ (2 ÑÐ»ÐµÐ¼ÐµÐ½Ñ‚Ð°)
        add(
            SettingsGroup(
                title = stringResource(R.string.settings_section_network),
                items =
                    listOf(
                        SettingsItem(
                            key = "internet",
                            icon = painterResource(R.drawable.wifi_proxy),
                            title = stringResource(R.string.internet),
                            subtitle = stringResource(R.string.settings_internet_subtitle),
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            onClick = { navController.navigate("settings/internet") },
                        ),
                    ),
            ),
        )

        // Ð“Ñ€ÑƒÐ¿Ð¿Ð° 5: Ðž ÑÐ¸ÑÑ‚ÐµÐ¼Ðµ Ð¸ Ð¿Ñ€Ð¸Ð»Ð¾Ð¶ÐµÐ½Ð¸Ð¸ (2-3 ÑÐ»ÐµÐ¼ÐµÐ½Ñ‚Ð°)
        add(
            SettingsGroup(
                title = stringResource(R.string.settings_section_about),
                items =
                    buildList {
                        add(
                            SettingsItem(
                                key = "behavior",
                                icon = painterResource(R.drawable.swipe),
                                title = stringResource(R.string.settings_behavior_title),
                                subtitle = stringResource(R.string.settings_behavior_subtitle),
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = { navController.navigate("settings/privacy") },
                            ),
                        )
                        if (isAndroid12OrLater) {
                            add(
                                SettingsItem(
                                    key = "default_links",
                                    icon = painterResource(R.drawable.link),
                                    title = stringResource(R.string.default_links),
                                    subtitle = stringResource(R.string.open_supported_links),
                                    accentColor = MaterialTheme.colorScheme.secondary,
                                    onClick = {
                                        try {
                                            val intent =
                                                Intent(
                                                    Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS,
                                                    Uri.parse("package:${context.packageName}"),
                                                )
                                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.error_unknown),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    },
                                ),
                            )
                        }
                        if (BuildConfig.UPDATER_AVAILABLE) {
                            add(
                                SettingsItem(
                                    key = "updates",
                                    icon = painterResource(R.drawable.ic_refresh),
                                    title = stringResource(R.string.updates),
                                    subtitle =
                                        if (hasUpdate) {
                                            stringResource(R.string.new_version_available)
                                        } else {
                                            stringResource(R.string.settings_updates_subtitle)
                                        },
                                    showUpdateIndicator = hasUpdate,
                                    badge = if (hasUpdate) "v${BuildConfig.VERSION_NAME}" else BuildConfig.VERSION_NAME,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    onClick = { navController.navigate("settings/update") },
                                ),
                            )
                        }
                        add(
                            SettingsItem(
                                key = "about",
                                icon = painterResource(R.drawable.ic_about),
                                title = stringResource(R.string.about),
                                subtitle = "v${BuildConfig.VERSION_NAME}",
                                showUpdateIndicator = false,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = { navController.navigate("settings/about") },
                            ),
                        )
                    },
            ),
        )
    }




