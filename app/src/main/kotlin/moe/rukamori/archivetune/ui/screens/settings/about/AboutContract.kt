/*
 * Ariya (2026) | by TerrorBhai & Astrix Team
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.settings

import androidx.compose.runtime.Immutable
import moe.rukamori.archivetune.about.AboutScreenState

internal object AboutContract {
    const val SOLANA_ADDRESS = "DT3ckdbNuiQMR1mrCpBXCMrhLB19GckVv3YfxsLLiF8z"
    const val SOLANA_LABEL = "Solana (SOL)"
    const val GPL_LICENSE_NOTICE = "Made with passion for music lovers.\nDesigned and developed by TerrorBhai & Astrix Team"
}

typealias AboutUiState = AboutScreenState

@Immutable
data class AboutUiActions(
    val onNavigateUp: () -> Unit = {},
    val onNavigateHome: () -> Unit = {},
    val onOpenUri: (String) -> Unit = {},
    val onShowOverflowMenu: () -> Unit = {},
    val onDismissOverflowMenu: () -> Unit = {},
    val onOpenTranslationContributors: () -> Unit = {},
    val onOpenDependencyLicenses: () -> Unit = {},
    val onDismissDialog: () -> Unit = {},
    val onRetryTranslationContributors: () -> Unit = {},
    val onRetryDependencyLicenses: () -> Unit = {},
    val onRetryContributors: () -> Unit = {},
)

typealias AboutActions = AboutUiActions




