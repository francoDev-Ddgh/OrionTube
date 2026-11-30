package com.oriontube.app.player

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class LanguagePolicyTest {
    @Test fun exactRegionWinsOverSameLanguage() {
        val system = Locale.forLanguageTag("es-US")
        assertEquals(2, languageScore("es-US", system))
        assertEquals(1, languageScore("es-MX", system))
        assertEquals(1, languageScore("es-ES", system))
        assertEquals(0, languageScore("en-US", system))
    }
    @Test fun unknownIsNotTreatedAsAnyLanguage() {
        assertEquals(0, languageScore(null, Locale.ENGLISH))
        assertEquals(0, languageScore("und", Locale.ENGLISH))
        assertEquals(1, languageScore("fr-CA", Locale.FRANCE))
    }
}
