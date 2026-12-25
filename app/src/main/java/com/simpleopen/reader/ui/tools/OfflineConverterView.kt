package com.simpleopen.reader.ui.tools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.simpleopen.reader.engine.OfflineConverterEngine
import com.simpleopen.reader.engine.PageRangeParser
import com.simpleopen.reader.engine.PdfOrganizerEngine
import com.simpleopen.reader.domain.model.ImageExportFormat
import com.simpleopen.reader.domain.model.ImageToPdfFitMode
import kotlinx.coroutines.launch
import java.util.UUID

internal enum class ConverterKind {
    IMAGES,
    DOCX,
    MARKDOWN,
    TEXT
}

private enum class ConverterDirection {
    TO_PDF,
    FROM_PDF
}

private data class SelectedImageItem(
    val id: String,
    val uri: Uri,
    val displayName: String
)

private val ImagePickerMimes = arrayOf("image/png", "image/jpeg", "image/*")
private val DocxPickerMimes = arrayOf(
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/octet-stream",
    "*/*"
)
private val MarkdownPickerMimes = arrayOf(
    "text/markdown",
    "text/plain",
    "application/octet-stream",
    "*/*"
)
private val TextPickerMimes = arrayOf("text/plain", "*/*")
private const val DocxMimeType =
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

@Composable
internal fun OfflineConverterView(
    kind: ConverterKind,
    strings: ToolsStrings,
    onBack: () -> Unit,
    onOpenDocument: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val converterEngine = remember(context.applicationContext) {
        OfflineConverterEngine(context.applicationContext)
    }
    val organizerEngine = remember(context.applicationContext) {
        PdfOrganizerEngine(context.applicationContext)
    }

    DisposableEffect(organizerEngine) {
        onDispose { organizerEngine.close() }
    }

    var direction by remember(kind) { mutableStateOf(ConverterDirection.TO_PDF) }
    var isWorking by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successSummary by remember { mutableStateOf<String?>(null) }
    var successOpenUri by remember { mutableStateOf<Uri?>(null) }

    // Images -> PDF state
    var selectedImages by remember(kind) { mutableStateOf<List<SelectedImageItem>>(emptyList()) }
    var fitMode by remember(kind) { mutableStateOf(ImageToPdfFitMode.A4_FIT) }

    // PDF -> Images state
    var exportImageFormat by remember(kind) { mutableStateOf(ImageExportFormat.PNG) }
    var pdfImagesRangeInput by remember(kind) { mutableStateOf("") }

    // Single source file state (for PDF -> Images, Docx, Markdown, Text)
    var singleSourceUri by remember(kind, direction) { mutableStateOf<Uri?>(null) }
    var singleSourceName by remember(kind, direction) { mutableStateOf("") }
    var singleSourcePdfPages by remember(kind, direction) { mutableIntStateOf(0) }

    val title = when (kind) {
        ConverterKind.IMAGES -> strings.toolImagesTitle
        ConverterKind.DOCX -> strings.toolDocxTitle
        ConverterKind.MARKDOWN -> strings.toolMarkdownTitle
        ConverterKind.TEXT -> strings.toolTextTitle
    }

    val parsedImageExportRange = remember(pdfImagesRangeInput, singleSourcePdfPages) {
        if (pdfImagesRangeInput.isBlank() || singleSourcePdfPages <= 0) {
            null
        } else {
            PageRangeParser.parse(pdfImagesRangeInput, singleSourcePdfPages)
        }
    }

    val resetFeedback = {
        errorMessage = null
        successSummary = null
        successOpenUri = null
    }

    // Launchers
    val pickImagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            resetFeedback()
            val added = uris.map { uri ->
                SelectedImageItem(
                    id = UUID.randomUUID().toString(),
                    uri = uri,
                    displayName = resolveDisplayName(context, uri)
                )
            }
            selectedImages = selectedImages + added
        }
    }

    val pickSingleSourceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            resetFeedback()
            singleSourceUri = uri
            singleSourceName = resolveDisplayName(context, uri)
            if (direction == ConverterDirection.FROM_PDF) {
                coroutineScope.launch {
                    singleSourcePdfPages = organizerEngine.inspectPdfPageCount(uri).getOrDefault(0)
                }
            } else {
                singleSourcePdfPages = 0
            }
        }
    }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { targetPdfUri: Uri? ->
        if (targetPdfUri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isWorking = true
            resetFeedback()
            try {
                val result = when (kind) {
                    ConverterKind.IMAGES -> converterEngine.imagesToPdf(
                        imageUris = selectedImages.map { it.uri },
                        targetPdfUri = targetPdfUri,
                        fitMode = fitMode
                    )
                    ConverterKind.DOCX -> {
                        val src = singleSourceUri ?: return@launch
                        converterEngine.docxToPdf(src, targetPdfUri)
                    }
                    ConverterKind.MARKDOWN -> {
                        val src = singleSourceUri ?: return@launch
                        converterEngine.markdownToPdf(src, targetPdfUri)
                    }
                    ConverterKind.TEXT -> {
                        val src = singleSourceUri ?: return@launch
                        converterEngine.textToPdf(src, targetPdfUri)
                    }
                }
                result.fold(
                    onSuccess = { conv ->
                        successSummary = conv.summaryDetail.ifBlank {
                            strings.formatSavedPagesSummary(conv.outputCount)
                        }
                        successOpenUri = conv.outputUri ?: targetPdfUri
                    },
                    onFailure = { err ->
                        errorMessage = err.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: strings.genericError
                    }
                )
            } finally {
                isWorking = false
            }
        }
    }

    val createDocxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(DocxMimeType)
    ) { targetUri: Uri? ->
        val src = singleSourceUri ?: return@rememberLauncherForActivityResult
        if (targetUri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isWorking = true
            resetFeedback()
            try {
                converterEngine.pdfToDocx(src, targetUri).fold(
                    onSuccess = { conv ->
                        successSummary = conv.summaryDetail.ifBlank {
                            strings.formatPageCount(conv.outputCount)
                        }
                        successOpenUri = null
                    },
                    onFailure = { err ->
                        errorMessage = err.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: strings.genericError
                    }
                )
            } finally {
                isWorking = false
            }
        }
    }

    val createMarkdownLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { targetUri: Uri? ->
        val src = singleSourceUri ?: return@rememberLauncherForActivityResult
        if (targetUri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isWorking = true
            resetFeedback()
            try {
                converterEngine.pdfToMarkdown(src, targetUri).fold(
                    onSuccess = { conv ->
                        successSummary = conv.summaryDetail.ifBlank {
                            strings.formatPageCount(conv.outputCount)
                        }
                        // Simple Reader natively opens Markdown!
                        successOpenUri = conv.outputUri ?: targetUri
                    },
                    onFailure = { err ->
                        errorMessage = err.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: strings.genericError
                    }
                )
            } finally {
                isWorking = false
            }
        }
    }

    val createTextLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { targetUri: Uri? ->
        val src = singleSourceUri ?: return@rememberLauncherForActivityResult
        if (targetUri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isWorking = true
            resetFeedback()
            try {
                converterEngine.pdfToText(src, targetUri).fold(
                    onSuccess = { conv ->
                        successSummary = conv.summaryDetail.ifBlank {
                            strings.formatPageCount(conv.outputCount)
                        }
                        successOpenUri = null
                    },
                    onFailure = { err ->
                        errorMessage = err.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: strings.genericError
                    }
                )
            } finally {
                isWorking = false
            }
        }
    }

    val pickOutputTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        val src = singleSourceUri ?: return@rememberLauncherForActivityResult
        if (treeUri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isWorking = true
            resetFeedback()
            try {
                val indices: List<Int>? = if (pdfImagesRangeInput.isBlank()) {
                    null
                } else {
                    PageRangeParser.parse(pdfImagesRangeInput, singleSourcePdfPages)
                        .getOrElse { err ->
                            errorMessage = err.localizedMessage ?: strings.invalidRangeError
                            return@launch
                        }
                }
                val baseName = stripFileExtension(singleSourceName.ifBlank { "Document" })
                converterEngine.pdfToImages(
                    sourcePdfUri = src,
                    targetTreeUri = treeUri,
                    pageIndices = indices,
                    format = exportImageFormat,
                    baseName = baseName
                ).fold(
                    onSuccess = { conv ->
                        successSummary = strings.formatExportedImagesSummary(
                            count = conv.outputCount,
                            extension = exportImageFormat.extension
                        )
                        successOpenUri = null
                    },
                    onFailure = { err ->
                        errorMessage = err.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: strings.genericError
                    }
                )
            } finally {
                isWorking = false
            }
        }
    }

    val canRunPrimaryAction = when {
        isWorking -> false
        kind == ConverterKind.IMAGES && direction == ConverterDirection.TO_PDF -> selectedImages.isNotEmpty()
        kind == ConverterKind.IMAGES && direction == ConverterDirection.FROM_PDF -> {
            singleSourceUri != null && (pdfImagesRangeInput.isBlank() || parsedImageExportRange?.isSuccess == true)
        }
        else -> singleSourceUri != null
    }

    val primaryActionLabel = when {
        kind == ConverterKind.IMAGES && direction == ConverterDirection.TO_PDF -> strings.convertSavePdfButton
        kind == ConverterKind.IMAGES && direction == ConverterDirection.FROM_PDF -> strings.pdfToImagesExportButton
        direction == ConverterDirection.TO_PDF -> strings.convertToPdfAction
        kind == ConverterKind.DOCX -> strings.exportDocxButton
        kind == ConverterKind.MARKDOWN -> strings.exportMarkdownButton
        else -> strings.exportTextButton
    }

    val onPrimaryAction: () -> Unit = {
        val baseName = stripFileExtension(singleSourceName.ifBlank { "Converted" })
        when {
            kind == ConverterKind.IMAGES && direction == ConverterDirection.TO_PDF -> {
                createPdfLauncher.launch("Images-Document.pdf")
            }
            kind == ConverterKind.IMAGES && direction == ConverterDirection.FROM_PDF -> {
                pickOutputTreeLauncher.launch(null)
            }
            direction == ConverterDirection.TO_PDF -> {
                createPdfLauncher.launch("$baseName.pdf")
            }
            kind == ConverterKind.DOCX -> {
                createDocxLauncher.launch("$baseName.docx")
            }
            kind == ConverterKind.MARKDOWN -> {
                createMarkdownLauncher.launch("$baseName.md")
            }
            kind == ConverterKind.TEXT -> {
                createTextLauncher.launch("$baseName.txt")
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ToolSubHeader(
            title = title,
            subtitle = strings.savedCopyNote,
            backContentDescription = strings.backContentDesc,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Direction toggle
            item(key = "direction_toggle") {
                EditorialSegmentedToggle(
                    leftLabel = strings.directionToPdf,
                    rightLabel = strings.directionFromPdf,
                    isLeftSelected = direction == ConverterDirection.TO_PDF,
                    onSelectLeft = {
                        if (!isWorking && direction != ConverterDirection.TO_PDF) {
                            direction = ConverterDirection.TO_PDF
                            resetFeedback()
                        }
                    },
                    onSelectRight = {
                        if (!isWorking && direction != ConverterDirection.FROM_PDF) {
                            direction = ConverterDirection.FROM_PDF
                            resetFeedback()
                        }
                    }
                )
            }

            // Quiet honest layout note for Word (.docx)
            if (kind == ConverterKind.DOCX) {
                item(key = "docx_note") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = strings.toolDocxNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (isWorking) {
                item(key = "working_banner") {
                    ToolProgressBanner(message = strings.convertingStatus)
                }
            }

            errorMessage?.let { err ->
                item(key = "error_banner") {
                    ToolErrorBanner(
                        message = err,
                        onDismiss = { errorMessage = null }
                    )
                }
            }

            successSummary?.let { summary ->
                item(key = "success_card") {
                    ToolSuccessCard(
                        title = strings.conversionSuccessTitle,
                        summary = summary,
                        savedUri = successOpenUri,
                        openInReaderLabel = strings.openInReader,
                        doneLabel = strings.doneAction,
                        onOpenInReader = if (successOpenUri != null) onOpenDocument else null,
                        onDismiss = {
                            successSummary = null
                            successOpenUri = null
                        }
                    )
                }
            }

            // Mode-specific body
            if (kind == ConverterKind.IMAGES && direction == ConverterDirection.TO_PDF) {
                item(key = "images_controls") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { pickImagesLauncher.launch(ImagePickerMimes) },
                                enabled = !isWorking,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AddPhotoAlternate,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.imagesAddButton,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            if (selectedImages.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        selectedImages = emptyList()
                                        resetFeedback()
                                    },
                                    enabled = !isWorking,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = strings.clearAction,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }

                        ToolsSectionLabel(text = strings.imagesFitModeLabel)
                        EditorialSegmentedToggle(
                            leftLabel = strings.fitModeA4,
                            rightLabel = strings.fitModeOriginal,
                            isLeftSelected = fitMode == ImageToPdfFitMode.A4_FIT,
                            onSelectLeft = { fitMode = ImageToPdfFitMode.A4_FIT },
                            onSelectRight = { fitMode = ImageToPdfFitMode.ORIGINAL_SIZE }
                        )
                    }
                }

                if (selectedImages.isEmpty()) {
                    item(key = "images_empty") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Image,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = strings.imagesEmptyTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = strings.imagesEmptyBody,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    item(key = "images_count") {
                        ToolsSectionLabel(text = strings.formatImageCount(selectedImages.size))
                    }

                    itemsIndexed(
                        items = selectedImages,
                        key = { _, item -> item.id }
                    ) { index, item ->
                        SelectedImageRow(
                            orderNumber = index + 1,
                            item = item,
                            canMoveUp = index > 0 && !isWorking,
                            canMoveDown = index < selectedImages.lastIndex && !isWorking,
                            enabled = !isWorking,
                            strings = strings,
                            onMoveUp = {
                                if (index > 0) {
                                    val mutable = selectedImages.toMutableList()
                                    val moved = mutable.removeAt(index)
                                    mutable.add(index - 1, moved)
                                    selectedImages = mutable
                                }
                            },
                            onMoveDown = {
                                if (index < selectedImages.lastIndex) {
                                    val mutable = selectedImages.toMutableList()
                                    val moved = mutable.removeAt(index)
                                    mutable.add(index + 1, moved)
                                    selectedImages = mutable
                                }
                            },
                            onRemove = {
                                selectedImages = selectedImages.filterNot { it.id == item.id }
                            }
                        )
                    }
                }
            } else {
                // Single-file picker card (PDF -> Images, or Docx/Markdown/Text <-> PDF)
                item(key = "single_file_card") {
                    val pickButtonLabel = when {
                        direction == ConverterDirection.FROM_PDF -> {
                            if (singleSourceUri == null) strings.choosePdf else strings.changePdf
                        }
                        kind == ConverterKind.DOCX -> strings.pickDocxButton
                        kind == ConverterKind.MARKDOWN -> strings.pickMarkdownButton
                        else -> strings.pickTextButton
                    }
                    val pickMimes = when {
                        direction == ConverterDirection.FROM_PDF -> arrayOf("application/pdf")
                        kind == ConverterKind.DOCX -> DocxPickerMimes
                        kind == ConverterKind.MARKDOWN -> MarkdownPickerMimes
                        else -> TextPickerMimes
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ToolsSectionLabel(text = strings.pickSourceFileLabel)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = if (singleSourceUri != null) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(24.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (singleSourceUri != null) {
                                            singleSourceName
                                        } else {
                                            strings.noFileSelected
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (singleSourceUri != null && singleSourcePdfPages > 0) {
                                        Text(
                                            text = strings.formatPageCount(singleSourcePdfPages),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = { pickSingleSourceLauncher.launch(pickMimes) },
                                enabled = !isWorking,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FileOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = pickButtonLabel,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }

                // Extra options for PDF -> Images
                if (kind == ConverterKind.IMAGES && direction == ConverterDirection.FROM_PDF) {
                    item(key = "pdf_to_images_options") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ToolsSectionLabel(text = strings.pdfToImagesFormatLabel)
                                EditorialSegmentedToggle(
                                    leftLabel = "PNG",
                                    rightLabel = "JPG",
                                    isLeftSelected = exportImageFormat == ImageExportFormat.PNG,
                                    onSelectLeft = { exportImageFormat = ImageExportFormat.PNG },
                                    onSelectRight = { exportImageFormat = ImageExportFormat.JPG }
                                )

                                OutlinedTextField(
                                    value = pdfImagesRangeInput,
                                    onValueChange = { pdfImagesRangeInput = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    enabled = singleSourceUri != null && !isWorking,
                                    label = {
                                        Text(
                                            text = strings.pdfToImagesRangeLabel,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    placeholder = {
                                        Text(
                                            text = strings.pdfToImagesAllPagesPlaceholder,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    },
                                    isError = parsedImageExportRange?.isFailure == true,
                                    supportingText = {
                                        when {
                                            parsedImageExportRange?.isSuccess == true -> {
                                                Text(
                                                    text = strings.formatRangeValidSummary(
                                                        parsedImageExportRange.getOrNull()?.size ?: 0
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            parsedImageExportRange?.isFailure == true -> {
                                                Text(
                                                    text = strings.invalidRangeError,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom primary action bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Button(
                    onClick = onPrimaryAction,
                    enabled = canRunPrimaryAction,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = if (kind == ConverterKind.IMAGES && direction == ConverterDirection.FROM_PDF) {
                            Icons.Outlined.FolderOpen
                        } else {
                            Icons.Outlined.SwapHoriz
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = primaryActionLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedImageRow(
    orderNumber: Int,
    item: SelectedImageItem,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    enabled: Boolean,
    strings: ToolsStrings,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = orderNumber.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onMoveUp,
                enabled = canMoveUp,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ArrowUpward,
                    contentDescription = strings.moveUpAction,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onMoveDown,
                enabled = canMoveDown,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ArrowDownward,
                    contentDescription = strings.moveDownAction,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onRemove,
                enabled = enabled,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = strings.removeAction,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
