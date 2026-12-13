package com.winlauncher.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrefsJsonTest {
    @Test
    fun foldersKeepTheirAppsInOrder() {
        val folders = mapOf("f:1" to listOf("b/B#0", "a/A#0", "c/C#10"), "f:2" to listOf("x/X#0"))
        assertEquals(folders, Prefs.parseFolders(Prefs.foldersJson(folders)))
    }

    @Test
    fun peopleRoundTripAndBlankLookupsAreDropped() {
        val people = listOf(Person("content://com.android.contacts/contacts/lookup/abc/1", "Ann Lee"))
        assertEquals(people, Prefs.parsePeople(Prefs.peopleJson(people)))
        assertEquals(emptyList<Person>(), Prefs.parsePeople("""[{"lookup":"","name":"Nobody"}]"""))
        assertEquals(emptyList<Person>(), Prefs.parsePeople("not json"))
    }

    @Test
    fun iconSizeAndLiveSwitchAreSaved() {
        val customs = mapOf(
            "a/A#0" to AppCustom(label = "Mail", iconScale = 1.2f, live = false, badge = false, news = false, idle = true),
            "w:clock" to AppCustom(tileColor = 0xFF00FF00.toInt())
        )
        val back = Prefs.parseCustoms(Prefs.customsJson(customs))
        assertEquals(customs, back)
        assertNull(back["w:clock"]?.iconScale)
    }

    @Test
    fun emptyCustomsAreNotSaved() {
        assertTrue(AppCustom().isEmpty)
        assertEquals(emptyMap<String, AppCustom>(), Prefs.parseCustoms(Prefs.customsJson(mapOf("k" to AppCustom()))))
    }

    @Test
    fun notesAreSavedAndBlankOnesDropped() {
        val notes = listOf(QuickNote(2, "Milk\nEggs", 1700000000000), QuickNote(1, "Call Sam", 1690000000000))
        assertEquals(notes, Prefs.parseNotes(Prefs.notesJson(notes)))
        assertEquals(emptyList<QuickNote>(), Prefs.parseNotes("""[{"id":3,"text":"  ","updated":1}]"""))
        assertEquals(emptyList<QuickNote>(), Prefs.parseNotes("not json"))
    }

    @Test
    fun folderKeysAreRecognised() {
        assertTrue(isFolderKey(FOLDER_PREFIX + 123))
        assertEquals(false, isFolderKey("w:people"))
    }
}
