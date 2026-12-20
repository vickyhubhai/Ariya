package com.music.bitchord.desktop

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import com.music.bitchord.ui.components.TextInputFocus
import com.music.bitchord.ui.components.textInputFocus

/**
 * What a key press can ask the app to do.
 *
 * The list, and not the keys, is what the rest of the app talks about: a page says "the Queue
 * action" and this registry decides which keystroke means it. Sonora's `crates/input` is built the
 * same way — one table of keystroke, action and context, consulted by the window — and the
 * desktop's key handling was the last place that still spelled its shortcuts out inline in a
 * `when`, where adding one meant editing the app composable and two bindings could quietly agree
 * to disagree.
 */
internal enum class DesktopKeyAction(
    val id: String,
    val labelKey: String,
    val labelFallback: String,
    /** Which part of the shortcuts page this action is listed under, so adding one cannot hide it. */
    val group: DesktopShortcutGroup,
) {

    /** Play or pause whatever is loaded. */
    TogglePlayback("toggle_playback", "shortcut_toggle_playback", "Play / pause", DesktopShortcutGroup.PLAYBACK),

    /** The tracks before this one. */
    PlayPrevious("play_previous", "shortcut_play_previous", "Previous track", DesktopShortcutGroup.PLAYBACK),

    /** Whatever comes after this one. */
    PlayNext("play_next", "shortcut_play_next", "Next track", DesktopShortcutGroup.PLAYBACK),

    /** Rewalk the queue in a different order. */
    ToggleShuffle("toggle_shuffle", "shortcut_toggle_shuffle", "Shuffle", DesktopShortcutGroup.PLAYBACK),

    /** Step none, all, one. */
    CycleRepeat("cycle_repeat", "shortcut_cycle_repeat", "Repeat mode", DesktopShortcutGroup.PLAYBACK),

    /** Back through where the app has been. */
    GoBack("go_back", "shortcut_go_back", "Back", DesktopShortcutGroup.NAVIGATION),

    /** Put the cursor in the search field. */
    FocusSearch("focus_search", "shortcut_focus_search", "Search", DesktopShortcutGroup.NAVIGATION),

    /** Open Settings. */
    OpenSettings("open_settings", "shortcut_open_settings", "Settings", DesktopShortcutGroup.NAVIGATION),

    /** The topmost layer, going outwards: a panel, then the player, then a page. */
    Dismiss("dismiss", "shortcut_dismiss", "Close the top layer", DesktopShortcutGroup.NAVIGATION),

    /** The column beside the page, showing the queue. */
    ToggleQueue("toggle_queue", "shortcut_toggle_queue", "Queue panel", DesktopShortcutGroup.PANELS),

    /** The column beside the page, showing the lyrics. */
    ToggleLyrics("toggle_lyrics", "shortcut_toggle_lyrics", "Lyrics panel", DesktopShortcutGroup.PANELS),

    /** The player at the size of the window. */
    ToggleNowPlaying("toggle_now_playing", "shortcut_toggle_now_playing", "Full player", DesktopShortcutGroup.PANELS),

    /** The window without its frame. */
    ToggleFullscreen("toggle_fullscreen", "shortcut_toggle_fullscreen", "Full screen", DesktopShortcutGroup.WINDOW),

    /** Tuck the window away. */
    MinimizeWindow("minimize_window", "shortcut_minimize_window", "Minimize window", DesktopShortcutGroup.WINDOW),

    /** This window only — the app keeps playing. */
    CloseWindow("close_window", "shortcut_close_window", "Close window", DesktopShortcutGroup.WINDOW),
}

/** The headings the shortcuts page files the actions under. */
internal enum class DesktopShortcutGroup(val labelKey: String, val labelFallback: String) {
    PLAYBACK("shortcut_group_playback", "Playback"),
    PANELS("shortcut_group_panels", "Panels"),
    NAVIGATION("shortcut_group_navigation", "Navigation"),
    WINDOW("shortcut_group_window", "Window"),
}

/** Where a keystroke belongs: everywhere, or only the platform that names its modifier. */
internal enum class DesktopChordScope { ANY, MAC_ONLY, OTHER_ONLY }

/**
 * One keystroke: a key, the modifiers that must be held with it, and when it is allowed to mean
 * anything.
 *
 * Keys are named rather than stored by code, so a binding the listener set survives a change in the
 * toolkit's numbering and reads as itself in a log. Numbering is also not something to guess at:
 * a letter key's code is the hardware position, not the character, so names are the only currency
 * here and the table behind them is written out rather than derived.
 */
@Immutable
internal data class DesktopChord(
    val keyName: String,
    val ctrl: Boolean = false,
    val alt: Boolean = false,
    val shift: Boolean = false,
    val meta: Boolean = false,
    val scope: DesktopChordScope = DesktopChordScope.ANY,
    /**
     * Whether a field being typed into stops this keystroke. Sonora keeps this in the context a
     * binding is registered against; the same rule rides on the chord here, because a bare `space`
     * must stay a space and a bare `f` must stay an f.
     */
    val blockWhileTyping: Boolean = false,
) {

    /** Whether the modifiers this keystroke asks for are the ones actually down. */
    private fun modifiersMatch(event: KeyEvent): Boolean =
        event.isCtrlPressed == ctrl &&
            event.isAltPressed == alt &&
            event.isShiftPressed == shift &&
            event.isMetaPressed == meta

    fun matches(event: KeyEvent, isTyping: Boolean): Boolean {
        if (isTyping && blockWhileTyping) return false
        val key = DesktopKeyNames.keyFor(keyName) ?: return false
        return event.key == key && modifiersMatch(event)
    }

    /** The same keystroke without its platform tag or its typing rule — what a collision is about. */
    internal fun sameKeystrokeAs(other: DesktopChord): Boolean =
        keyName == other.keyName &&
            ctrl == other.ctrl &&
            alt == other.alt &&
            shift == other.shift &&
            meta == other.meta

    /** How the listener would name this keystroke back to us. */
    fun label(): String = buildString {
        val plus = DesktopStrings["shortcut_mod_plus", "+"]
        if (ctrl) append(DesktopStrings["shortcut_mod_ctrl", "Ctrl"]).append(plus)
        if (alt) append(DesktopStrings["shortcut_mod_alt", "Alt"]).append(plus)
        if (shift) append(DesktopStrings["shortcut_mod_shift", "Shift"]).append(plus)
        if (meta) append(DesktopStrings["shortcut_mod_cmd", "Cmd"]).append(plus)
        append(DesktopKeyNames.displayName(keyName))
    }

    companion object {

        /**
         * The keystroke an event carries, ignoring whatever it is bound to.
         *
         * A modifier held on its own is not a keystroke anyone means, so those names are refused
         * here rather than reaching the page as a binding that can never be typed again.
         */
        fun of(event: KeyEvent): DesktopChord? {
            val name = DesktopKeyNames.nameOf(event.key) ?: return null
            return DesktopChord(
                keyName = name,
                ctrl = event.isCtrlPressed,
                alt = event.isAltPressed,
                shift = event.isShiftPressed,
                meta = event.isMetaPressed,
                // Whatever was typed is asked for plainly, and a plain keystroke is what needs to
                // keep its hands off a field.
                blockWhileTyping = !(event.isCtrlPressed || event.isAltPressed || event.isMetaPressed),
            )
        }

        /** How a chord is written to the preference store: its name, its modifiers, its scope, its typing rule. */
        internal fun encode(chord: DesktopChord): String = buildString {
            append(chord.keyName)
            append(':')
            if (chord.ctrl) append('c')
            if (chord.alt) append('a')
            if (chord.shift) append('s')
            if (chord.meta) append('m')
            append(':')
            append(chord.scope.name)
            append(':')
            if (chord.blockWhileTyping) append('t')
        }

        /** Reads [encode] back, or nothing when the stored text is not a chord this build knows. */
        internal fun decode(text: String): DesktopChord? {
            val parts = text.split(':')
            // Four fields and no more: a value written by some other layout is a value this build
            // cannot vouch for, and a shortcut that fails to read back keeps its default.
            if (parts.size != 4) return null
            val keyName = parts[0]
            if (keyName.isEmpty() || DesktopKeyNames.keyFor(keyName) == null) return null
            val modifiers = parts[1]
            return DesktopChord(
                keyName = keyName,
                ctrl = 'c' in modifiers,
                alt = 'a' in modifiers,
                shift = 's' in modifiers,
                meta = 'm' in modifiers,
                scope = DesktopChordScope.entries.firstOrNull { it.name == parts[2] }
                    ?: DesktopChordScope.ANY,
                blockWhileTyping = 't' in parts[3],
            )
        }

        /** What the store holds for a shortcut the listener switched off. */
        internal const val UNBOUND = "-"
    }
}

/**
 * The keys a shortcut may be set to, by name.
 *
 * A deliberate list rather than every constant the toolkit exports: what is left out is remote, TV
 * and soft-keyboard keys no desktop listener has, and offering them in the recorder would promise
 * a binding that cannot be typed. The letters are written out because their codes are hardware
 * positions rather than characters, so there is nothing to derive them from.
 */
internal object DesktopKeyNames {

    private val letters: Map<String, Key> = mapOf(
        "A" to Key.A, "B" to Key.B, "C" to Key.C, "D" to Key.D, "E" to Key.E,
        "F" to Key.F, "G" to Key.G, "H" to Key.H, "I" to Key.I, "J" to Key.J,
        "K" to Key.K, "L" to Key.L, "M" to Key.M, "N" to Key.N, "O" to Key.O,
        "P" to Key.P, "Q" to Key.Q, "R" to Key.R, "S" to Key.S, "T" to Key.T,
        "U" to Key.U, "V" to Key.V, "W" to Key.W, "X" to Key.X, "Y" to Key.Y,
        "Z" to Key.Z,
    )

    /** The top row, named for the character it strikes. */
    private val digits: Map<String, Key> = mapOf(
        "1" to Key.One, "2" to Key.Two, "3" to Key.Three, "4" to Key.Four,
        "5" to Key.Five, "6" to Key.Six, "7" to Key.Seven, "8" to Key.Eight,
        "9" to Key.Nine, "0" to Key.Zero,
    )

    private val punctuation: Map<String, Key> = mapOf(
        "," to Key.Comma, "." to Key.Period, "/" to Key.Slash, "\\" to Key.Backslash,
        ";" to Key.Semicolon, "'" to Key.Apostrophe, "-" to Key.Minus, "=" to Key.Equals,
        "[" to Key.LeftBracket, "]" to Key.RightBracket,
    )

    private val functionKeys: Map<String, Key> = mapOf(
        "F1" to Key.F1, "F2" to Key.F2, "F3" to Key.F3, "F4" to Key.F4,
        "F5" to Key.F5, "F6" to Key.F6, "F7" to Key.F7, "F8" to Key.F8,
        "F9" to Key.F9, "F10" to Key.F10, "F11" to Key.F11, "F12" to Key.F12,
    )

    private val navigation: Map<String, Key> = mapOf(
        "Space" to Key.Spacebar, "Enter" to Key.Enter, "Escape" to Key.Escape,
        "Tab" to Key.Tab, "Backspace" to Key.Backspace, "Delete" to Key.Delete,
        "Insert" to Key.Insert, "Home" to Key.MoveHome, "End" to Key.MoveEnd,
        "Page Up" to Key.PageUp, "Page Down" to Key.PageDown,
        "Left" to Key.DirectionLeft, "Right" to Key.DirectionRight,
        "Up" to Key.DirectionUp, "Down" to Key.DirectionDown,
    )

    /** The keys a media keyboard carries, which are why play/pause works with nothing focused. */
    private val media: Map<String, Key> = mapOf(
        "Play/Pause" to Key.MediaPlayPause,
        "Next Track" to Key.MediaNext,
        "Previous Track" to Key.MediaPrevious,
        "Stop" to Key.MediaStop,
    )

    private val byName: Map<String, Key> =
        letters + digits + punctuation + functionKeys + navigation + media

    /** What a name is on this machine, or nothing when this build does not offer it. */
    fun keyFor(name: String): Key? = byName[name]

    /**
     * What the toolkit calls this key, or nothing when it is a key no listener would bind.
     *
     * The recorder reports the refusal rather than taking a binding it cannot play back.
     */
    fun nameOf(key: Key): String? = byName.entries.firstOrNull { it.value == key }?.key

    /** Names are already what the keyboard prints, so there is nothing to translate. */
    fun displayName(name: String): String = name
}

/**
 * The one thing the table needs of a store: a word kept under a name.
 *
 * Asked for as a seam rather than reached into Settings directly, so a test can keep the bindings it
 * sets in memory. A unit test that wrote through to the real store would leave the machine it ran on
 * answering to keys somebody had chosen for themselves.
 */
internal interface DesktopKeyBindingStore {

    fun read(key: String): String

    fun write(key: String, value: String)
}

/** The store the app uses: the same Settings the rest of the desktop reads and writes. */
private class SettingsKeyBindingStore : DesktopKeyBindingStore {

    private val persistence = DesktopPersistence()

    override fun read(key: String): String = persistence.string(key)

    override fun write(key: String, value: String) = persistence.saveString(key, value)
}

/**
 * Which keystroke means which action, and the one keystroke the recorder is waiting for.
 *
 * The listener's own bindings sit over the defaults rather than replacing the table, so a shortcut
 * that has never been touched still follows the platform — `Cmd+,` on the Mac, `Ctrl+,` elsewhere
 * — and one that has is exactly what was asked for, even when that is nothing at all.
 */
@Stable
internal object DesktopKeyBindings {

    private const val KEY_PREFIX = "keybinding_"

    /** The bindings this build ships with, in the order they are tried. */
    private val defaults: Map<DesktopKeyAction, List<DesktopChord>> = mapOf(
        // The media keys are the only play control that works with the window not focused on the
        // keyboard at all, so they keep their own keys and never a modifier.
        DesktopKeyAction.TogglePlayback to listOf(DesktopChord("Play/Pause")),
        DesktopKeyAction.PlayPrevious to listOf(DesktopChord("Previous Track")),
        DesktopKeyAction.PlayNext to listOf(DesktopChord("Next Track")),
        DesktopKeyAction.GoBack to listOf(DesktopChord("Left", alt = true)),
        DesktopKeyAction.ToggleFullscreen to listOf(DesktopChord("F11")),
        DesktopKeyAction.Dismiss to listOf(DesktopChord("Escape")),
        // The Mac gets the keystroke its users already know; elsewhere the same letter under Ctrl,
        // which is where a bare letter could not have gone without stealing it from the fields.
        DesktopKeyAction.FocusSearch to listOf(
            DesktopChord("F", meta = true, scope = DesktopChordScope.MAC_ONLY),
            DesktopChord("F", ctrl = true, scope = DesktopChordScope.OTHER_ONLY),
        ),
        DesktopKeyAction.OpenSettings to listOf(
            DesktopChord(",", meta = true, scope = DesktopChordScope.MAC_ONLY),
            DesktopChord(",", ctrl = true, scope = DesktopChordScope.OTHER_ONLY),
        ),
        DesktopKeyAction.CloseWindow to listOf(
            DesktopChord("W", meta = true, scope = DesktopChordScope.MAC_ONLY),
        ),
        DesktopKeyAction.MinimizeWindow to listOf(
            DesktopChord("M", meta = true, scope = DesktopChordScope.MAC_ONLY),
        ),
        DesktopKeyAction.ToggleQueue to listOf(DesktopChord("Q", ctrl = true)),
        DesktopKeyAction.ToggleLyrics to listOf(DesktopChord("L", ctrl = true)),
        DesktopKeyAction.ToggleNowPlaying to listOf(DesktopChord("P", ctrl = true)),
        DesktopKeyAction.ToggleShuffle to listOf(DesktopChord("S", ctrl = true)),
        DesktopKeyAction.CycleRepeat to listOf(DesktopChord("R", ctrl = true)),
    )

    /** Where the bindings the listener set are kept, so the table can be exercised without a person's own Settings being the thing that gets rewritten. */
    private var store: DesktopKeyBindingStore = SettingsKeyBindingStore()

    /** Bindings the listener set, by action. Absent means the defaults still stand. */
    private val overrides: MutableMap<DesktopKeyAction, List<DesktopChord>> = mutableMapOf()

    /** Bumped by every change, so the page listing the bindings follows one. */
    private var changed by mutableStateOf(0)

    /** Which action the recorder is waiting for a keystroke for, or none. */
    var recordingFor by mutableStateOf<DesktopKeyAction?>(null)
        private set

    /** What the last keystroke a row asked for came to, in words, or nothing yet. */
    var feedback by mutableStateOf<String?>(null)
        private set

    init {
        load()
    }

    /**
     * Read the stored bindings in.
     *
     * A binding that does not read back is left at its default rather than switched off: a shortcut
     * the person had set should survive a build that changed how chords are written better than it
     * survives being quietly cleared because this build could not parse it.
     */
    private fun load() {
        overrides.clear()
        DesktopKeyAction.entries.forEach { action ->
            val stored = store.read(KEY_PREFIX + action.id)
            if (stored.isBlank()) return@forEach
            if (stored == DesktopChord.UNBOUND) {
                overrides[action] = emptyList()
            } else {
                val decoded = stored.split(';').mapNotNull(DesktopChord::decode)
                if (decoded.isNotEmpty()) overrides[action] = decoded
            }
        }
    }

    /**
     * Keep the bindings in [next] instead of the person's own Settings, and reread them from there.
     *
     * Only a test has a reason to ask, which is why this is internal: a unit test that bound a
     * shortcut through the real store would leave the machine it ran on with someone else's keys.
     */
    internal fun useStoreForTesting(next: DesktopKeyBindingStore) {
        store = next
        recordingFor = null
        feedback = null
        load()
        changed++
    }

    /** The keystrokes that mean this action right now, in the order they are tried. */
    fun chords(action: DesktopKeyAction): List<DesktopChord> {
        changed
        return overrides[action] ?: defaults[action].orEmpty().filter(::scopeAllows)
    }

    /**
     * Which action [event] means, or none.
     *
     * [isTyping] is what makes a bare key safe to offer at all: with the cursor in a field, a
     * binding that asks for no modifiers steps aside, so space stays a space.
     */
    fun resolve(event: KeyEvent, isTyping: Boolean): DesktopKeyAction? {
        changed
        return DesktopKeyAction.entries.firstNotNullOfOrNull { action ->
            chords(action).firstOrNull { it.matches(event, isTyping) }?.let { action }
        }
    }

    /** Which action already answers to this keystroke, if any. */
    fun actionClaiming(chord: DesktopChord): DesktopKeyAction? {
        changed
        return DesktopKeyAction.entries.firstOrNull { action ->
            chords(action).any { it.sameKeystrokeAs(chord) }
        }
    }

    /** Point this action at [chord], taking the keystroke away from whatever held it. */
    fun bind(action: DesktopKeyAction, chord: DesktopChord) {
        actionClaiming(chord)?.takeIf { it != action }?.let(::unbind)
        set(action, listOf(chord.copy(scope = DesktopChordScope.ANY)))
    }

    /** Switch an action off, which is a decision worth keeping across a restart. */
    fun unbind(action: DesktopKeyAction) = set(action, emptyList())

    /** Give the platform's own binding back to this action. */
    fun reset(action: DesktopKeyAction) {
        overrides.remove(action)
        store.write(KEY_PREFIX + action.id, "")
        changed++
    }

    /** Every action back to the binding this build shipped it with. */
    fun resetAll() = DesktopKeyAction.entries.forEach(::reset)

    /** Whether the listener has set this action's binding, rather than the build's default standing. */
    fun isCustomised(action: DesktopKeyAction): Boolean {
        changed
        return action in overrides
    }

    /**
     * Hand the recorder the key it is waiting for.
     *
     * Returns what happened in words the page can show, or nothing when there was nothing to
     * record — which is how the caller tells a captured keystroke from a stray one.
     */
    fun recordKeystroke(event: KeyEvent): String? {
        val action = recordingFor ?: return null
        if (DesktopKeyNames.nameOf(event.key) == "Escape") {
            // Escape is how a capture is got out of rather than a keystroke to be caught: asking
            // first means the key that cancels can never also be the key that binds.
            stopRecording()
            return report(DesktopStrings["shortcut_cancelled", "Cancelled."])
        }
        val chord = DesktopChord.of(event)
            ?: return report(DesktopStrings["shortcut_key_unsupported", "That key cannot be bound."])
        bind(action, chord)
        // One keystroke per click: the row that asked for a key has now got one, and a recorder left
        // open would take the next keystroke for the same action without anyone pressing anything.
        stopRecording()
        return report(DesktopStrings.format("shortcut_recorded", chord.label(), fallback = "Bound to %1\$s."))
    }

    /** Put [message] under the row that is listening, and hand the same words back. */
    private fun report(message: String): String {
        feedback = message
        return message
    }

    /** Stop waiting, and say what was being waited for. */
    fun stopRecording(): DesktopKeyAction? {
        val action = recordingFor
        recordingFor = null
        return action
    }

    fun startRecording(action: DesktopKeyAction) {
        recordingFor = action
        // What the last keystroke came to was said about a different row, so a row that has only
        // just started listening must not open wearing somebody else's answer.
        feedback = null
    }

    /**
     * Whether the recorder is holding the keyboard.
     *
     * The window's handler asks this first: while a keystroke is being caught it belongs to the
     * recorder, and an app-wide shortcut firing mid-capture would bind one thing and do another.
     */
    val isRecording: Boolean get() = recordingFor != null

    private fun set(action: DesktopKeyAction, chords: List<DesktopChord>) {
        overrides[action] = chords
        store.write(
            KEY_PREFIX + action.id,
            if (chords.isEmpty()) {
                DesktopChord.UNBOUND
            } else {
                chords.joinToString(";") { DesktopChord.encode(it) }
            },
        )
        changed++
    }

    private fun scopeAllows(chord: DesktopChord): Boolean = when (chord.scope) {
        DesktopChordScope.ANY -> true
        DesktopChordScope.MAC_ONLY -> DesktopPlatform.isMac
        DesktopChordScope.OTHER_ONLY -> !DesktopPlatform.isMac
    }
}

/**
 * Whether the keyboard is feeding a field rather than the app.
 *
 * The count belongs to the widget kit, because the kit is what draws the fields and can say when one
 * of them holds the cursor — including the search page's, which the desktop does not build itself.
 * This is the desktop's reading of it, taken before a binding that asks for no modifiers is honoured.
 */
internal object DesktopTypingFocus {

    val isTyping: Boolean get() = TextInputFocus.isTyping
}

/** Tells the kit that this desktop field holds the keyboard while it has the focus. */
internal fun Modifier.desktopTypingFocus(): Modifier = textInputFocus()
