package com.simplepdf.reader.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [RecentDocumentEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SimplePdfDatabase : RoomDatabase() {

    abstract fun recentDocumentDao(): RecentDocumentDao

    companion object {
        private const val DB_NAME = "simple_pdf.db"

        @Volatile
        private var INSTANCE: SimplePdfDatabase? = null

        fun getInstance(context: Context): SimplePdfDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SimplePdfDatabase::class.java,
                    DB_NAME
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
