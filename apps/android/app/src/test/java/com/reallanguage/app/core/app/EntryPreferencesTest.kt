package com.reallanguage.app.core.app

import org.junit.Assert.*
import org.junit.Test

class EntryPreferencesTest {
    @Test fun microphoneRequiresOptInAndTranslationDefaultsToChinese() {
        val initial = EntryPreferences()
        assertFalse(initial.quickRecord)
        assertEquals(DeskLanguage.CHINESE, initial.source)
        assertEquals(DeskLanguage.ENGLISH, initial.target)
    }

    @Test fun choosingEitherColumnReversesDirectionWithoutChangingTheRecordingChoice() {
        val current = EntryPreferences(quickRecord = true)
        for (language in DeskLanguage.entries) {
            val source = current.select(language, original = true)
            assertEquals(language, source.source)
            assertNotEquals(language, source.target)
            assertEquals(source, current.select(language.opposite(), original = false))
            assertTrue(source.quickRecord)
        }
    }
}
