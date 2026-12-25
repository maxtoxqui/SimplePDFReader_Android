package com.simpleopen.reader.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.simpleopen.reader.data.AnnotationDao
import com.simpleopen.reader.data.RecentDocumentDao
import com.simpleopen.reader.data.SimpleReaderDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "simple_reader_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideSettingsDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.settingsDataStore

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): SimpleReaderDatabase =
        SimpleReaderDatabase.build(context)

    @Provides
    fun provideRecentDocumentDao(database: SimpleReaderDatabase): RecentDocumentDao =
        database.recentDocumentDao()

    @Provides
    fun provideAnnotationDao(database: SimpleReaderDatabase): AnnotationDao =
        database.annotationDao()
}
