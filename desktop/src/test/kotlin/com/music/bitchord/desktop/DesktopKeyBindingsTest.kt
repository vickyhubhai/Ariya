package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The shortcut table: what a keystroke is made of, what survives a round trip through Settings, and
 * what happens when two actions are offered the same key.
 *
 * Every case here points the registry at a store kept in memory. `DesktopKeyBindings` is the app's
 * one table, and a test that let it write through to the real Settings would leave the machine it
 * ran on answering to keys the person sitting at it had chosen for themselves.
 */
class DesktopKeyBindingsTest {

    private class MemoryStore : DesktopKeyBindingStore {
        val values = mutableMapOf<String, String>()

        override fun read(key: String): String = values[key].orEmpty()

        override fun write(key: String, value: String) {
            values[key] = value
        }
    }

    /** A registry with nothing remembered, reading and writing through a fresh [store]. */
    private fun registryWith(store: MemoryStore): DesktopKeyBindings =
        DesktopKeyBindings.apply { useStoreForTesting(store) }

    @Test
    fun `a keystroke reads back as the keystroke that was written`() {
        listOf(
            DesktopChord("F11"),
            DesktopChord("Space", blockWhileTyping = true),
            DesktopChord("Q", ctrl = true),
            DesktopChord("F", meta = true, scope = DesktopChordScope.MAC_ONLY),
            DesktopChord("S", ctrl = true, alt = true, shift = true, meta = true),
            DesktopChord("Page Up", shift = true, blockWhileTyping = true),
            DesktopChord("Play/Pause"),
            DesktopChord("-", ctrl = true),
        ).forEach { chord ->
            assertEquals(chord, DesktopChord.decode(DesktopChord.encode(chord)), chord.keyName)
        }
    }

    @Test
    fun `every modifier survives being stored`() {
        // The regression this guards: the flags were once written one per field and read back from
        // another, so Alt, Shift and Cmd quietly vanished from a stored binding at the next start.
        val chord = DesktopChord("K", ctrl = true, alt = true, shift = true, meta = true)
        val readBack = DesktopChord.decode(DesktopChord.encode(chord))!!
        assertTrue(readBack.ctrl && readBack.alt && readBack.shift && readBack.meta)
    }

    @Test
    fun `text written by some other layout leaves the default alone`() {
        assertNull(DesktopChord.decode("F11:c::::ANY:"))
        assertNull(DesktopChord.decode(""))
        assertNull(DesktopChord.decode("NoSuchKey::ANY:"))
    }

    @Test
    fun `the keys the recorder offers go by and come back by name`() {
        listOf("A", "Z", "1", "0", ",", "Space", "Enter", "F3", "Page Down", "Play/Pause").forEach { name ->
            val key = DesktopKeyNames.keyFor(name)
            assertTrue(key != null, "$name has no key behind it")
            assertEquals(name, DesktopKeyNames.nameOf(key!!), name)
        }
        // A modifier held on its own is not a keystroke anybody means, so the recorder must refuse
        // it rather than store a binding that could never be typed again.
        assertNull(DesktopKeyNames.nameOf(androidx.compose.ui.input.key.Key.ShiftLeft))
        assertNull(DesktopKeyNames.nameOf(androidx.compose.ui.input.key.Key.MetaLeft))
    }

    @Test
    fun `a binding the listener set is what a restart reads back`() {
        val store = MemoryStore()
        val registry = registryWith(store)
        registry.bind(DesktopKeyAction.ToggleLyrics, DesktopChord("J", ctrl = true))

        val afterRestart = registryWith(store)
        assertEquals(
            listOf(DesktopChord("J", ctrl = true, blockWhileTyping = false)),
            afterRestart.chords(DesktopKeyAction.ToggleLyrics),
        )
    }

    @Test
    fun `switching a shortcut off is remembered as off, not as the default`() {
        val store = MemoryStore()
        val registry = registryWith(store)
        registry.unbind(DesktopKeyAction.ToggleQueue)
        assertEquals(emptyList(), registry.chords(DesktopKeyAction.ToggleQueue))
        assertEquals(DesktopChord.UNBOUND, store.values.getValue("keybinding_toggle_queue"))

        registryWith(store).also {
            assertEquals(emptyList(), it.chords(DesktopKeyAction.ToggleQueue))
            assertTrue(it.isCustomised(DesktopKeyAction.ToggleQueue))
        }
    }

    @Test
    fun `resetting hands the platform's own binding back`() {
        val registry = registryWith(MemoryStore())
        val shipped = registry.chords(DesktopKeyAction.ToggleQueue)
        registry.bind(DesktopKeyAction.ToggleQueue, DesktopChord("J", ctrl = true))
        registry.reset(DesktopKeyAction.ToggleQueue)

        assertEquals(shipped, registry.chords(DesktopKeyAction.ToggleQueue))
        assertTrue(!registry.isCustomised(DesktopKeyAction.ToggleQueue))
    }

    @Test
    fun `one keystroke is only ever offered to one action`() {
        val registry = registryWith(MemoryStore())
        val chord = DesktopChord("G", ctrl = true)
        registry.bind(DesktopKeyAction.ToggleShuffle, chord)
        registry.bind(DesktopKeyAction.ToggleLyrics, chord)

        assertEquals(emptyList(), registry.chords(DesktopKeyAction.ToggleShuffle))
        assertEquals(listOf(chord), registry.chords(DesktopKeyAction.ToggleLyrics))
        assertEquals(DesktopKeyAction.ToggleLyrics, registry.actionClaiming(chord))
    }

    @Test
    fun `the shipped bindings do not step on each other`() {
        val registry = registryWith(MemoryStore())
        val claimed = mutableMapOf<String, DesktopKeyAction>()
        DesktopKeyAction.entries.forEach { action ->
            registry.chords(action).forEach { chord ->
                // The platform tag is part of what a keystroke is to the resolver, but not part of
                // what makes two bindings collide: Cmd+F and Ctrl+F are the same keys on machines
                // that will never both be this one.
                val clash = claimed.put(chord.keyName + chord.ctrl + chord.alt + chord.shift + chord.meta, action)
                assertNull(clash, "${action.id} and ${clash?.id} both answer to ${chord.keyName}")
            }
        }
    }

    @Test
    fun `every action has its own place in the store and its own words on the page`() {
        val ids = DesktopKeyAction.entries.map { it.id }
        assertEquals(ids.size, ids.distinct().size, "two actions share a store key")
        val labels = DesktopKeyAction.entries.map { it.labelKey }
        assertEquals(labels.size, labels.distinct().size, "two actions share a label")
        DesktopKeyAction.entries.forEach { action ->
            assertTrue(action.labelFallback.isNotBlank(), action.name)
            // An action the page cannot file would be a shortcut nobody can change.
            assertTrue(DesktopShortcutGroup.entries.contains(action.group), action.name)
        }
        DesktopShortcutGroup.entries.forEach { group ->
            assertNotEquals(0, DesktopKeyAction.entries.count { it.group == group }, group.name)
        }
    }

    @Test
    fun `recording is a question asked one row at a time`() {
        val registry = registryWith(MemoryStore())
        assertTrue(!registry.isRecording)
        registry.startRecording(DesktopKeyAction.PlayNext)
        assertEquals(DesktopKeyAction.PlayNext, registry.recordingFor)

        registry.startRecording(DesktopKeyAction.PlayPrevious)
        assertEquals(DesktopKeyAction.PlayPrevious, registry.recordingFor)
        assertEquals(DesktopKeyAction.PlayPrevious, registry.stopRecording())
        assertTrue(!registry.isRecording)
        assertNull(registry.stopRecording())
    }

    @Test
    fun `a bare keystroke steps aside while a field is being typed into`() {
        val registry = registryWith(MemoryStore())
        val bare = DesktopChord("Space", blockWhileTyping = true)
        val withModifier = DesktopChord("Q", ctrl = true)

        // What the resolver does with these is about the event, which a unit test cannot make; what
        // the chord decides is here: a bare key keeps out of the field's way, a modified one does not.
        assertTrue(bare.blockWhileTyping)
        assertTrue(!withModifier.blockWhileTyping)
        assertNotEquals(bare, withModifier)
    }
}
