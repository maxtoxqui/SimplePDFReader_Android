package com.simpleopen.reader.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RecentDocumentDao {

    @Query("SELECT * FROM recent_documents ORDER BY isPinned DESC, lastOpenedEpochMs DESC")
    fun observeAll(): Flow<List<RecentDocumentEntity>>

    @Query("SELECT * FROM recent_documents WHERE uriString = :uriString LIMIT 1")
    suspend fun getByUri(uriString: String): RecentDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecentDocumentEntity)

    @Query(
        """
        UPDATE recent_documents
        SET pageCount = :pageCount,
            lastPage = :lastPage,
            progressPercent = :progressPercent,
            zoomScale = :zoomScale,
            fitMode = :fitMode,
            scrollMode = :scrollMode,
            readingTheme = :readingTheme,
            isReflowMode = :isReflowMode,
            reflowFontScale = :reflowFontScale,
            horizontalLock = :horizontalLock
        WHERE uriString = :uriString
        """
    )
    suspend fun updateReadingState(
        uriString: String,
        pageCount: Int,
        lastPage: Int,
        progressPercent: Int,
        zoomScale: Float,
        fitMode: String,
        scrollMode: String,
        readingTheme: String,
        isReflowMode: Boolean,
        reflowFontScale: Float,
        horizontalLock: Boolean
    )

    @Query("UPDATE recent_documents SET isPinned = NOT isPinned WHERE uriString = :uriString")
    suspend fun togglePin(uriString: String)

    @Query("DELETE FROM recent_documents WHERE uriString = :uriString")
    suspend fun deleteByUri(uriString: String)
}
