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
}
