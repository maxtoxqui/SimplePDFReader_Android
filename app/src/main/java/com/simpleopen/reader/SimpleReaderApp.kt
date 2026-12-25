package com.simpleopen.reader

import android.app.Application
import com.simpleopen.reader.data.SettingsRepository
import com.simpleopen.reader.simpleopen.i18n.LocaleManager
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class SimpleReaderApp : Application() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        applyPersistedLanguage()
    }

    /**
     * Re-applies the language saved in DataStore. This also warms the DataStore snapshot so later
     * synchronous reads are served from memory. Only applied when it differs from the current
     * per-app locale, to avoid needless activity recreation.
     */
    private fun applyPersistedLanguage() {
        val saved = settingsRepository.languageBlocking()
        if (saved != LocaleManager.getCurrentLanguage()) {
            LocaleManager.applyLanguage(saved)
        }
    }
}
