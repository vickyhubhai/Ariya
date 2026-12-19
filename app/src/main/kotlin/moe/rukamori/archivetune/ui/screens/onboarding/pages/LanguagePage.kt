/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.onboarding.pages

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.LocaleList
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ariya.music.R
import moe.rukamori.archivetune.constants.AppLanguageKey
import moe.rukamori.archivetune.constants.ContentLanguageKey
import moe.rukamori.archivetune.constants.LanguageCodeToName
import moe.rukamori.archivetune.constants.LanguageCodesWithUiResources
import moe.rukamori.archivetune.constants.SYSTEM_DEFAULT
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.onboarding.OnboardingUiState
import moe.rukamori.archivetune.ui.screens.onboarding.components.ExpressivePageHeader
import moe.rukamori.archivetune.ui.screens.onboarding.components.OnboardingContentMaxWidth
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.LocalArchiveTuneFontFamily
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import moe.rukamori.archivetune.utils.rememberPreference
import moe.rukamori.archivetune.utils.setAppLocale
import java.util.Locale

private data class OnboardingLanguageOption(
    val tag: String,
    val nativeLabel: String,
    val secondaryLabel: String?,
)

private val PreferredLanguageOrder =
    listOf(
        SYSTEM_DEFAULT,
        "en",
        "en-GB",
        "hi",
        "es",
        "fr",
        "de",
        "pt",
        "pt-BR",
        "id",
        "ar",
        "ja",
        "ko",
        "zh-CN",
        "zh-TW",
        "ru",
        "tr",
        "it",
        "vi",
        "ta",
        "ml",
    )

@Composable
internal fun LanguagePage(
    uiState: OnboardingUiState,
    pageIndex: Int,
) {
    val page = uiState.pages[pageIndex]
    val context = LocalContext.current
    val (savedAppLanguage, onAppLanguageChange) =
        rememberPreference(key = AppLanguageKey, defaultValue = SYSTEM_DEFAULT)
    val (_, onContentLanguageChange) =
        rememberPreference(key = ContentLanguageKey, defaultValue = SYSTEM_DEFAULT)

    val activeTag =
        remember(savedAppLanguage, context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val systemTags =
                    context
                        .getSystemService(LocaleManager::class.java)
                        ?.applicationLocales
                        ?.toLanguageTags()
                        .orEmpty()
                val primary = systemTags.substringBefore(',').trim()
                when {
                    primary.isBlank() -> savedAppLanguage.ifBlank { SYSTEM_DEFAULT }
                    primary in LanguageCodesWithUiResources -> primary
                    else -> primary.substringBefore('-').takeIf { it in LanguageCodesWithUiResources } ?: savedAppLanguage
                }
            } else {
                savedAppLanguage.ifBlank { SYSTEM_DEFAULT }
            }
        }

    val systemLabel = stringResource(R.string.onboarding_language_system)
    val systemDesc = stringResource(R.string.onboarding_language_system_desc)

    val options =
        remember(systemLabel, systemDesc) {
            val allCodes =
                (PreferredLanguageOrder + LanguageCodesWithUiResources)
                    .distinct()
                    .filter { it == SYSTEM_DEFAULT || it in LanguageCodesWithUiResources }
            allCodes.map { tag ->
                if (tag == SYSTEM_DEFAULT) {
                    OnboardingLanguageOption(
                        tag = SYSTEM_DEFAULT,
                        nativeLabel = systemLabel,
                        secondaryLabel = systemDesc,
                    )
                } else {
                    val native = LanguageCodeToName[tag] ?: Locale.forLanguageTag(tag).getDisplayName(Locale.forLanguageTag(tag))
                    val englishName = Locale.forLanguageTag(tag).getDisplayName(Locale.ENGLISH)
                    OnboardingLanguageOption(
                        tag = tag,
                        nativeLabel = native,
                        secondaryLabel = englishName.takeIf { !it.equals(native, ignoreCase = true) },
                    )
                }
            }
        }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(
            key = page.id.name,
            contentType = "header",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                ExpressivePageHeader(
                    iconResId = page.iconResId,
                    titleResId = page.titleResId,
                    subtitleResId = page.subtitleResId,
                )
            }
        }

        items(
            items = options,
            key = { it.tag },
            contentType = { "language_option" },
        ) { option ->
            val isSelected = activeTag == option.tag
            Box(
                modifier =
                    Modifier
                        .widthIn(max = OnboardingContentMaxWidth)
                        .fillMaxWidth(),
            ) {
                LanguageOptionTile(
                    option = option,
                    selected = isSelected,
                    onClick = {
                        applyOnboardingLanguage(
                            context = context,
                            tag = option.tag,
                            previousTag = activeTag,
                            onAppLanguageChange = onAppLanguageChange,
                            onContentLanguageChange = onContentLanguageChange,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun LanguageOptionTile(
    option: OnboardingLanguageOption,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalYumaColors.current
    val shape = RoundedCornerShape(18.dp)
    val bgColor =
        animateColorAsState(
            targetValue =
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    colors.glassBackground
                },
            label = "LanguageTileBg",
        ).value
    val borderColor =
        animateColorAsState(
            targetValue =
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    colors.glassBorder
                },
            label = "LanguageTileBorder",
        ).value

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp)
                .clip(shape)
                .yumaClickable(onClick = onClick)
                .yumaGlassCard(
                    shape = shape,
                    backgroundColor = bgColor,
                    borderColor = borderColor,
                    strokeWidth = if (selected) 1.5.dp else SettingsDimensions.GlassBorderThickness,
                )
                .border(
                    width = if (selected) 1.5.dp else 0.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
                    shape = shape,
                )
                .semantics {
                    this.selected = selected
                    this.role = Role.RadioButton
                }
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = option.nativeLabel,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = LocalArchiveTuneFontFamily.current,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!option.secondaryLabel.isNullOrBlank()) {
                Text(
                    text = option.secondaryLabel,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = LocalArchiveTuneFontFamily.current,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        AnimatedVisibility(
            visible = selected,
            enter = scaleIn() + fadeIn(),
            exit = scaleOut() + fadeOut(),
        ) {
            Box(
                modifier =
                    Modifier
                        .padding(start = 8.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

private fun applyOnboardingLanguage(
    context: Context,
    tag: String,
    previousTag: String,
    onAppLanguageChange: (String) -> Unit,
    onContentLanguageChange: (String) -> Unit,
) {
    if (tag == previousTag) return

    onAppLanguageChange(tag)
    val contentLang = if (tag == SYSTEM_DEFAULT) SYSTEM_DEFAULT else tag.substringBefore('-')
    onContentLanguageChange(contentLang)

    val effectiveLocale =
        tag.takeUnless { it == SYSTEM_DEFAULT }?.let { Locale.forLanguageTag(it) }
            ?: Locale.getDefault()
    val hlCode =
        tag.takeUnless { it == SYSTEM_DEFAULT }
            ?: effectiveLocale.language.takeIf { it in LanguageCodeToName }
            ?: "en"
    YouTube.locale = YouTube.locale.copy(hl = hlCode)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val locales =
            if (tag == SYSTEM_DEFAULT) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(tag)
            }
        context.getSystemService(LocaleManager::class.java)?.applicationLocales = locales
    } else {
        setAppLocale(context, effectiveLocale)
        context.findActivity()?.recreate()
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
