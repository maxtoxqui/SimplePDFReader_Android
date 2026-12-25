package com.simpleopen.reader.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.simpleopen.reader.domain.model.DocumentType
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import kotlin.math.roundToInt

internal object ThumbnailGenerator {

    private const val COVER_WIDTH = 360
    private const val COVER_HEIGHT = 480

    data class Result(
        val thumbnailPath: String?,
        val detectedPageCount: Int
    )

    fun thumbnailFileForUri(context: Context, uriString: String): File {
        val dir = File(context.filesDir, "thumbnails")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val sha256 = sha256Hex(uriString)
        return File(dir, "$sha256.jpg")
    }

    fun generateIfNeeded(
        context: Context,
        uri: Uri,
        displayName: String,
        docType: DocumentType
    ): Result {
        val thumbFile = thumbnailFileForUri(context, uri.toString())
        val alreadyExists = thumbFile.exists() && thumbFile.length() > 0L

        return when (docType) {
            DocumentType.PDF -> generatePdfThumbnail(context, uri, displayName, thumbFile, alreadyExists)
            DocumentType.MARKDOWN -> {
                if (!alreadyExists) {
                    runCatching {
                        val excerpt = readMarkdownExcerpt(context, uri)
                        val cleanTitle = displayName
                            .substringBeforeLast('.')
                            .ifBlank { displayName }
                        val bmp = renderEditorialCover(
                            badge = "MARKDOWN",
                            title = cleanTitle,
                            excerpt = excerpt,
                            spineColor = Color.parseColor("#8C6D46") // Antique bronze
                        )
                        saveJpeg(bmp, thumbFile, 88)
                        bmp.recycle()
                    }
                }
                Result(
                    thumbnailPath = thumbFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath,
                    detectedPageCount = 0
                )
            }
        }
    }

    private fun generatePdfThumbnail(
        context: Context,
        uri: Uri,
        displayName: String,
        thumbFile: File,
        alreadyExists: Boolean
    ): Result {
        var tempCopy: File? = null
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        var isLocked = false
        var pageCount = 0

        try {
            pfd = openSeekableDescriptor(context, uri) { createdTemp ->
                tempCopy = createdTemp
            }
            if (pfd != null) {
                renderer = PdfRenderer(pfd)
                pageCount = renderer.pageCount
                if (!alreadyExists && pageCount > 0) {
                    val page = renderer.openPage(0)
                    try {
                        val srcW = page.width.coerceAtLeast(1)
                        val srcH = page.height.coerceAtLeast(1)
                        val targetW = COVER_WIDTH
                        val targetH = (targetW * (srcH.toFloat() / srcW.toFloat()))
                            .roundToInt()
                            .coerceIn(240, 640)

                        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        try {
                            Canvas(bitmap).drawColor(Color.WHITE)
                            page.render(
                                bitmap,
                                null,
                                null,
                                PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                            )
                            saveJpeg(bitmap, thumbFile, 85)
                        } finally {
                            bitmap.recycle()
                        }
                    } finally {
                        page.close()
                    }
                }
            }
        } catch (_: SecurityException) {
            isLocked = true
        } catch (_: Throwable) {
            // Fall through to editorial cover fallback
        } finally {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
            runCatching { tempCopy?.delete() }
        }

        if (!thumbFile.exists() || thumbFile.length() == 0L) {
            runCatching {
                val cleanTitle = displayName
                    .substringBeforeLast('.')
                    .ifBlank { displayName }
                val badge = if (isLocked) "PDF  •  PROTECTED" else "PDF DOCUMENT"
                val subtitle = if (isLocked) {
                    "Password-protected document"
                } else {
                    "Portable Document Format"
                }
                val bmp = renderEditorialCover(
                    badge = badge,
                    title = cleanTitle,
                    excerpt = subtitle,
                    spineColor = Color.parseColor("#2C3E50") // Slate-navy
                )
                saveJpeg(bmp, thumbFile, 88)
                bmp.recycle()
            }
        }

        return Result(
            thumbnailPath = thumbFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath,
            detectedPageCount = pageCount
        )
    }

    private fun openSeekableDescriptor(
        context: Context,
        uri: Uri,
        onTempCreated: (File) -> Unit
    ): ParcelFileDescriptor? {
        if (uri.scheme == "file") {
            val path = uri.path ?: return null
            val file = File(path)
            if (file.exists()) {
                return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            }
        }
        val direct = runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")
        }.getOrNull()
        if (direct != null) {
            return direct
        }
        // Fallback for stream-only content providers
        val stream = openInputStream(context, uri) ?: return null
        val temp = File.createTempFile("thumb_src_", ".pdf", context.cacheDir)
        onTempCreated(temp)
        stream.use { input ->
            FileOutputStream(temp).use { output ->
                input.copyTo(output)
            }
        }
        return ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun openInputStream(context: Context, uri: Uri): InputStream? {
        return runCatching {
            if (uri.scheme == "file" && uri.path != null) {
                File(uri.path!!).inputStream()
            } else {
                context.contentResolver.openInputStream(uri)
            }
        }.getOrNull()
    }

    private fun readMarkdownExcerpt(context: Context, uri: Uri): String {
        val raw = runCatching {
            openInputStream(context, uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                val buffer = CharArray(800)
                val read = reader.read(buffer)
                if (read > 0) String(buffer, 0, read) else ""
            } ?: ""
        }.getOrDefault("")

        if (raw.isBlank()) return ""

        return raw
            .removePrefix("\uFEFF")
            .lineSequence()
            .map { line ->
                line.trim()
                    .removePrefix(">")
                    .replace(Regex("^#{1,6}\\s+"), "")
                    .replace(Regex("^[-*+]\\s+"), "")
                    .replace(Regex("^\\d+[.)]\\s+"), "")
                    .replace("`", "")
                    .replace("**", "")
                    .replace("__", "")
                    .trim()
            }
            .filter { it.isNotBlank() && !it.startsWith("```") && !it.matches(Regex("^[-*_\\s|]+$")) }
            .take(6)
            .joinToString(" ")
            .take(240)
    }

    private fun renderEditorialCover(
        badge: String,
        title: String,
        excerpt: String,
        spineColor: Int
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(COVER_WIDTH, COVER_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val paperBg = Color.parseColor("#FAF8F5")
        val innerSurface = Color.parseColor("#F3EFEA")
        val borderHairline = Color.parseColor("#E2DDD5")
        val primaryInk = Color.parseColor("#191816")
        val secondaryInk = Color.parseColor("#5C5852")
        val bronzeRule = Color.parseColor("#8C6D46")

        // Paper background
        canvas.drawColor(paperBg)

        // Subtle inner inset card
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.FILL
        paint.color = innerSurface
        canvas.drawRect(RectF(20f, 18f, COVER_WIDTH - 18f, COVER_HEIGHT - 18f), paint)

        // Left book-spine accent
        paint.color = spineColor
        canvas.drawRect(0f, 0f, 14f, COVER_HEIGHT.toFloat(), paint)

        // Hairline frame
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = borderHairline
        canvas.drawRect(RectF(20f, 18f, COVER_WIDTH - 18f, COVER_HEIGHT - 18f), paint)

        val contentLeft = 40f
        val contentWidth = (COVER_WIDTH - 76).coerceAtLeast(100)

        // Uppercase tracking label
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryInk
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.14f
        }
        canvas.drawText(badge, contentLeft, 64f, badgePaint)

        // Serif title (up to 3 lines)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryInk
            textSize = 30f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val safeTitle = title.ifBlank { "Untitled" }
        val titleLayout = StaticLayout.Builder
            .obtain(safeTitle, 0, safeTitle.length, titlePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.12f)
            .setMaxLines(3)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

        canvas.save()
        canvas.translate(contentLeft, 92f)
        titleLayout.draw(canvas)
        canvas.restore()

        val dividerY = 92f + titleLayout.height + 24f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = bronzeRule
        canvas.drawLine(contentLeft, dividerY, contentLeft + 56f, dividerY, paint)

        if (excerpt.isNotBlank()) {
            val excerptPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = secondaryInk
                textSize = 18.5f
                typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
            }
            val excerptLayout = StaticLayout.Builder
                .obtain(excerpt, 0, excerpt.length, excerptPaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(3f, 1.22f)
                .setMaxLines(7)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()

            canvas.save()
            canvas.translate(contentLeft, dividerY + 22f)
            excerptLayout.draw(canvas)
            canvas.restore()
        }

        return bitmap
    }

    private fun saveJpeg(bitmap: Bitmap, targetFile: File, quality: Int) {
        targetFile.parentFile?.mkdirs()
        FileOutputStream(targetFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            out.flush()
        }
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }
}
