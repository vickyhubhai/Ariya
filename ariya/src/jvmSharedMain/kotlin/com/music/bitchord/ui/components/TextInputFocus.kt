/*
 * Whether the keyboard is being typed into a field, or belongs to the app around it.
 *
 * The kit owns this because the kit owns its fields: an app-wide shortcut can only stay out of the
 * way of a letter the user meant to type if the thing that made the field can say when the field
 * has the cursor. The desktop's shortcut resolver asks [isTyping] before it honours a binding that
 * carries no modifier.
 */
package com.music.bitchord.ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged

/**
 * How many fields the cursor is typed into.
 *
 * A count rather than a flag: a dialog can sit over a page whose own field still has focus, and the
 * last of them to lose it would clear a flag both had set.
 */
@Stable
object TextInputFocus {

    private var depth by mutableStateOf(0)

    /** Whether a field is reading the keyboard rather than the app behind it. */
    val isTyping: Boolean get() = depth > 0

    /**
     * Note a field taking or losing the focus.
     *
     * Called from [textInputFocus], where a focus switch arrives as the old owner losing it and the
     * new one gaining it in the same pass — which is why this counts rather than remembers, and why
     * a field re-focusing itself cannot leave the count stuck above zero.
     */
    fun onChange(hasFocus: Boolean) {
        depth = if (hasFocus) depth + 1 else (depth - 1).coerceAtLeast(0)
    }
}

/**
 * Reports to [TextInputFocus] when the field this is on holds the keyboard.
 *
 * Safe to put on a field's own chain or on the container drawn around it: a focus change reaches
 * both, and the count nets out to the same thing either way.
 */
fun Modifier.textInputFocus(): Modifier =
    onFocusChanged { TextInputFocus.onChange(it.hasFocus) }
