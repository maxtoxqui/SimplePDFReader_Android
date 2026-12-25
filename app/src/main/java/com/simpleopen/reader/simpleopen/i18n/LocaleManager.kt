package com.simpleopen.reader.simpleopen.i18n

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

/** Languages offered by the in-app language picker. [SYSTEM] follows the device language. */
enum class AppLanguage(val languageTag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    SPANISH("es");

    companion object {
        /** Maps a stored/BCP-47 tag (e.g. "es", "es-MX", "") to a supported [AppLanguage]. */
        fun fromLanguageTag(tag: String?): AppLanguage {
            val language = tag.orEmpty().trim().lowercase(Locale.ROOT).substringBefore('-').substringBefore('_')
            return entries.firstOrNull { it != SYSTEM && it.languageTag == language } ?: SYSTEM
        }
    }
}

/** Thin wrapper over per-app locales (AppCompatDelegate) shared across the Simple Open suite. */
object LocaleManager {

    fun applyLanguage(language: AppLanguage) = applyLanguageTag(language.languageTag)

    /** An empty tag installs an empty [LocaleListCompat], i.e. follow the system language. */
    fun applyLanguageTag(languageTag: String) {
        val locales = if (languageTag.isEmpty()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(languageTag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }

    fun getCurrentLanguage(): AppLanguage {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return AppLanguage.SYSTEM
        return AppLanguage.fromLanguageTag(locales.get(0)?.language)
    }
}
