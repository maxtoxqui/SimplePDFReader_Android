package com.simpleopen.reader.ui.tools

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.simpleopen.reader.R

@Immutable
data class ToolsStrings(
    private val resources: Resources,
    // Hub
    val hubTitle: String,
    val hubSubtitle: String,
    val sectionPdfStudio: String,
    val sectionOfflineConversions: String,
    val toolMergeTitle: String,
    val toolMergeDesc: String,
    val toolOrganizerTitle: String,
    val toolOrganizerDesc: String,
    val toolImagesTitle: String,
    val toolImagesDesc: String,
    val toolDocxTitle: String,
    val toolDocxDesc: String,
    val toolDocxNote: String,
    val toolMarkdownTitle: String,
    val toolMarkdownDesc: String,
    val toolTextTitle: String,
    val toolTextDesc: String,
    // Common
    val backContentDesc: String,
    val openInReader: String,
    val doneAction: String,
    val clearAction: String,
    val removeAction: String,
    val moveUpAction: String,
    val moveDownAction: String,
    val moveLeftAction: String,
    val moveRightAction: String,
    val choosePdf: String,
    val changePdf: String,
    val processingStatus: String,
    val savedCopyNote: String,
    val genericError: String,
    val badgePdf: String,
    // Merge
    val mergeAddPdfs: String,
    val mergeEmptyTitle: String,
    val mergeEmptyBody: String,
    val mergeButton: String,
    val mergeNeedTwoHint: String,
    val mergingStatus: String,
    val mergeSuccessTitle: String,
    val inspectingFileStatus: String,
    // Organizer & Split
    val organizerEmptyTitle: String,
    val organizerEmptyBody: String,
    val splitCardTitle: String,
    val splitRangeLabel: String,
    val splitRangePlaceholder: String,
    val splitRangeButton: String,
    val splitSuccessTitle: String,
    val rotate90Action: String,
    val deleteAction: String,
    val extractSelectedAction: String,
    val selectAllAction: String,
    val clearSelectionAction: String,
    val saveOrganizedCopy: String,
    val organizerSuccessTitle: String,
    val extractSuccessTitle: String,
    val keepOnePageWarning: String,
    val savingCopyStatus: String,
    val loadingPagesStatus: String,
    // Converter
    val directionToPdf: String,
    val directionFromPdf: String,
    val imagesAddButton: String,
    val imagesEmptyTitle: String,
    val imagesEmptyBody: String,
    val imagesFitModeLabel: String,
    val fitModeA4: String,
    val fitModeOriginal: String,
    val convertSavePdfButton: String,
    val pdfToImagesFormatLabel: String,
    val pdfToImagesRangeLabel: String,
    val pdfToImagesAllPagesPlaceholder: String,
    val pdfToImagesExportButton: String,
    val pickSourceFileLabel: String,
    val selectedFileLabel: String,
    val noFileSelected: String,
    val convertToPdfAction: String,
    val convertFromPdfAction: String,
    val convertingStatus: String,
    val conversionSuccessTitle: String,
    val pickDocxButton: String,
    val pickMarkdownButton: String,
    val pickTextButton: String,
    val exportDocxButton: String,
    val exportMarkdownButton: String,
    val exportTextButton: String,
    val invalidRangeError: String
) {
    fun formatPageCount(count: Int): String =
        resources.getQuantityString(R.plurals.tools_page_count, count, count)

    fun formatFileCount(count: Int): String =
        resources.getQuantityString(R.plurals.tools_file_count, count, count)

    fun formatImageCount(count: Int): String =
        resources.getQuantityString(R.plurals.tools_image_count, count, count)

    fun formatPageBadge(pageNumber: Int): String =
        resources.getString(R.string.tools_page_badge, pageNumber)

    fun formatSelectedCount(count: Int): String =
        resources.getQuantityString(R.plurals.tools_selected_count, count, count)

    fun formatRangeValidSummary(count: Int): String =
        resources.getQuantityString(R.plurals.tools_range_valid_summary, count, count)

    fun formatMergedSummary(pageCount: Int): String =
        resources.getString(R.string.tools_merged_summary, formatPageCount(pageCount))

    fun formatSavedPagesSummary(pageCount: Int): String =
        resources.getString(R.string.tools_saved_pages_summary, formatPageCount(pageCount))

    fun formatExportedImagesSummary(count: Int, extension: String): String =
        resources.getString(
            R.string.tools_exported_images_summary,
            formatImageCount(count),
            extension
        )
}

@Composable
fun rememberToolsStrings(): ToolsStrings {
    val configuration = LocalConfiguration.current
    val res = LocalContext.current.resources

    return remember(configuration, res) {
        ToolsStrings(
            resources = res,
            hubTitle = res.getString(R.string.tools_hub_title),
            hubSubtitle = res.getString(R.string.tools_hub_subtitle),
            sectionPdfStudio = res.getString(R.string.tools_section_pdf_studio),
            sectionOfflineConversions = res.getString(R.string.tools_section_offline_conversions),
            toolMergeTitle = res.getString(R.string.tools_merge_title),
            toolMergeDesc = res.getString(R.string.tools_merge_desc),
            toolOrganizerTitle = res.getString(R.string.tools_organizer_title),
            toolOrganizerDesc = res.getString(R.string.tools_organizer_desc),
            toolImagesTitle = res.getString(R.string.tools_images_title),
            toolImagesDesc = res.getString(R.string.tools_images_desc),
            toolDocxTitle = res.getString(R.string.tools_docx_title),
            toolDocxDesc = res.getString(R.string.tools_docx_desc),
            toolDocxNote = res.getString(R.string.tools_docx_note),
            toolMarkdownTitle = res.getString(R.string.tools_markdown_title),
            toolMarkdownDesc = res.getString(R.string.tools_markdown_desc),
            toolTextTitle = res.getString(R.string.tools_text_title),
            toolTextDesc = res.getString(R.string.tools_text_desc),
            backContentDesc = res.getString(R.string.tools_back_content_desc),
            openInReader = res.getString(R.string.tools_open_in_reader),
            doneAction = res.getString(R.string.tools_done_action),
            clearAction = res.getString(R.string.tools_clear_action),
            removeAction = res.getString(R.string.tools_remove_action),
            moveUpAction = res.getString(R.string.tools_move_up_action),
            moveDownAction = res.getString(R.string.tools_move_down_action),
            moveLeftAction = res.getString(R.string.tools_move_left_action),
            moveRightAction = res.getString(R.string.tools_move_right_action),
            choosePdf = res.getString(R.string.tools_choose_pdf),
            changePdf = res.getString(R.string.tools_change_pdf),
            processingStatus = res.getString(R.string.tools_processing_status),
            savedCopyNote = res.getString(R.string.tools_saved_copy_note),
            genericError = res.getString(R.string.tools_generic_error),
            badgePdf = res.getString(R.string.tools_badge_pdf),
            mergeAddPdfs = res.getString(R.string.tools_merge_add_pdfs),
            mergeEmptyTitle = res.getString(R.string.tools_merge_empty_title),
            mergeEmptyBody = res.getString(R.string.tools_merge_empty_body),
            mergeButton = res.getString(R.string.tools_merge_button),
            mergeNeedTwoHint = res.getString(R.string.tools_merge_need_two_hint),
            mergingStatus = res.getString(R.string.tools_merging_status),
            mergeSuccessTitle = res.getString(R.string.tools_merge_success_title),
            inspectingFileStatus = res.getString(R.string.tools_inspecting_file_status),
            organizerEmptyTitle = res.getString(R.string.tools_organizer_empty_title),
            organizerEmptyBody = res.getString(R.string.tools_organizer_empty_body),
            splitCardTitle = res.getString(R.string.tools_split_card_title),
            splitRangeLabel = res.getString(R.string.tools_split_range_label),
            splitRangePlaceholder = res.getString(R.string.tools_split_range_placeholder),
            splitRangeButton = res.getString(R.string.tools_split_range_button),
            splitSuccessTitle = res.getString(R.string.tools_split_success_title),
            rotate90Action = res.getString(R.string.tools_rotate_90_action),
            deleteAction = res.getString(R.string.tools_delete_action),
            extractSelectedAction = res.getString(R.string.tools_extract_selected_action),
            selectAllAction = res.getString(R.string.tools_select_all_action),
            clearSelectionAction = res.getString(R.string.tools_clear_selection_action),
            saveOrganizedCopy = res.getString(R.string.tools_save_organized_copy),
            organizerSuccessTitle = res.getString(R.string.tools_organizer_success_title),
            extractSuccessTitle = res.getString(R.string.tools_extract_success_title),
            keepOnePageWarning = res.getString(R.string.tools_keep_one_page_warning),
            savingCopyStatus = res.getString(R.string.tools_saving_copy_status),
            loadingPagesStatus = res.getString(R.string.tools_loading_pages_status),
            directionToPdf = res.getString(R.string.tools_direction_to_pdf),
            directionFromPdf = res.getString(R.string.tools_direction_from_pdf),
            imagesAddButton = res.getString(R.string.tools_images_add_button),
            imagesEmptyTitle = res.getString(R.string.tools_images_empty_title),
            imagesEmptyBody = res.getString(R.string.tools_images_empty_body),
            imagesFitModeLabel = res.getString(R.string.tools_images_fit_mode_label),
            fitModeA4 = res.getString(R.string.tools_fit_mode_a4),
            fitModeOriginal = res.getString(R.string.tools_fit_mode_original),
            convertSavePdfButton = res.getString(R.string.tools_convert_save_pdf_button),
            pdfToImagesFormatLabel = res.getString(R.string.tools_pdf_to_images_format_label),
            pdfToImagesRangeLabel = res.getString(R.string.tools_pdf_to_images_range_label),
            pdfToImagesAllPagesPlaceholder = res.getString(R.string.tools_pdf_to_images_all_pages_placeholder),
            pdfToImagesExportButton = res.getString(R.string.tools_pdf_to_images_export_button),
            pickSourceFileLabel = res.getString(R.string.tools_pick_source_file_label),
            selectedFileLabel = res.getString(R.string.tools_selected_file_label),
            noFileSelected = res.getString(R.string.tools_no_file_selected),
            convertToPdfAction = res.getString(R.string.tools_convert_to_pdf_action),
            convertFromPdfAction = res.getString(R.string.tools_convert_from_pdf_action),
            convertingStatus = res.getString(R.string.tools_converting_status),
            conversionSuccessTitle = res.getString(R.string.tools_conversion_success_title),
            pickDocxButton = res.getString(R.string.tools_pick_docx_button),
            pickMarkdownButton = res.getString(R.string.tools_pick_markdown_button),
            pickTextButton = res.getString(R.string.tools_pick_text_button),
            exportDocxButton = res.getString(R.string.tools_export_docx_button),
            exportMarkdownButton = res.getString(R.string.tools_export_markdown_button),
            exportTextButton = res.getString(R.string.tools_export_text_button),
            invalidRangeError = res.getString(R.string.tools_invalid_range_error)
        )
    }
}
