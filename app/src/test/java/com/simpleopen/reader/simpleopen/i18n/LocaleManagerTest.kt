package com.simpleopen.reader.simpleopen.i18n

import org.junit.Assert.assertEquals
import org.junit.Test

class LocaleManagerTest {

    @Test
    fun fromLanguageTag_mapsExactAndRegionalTags() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLanguageTag(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLanguageTag(""))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLanguageTag("   "))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromLanguageTag("en"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromLanguageTag("en-US"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromLanguageTag("EN_GB"))
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromLanguageTag("es"))
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromLanguageTag("es-MX"))
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromLanguageTag("ES_419"))
    }

    @Test
    fun fromLanguageTag_fallsBackToSystemForUnsupportedTags() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLanguageTag("fr"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromLanguageTag("de-DE"))
    }
}
