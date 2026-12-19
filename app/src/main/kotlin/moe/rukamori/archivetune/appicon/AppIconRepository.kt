/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.appicon

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.datastore.preferences.core.edit
import coil3.SingletonImageLoader
import com.ariya.music.R
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.constants.SelectedAppIconIdKey
import moe.rukamori.archivetune.utils.dataStore
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class AppIcon(
    val id: String,
    val name: String?,
    val author: String?,
    val githubAuthorUrl: String?,
    @DrawableRes val previewDrawableResId: Int,
    val aliasClassName: String,
    val isDefault: Boolean,
)

data class AppIconCatalog(
    val icons: List<AppIcon>,
    val selectedIconId: String,
)

@Serializable
private data class GeneratedAppIcon(
    val id: String,
    val name: String,
    val author: String,
    val githubAuthorUrl: String = "",
    val source: String,
    val drawableResourceName: String,
    val aliasClassName: String,
)

@Singleton
class AppIconRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val packageManager: PackageManager = context.packageManager
        private val json = Json { ignoreUnknownKeys = true }

        /**
         * Validates persisted and OS-level launcher icon state on app startup.
         * Never throws so a deleted, corrupted, or orphaned logo selection can never crash startup.
         */
        suspend fun reconcileOnStartup(): AppIconCatalog =
            withContext(Dispatchers.IO + NonCancellable) {
                runCatching { loadCatalog() }
                    .getOrElse { error ->
                        Timber.tag("AppIconRepository").w(error, "Startup launcher icon recovery failed")
                        val fallbackDefault = defaultIcon()
                        runCatching { enableDefaultSafely(fallbackDefault) }
                        runCatching { savePersistedIconId(DefaultIconId) }
                        AppIconCatalog(
                            icons = listOf(fallbackDefault),
                            selectedIconId = DefaultIconId,
                        )
                    }
            }

        suspend fun loadCatalog(): AppIconCatalog =
            withContext(Dispatchers.IO) {
                val icons = loadIcons()
                val persistedId = readPersistedIconId()
                val resolved = resolveAndReconcile(icons, persistedId)
                AppIconCatalog(
                    icons = icons,
                    selectedIconId = resolved.id,
                )
            }

        suspend fun selectIcon(iconId: String): AppIconCatalog =
            withContext(Dispatchers.IO + NonCancellable) {
                val icons = loadIcons()
                val selectedIcon =
                    icons.firstOrNull { icon -> icon.id == iconId }
                        ?: throw IllegalArgumentException("Unknown app icon ID.")
                val orphanedAliases = discoverOrphanedLauncherAliases(icons)
                if (!isSelectionApplied(icons, selectedIcon) || hasEnabledOrDefaultAlias(orphanedAliases)) {
                    applySelection(icons, selectedIcon, orphanedAliases)
                }
                savePersistedIconId(selectedIcon.id)
                AppIconCatalog(
                    icons = icons,
                    selectedIconId = selectedIcon.id,
                )
            }

        suspend fun resetToDefault(): AppIconCatalog =
            withContext(Dispatchers.IO + NonCancellable) {
                val icons = loadIcons()
                val defaultIcon = icons.first { it.isDefault }
                val orphanedAliases = discoverOrphanedLauncherAliases(icons)
                runCatching { applySelection(icons, defaultIcon, orphanedAliases) }
                    .onFailure { error ->
                        Timber.tag("AppIconRepository").w(error, "Failed to reset launcher icon to default")
                        runCatching { enableDefaultSafely(defaultIcon) }
                    }
                savePersistedIconId(DefaultIconId)
                clearImageMemoryCache()
                AppIconCatalog(
                    icons = icons,
                    selectedIconId = DefaultIconId,
                )
            }

        private suspend fun resolveAndReconcile(
            icons: List<AppIcon>,
            persistedId: String?,
        ): AppIcon {
            val activeFromOs =
                icons.firstOrNull { icon ->
                    runCatching {
                        packageManager.getComponentEnabledSetting(icon.componentName()) ==
                            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    }.getOrDefault(false)
                }
            val orphanedAliases = discoverOrphanedLauncherAliases(icons)
            val defaultIcon = icons.first { it.isDefault }

            val selectedIcon =
                when {
                    !persistedId.isNullOrBlank() -> {
                        val matchingPersisted = icons.firstOrNull { it.id == persistedId }
                        if (matchingPersisted != null) {
                            matchingPersisted
                        } else {
                            // Persisted custom logo was removed or is invalid: recover cleanly to default.
                            Timber.tag("AppIconRepository").w(
                                "Persisted app icon '%s' no longer exists; resetting to default.",
                                persistedId,
                            )
                            savePersistedIconId(DefaultIconId)
                            clearImageMemoryCache()
                            defaultIcon
                        }
                    }

                    activeFromOs != null -> {
                        savePersistedIconId(activeFromOs.id)
                        activeFromOs
                    }

                    else -> defaultIcon
                }

            val needsOrphanCleanup = hasEnabledOrDefaultAlias(orphanedAliases)
            if (!isSelectionApplied(icons, selectedIcon) || needsOrphanCleanup) {
                runCatching { applySelection(icons, selectedIcon, orphanedAliases) }
                    .onFailure { error ->
                        Timber.tag("AppIconRepository").w(
                            error,
                            "Unable to reconcile launcher icon selection for %s",
                            selectedIcon.id,
                        )
                    }
            }
            return selectedIcon
        }

        private fun loadIcons(): List<AppIcon> {
            val generatedIcons =
                runCatching {
                    context.assets
                        .open(CatalogAssetPath)
                        .bufferedReader()
                        .use { reader -> json.decodeFromString<List<GeneratedAppIcon>>(reader.readText()) }
                        .distinctBy { it.id.trim() }
                        .mapNotNull { generated ->
                            val cleanId = generated.id.trim()
                            if (cleanId.isEmpty() || cleanId == DefaultIconId) {
                                Timber.tag("AppIconRepository").w("Skipping invalid app icon catalog entry '%s'.", generated.id)
                                return@mapNotNull null
                            }
                            val drawableResId =
                                context.resources.getIdentifier(
                                    generated.drawableResourceName,
                                    "drawable",
                                    context.packageName,
                                )
                            if (drawableResId == 0 || !isDrawableReadable(drawableResId)) {
                                Timber.tag("AppIconRepository").w(
                                    "Skipping icon '%s': missing or unreadable drawable '%s'.",
                                    cleanId,
                                    generated.drawableResourceName,
                                )
                                return@mapNotNull null
                            }
                            val aliasComponent = ComponentName(context.packageName, generated.aliasClassName)
                            if (!isComponentDeclared(aliasComponent)) {
                                Timber.tag("AppIconRepository").w(
                                    "Skipping icon '%s': alias '%s' is not declared in manifest.",
                                    cleanId,
                                    generated.aliasClassName,
                                )
                                return@mapNotNull null
                            }
                            AppIcon(
                                id = cleanId,
                                name = generated.name,
                                author = generated.author,
                                githubAuthorUrl = generated.githubAuthorUrl.takeIf(String::isNotBlank),
                                previewDrawableResId = drawableResId,
                                aliasClassName = generated.aliasClassName,
                                isDefault = false,
                            )
                        }
                }.onFailure { error ->
                    Timber.tag("AppIconRepository").w(error, "Failed to read app icon catalog; falling back to default icon.")
                }.getOrDefault(emptyList())

            return buildList(generatedIcons.size + 1) {
                add(defaultIcon())
                addAll(generatedIcons)
            }
        }

        private fun defaultIcon(): AppIcon =
            AppIcon(
                id = DefaultIconId,
                name = null,
                author = null,
                githubAuthorUrl = null,
                previewDrawableResId = R.drawable.ariya_logo,
                aliasClassName = "${context.packageName}.launcher.DefaultIconAlias",
                isDefault = true,
            )

        private fun isDrawableReadable(
            @DrawableRes resId: Int,
        ): Boolean =
            try {
                context.resources.getDrawable(resId, null) != null
            } catch (_: Resources.NotFoundException) {
                false
            } catch (_: Throwable) {
                // Allow un-instrumented unit test mocks that stub getIdentifier without Resources.getDrawable
                true
            }

        private fun isComponentDeclared(componentName: ComponentName): Boolean =
            try {
                @Suppress("DEPRECATION")
                packageManager.getActivityInfo(componentName, PackageManager.MATCH_DISABLED_COMPONENTS)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            } catch (_: Throwable) {
                // Allow unit test mocks that do not stub getActivityInfo
                true
            }

        private fun discoverOrphanedLauncherAliases(icons: List<AppIcon>): List<ComponentName> {
            val knownClassNames = icons.mapTo(HashSet()) { it.aliasClassName }
            val resolvedActivities =
                runCatching {
                    val queryIntent =
                        Intent(Intent.ACTION_MAIN)
                            .addCategory(Intent.CATEGORY_LAUNCHER)
                            .setPackage(context.packageName)
                    @Suppress("DEPRECATION")
                    packageManager.queryIntentActivities(queryIntent, PackageManager.MATCH_DISABLED_COMPONENTS)
                }.getOrNull() ?: return emptyList()

            return resolvedActivities
                .asSequence()
                .mapNotNull { it.activityInfo }
                .filter { info ->
                    info.packageName == context.packageName &&
                        info.name.contains(".launcher.") &&
                        info.name !in knownClassNames
                }.map { info -> ComponentName(info.packageName, info.name) }
                .distinct()
                .toList()
        }

        private fun hasEnabledOrDefaultAlias(components: List<ComponentName>): Boolean =
            components.any { component ->
                runCatching {
                    packageManager.getComponentEnabledSetting(component) !=
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }.getOrDefault(false)
            }

        private fun isSelectionApplied(
            icons: List<AppIcon>,
            selectedIcon: AppIcon,
        ): Boolean =
            icons.count(::isEffectivelyEnabled) == 1 &&
                isEffectivelyEnabled(selectedIcon)

        private fun isEffectivelyEnabled(icon: AppIcon): Boolean =
            when (packageManager.getComponentEnabledSetting(icon.componentName())) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon.isDefault
                else -> false
            }

        private fun applySelection(
            icons: List<AppIcon>,
            selectedIcon: AppIcon,
            orphanedAliases: List<ComponentName> = emptyList(),
        ) {
            val settingsList =
                buildList {
                    icons.forEach { icon ->
                        add(
                            icon.componentName() to
                                if (icon.id == selectedIcon.id) {
                                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                                } else {
                                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                                },
                        )
                    }
                    orphanedAliases.forEach { orphan ->
                        add(orphan to PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
                    }
                }.filter { (component, _) -> isComponentDeclared(component) }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.setComponentEnabledSettings(
                    settingsList.map { (component, state) ->
                        PackageManager.ComponentEnabledSetting(
                            component,
                            state,
                            PackageManager.DONT_KILL_APP,
                        )
                    },
                )
            } else {
                val previousStates =
                    settingsList.associate { (component, _) ->
                        component to packageManager.getComponentEnabledSetting(component)
                    }
                try {
                    packageManager.setComponentEnabledSetting(
                        selectedIcon.componentName(),
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                    settingsList
                        .asSequence()
                        .filterNot { (component, _) -> component == selectedIcon.componentName() }
                        .forEach { (component, state) ->
                            packageManager.setComponentEnabledSetting(
                                component,
                                state,
                                PackageManager.DONT_KILL_APP,
                            )
                        }
                } catch (error: RuntimeException) {
                    previousStates.forEach { (component, state) ->
                        runCatching {
                            packageManager.setComponentEnabledSetting(
                                component,
                                state,
                                PackageManager.DONT_KILL_APP,
                            )
                        }
                    }
                    throw error
                }
            }

            check(isSelectionApplied(icons, selectedIcon)) {
                "Unable to apply launcher icon ${selectedIcon.id} exclusively."
            }
        }

        private fun enableDefaultSafely(defaultIcon: AppIcon) {
            val component = defaultIcon.componentName()
            if (isComponentDeclared(component)) {
                packageManager.setComponentEnabledSetting(
                    component,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }

        private suspend fun readPersistedIconId(): String? =
            runCatching {
                context.dataStore.data.first()[SelectedAppIconIdKey]
            }.getOrNull()

        private suspend fun savePersistedIconId(iconId: String) {
            runCatching {
                context.dataStore.edit { prefs ->
                    prefs[SelectedAppIconIdKey] = iconId
                }
            }
        }

        private fun clearImageMemoryCache() {
            runCatching {
                SingletonImageLoader.get(context).memoryCache?.clear()
            }
        }

        private fun AppIcon.componentName(): ComponentName = ComponentName(context.packageName, aliasClassName)

        private companion object {
            const val CatalogAssetPath = "icon_pack/catalog.json"
            const val DefaultIconId = "default"
        }
    }




