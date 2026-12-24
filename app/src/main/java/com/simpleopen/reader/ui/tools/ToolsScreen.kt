package com.simpleopen.reader.ui.tools

import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private enum class ToolDestination {
    HUB,
    MERGE,
    ORGANIZER,
    CONVERT_IMAGES,
    CONVERT_DOCX,
    CONVERT_MARKDOWN,
    CONVERT_TEXT
}

@Composable
fun ToolsScreen(
    onOpenDocument: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = rememberToolsStrings()
    var activeDestination by rememberSaveable { mutableStateOf(ToolDestination.HUB) }

    BackHandler(enabled = activeDestination != ToolDestination.HUB) {
        activeDestination = ToolDestination.HUB
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            when (activeDestination) {
            ToolDestination.HUB -> ToolsHubView(
                strings = strings,
                onSelectDestination = { activeDestination = it }
            )
            ToolDestination.MERGE -> MergePdfView(
                strings = strings,
                onBack = { activeDestination = ToolDestination.HUB },
                onOpenDocument = onOpenDocument
            )
            ToolDestination.ORGANIZER -> PdfOrganizerView(
                strings = strings,
                onBack = { activeDestination = ToolDestination.HUB },
                onOpenDocument = onOpenDocument
            )
            ToolDestination.CONVERT_IMAGES -> OfflineConverterView(
                kind = ConverterKind.IMAGES,
                strings = strings,
                onBack = { activeDestination = ToolDestination.HUB },
                onOpenDocument = onOpenDocument
            )
            ToolDestination.CONVERT_DOCX -> OfflineConverterView(
                kind = ConverterKind.DOCX,
                strings = strings,
                onBack = { activeDestination = ToolDestination.HUB },
                onOpenDocument = onOpenDocument
            )
            ToolDestination.CONVERT_MARKDOWN -> OfflineConverterView(
                kind = ConverterKind.MARKDOWN,
                strings = strings,
                onBack = { activeDestination = ToolDestination.HUB },
                onOpenDocument = onOpenDocument
            )
                ToolDestination.CONVERT_TEXT -> OfflineConverterView(
                    kind = ConverterKind.TEXT,
                    strings = strings,
                    onBack = { activeDestination = ToolDestination.HUB },
                    onOpenDocument = onOpenDocument
                )
            }
        }
    }
}

@Composable
private fun ToolsHubView(
    strings: ToolsStrings,
    onSelectDestination: (ToolDestination) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Editorial serif masthead
        item(key = "masthead") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = strings.hubTitle,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.hubSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(
                    thickness = 0.8.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }

        // Section 1: PDF Studio
        item(key = "section_pdf_studio") {
            ToolsSectionLabel(
                text = strings.sectionPdfStudio,
                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
            )
        }

        item(key = "tool_merge") {
            ToolHubCard(
                icon = Icons.AutoMirrored.Outlined.MergeType,
                title = strings.toolMergeTitle,
                description = strings.toolMergeDesc,
                note = null,
                onClick = { onSelectDestination(ToolDestination.MERGE) }
            )
        }

        item(key = "tool_organizer") {
            ToolHubCard(
                icon = Icons.Outlined.GridView,
                title = strings.toolOrganizerTitle,
                description = strings.toolOrganizerDesc,
                note = null,
                onClick = { onSelectDestination(ToolDestination.ORGANIZER) }
            )
        }

        // Section 2: Offline Conversions
        item(key = "section_conversions") {
            ToolsSectionLabel(
                text = strings.sectionOfflineConversions,
                modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
            )
        }

        item(key = "tool_images") {
            ToolHubCard(
                icon = Icons.Outlined.Image,
                title = strings.toolImagesTitle,
                description = strings.toolImagesDesc,
                note = null,
                onClick = { onSelectDestination(ToolDestination.CONVERT_IMAGES) }
            )
        }

        item(key = "tool_docx") {
            ToolHubCard(
                icon = Icons.Outlined.Description,
                title = strings.toolDocxTitle,
                description = strings.toolDocxDesc,
                note = strings.toolDocxNote,
                onClick = { onSelectDestination(ToolDestination.CONVERT_DOCX) }
            )
        }

        item(key = "tool_markdown") {
            ToolHubCard(
                icon = Icons.AutoMirrored.Outlined.Article,
                title = strings.toolMarkdownTitle,
                description = strings.toolMarkdownDesc,
                note = null,
                onClick = { onSelectDestination(ToolDestination.CONVERT_MARKDOWN) }
            )
        }

        item(key = "tool_text") {
            ToolHubCard(
                icon = Icons.AutoMirrored.Outlined.Notes,
                title = strings.toolTextTitle,
                description = strings.toolTextDesc,
                note = null,
                onClick = { onSelectDestination(ToolDestination.CONVERT_TEXT) }
            )
        }
    }
}

@Composable
private fun ToolHubCard(
    icon: ImageVector,
    title: String,
    description: String,
    note: String?,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(42.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!note.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = note,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
