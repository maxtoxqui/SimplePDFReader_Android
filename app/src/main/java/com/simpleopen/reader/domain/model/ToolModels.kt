package com.simpleopen.reader.domain.model

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class MergeSourceItem(
    val id: String,
    val uri: Uri,
    val displayName: String,
    val pageCount: Int
)

@Immutable
data class OrganizerPageItem(
    val uid: String,
    val originalPageIndex: Int, // 0-based index in source PDF
    val rotationDegrees: Int = 0, // 0, 90, 180, 270
    val isSelected: Boolean = false
)

enum class ImageExportFormat(val extension: String, val mimeType: String) {
    PNG("png", "image/png"),
    JPG("jpg", "image/jpeg")
}

enum class ImageToPdfFitMode {
    A4_FIT,
    ORIGINAL_SIZE
}

@Immutable
data class ConversionResult(
    val outputUri: Uri?,
    val outputCount: Int,
    val summaryDetail: String
)
