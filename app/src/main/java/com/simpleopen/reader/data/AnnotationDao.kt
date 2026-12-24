package com.simpleopen.reader.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AnnotationDao {

    @Query("SELECT * FROM document_highlights WHERE document_uri = :documentUri ORDER BY page_index ASC, created_at_epoch_ms ASC")
    fun observeHighlights(documentUri: String): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM document_flags WHERE document_uri = :documentUri ORDER BY page_index ASC, created_at_epoch_ms ASC")
    fun observeFlags(documentUri: String): Flow<List<FlagEntity>>

    @Query("SELECT * FROM document_comments WHERE document_uri = :documentUri ORDER BY page_index ASC, created_at_epoch_ms ASC")
    fun observeComments(documentUri: String): Flow<List<CommentEntity>>

    @Query("SELECT * FROM document_highlights WHERE document_uri = :documentUri ORDER BY page_index ASC, created_at_epoch_ms ASC")
    suspend fun getHighlightsForDocument(documentUri: String): List<HighlightEntity>

    @Query("SELECT * FROM document_flags WHERE document_uri = :documentUri ORDER BY page_index ASC, created_at_epoch_ms ASC")
    suspend fun getFlagsForDocument(documentUri: String): List<FlagEntity>

    @Query("SELECT * FROM document_comments WHERE document_uri = :documentUri ORDER BY page_index ASC, created_at_epoch_ms ASC")
    suspend fun getCommentsForDocument(documentUri: String): List<CommentEntity>

    @Query("SELECT * FROM document_highlights ORDER BY document_uri ASC, page_index ASC, created_at_epoch_ms ASC")
    suspend fun getAllHighlights(): List<HighlightEntity>

    @Query("SELECT * FROM document_flags ORDER BY document_uri ASC, page_index ASC, created_at_epoch_ms ASC")
    suspend fun getAllFlags(): List<FlagEntity>

    @Query("SELECT * FROM document_comments ORDER BY document_uri ASC, page_index ASC, created_at_epoch_ms ASC")
    suspend fun getAllComments(): List<CommentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHighlight(entity: HighlightEntity): Long

    @Query("UPDATE document_highlights SET color = :color WHERE id = :id")
    suspend fun updateHighlightColor(id: Long, color: String)

    @Query("UPDATE document_highlights SET comment = :comment WHERE id = :id")
    suspend fun updateHighlightComment(id: Long, comment: String?)

    @Query("DELETE FROM document_highlights WHERE id = :id")
    suspend fun deleteHighlight(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFlag(entity: FlagEntity): Long

    @Query("UPDATE document_flags SET label = :label, color = :color WHERE id = :id")
    suspend fun updateFlag(id: Long, label: String, color: String)

    @Query("DELETE FROM document_flags WHERE id = :id")
    suspend fun deleteFlag(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComment(entity: CommentEntity): Long

    @Query("UPDATE document_comments SET body = :body WHERE id = :id")
    suspend fun updateComment(id: Long, body: String)

    @Query("DELETE FROM document_comments WHERE id = :id")
    suspend fun deleteComment(id: Long)
}
