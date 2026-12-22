package com.simplepdf.reader.ui.tools

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.simplepdf.reader.engine.PageRangeParser
import com.simplepdf.reader.engine.PdfOrganizerEngine
import com.simplepdf.reader.model.OrganizerPageItem
import kotlinx.coroutines.launch

private enum class OrganizerSaveKind {
    ORGANIZED,
    SPLIT_RANGE,
    EXTRACT_SELECTED
}

@Composable
internal fun PdfOrganizerView(
    strings: ToolsStrings,
    onBack: () -> Unit,
    onOpenDocument: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val organizerEngine = remember(context.applicationContext) {
        PdfOrganizerEngine(context.applicationContext)
    }

    DisposableEffect(organizerEngine) {
        onDispose { organizerEngine.close() }
    }

    var sourceUri by remember { mutableStateOf<Uri?>(null) }
    var sourceName by remember { mutableStateOf("") }
    var totalSourcePages by remember { mutableStateOf(0) }
    var pages by remember { mutableStateOf<List<OrganizerPageItem>>(emptyList()) }
    val thumbnailCache = remember { mutableStateMapOf<Int, Bitmap?>() }

    var splitRangeInput by remember { mutableStateOf("") }
    var isLoadingDoc by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var savedUri by remember { mutableStateOf<Uri?>(null) }
    var savedTitle by remember { mutableStateOf("") }
    var savedSummary by remember { mutableStateOf("") }
    var pendingSaveKind by remember { mutableStateOf<OrganizerSaveKind?>(null) }

    val selectedCount = pages.count { it.isSelected }
    val singleSelectedIndex = if (selectedCount == 1) {
        pages.indexOfFirst { it.isSelected }
    } else {
        -1
    }

    val parsedSplitRange = remember(splitRangeInput, totalSourcePages) {
        if (splitRangeInput.isBlank() || totalSourcePages <= 0) {
            null
        } else {
            PageRangeParser.parse(splitRangeInput, totalSourcePages)
        }
    }

    val pickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                isLoadingDoc = true
                errorMessage = null
                savedUri = null
                thumbnailCache.clear()
                try {
                    val countResult = organizerEngine.inspectPdfPageCount(uri)
                    countResult.fold(
                        onSuccess = { count ->
                            sourceUri = uri
                            sourceName = resolveDisplayName(context, uri)
                            totalSourcePages = count
                            splitRangeInput = ""
                            pages = List(count) { idx ->
                                OrganizerPageItem(
                                    uid = "${uri}_$idx",
                                    originalPageIndex = idx,
                                    rotationDegrees = 0,
                                    isSelected = false
                                )
                            }
                        },
                        onFailure = { err ->
                            errorMessage = err.localizedMessage?.takeIf { it.isNotBlank() }
                                ?: strings.genericError
                        }
                    )
                } finally {
                    isLoadingDoc = false
                }
            }
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { targetUri: Uri? ->
        val activeSource = sourceUri
        val kind = pendingSaveKind
        pendingSaveKind = null
        if (targetUri != null && activeSource != null && kind != null) {
            coroutineScope.launch {
                isSaving = true
                errorMessage = null
                savedUri = null
                try {
                    val result = when (kind) {
                        OrganizerSaveKind.ORGANIZED -> {
                            organizerEngine.saveOrganizedPdf(
                                sourceUri = activeSource,
                                pages = pages,
                                targetUri = targetUri
                            )
                        }
                        OrganizerSaveKind.EXTRACT_SELECTED -> {
                            val selectedItems = pages.filter { it.isSelected }
                            organizerEngine.saveOrganizedPdf(
                                sourceUri = activeSource,
                                pages = selectedItems,
                                targetUri = targetUri
                            )
                        }
                        OrganizerSaveKind.SPLIT_RANGE -> {
                            val indices = PageRangeParser.parse(splitRangeInput, totalSourcePages)
                                .getOrElse { err ->
                                    errorMessage = err.localizedMessage ?: strings.invalidRangeError
                                    return@launch
                                }
                            organizerEngine.splitPdfByIndices(
                                sourceUri = activeSource,
                                zeroBasedIndices = indices,
                                targetUri = targetUri
                            )
                        }
                    }

                    result.fold(
                        onSuccess = { count ->
                            savedTitle = when (kind) {
                                OrganizerSaveKind.ORGANIZED -> strings.organizerSuccessTitle
                                OrganizerSaveKind.SPLIT_RANGE -> strings.splitSuccessTitle
                                OrganizerSaveKind.EXTRACT_SELECTED -> strings.extractSuccessTitle
                            }
                            savedSummary = strings.formatSavedPagesSummary(count)
                            savedUri = targetUri
                        },
                        onFailure = { err ->
                            errorMessage = err.localizedMessage?.takeIf { it.isNotBlank() }
                                ?: strings.genericError
                        }
                    )
                } finally {
                    isSaving = false
                }
            }
        }
    }

    val isBusy = isLoadingDoc || isSaving
    val baseName = remember(sourceName) {
        stripFileExtension(sourceName.ifBlank { "Document" })
    }

    fun movePage(fromIndex: Int, delta: Int) {
        val toIndex = fromIndex + delta
        if (fromIndex !in pages.indices || toIndex !in pages.indices) return
        val mutable = pages.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        pages = mutable
    }

    Column(modifier = modifier.fillMaxSize()) {
        ToolSubHeader(
            title = strings.toolOrganizerTitle,
            subtitle = if (sourceUri != null) {
                "$sourceName • ${strings.formatPageCount(pages.size)}"
            } else {
                strings.savedCopyNote
            },
            backContentDescription = strings.backContentDesc,
            onBack = onBack
        )

        if (sourceUri == null) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (isLoadingDoc) {
                    ToolProgressBanner(message = strings.loadingPagesStatus)
                }
                errorMessage?.let { err ->
                    ToolErrorBanner(message = err, onDismiss = { errorMessage = null })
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
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GridView,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = strings.organizerEmptyTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = strings.organizerEmptyBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Button(
                            onClick = { pickPdfLauncher.launch(arrayOf("application/pdf")) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.choosePdf,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        } else {
            val activeSourceUri = sourceUri!!

            // Selection action bar (when 1+ pages selected)
            if (selectedCount > 0) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.formatSelectedCount(selectedCount),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (singleSelectedIndex >= 0) {
                                    IconButton(
                                        onClick = { movePage(singleSelectedIndex, -1) },
                                        enabled = singleSelectedIndex > 0 && !isBusy,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                            contentDescription = strings.moveLeftAction,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { movePage(singleSelectedIndex, +1) },
                                        enabled = singleSelectedIndex < pages.lastIndex && !isBusy,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                            contentDescription = strings.moveRightAction,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        val allSelected = selectedCount == pages.size
                                        pages = pages.map { it.copy(isSelected = !allSelected) }
                                    },
                                    enabled = !isBusy
                                ) {
                                    Text(
                                        text = if (selectedCount == pages.size) {
                                            strings.clearSelectionAction
                                        } else {
                                            strings.selectAllAction
                                        },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    pages = pages.map { item ->
                                        if (item.isSelected) {
                                            item.copy(rotationDegrees = (item.rotationDegrees + 90) % 360)
                                        } else {
                                            item
                                        }
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.RotateRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.rotate90Action,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    val remaining = pages.filterNot { it.isSelected }
                                    if (remaining.isEmpty()) {
                                        errorMessage = strings.keepOnePageWarning
                                    } else {
                                        pages = remaining
                                        errorMessage = null
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.deleteAction,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = {
                                    pendingSaveKind = OrganizerSaveKind.EXTRACT_SELECTED
                                    savePdfLauncher.launch("$baseName-Extracted.pdf")
                                },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCut,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.extractSelectedAction,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isBusy) {
                    item(span = { GridItemSpan(3) }, key = "busy_banner") {
                        ToolProgressBanner(
                            message = if (isSaving) strings.savingCopyStatus else strings.loadingPagesStatus
                        )
                    }
                }

                errorMessage?.let { err ->
                    item(span = { GridItemSpan(3) }, key = "error_banner") {
                        ToolErrorBanner(
                            message = err,
                            onDismiss = { errorMessage = null }
                        )
                    }
                }

                savedUri?.let { uri ->
                    item(span = { GridItemSpan(3) }, key = "saved_card") {
                        ToolSuccessCard(
                            title = savedTitle,
                            summary = savedSummary,
                            savedUri = uri,
                            openInReaderLabel = strings.openInReader,
                            doneLabel = strings.doneAction,
                            onOpenInReader = onOpenDocument,
                            onDismiss = { savedUri = null }
                        )
                    }
                }

                // Fast Split by Page Range card right above the grid
                item(span = { GridItemSpan(3) }, key = "fast_split_card") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.CallSplit,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = strings.splitCardTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                TextButton(
                                    onClick = { pickPdfLauncher.launch(arrayOf("application/pdf")) },
                                    enabled = !isBusy,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = strings.changePdf,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                OutlinedTextField(
                                    value = splitRangeInput,
                                    onValueChange = { splitRangeInput = it },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    label = {
                                        Text(
                                            text = strings.splitRangeLabel,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    placeholder = {
                                        Text(
                                            text = strings.splitRangePlaceholder,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    },
                                    isError = parsedSplitRange?.isFailure == true,
                                    supportingText = {
                                        when {
                                            parsedSplitRange?.isSuccess == true -> {
                                                Text(
                                                    text = strings.formatRangeValidSummary(
                                                        parsedSplitRange.getOrNull()?.size ?: 0
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            parsedSplitRange?.isFailure == true -> {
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

                                Button(
                                    onClick = {
                                        pendingSaveKind = OrganizerSaveKind.SPLIT_RANGE
                                        savePdfLauncher.launch("$baseName-Split.pdf")
                                    },
                                    enabled = parsedSplitRange?.isSuccess == true && !isBusy,
                                    modifier = Modifier.padding(top = 6.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = MaterialTheme.colorScheme.onSecondary
                                    )
                                ) {
                                    Text(
                                        text = strings.splitRangeButton,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }

                // 3-column visual page thumbnail grid
                itemsIndexed(
                    items = pages,
                    key = { _, item -> item.uid }
                ) { index, item ->
                    val cachedBitmap = thumbnailCache[item.originalPageIndex]
                    val hasRequested = thumbnailCache.containsKey(item.originalPageIndex)

                    LaunchedEffect(activeSourceUri, item.originalPageIndex) {
                        if (!thumbnailCache.containsKey(item.originalPageIndex)) {
                            val bmp = organizerEngine.renderPageThumbnail(
                                uri = activeSourceUri,
                                pageIndex = item.originalPageIndex,
                                maxWidthPx = 280
                            )
                            thumbnailCache[item.originalPageIndex] = bmp
                        }
                    }

                    OrganizerPageTile(
                        displayPosition = index + 1,
                        item = item,
                        bitmap = cachedBitmap,
                        isLoading = !hasRequested,
                        canMoveLeft = index > 0 && !isBusy,
                        canMoveRight = index < pages.lastIndex && !isBusy,
                        strings = strings,
                        onToggleSelect = {
                            pages = pages.mapIndexed { i, p ->
                                if (i == index) p.copy(isSelected = !p.isSelected) else p
                            }
                        },
                        onMoveLeft = { movePage(index, -1) },
                        onMoveRight = { movePage(index, +1) }
                    )
                }
            }

            // Bottom Save Organized Copy bar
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
                        onClick = {
                            pendingSaveKind = OrganizerSaveKind.ORGANIZED
                            savePdfLauncher.launch("$baseName-Organized.pdf")
                        },
                        enabled = pages.isNotEmpty() && !isBusy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.saveOrganizedCopy,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrganizerPageTile(
    displayPosition: Int,
    item: OrganizerPageItem,
    bitmap: Bitmap?,
    isLoading: Boolean,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    strings: ToolsStrings,
    onToggleSelect: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit
) {
    val borderColor = if (item.isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val borderWidth = if (item.isSelected) 2.dp else 1.dp

    Surface(
        onClick = onToggleSelect,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(borderWidth, borderColor)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.74f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = strings.formatPageBadge(displayPosition),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                            .graphicsLayer {
                                rotationZ = item.rotationDegrees.toFloat()
                            }
                    )
                } else if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        text = displayPosition.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Selection checkmark badge
                if (item.isSelected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                // Rotation badge if rotated
                if (item.rotationDegrees != 0) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = "${item.rotationDegrees}°",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Footer: Page badge + one-thumb reorder arrows when selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (item.isSelected) {
                    IconButton(
                        onClick = onMoveLeft,
                        enabled = canMoveLeft,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = strings.moveLeftAction,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = "$displayPosition",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(
                        onClick = onMoveRight,
                        enabled = canMoveRight,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = strings.moveRightAction,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                } else {
                    Text(
                        text = strings.formatPageBadge(displayPosition),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                    )
                }
            }
        }
    }
}
