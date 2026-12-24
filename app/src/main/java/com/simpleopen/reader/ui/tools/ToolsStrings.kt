package com.simpleopen.reader.ui.tools

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.os.ConfigurationCompat
import java.util.Locale

@Immutable
data class ToolsStrings(
    val isSpanish: Boolean,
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
    fun formatPageCount(count: Int): String = if (isSpanish) {
        if (count == 1) "1 página" else "$count páginas"
    } else {
        if (count == 1) "1 page" else "$count pages"
    }

    fun formatFileCount(count: Int): String = if (isSpanish) {
        if (count == 1) "1 archivo" else "$count archivos"
    } else {
        if (count == 1) "1 file" else "$count files"
    }

    fun formatImageCount(count: Int): String = if (isSpanish) {
        if (count == 1) "1 imagen" else "$count imágenes"
    } else {
        if (count == 1) "1 image" else "$count images"
    }

    fun formatPageBadge(pageNumber: Int): String = if (isSpanish) {
        "Pág. $pageNumber"
    } else {
        "Page $pageNumber"
    }

    fun formatSelectedCount(count: Int): String = if (isSpanish) {
        if (count == 1) "1 seleccionada" else "$count seleccionadas"
    } else {
        "$count selected"
    }

    fun formatRangeValidSummary(count: Int): String = if (isSpanish) {
        if (count == 1) "Se extraerá 1 página" else "Se extraerán $count páginas"
    } else {
        if (count == 1) "1 page will be exported" else "$count pages will be exported"
    }

    fun formatMergedSummary(pageCount: Int): String = if (isSpanish) {
        "Se guardó una copia combinada con ${formatPageCount(pageCount)}."
    } else {
        "Saved merged copy with ${formatPageCount(pageCount)}."
    }

    fun formatSavedPagesSummary(pageCount: Int): String = if (isSpanish) {
        "Nueva copia PDF guardada con ${formatPageCount(pageCount)}."
    } else {
        "New PDF copy saved with ${formatPageCount(pageCount)}."
    }

    fun formatExportedImagesSummary(count: Int, extension: String): String = if (isSpanish) {
        "Se exportaron ${formatImageCount(count)} (.${extension}) en la carpeta seleccionada."
    } else {
        "Exported ${formatImageCount(count)} (.${extension}) to the selected folder."
    }
}

private val EnglishToolsStrings = ToolsStrings(
    isSpanish = false,
    hubTitle = "Document Tools",
    hubSubtitle = "100% Offline • Originals stay untouched",
    sectionPdfStudio = "PDF Studio",
    sectionOfflineConversions = "Offline Conversions (To & From PDF)",
    toolMergeTitle = "Merge PDFs",
    toolMergeDesc = "Combine 2 or more PDFs in custom order into a new copy.",
    toolOrganizerTitle = "Organize & Split PDF",
    toolOrganizerDesc = "Visual page grid to reorder, rotate, delete, extract, or split by page range.",
    toolImagesTitle = "Images (.png, .jpg) ↔ PDF",
    toolImagesDesc = "Combine photos into a PDF or export PDF pages as PNG/JPG images.",
    toolDocxTitle = "Word (.docx) ↔ PDF",
    toolDocxDesc = "Convert Word documents to PDF or export PDF text to .docx.",
    toolDocxNote = "Best-effort offline layout for text, headings, lists, tables & images",
    toolMarkdownTitle = "Markdown (.md) ↔ PDF",
    toolMarkdownDesc = "Render Markdown into clean A4 PDF pages or extract PDF text to Markdown.",
    toolTextTitle = "Plain Text (.txt) ↔ PDF",
    toolTextDesc = "Paginate plain text into a readable PDF or extract text from any PDF.",
    backContentDesc = "Back to Document Tools",
    openInReader = "Open in Reader",
    doneAction = "Done",
    clearAction = "Clear",
    removeAction = "Remove",
    moveUpAction = "Move up",
    moveDownAction = "Move down",
    moveLeftAction = "Move left",
    moveRightAction = "Move right",
    choosePdf = "Choose PDF",
    changePdf = "Change PDF",
    processingStatus = "Working offline…",
    savedCopyNote = "Always saves as a new copy. Original files are never modified.",
    genericError = "Operation failed. Please check the selected file and try again.",
    badgePdf = "PDF",
    mergeAddPdfs = "Add PDFs",
    mergeEmptyTitle = "No PDFs selected yet",
    mergeEmptyBody = "Add two or more PDF documents, arrange their order, and save a freshly merged copy.",
    mergeButton = "Merge & Save Copy",
    mergeNeedTwoHint = "Add at least 2 PDFs to merge.",
    mergingStatus = "Merging PDFs offline…",
    mergeSuccessTitle = "Merged PDF Saved",
    inspectingFileStatus = "Reading PDF metadata…",
    organizerEmptyTitle = "Select a PDF to organize",
    organizerEmptyBody = "Inspect every page in a 3-column visual grid. Reorder, rotate, delete, extract, or split by range.",
    splitCardTitle = "Fast Split by Page Range",
    splitRangeLabel = "Page range (e.g. 1-10, 15)",
    splitRangePlaceholder = "1-3, 5",
    splitRangeButton = "Split Range",
    splitSuccessTitle = "Split PDF Saved",
    rotate90Action = "Rotate 90°",
    deleteAction = "Delete",
    extractSelectedAction = "Extract",
    selectAllAction = "Select All",
    clearSelectionAction = "Clear",
    saveOrganizedCopy = "Save Organized Copy",
    organizerSuccessTitle = "Organized Copy Saved",
    extractSuccessTitle = "Extracted Pages Saved",
    keepOnePageWarning = "At least one page must remain in the document.",
    savingCopyStatus = "Saving new PDF copy…",
    loadingPagesStatus = "Loading document pages…",
    directionToPdf = "To PDF",
    directionFromPdf = "From PDF",
    imagesAddButton = "Add Images",
    imagesEmptyTitle = "No images selected",
    imagesEmptyBody = "Select one or more PNG or JPG images, arrange their order, and create a PDF offline.",
    imagesFitModeLabel = "Page Sizing",
    fitModeA4 = "Fit to A4",
    fitModeOriginal = "Original Size",
    convertSavePdfButton = "Create & Save PDF",
    pdfToImagesFormatLabel = "Image Format",
    pdfToImagesRangeLabel = "Page range (optional)",
    pdfToImagesAllPagesPlaceholder = "All pages (or e.g. 1-5)",
    pdfToImagesExportButton = "Choose Folder & Export",
    pickSourceFileLabel = "Source Document",
    selectedFileLabel = "Selected File",
    noFileSelected = "No file selected yet",
    convertToPdfAction = "Convert & Save PDF",
    convertFromPdfAction = "Convert & Save File",
    convertingStatus = "Converting offline…",
    conversionSuccessTitle = "Conversion Complete",
    pickDocxButton = "Choose Word (.docx)",
    pickMarkdownButton = "Choose Markdown (.md)",
    pickTextButton = "Choose Text (.txt)",
    exportDocxButton = "Export as Word (.docx)",
    exportMarkdownButton = "Export as Markdown (.md)",
    exportTextButton = "Export as Text (.txt)",
    invalidRangeError = "Enter valid page numbers within the document range."
)

private val SpanishToolsStrings = ToolsStrings(
    isSpanish = true,
    hubTitle = "Herramientas",
    hubSubtitle = "100% sin conexión • Los originales nunca se modifican",
    sectionPdfStudio = "Estudio PDF",
    sectionOfflineConversions = "Conversiones sin conexión (Hacia y desde PDF)",
    toolMergeTitle = "Unir PDFs",
    toolMergeDesc = "Combina 2 o más PDFs en el orden que elijas en una copia nueva.",
    toolOrganizerTitle = "Organizar y dividir PDF",
    toolOrganizerDesc = "Cuadrícula visual para reordenar, rotar, eliminar, extraer o dividir por rango.",
    toolImagesTitle = "Imágenes (.png, .jpg) ↔ PDF",
    toolImagesDesc = "Une fotos en un PDF o exporta páginas PDF como imágenes PNG/JPG.",
    toolDocxTitle = "Word (.docx) ↔ PDF",
    toolDocxDesc = "Convierte documentos Word a PDF o exporta texto de PDF a .docx.",
    toolDocxNote = "Diseño sin conexión de mejor esfuerzo para texto, encabezados, listas, tablas e imágenes",
    toolMarkdownTitle = "Markdown (.md) ↔ PDF",
    toolMarkdownDesc = "Convierte Markdown a páginas PDF A4 limpias o extrae texto PDF a Markdown.",
    toolTextTitle = "Texto plano (.txt) ↔ PDF",
    toolTextDesc = "Pagina texto plano en un PDF legible o extrae texto de cualquier PDF.",
    backContentDesc = "Volver a Herramientas",
    openInReader = "Abrir en el lector",
    doneAction = "Listo",
    clearAction = "Limpiar",
    removeAction = "Quitar",
    moveUpAction = "Subir",
    moveDownAction = "Bajar",
    moveLeftAction = "Mover izquierda",
    moveRightAction = "Mover derecha",
    choosePdf = "Elegir PDF",
    changePdf = "Cambiar PDF",
    processingStatus = "Procesando sin conexión…",
    savedCopyNote = "Siempre guarda una copia nueva. Los archivos originales nunca se alteran.",
    genericError = "No se pudo completar la operación. Verifica el archivo e inténtalo de nuevo.",
    badgePdf = "PDF",
    mergeAddPdfs = "Agregar PDFs",
    mergeEmptyTitle = "Aún no hay PDFs seleccionados",
    mergeEmptyBody = "Agrega dos o más documentos PDF, ordena la lista y guarda una copia combinada.",
    mergeButton = "Unir y guardar copia",
    mergeNeedTwoHint = "Agrega al menos 2 PDFs para unir.",
    mergingStatus = "Uniendo PDFs sin conexión…",
    mergeSuccessTitle = "PDF combinado guardado",
    inspectingFileStatus = "Leyendo metadatos del PDF…",
    organizerEmptyTitle = "Selecciona un PDF para organizar",
    organizerEmptyBody = "Visualiza cada página en una cuadrícula de 3 columnas. Reordena, rota, elimina, extrae o divide por rango.",
    splitCardTitle = "División rápida por rango",
    splitRangeLabel = "Rango de páginas (ej. 1-10, 15)",
    splitRangePlaceholder = "1-3, 5",
    splitRangeButton = "Dividir rango",
    splitSuccessTitle = "PDF dividido guardado",
    rotate90Action = "Rotar 90°",
    deleteAction = "Eliminar",
    extractSelectedAction = "Extraer",
    selectAllAction = "Todo",
    clearSelectionAction = "Limpiar",
    saveOrganizedCopy = "Guardar copia organizada",
    organizerSuccessTitle = "Copia organizada guardada",
    extractSuccessTitle = "Páginas extraídas guardadas",
    keepOnePageWarning = "Debe permanecer al menos una página en el documento.",
    savingCopyStatus = "Guardando nueva copia PDF…",
    loadingPagesStatus = "Cargando páginas del documento…",
    directionToPdf = "Hacia PDF",
    directionFromPdf = "Desde PDF",
    imagesAddButton = "Agregar imágenes",
    imagesEmptyTitle = "Sin imágenes seleccionadas",
    imagesEmptyBody = "Selecciona una o más imágenes PNG o JPG, ordénalas y crea un PDF sin conexión.",
    imagesFitModeLabel = "Tamaño de página",
    fitModeA4 = "Ajustar a A4",
    fitModeOriginal = "Tamaño original",
    convertSavePdfButton = "Crear y guardar PDF",
    pdfToImagesFormatLabel = "Formato de imagen",
    pdfToImagesRangeLabel = "Rango de páginas (opcional)",
    pdfToImagesAllPagesPlaceholder = "Todas las páginas (o ej. 1-5)",
    pdfToImagesExportButton = "Elegir carpeta y exportar",
    pickSourceFileLabel = "Documento de origen",
    selectedFileLabel = "Archivo seleccionado",
    noFileSelected = "Ningún archivo seleccionado",
    convertToPdfAction = "Convertir y guardar PDF",
    convertFromPdfAction = "Convertir y guardar archivo",
    convertingStatus = "Convirtiendo sin conexión…",
    conversionSuccessTitle = "Conversión completada",
    pickDocxButton = "Elegir Word (.docx)",
    pickMarkdownButton = "Elegir Markdown (.md)",
    pickTextButton = "Elegir texto (.txt)",
    exportDocxButton = "Exportar como Word (.docx)",
    exportMarkdownButton = "Exportar como Markdown (.md)",
    exportTextButton = "Exportar como texto (.txt)",
    invalidRangeError = "Ingresa números de página válidos dentro del documento."
)

@Composable
fun rememberToolsStrings(): ToolsStrings {
    val configuration = LocalConfiguration.current
    val configLocale = ConfigurationCompat.getLocales(configuration).get(0)
    val defaultLocale = Locale.getDefault()

    return remember(configuration, configLocale, defaultLocale) {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        val resolvedLang = when {
            !appLocales.isEmpty -> appLocales.get(0)?.language
            configLocale != null -> configLocale.language
            else -> defaultLocale.language
        }
        val isEs = resolvedLang?.lowercase(Locale.ROOT)?.startsWith("es") == true
        if (isEs) SpanishToolsStrings else EnglishToolsStrings
    }
}
