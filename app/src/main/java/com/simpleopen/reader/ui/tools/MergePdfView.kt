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
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.simpleopen.reader.engine.PdfOrganizerEngine
import com.simpleopen.reader.domain.model.MergeSourceItem
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
internal fun MergePdfView(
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

    var sourceItems by remember { mutableStateOf<List<MergeSourceItem>>(emptyList()) }
    var isInspecting by remember { mutableStateOf(false) }
    var isMerging by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var mergedUri by remember { mutableStateOf<Uri?>(null) }
    var mergedPageCount by remember { mutableIntStateOf(0) }

    val addPdfsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            coroutineScope.launch {
                isInspecting = true
                errorMessage = null
                mergedUri = null
                try {
                    val appended = mutableListOf<MergeSourceItem>()
                    for (uri in uris) {
                        val count = organizerEngine.inspectPdfPageCount(uri).getOrDefault(0)
                        val name = resolveDisplayName(context, uri)
                        appended.add(
                            MergeSourceItem(
                                id = UUID.randomUUID().toString(),
                                uri = uri,
                                displayName = name,
                                pageCount = count
                            )
                        )
                    }
                    sourceItems = sourceItems + appended
                } catch (_: Throwable) {
                    errorMessage = strings.genericError
                } finally {
                    isInspecting = false
                }
            }
        }
    }

    val saveMergedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { targetUri: Uri? ->
        if (targetUri != null && sourceItems.size >= 2) {
            coroutineScope.launch {
                isMerging = true
                errorMessage = null
                mergedUri = null
                try {
                    val result = organizerEngine.mergePdfs(
                        sourceUris = sourceItems.map { it.uri },
                        targetUri = targetUri
                    )
                    result.fold(
                        onSuccess = { totalPages ->
                            mergedPageCount = totalPages
                            mergedUri = targetUri
                        },
                        onFailure = { err ->
                            errorMessage = err.localizedMessage?.takeIf { it.isNotBlank() }
                                ?: strings.genericError
                        }
                    )
                } finally {
                    isMerging = false
                }
            }
        }
    }

    val totalPages = sourceItems.sumOf { it.pageCount }
    val isBusy = isInspecting || isMerging

    Column(modifier = modifier.fillMaxSize()) {
        ToolSubHeader(
            title = strings.toolMergeTitle,
            subtitle = strings.savedCopyNote,
            backContentDescription = strings.backContentDesc,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isInspecting) {
                item(key = "inspecting_banner") {
                    ToolProgressBanner(message = strings.inspectingFileStatus)
                }
            }

            if (isMerging) {
                item(key = "merging_banner") {
                    ToolProgressBanner(message = strings.mergingStatus)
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

            mergedUri?.let { saved ->
                item(key = "success_card") {
                    ToolSuccessCard(
                        title = strings.mergeSuccessTitle,
                        summary = strings.formatMergedSummary(mergedPageCount),
                        savedUri = saved,
                        openInReaderLabel = strings.openInReader,
                        doneLabel = strings.doneAction,
                        onOpenInReader = onOpenDocument,
                        onDismiss = { mergedUri = null }
                    )
                }
            }

            item(key = "top_controls") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { addPdfsLauncher.launch(arrayOf("application/pdf")) },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.mergeAddPdfs,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    if (sourceItems.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                sourceItems = emptyList()
                                mergedUri = null
                                errorMessage = null
                            },
                            enabled = !isBusy,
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
            }

            if (sourceItems.isEmpty()) {
                item(key = "empty_merge") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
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
                                imageVector = Icons.AutoMirrored.Outlined.MergeType,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = strings.mergeEmptyTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = strings.mergeEmptyBody,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                item(key = "summary_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ToolsSectionLabel(
                            text = "${strings.formatFileCount(sourceItems.size)} • ${strings.formatPageCount(totalPages)}"
                        )
                        if (sourceItems.size < 2) {
                            Text(
                                text = strings.mergeNeedTwoHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }

                itemsIndexed(
                    items = sourceItems,
                    key = { _, item -> item.id }
                ) { index, item ->
                    MergeSourceRow(
                        orderNumber = index + 1,
                        item = item,
                        canMoveUp = index > 0 && !isBusy,
                        canMoveDown = index < sourceItems.lastIndex && !isBusy,
                        enabled = !isBusy,
                        strings = strings,
                        onMoveUp = {
                            if (index > 0) {
                                val mutable = sourceItems.toMutableList()
                                val moved = mutable.removeAt(index)
                                mutable.add(index - 1, moved)
                                sourceItems = mutable
                            }
                        },
                        onMoveDown = {
                            if (index < sourceItems.lastIndex) {
                                val mutable = sourceItems.toMutableList()
                                val moved = mutable.removeAt(index)
                                mutable.add(index + 1, moved)
                                sourceItems = mutable
                            }
                        },
                        onRemove = {
                            sourceItems = sourceItems.filterNot { it.id == item.id }
                        }
                    )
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
                    onClick = { saveMergedLauncher.launch("Merged-Document.pdf") },
                    enabled = sourceItems.size >= 2 && !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.MergeType,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.mergeButton,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun MergeSourceRow(
    orderNumber: Int,
    item: MergeSourceItem,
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
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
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

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (item.pageCount > 0) {
                        strings.formatPageCount(item.pageCount)
                    } else {
                        strings.badgePdf
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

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
