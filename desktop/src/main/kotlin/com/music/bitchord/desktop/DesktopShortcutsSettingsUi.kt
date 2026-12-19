package com.music.bitchord.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.glass.GlassTokens

/**
 * The page that says which keystroke means what.
 *
 * Sonora keeps its bindings in one table the window consults and lets nobody change them; this is the
 * same table with a page in front of it, because a player that answers to `Cmd+F` on one machine and
 * `Ctrl+F` on another has no business deciding for the person at the keyboard which of the two they
 * would rather press. Every action the registry knows is listed, filed under the part of the app it
 * moves, so an action added to the registry appears here whether or not anyone remembers to say so.
 */
@Composable
internal fun DesktopShortcutsSettingsScreen(onDismiss: () -> Unit) {
    // A capture left open when the page goes would keep the window's handler catching keystrokes for
    // a row nobody can see, so closing the page closes the recorder with it.
    DisposableEffect(Unit) {
        onDispose { DesktopKeyBindings.stopRecording() }
    }
    DesktopSettingsPageFrame {
        Text(
            DesktopStrings["shortcuts", "Keyboard shortcuts"],
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
        )
        Text(
            DesktopStrings[
                "shortcuts_subtitle",
                "Press a row to give its action a key of your own. Escape while it is listening gives up.",
            ],
            style = MaterialTheme.typography.bodySmall,
            color = DesktopSecondary,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp),
        ) {
            DesktopShortcutGroup.entries.forEach { group ->
                item(key = group.name) {
                    SettingsGroup(DesktopStrings[group.labelKey, group.labelFallback]) {
                        DesktopKeyAction.entries
                            .filter { it.group == group }
                            .forEach { action -> DesktopShortcutRow(action) }
                    }
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { DesktopKeyBindings.resetAll() }) {
                Text(DesktopStrings["shortcut_reset_all", "Restore the defaults"])
            }
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DesktopAccent,
                    contentColor = DesktopOnInk,
                ),
            ) { Text(DesktopStrings["done", "Done"]) }
        }
    }
}

/**
 * One action, the keystrokes that mean it, and the two ways to change that.
 *
 * The row itself is the target for a rebind — pressing it opens the capture the window's handler is
 * waiting for — while clearing and resetting stay buttons, because both are decisions rather than
 * something to reach for by accident.
 */
@Composable
private fun DesktopShortcutRow(action: DesktopKeyAction) {
    val title = DesktopStrings[action.labelKey, action.labelFallback]
    val recording = DesktopKeyBindings.recordingFor == action
    val chords = DesktopKeyBindings.chords(action)
    val subtitle = when {
        recording -> DesktopStrings["shortcut_press_key", "Press the key you want to use."]
        chords.isEmpty() -> DesktopStrings["shortcut_unbound", "Not bound"]
        else -> chords.joinToString("   ") { it.label() }
    }
    if (!settingsRowVisible(title, subtitle)) return
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .desktopHoverFill(corner = GlassTokens.Radii.ROW)
                .desktopRowClickable(enabled = !recording) { DesktopKeyBindings.startRecording(action) }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (recording) DesktopAccent else DesktopSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            if (recording) {
                // The message from the last keystroke this row was offered, if there was one: a key
                // that cannot be bound has to be said out loud rather than swallowed.
                Text(
                    DesktopKeyBindings.feedback ?: DesktopStrings["shortcut_listening", "Listening…"],
                    style = MaterialTheme.typography.labelLarge,
                    color = DesktopAccent,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    chords.forEach { chord -> DesktopShortcutChip(chord.label()) }
                    if (chords.isNotEmpty()) {
                        TextButton(onClick = { DesktopKeyBindings.unbind(action) }) {
                            Text(DesktopStrings["shortcut_clear", "Clear"])
                        }
                    }
                    if (DesktopKeyBindings.isCustomised(action)) {
                        TextButton(onClick = { DesktopKeyBindings.reset(action) }) {
                            Text(DesktopStrings["shortcut_reset", "Default"])
                        }
                    }
                }
            }
        }
        SettingsDivider()
    }
}

/** A keystroke drawn as the key it is, so a binding reads as one object rather than as a sentence. */
@Composable
private fun DesktopShortcutChip(label: String) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = DesktopInk,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(DesktopInk.copy(alpha = 0.10f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}
