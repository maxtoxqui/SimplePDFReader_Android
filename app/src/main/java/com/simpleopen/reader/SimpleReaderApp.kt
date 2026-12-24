package com.simpleopen.reader

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class SimpleReaderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
    }
}
