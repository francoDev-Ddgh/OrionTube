package com.oriontube.app.player

import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class LanguagePolicyTest {
    @Test fun exactAndSpanishRegionalPreference() {
        val system = Locale.forLanguageTag("es-US")
        assertTrue(languageScore("es-US", system) > languageScore("es-419", system))
        assertTrue(languageScore("es-419", system) > languageScore("es-MX", system))
        assertTrue(languageScore("es-MX", system) > languageScore("es-ES", system))
        assertTrue(languageScore("es-ES", system) > languageScore("es-AR", system))
        assertEquals(0, languageScore("en-US", system))
        assertTrue(languageScore("es-ES", Locale.forLanguageTag("es-ES")) > languageScore("es-419", Locale.forLanguageTag("es-ES")))
    }
    @Test fun unknownIsNotTreatedAsAnyLanguage() {
        assertEquals(0, languageScore(null, Locale.ENGLISH))
        assertEquals(0, languageScore("und", Locale.ENGLISH))
        assertTrue(languageScore("fr-CA", Locale.FRANCE) > 0)
        assertNull(resolveTrackLocale(null, "und.4"))
        assertNull(resolveTrackLocale(null, "140"))
    }
    @Test fun idProvidesLocaleAndNamesAreNotUnknown() {
        val locale = resolveTrackLocale(null, "es-419.4")!!
        assertEquals("es", locale.language)
        assertEquals("419", locale.country)
        assertTrue(trackDisplayName(null, null, "es-US.4", "ORIGINAL", 1, Locale("es")).contains("original"))
        assertEquals("Original (original)", trackDisplayName(null, "original", null, null, 1, Locale("es")))
        assertEquals("Pista 3", trackDisplayName(null, null, null, null, 3, Locale("es")))
    }
    @Test fun variantsWithSameIdAreGrouped() {
        assertEquals(audioTrackKey("es-US.4", null, "es", "DUBBED"),
            audioTrackKey("es-US.4", Locale.US, "other bitrate", "DUBBED"))
        assertNotEquals(audioTrackKey("es-US.4", null, null, null), audioTrackKey("en.4", null, null, null))
    }
}
