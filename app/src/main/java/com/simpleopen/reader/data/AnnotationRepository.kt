package com.simpleopen.reader.data

import android.content.Context
import com.simpleopen.reader.model.AnnotationColor
import com.simpleopen.reader.model.DocumentComment
import com.simpleopen.reader.model.DocumentFlag
import com.simpleopen.reader.model.DocumentHighlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class AnnotationRepository private constructor(
    private val dao: AnnotationDao
) {

    fun observeHighlights(documentUri: String): Flow<List<DocumentHighlight>> =
        dao.observeHighlights(documentUri).map { list -> list.map { it.toDomain() } }

    fun observeFlags(documentUri: String): Flow<List<DocumentFlag>> =
        dao.observeFlags(documentUri).map { list -> list.map { it.toDomain() } }

    fun observeComments(documentUri: String): Flow<List<DocumentComment>> =
        dao.observeComments(documentUri).map { list -> list.map { it.toDomain() } }

    suspend fun getHighlightsSnapshot(documentUri: String): List<DocumentHighlight> =
        withContext(Dispatchers.IO) {
            dao.getHighlightsForDocument(documentUri).map { it.toDomain() }
        }

    suspend fun getFlagsSnapshot(documentUri: String): List<DocumentFlag> =
        withContext(Dispatchers.IO) {
            dao.getFlagsForDocument(documentUri).map { it.toDomain() }
        }

    suspend fun getCommentsSnapshot(documentUri: String): List<DocumentComment> =
        withContext(Dispatchers.IO) {
            dao.getCommentsForDocument(documentUri).map { it.toDomain() }
        }

    suspend fun addHighlight(highlight: DocumentHighlight): Long =
        withContext(Dispatchers.IO) {
            dao.insertHighlight(HighlightEntity.fromDomain(highlight))
        }

    suspend fun updateHighlightColor(id: Long, color: AnnotationColor) {
        withContext(Dispatchers.IO) {
            dao.updateHighlightColor(id, color.name)
        }
    }

    suspend fun updateHighlightComment(id: Long, comment: String?) {
        withContext(Dispatchers.IO) {
            dao.updateHighlightComment(id, comment)
        }
    }

    suspend fun deleteHighlight(id: Long) {
        withContext(Dispatchers.IO) {
            dao.deleteHighlight(id)
        }
    }

    suspend fun addFlag(flag: DocumentFlag): Long =
        withContext(Dispatchers.IO) {
            dao.insertFlag(FlagEntity.fromDomain(flag))
        }

    suspend fun updateFlag(id: Long, label: String, color: AnnotationColor) {
        withContext(Dispatchers.IO) {
            dao.updateFlag(id, label, color.name)
        }
    }

    suspend fun deleteFlag(id: Long) {
        withContext(Dispatchers.IO) {
            dao.deleteFlag(id)
        }
    }

    suspend fun addComment(comment: DocumentComment): Long =
        withContext(Dispatchers.IO) {
            dao.insertComment(CommentEntity.fromDomain(comment))
        }

    suspend fun updateComment(id: Long, body: String) {
        withContext(Dispatchers.IO) {
            dao.updateComment(id, body)
        }
    }

    suspend fun deleteComment(id: Long) {
        withContext(Dispatchers.IO) {
            dao.deleteComment(id)
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: AnnotationRepository? = null

        fun getInstance(context: Context): AnnotationRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AnnotationRepository(
                    dao = SimpleReaderDatabase.getInstance(context.applicationContext).annotationDao()
                ).also { INSTANCE = it }
            }
        }
    }
}
