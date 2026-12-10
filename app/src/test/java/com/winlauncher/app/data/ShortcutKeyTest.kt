package com.winlauncher.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShortcutKeyTest {
    @Test
    fun keyRoundTripsEvenWithBarsInIdAndName() {
        val key = shortcutKey("com.whatsapp/com.whatsapp.Main#0", "chat|123 456", "Mum | home")
        val ref = parseShortcut(key)!!
        assertEquals("com.whatsapp/com.whatsapp.Main#0", ref.appKey)
        assertEquals("chat|123 456", ref.id)
        assertEquals("Mum | home", ref.label)
    }

    @Test
    fun otherKeysAreNotShortcuts() {
        assertNull(parseShortcut("com.whatsapp/com.whatsapp.Main#0"))
        assertNull(parseShortcut(SETTINGS_TILE))
        assertNull(parseShortcut("s:broken"))
    }

    @Test
    fun contactAndWidgetKeysRoundTrip() {
        val lookup = "content://com.android.contacts/contacts/lookup/0r1-ABC|x/7"
        val person = parseContact(contactKey(lookup, "Asha | Home"))!!
        assertEquals(lookup, person.lookup)
        assertEquals("Asha | Home", person.name)
        assertEquals(42, parseWidget(widgetKey(42)))
        assertNull(parseWidget("g:x"))
        assertNull(parseContact(SETTINGS_TILE))
    }
}
