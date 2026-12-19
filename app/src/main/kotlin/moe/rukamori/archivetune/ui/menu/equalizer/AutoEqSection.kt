/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.menu.equalizer

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ariya.music.R
import moe.rukamori.archivetune.autoeq.AutoEqCodec
import moe.rukamori.archivetune.autoeq.AutoEqProfileDto
import moe.rukamori.archivetune.autoeq.AutoEqSavedProfileDto
import moe.rukamori.archivetune.autoeq.AutoEqSelection
import moe.rukamori.archivetune.autoeq.ResolvedAutoEqProfile

/**
 * The AutoEq block inside the equalizer dialog: what is applied, why it might be wrong, and the
 * buttons that change it.
 *
 * It lives beside the graphic bands instead of replacing them, and the playback service decides the
 * order of precedence, so turning this off never silently rewrites the ten-band sliders.
 */
@Composable
internal fun AutoEqSection(
    selection: AutoEqSelection,
    onBrowse: () -> Unit,
    onImportText: () -> Unit,
    onEdit: () -> Unit,
    onSaveAs: () -> Unit,
    onResetToLab: () -> Unit,
    onRemove: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onApplySaved: (AutoEqSavedProfileDto) -> Unit,
    onDeleteSaved: (AutoEqSavedProfileDto) -> Unit,
) {
    val active = selection.profile
    val resolved = active?.let(AutoEqCodec::resolve)

    EqSection(
        title = stringResource(R.string.auto_eq_title),
        subtitle = stringResource(R.string.auto_eq_subtitle),
        trailing = {
            Switch(
                checked = selection.isActive,
                onCheckedChange = onToggleEnabled,
                enabled = active != null,
                thumbContent = {
                    Icon(
                        painter = painterResource(id = if (selection.isActive) R.drawable.check else R.drawable.close),
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                    )
                },
            )
        },
    ) {
        if (active == null) {
            Text(
                text = stringResource(R.string.auto_eq_no_profile),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onBrowse) {
                    Text(text = stringResource(R.string.auto_eq_browse))
                }
                OutlinedButton(onClick = onImportText) {
                    Text(text = stringResource(R.string.auto_eq_import_text))
                }
            }
        } else {
            AutoEqActiveRow(
                profile = active,
                resolved = resolved,
                enabled = selection.enabled,
            )

            Spacer(Modifier.height(12.dp))

            resolved?.let { shape ->
                AutoEqResponseChart(
                    eq = shape.eq,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (shape.problems.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    AutoEqProblemPanel(shape.problems)
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onBrowse) {
                    Text(text = stringResource(R.string.auto_eq_browse))
                }
                OutlinedButton(onClick = onEdit) {
                    Text(text = stringResource(R.string.auto_eq_edit))
                }
                OutlinedButton(onClick = onSaveAs) {
                    Text(text = stringResource(R.string.auto_eq_save_as))
                }
                OutlinedButton(
                    onClick = onResetToLab,
                    enabled = active.isCustom,
                ) {
                    Text(text = stringResource(R.string.auto_eq_reset_lab))
                }
                TextButton(onClick = onRemove) {
                    Text(text = stringResource(R.string.auto_eq_remove))
                }
            }
        }

        AutoEqSavedList(
            saved = selection.saved,
            activeName = active?.name,
            onApplySaved = onApplySaved,
            onDeleteSaved = onDeleteSaved,
        )

        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.auto_eq_source_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Which of the three honest states the stored curve is in, and what it holds. */
@Composable
private fun AutoEqActiveRow(
    profile: AutoEqProfileDto,
    resolved: ResolvedAutoEqProfile?,
    enabled: Boolean,
) {
    // "Applied" has to mean the curve is reaching the output: a stored profile whose filters change
    // nothing, or one the switch is off, is reported as what it is instead.
    val statusText =
        when {
            !enabled -> stringResource(R.string.auto_eq_status_stored)
            resolved == null || !resolved.shapesAudio -> stringResource(R.string.auto_eq_status_flat)
            else -> stringResource(R.string.auto_eq_status_applied)
        }
    val isApplying = enabled && resolved != null && resolved.shapesAudio
    val statusContainer =
        if (isApplying) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
    val statusContent =
        if (isApplying) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text =
                        stringResource(
                            R.string.auto_eq_summary,
                            resolved?.eq?.bands?.size ?: 0,
                            "%.1f".format(resolved?.eq?.preamp ?: 0.0),
                        ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = profile.entry.subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Surface(
                shape = CircleShape,
                color = statusContainer,
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusContent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
internal fun AutoEqProblemPanel(problems: List<String>) {
    AutoEqNotice(
        icon = R.drawable.error,
        text = problems.joinToString(separator = "\n"),
        tone = AutoEqNoticeTone.Problem,
    )
}

enum class AutoEqNoticeTone { Info, Problem }

/** One line of honest status: what the catalogue is doing offline, or what is wrong with a curve. */
@Composable
internal fun AutoEqNotice(
    icon: Int,
    text: String,
    tone: AutoEqNoticeTone,
    modifier: Modifier = Modifier,
) {
    val contentColor =
        if (tone == AutoEqNoticeTone.Problem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 8,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AutoEqSavedList(
    saved: List<AutoEqSavedProfileDto>,
    activeName: String?,
    onApplySaved: (AutoEqSavedProfileDto) -> Unit,
    onDeleteSaved: (AutoEqSavedProfileDto) -> Unit,
) {
    if (saved.isEmpty()) return

    Spacer(Modifier.height(14.dp))
    Text(
        text = stringResource(R.string.auto_eq_saved_title),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(6.dp))

    saved.forEach { entry ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.name == activeName) {
                    Text(
                        text = stringResource(R.string.auto_eq_status_applied),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            TextButton(onClick = { onApplySaved(entry) }) {
                Text(text = stringResource(R.string.auto_eq_apply))
            }
            IconButton(onClick = { onDeleteSaved(entry) }) {
                Icon(
                    painter = painterResource(R.drawable.delete),
                    contentDescription = stringResource(R.string.auto_eq_delete),
                )
            }
        }
    }
}
