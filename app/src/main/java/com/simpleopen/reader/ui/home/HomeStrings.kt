package com.simpleopen.reader.ui.home

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.simpleopen.reader.R
import com.simpleopen.reader.domain.model.DocumentType
import com.simpleopen.reader.domain.model.RecentDocument
import java.text.DateFormat
import java.util.Date

/**
 * Localised strings for the library screen. Every value comes from `res/values/strings.xml`
 * (and its locale variants) so the active per-app locale (see LocaleManager) is honoured automatically.
 */
@Immutable
data class HomeStrings(
    private val resources: Resources,
    val appTitle: String,
    val librarySubtitle: String,
    val openDocument: String,
    val searchPlaceholder: String,
    val clearSearch: String,
    val filterAll: String,
    val filterPdf: String,
    val filterMarkdown: String,
    val badgePdf: String,
    val badgeMd: String,
    val sectionPinned: String,
    val sectionRecent: String,
    val viewList: String,
    val viewGrid: String,
    val emptyTitle: String,
    val emptyBody: String,
    val emptySupportedNote: String,
    val noFilterMatchesTitle: String,
    val noFilterMatchesBody: String,
    val clearFilters: String,
    val actionOpen: String,
    val actionPin: String,
    val actionUnpin: String,
    val actionRemoveRecent: String,
    val moreOptions: String,
    val unsupportedFileMessage: String,
    val errorOpeningFileMessage: String,
    val openingDocumentStatus: String
) {
    fun formatDocumentCount(count: Int): String {
        if (count <= 0) return ""
        return resources.getQuantityString(R.plurals.home_document_count, count, count)
    }

    fun formatPageProgress(doc: RecentDocument): String {
        val clampedPercent = doc.progressPercent.coerceIn(0, 100)
        return when (doc.docType) {
            DocumentType.MARKDOWN -> resources.getString(R.string.home_progress_markdown, clampedPercent)
            DocumentType.PDF -> {
                if (doc.pageCount > 0) {
                    val page = (doc.lastPage + 1).coerceIn(1, doc.pageCount)
                    resources.getString(R.string.home_progress_page_of, page, doc.pageCount, clampedPercent)
                } else {
                    val page = (doc.lastPage + 1).coerceAtLeast(1)
                    resources.getString(R.string.home_progress_page, page, clampedPercent)
                }
            }
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return resources.getString(R.string.home_file_size_unknown)
        return when {
            bytes < 1024L -> resources.getString(R.string.home_file_size_bytes, bytes)
            bytes < 1024L * 1024L -> {
                val kb = bytes / 1024.0
                resources.getString(
                    if (kb >= 100) R.string.home_file_size_kb_whole else R.string.home_file_size_kb_decimal,
                    kb
                )
            }
            bytes < 1024L * 1024L * 1024L -> {
                val mb = bytes / (1024.0 * 1024.0)
                resources.getString(
                    if (mb >= 100) R.string.home_file_size_mb_whole else R.string.home_file_size_mb_decimal,
                    mb
                )
            }
            else -> {
                val gb = bytes / (1024.0 * 1024.0 * 1024.0)
                resources.getString(R.string.home_file_size_gb, gb)
            }
        }
    }

    fun formatRelativeTime(epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (epochMs <= 0L) return ""
        val diffMs = (nowMs - epochMs).coerceAtLeast(0L)
        val minutes = diffMs / 60_000L
        val hours = diffMs / 3_600_000L
        val days = diffMs / 86_400_000L

        return when {
            minutes < 1L -> resources.getString(R.string.home_time_just_now)
            minutes < 60L -> resources.getString(R.string.home_time_minutes_ago, minutes)
            hours < 24L -> resources.getString(R.string.home_time_hours_ago, hours)
            days == 1L -> resources.getString(R.string.home_time_yesterday)
            days < 7L -> resources.getString(R.string.home_time_days_ago, days)
            else -> {
                val locale = resources.configuration.locales[0]
                DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(epochMs))
            }
        }
    }
}

@Composable
fun rememberHomeStrings(): HomeStrings {
    // Re-read whenever the configuration (e.g. per-app locale) changes.
    val configuration = LocalConfiguration.current
    val resources = LocalContext.current.resources
    val appTitle = stringResource(R.string.app_name)
    val librarySubtitle = stringResource(R.string.home_library_subtitle)
    val openDocument = stringResource(R.string.home_open_document)
    val searchPlaceholder = stringResource(R.string.home_search_placeholder)
    val clearSearch = stringResource(R.string.home_clear_search)
    val filterAll = stringResource(R.string.home_filter_all)
    val filterPdf = stringResource(R.string.home_filter_pdf)
    val filterMarkdown = stringResource(R.string.home_filter_markdown)
    val badgePdf = stringResource(R.string.home_badge_pdf)
    val badgeMd = stringResource(R.string.home_badge_md)
    val sectionPinned = stringResource(R.string.home_section_pinned)
    val sectionRecent = stringResource(R.string.home_section_recent)
    val viewList = stringResource(R.string.home_view_list)
    val viewGrid = stringResource(R.string.home_view_grid)
    val emptyTitle = stringResource(R.string.home_empty_title)
    val emptyBody = stringResource(R.string.home_empty_body)
    val emptySupportedNote = stringResource(R.string.home_empty_supported_note)
    val noFilterMatchesTitle = stringResource(R.string.home_no_matches_title)
    val noFilterMatchesBody = stringResource(R.string.home_no_matches_body)
    val clearFilters = stringResource(R.string.home_clear_filters)
    val actionOpen = stringResource(R.string.home_action_open)
    val actionPin = stringResource(R.string.home_action_pin)
    val actionUnpin = stringResource(R.string.home_action_unpin)
    val actionRemoveRecent = stringResource(R.string.home_action_remove_recent)
    val moreOptions = stringResource(R.string.home_more_options)
    val unsupportedFileMessage = stringResource(R.string.home_unsupported_file)
    val errorOpeningFileMessage = stringResource(R.string.home_error_opening_file)
    val openingDocumentStatus = stringResource(R.string.home_opening_document)

    return remember(configuration, resources, appTitle, openDocument) {
        HomeStrings(
            resources = resources,
            appTitle = appTitle,
            librarySubtitle = librarySubtitle,
            openDocument = openDocument,
            searchPlaceholder = searchPlaceholder,
            clearSearch = clearSearch,
            filterAll = filterAll,
            filterPdf = filterPdf,
            filterMarkdown = filterMarkdown,
            badgePdf = badgePdf,
            badgeMd = badgeMd,
            sectionPinned = sectionPinned,
            sectionRecent = sectionRecent,
            viewList = viewList,
            viewGrid = viewGrid,
            emptyTitle = emptyTitle,
            emptyBody = emptyBody,
            emptySupportedNote = emptySupportedNote,
            noFilterMatchesTitle = noFilterMatchesTitle,
            noFilterMatchesBody = noFilterMatchesBody,
            clearFilters = clearFilters,
            actionOpen = actionOpen,
            actionPin = actionPin,
            actionUnpin = actionUnpin,
            actionRemoveRecent = actionRemoveRecent,
            moreOptions = moreOptions,
            unsupportedFileMessage = unsupportedFileMessage,
            errorOpeningFileMessage = errorOpeningFileMessage,
            openingDocumentStatus = openingDocumentStatus
        )
    }
}
