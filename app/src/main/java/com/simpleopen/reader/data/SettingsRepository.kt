package com.simpleopen.reader.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.simpleopen.reader.domain.model.ReadingTheme
import com.simpleopen.reader.simpleopen.i18n.AppLanguage
import com.simpleopen.reader.simpleopen.theme.ThemeMode
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

/** Immutable snapshot of every persisted app setting. */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val defaultReadingTheme: ReadingTheme = ReadingTheme.NORMAL
)

/** App-level user settings persisted in Preferences DataStore. */
@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {

    val settings: Flow<AppSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toAppSettings() }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[KEY_LANGUAGE_TAG] = language.languageTag }
    }

    suspend fun setDefaultReadingTheme(theme: ReadingTheme) {
        dataStore.edit { it[KEY_DEFAULT_READING_THEME] = theme.name }
    }

    /**
     * Synchronous reads used only where a first value is needed immediately (first frame, view-model
     * initialisers, app start). DataStore keeps its snapshot in memory after the first read and the
     * app warms it up at start-up, so these normally return immediately.
     */
    fun snapshotBlocking(): AppSettings = runBlocking { settings.first() }

    fun defaultReadingThemeBlocking(): ReadingTheme = snapshotBlocking().defaultReadingTheme

    fun languageBlocking(): AppLanguage = snapshotBlocking().language

    private fun Preferences.toAppSettings() = AppSettings(
        themeMode = this[KEY_THEME_MODE].toThemeMode(),
        dynamicColor = this[KEY_DYNAMIC_COLOR] ?: false,
        language = AppLanguage.fromLanguageTag(this[KEY_LANGUAGE_TAG]),
        defaultReadingTheme = this[KEY_DEFAULT_READING_THEME].toReadingTheme()
    )

    private fun String?.toThemeMode(): ThemeMode =
        ThemeMode.entries.firstOrNull { it.name == this } ?: ThemeMode.SYSTEM

    private fun String?.toReadingTheme(): ReadingTheme =
        ReadingTheme.entries.firstOrNull { it.name == this } ?: ReadingTheme.NORMAL

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val KEY_LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val KEY_DEFAULT_READING_THEME = stringPreferencesKey("default_reading_theme")
    }
}
