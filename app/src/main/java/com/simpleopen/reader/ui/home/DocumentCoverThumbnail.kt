package com.simpleopen.reader.ui.home

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simpleopen.reader.domain.model.DocumentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private object CoverThumbnailCache {
    private val maxCacheKb: Int =
        ((Runtime.getRuntime().maxMemory() / 1024L) / 32L).toInt().coerceIn(2048, 8192)

    private val lru = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    fun get(path: String): Bitmap? = synchronized(lru) {
        val bmp = lru.get(path)
        if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun put(path: String, bitmap: Bitmap) = synchronized(lru) {
        if (!bitmap.isRecycled) {
            lru.put(path, bitmap)
        }
    }
}

private fun decodeDownsampledThumbnail(path: String, reqWidth: Int = 320, reqHeight: Int = 440): Bitmap? {
    return runCatching {
        val file = File(path)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null

        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(file.absolutePath, boundsOptions)
        val srcW = boundsOptions.outWidth
        val srcH = boundsOptions.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var sampleSize = 1
        if (srcH > reqHeight || srcW > reqWidth) {
            val halfH = srcH / 2
            val halfW = srcW / 2
            while ((halfH / sampleSize) >= reqHeight && (halfW / sampleSize) >= reqWidth) {
                sampleSize *= 2
            }
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(file.absolutePath, decodeOptions)
    }.getOrNull()
}

private fun extractMonogram(displayName: String): String {
    val base = displayName
        .substringBeforeLast('.')
        .trim()
    val firstAlphaNum = base.firstOrNull { it.isLetterOrDigit() }
    return firstAlphaNum?.toString()?.uppercase(Locale.getDefault()) ?: "¶"
}

@Composable
fun DocumentCoverThumbnail(
    thumbnailPath: String?,
    displayName: String,
    docType: DocumentType,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(6.dp),
    monogramFontSize: TextUnit = 20.sp,
    insetPadding: Dp = 4.dp
) {
    val initialCached = remember(thumbnailPath) {
        thumbnailPath?.takeIf { it.isNotBlank() }?.let { CoverThumbnailCache.get(it)?.asImageBitmap() }
    }

    var loadedBitmap by remember(thumbnailPath) { mutableStateOf(initialCached) }
    LaunchedEffect(thumbnailPath) {
        val cleanPath = thumbnailPath?.takeIf { it.isNotBlank() }
        if (cleanPath == null) {
            loadedBitmap = null
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) {
            val file = File(cleanPath)
            if (!file.exists() || !file.isFile || file.length() <= 0L) {
                null
            } else {
                val versionedKey = "$cleanPath#${file.lastModified()}"
                CoverThumbnailCache.get(versionedKey) ?: decodeDownsampledThumbnail(cleanPath)?.also { bmp ->
                    CoverThumbnailCache.put(versionedKey, bmp)
                    CoverThumbnailCache.put(cleanPath, bmp)
                }
            }
        }
        loadedBitmap = decoded?.asImageBitmap()
    }

    val monogram = remember(displayName) { extractMonogram(displayName) }
    val borderStroke = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                color = when (docType) {
                    DocumentType.PDF -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                    DocumentType.MARKDOWN -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.50f)
                }
            )
            .border(borderStroke, shape),
        contentAlignment = Alignment.Center
    ) {
        val bitmap = loadedBitmap
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Editorial bookplate monogram fallback
            val accentInk = when (docType) {
                DocumentType.PDF -> MaterialTheme.colorScheme.primary
                DocumentType.MARKDOWN -> MaterialTheme.colorScheme.secondary
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(insetPadding)
                    .border(
                        width = 0.5.dp,
                        color = accentInk.copy(alpha = 0.24f),
                        shape = RoundedCornerShape(3.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = monogram,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Medium,
                        fontSize = monogramFontSize,
                        color = accentInk
                    )
                    Text(
                        text = if (docType == DocumentType.PDF) "PDF" else "MD",
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 8.sp,
                        letterSpacing = 0.8.sp,
                        color = accentInk.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}
