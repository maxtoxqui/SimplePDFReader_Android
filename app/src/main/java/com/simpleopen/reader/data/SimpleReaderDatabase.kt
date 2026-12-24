package com.simpleopen.reader.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        RecentDocumentEntity::class,
        HighlightEntity::class,
        FlagEntity::class,
        CommentEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class SimpleReaderDatabase : RoomDatabase() {

    abstract fun recentDocumentDao(): RecentDocumentDao
    abstract fun annotationDao(): AnnotationDao

    companion object {
        private const val DB_NAME = "simple_reader.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `document_highlights` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `document_uri` TEXT NOT NULL,
                        `page_index` INTEGER NOT NULL,
                        `kind` TEXT NOT NULL,
                        `color` TEXT NOT NULL,
                        `quoted_text` TEXT NOT NULL,
                        `rects_json` TEXT NOT NULL,
                        `freehand_path_json` TEXT NOT NULL,
                        `stroke_width_ratio` REAL NOT NULL,
                        `start_char_offset` INTEGER NOT NULL,
                        `end_char_offset` INTEGER NOT NULL,
                        `comment` TEXT,
                        `created_at_epoch_ms` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_document_highlights_document_uri` ON `document_highlights` (`document_uri`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `document_flags` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `document_uri` TEXT NOT NULL,
                        `page_index` INTEGER NOT NULL,
                        `label` TEXT NOT NULL,
                        `color` TEXT NOT NULL,
                        `excerpt` TEXT NOT NULL,
                        `created_at_epoch_ms` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_document_flags_document_uri` ON `document_flags` (`document_uri`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `document_comments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `document_uri` TEXT NOT NULL,
                        `page_index` INTEGER NOT NULL,
                        `highlight_id` INTEGER,
                        `body` TEXT NOT NULL,
                        `excerpt` TEXT NOT NULL,
                        `created_at_epoch_ms` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_document_comments_document_uri` ON `document_comments` (`document_uri`)"
                )
            }
        }

        @Volatile
        private var INSTANCE: SimpleReaderDatabase? = null

        fun getInstance(context: Context): SimpleReaderDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SimpleReaderDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
