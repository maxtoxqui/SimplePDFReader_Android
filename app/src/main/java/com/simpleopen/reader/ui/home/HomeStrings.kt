package com.simpleopen.reader.ui.home

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.os.ConfigurationCompat
import androidx.core.os.LocaleListCompat
import com.simpleopen.reader.model.BackupSummary
import com.simpleopen.reader.model.DocumentType
import com.simpleopen.reader.model.RecentDocument
import java.text.DateFormat
import java.util.Date
import java.util.Locale

enum class AppLanguageOption(val tag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    SPANISH("es")
}

fun resolveCurrentLanguageOption(): AppLanguageOption {
    val locales = AppCompatDelegate.getApplicationLocales()
    if (locales.isEmpty) return AppLanguageOption.SYSTEM
    val firstTag = locales.get(0)?.language?.lowercase(Locale.ROOT).orEmpty()
    return when {
        firstTag.startsWith("es") -> AppLanguageOption.SPANISH
        firstTag.startsWith("en") -> AppLanguageOption.ENGLISH
        else -> AppLanguageOption.SYSTEM
    }
}

fun applyApplicationLanguage(option: AppLanguageOption) {
    val localeList = if (option.tag.isEmpty()) {
        LocaleListCompat.getEmptyLocaleList()
    } else {
        LocaleListCompat.forLanguageTags(option.tag)
    }
    AppCompatDelegate.setApplicationLocales(localeList)
}

@Immutable
data class HomeStrings(
    val isSpanish: Boolean,
    val appTitle: String,
    val librarySubtitle: String,
    val navLibrary: String,
    val navTools: String,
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
    val settingsContentDesc: String,
    val settingsTitle: String,
    val settingsSubtitle: String,
    val languageSectionTitle: String,
    val languageSystem: String,
    val languageEnglish: String,
    val languageSpanish: String,
    val defaultThemeSectionTitle: String,
    val themeNormal: String,
    val themeNormalDesc: String,
    val themeNaturalDark: String,
    val themeNaturalDarkDesc: String,
    val themeSepia: String,
    val themeSepiaDesc: String,
    val backupSectionTitle: String,
    val backupSectionDescription: String,
    val backupExportButton: String,
    val backupRestoreButton: String,
    val backupExportingStatus: String,
    val backupRestoringStatus: String,
    val backupExportFailedMessage: String,
    val backupRestoreFailedMessage: String,
    val offlineBadgeTitle: String,
    val offlineBadgeSubtitle: String,
    val unsupportedFileMessage: String,
    val errorOpeningFileMessage: String,
    val openingDocumentStatus: String
) {
    fun formatBackupSaved(summary: BackupSummary): String {
        val counts = formatBackupSummaryCounts(summary)
        return if (isSpanish) {
            "Respaldo guardado ($counts)"
        } else {
            "Backup saved ($counts)"
        }
    }

    fun formatBackupRestored(summary: BackupSummary): String {
        val counts = formatBackupSummaryCounts(summary)
        return if (isSpanish) {
            "Respaldo restaurado ($counts)"
        } else {
            "Backup restored ($counts)"
        }
    }

    private fun formatBackupSummaryCounts(summary: BackupSummary): String {
        val docs = summary.documentsCount
        val highlights = summary.highlightsCount
        val notes = summary.flagsCount + summary.commentsCount
        return if (isSpanish) {
            val docsLabel = if (docs == 1) "1 doc" else "$docs docs"
            val highlightsLabel = if (highlights == 1) "1 resaltado" else "$highlights resaltados"
            val notesLabel = if (notes == 1) "1 nota" else "$notes notas"
            "$docsLabel, $highlightsLabel, $notesLabel"
        } else {
            val docsLabel = if (docs == 1) "1 doc" else "$docs docs"
            val highlightsLabel = if (highlights == 1) "1 highlight" else "$highlights highlights"
            val notesLabel = if (notes == 1) "1 note" else "$notes notes"
            "$docsLabel, $highlightsLabel, $notesLabel"
        }
    }

    fun formatDocumentCount(count: Int): String {
        if (count <= 0) return ""
        return if (isSpanish) {
            if (count == 1) "1 documento" else "$count documentos"
        } else {
            if (count == 1) "1 document" else "$count documents"
        }
    }

    fun formatPageProgress(doc: RecentDocument): String {
        val clampedPercent = doc.progressPercent.coerceIn(0, 100)
        return when (doc.docType) {
            DocumentType.MARKDOWN -> "Markdown • $clampedPercent%"
            DocumentType.PDF -> {
                if (doc.pageCount > 0) {
                    val page = (doc.lastPage + 1).coerceIn(1, doc.pageCount)
                    if (isSpanish) {
                        "Página $page de ${doc.pageCount} • $clampedPercent%"
                    } else {
                        "Page $page of ${doc.pageCount} • $clampedPercent%"
                    }
                } else {
                    val page = (doc.lastPage + 1).coerceAtLeast(1)
                    if (isSpanish) {
                        "Página $page • $clampedPercent%"
                    } else {
                        "Page $page • $clampedPercent%"
                    }
                }
            }
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return if (isSpanish) "—" else "—"
        val locale = if (isSpanish) Locale("es", "MX") else Locale.US
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> {
                val kb = bytes / 1024.0
                String.format(locale, if (kb >= 100) "%.0f KB" else "%.1f KB", kb)
            }
            bytes < 1024L * 1024L * 1024L -> {
                val mb = bytes / (1024.0 * 1024.0)
                String.format(locale, if (mb >= 100) "%.0f MB" else "%.1f MB", mb)
            }
            else -> {
                val gb = bytes / (1024.0 * 1024.0 * 1024.0)
                String.format(locale, "%.2f GB", gb)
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
            minutes < 1L -> if (isSpanish) "Ahora mismo" else "Just now"
            minutes < 60L -> if (isSpanish) "Hace ${minutes} min" else "${minutes}m ago"
            hours < 24L -> if (isSpanish) "Hace ${hours} h" else "${hours}h ago"
            days == 1L -> if (isSpanish) "Ayer" else "Yesterday"
            days < 7L -> if (isSpanish) "Hace $days días" else "${days}d ago"
            else -> {
                val locale = if (isSpanish) Locale("es", "MX") else Locale.US
                DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(epochMs))
            }
        }
    }
}

private val EnglishHomeStrings = HomeStrings(
    isSpanish = false,
    appTitle = "Simple Reader",
    librarySubtitle = "Personal Library",
    navLibrary = "Library",
    navTools = "Tools",
    openDocument = "Open Document",
    searchPlaceholder = "Filter library by title…",
    clearSearch = "Clear search",
    filterAll = "All",
    filterPdf = "PDF",
    filterMarkdown = "Markdown",
    badgePdf = "PDF",
    badgeMd = "MD",
    sectionPinned = "Pinned",
    sectionRecent = "Recent Documents",
    viewList = "List view",
    viewGrid = "Grid view",
    emptyTitle = "Your quiet reading room",
    emptyBody = "Open any PDF or Markdown document from your device. Everything stays private and completely offline.",
    emptySupportedNote = "PDF (.pdf)  •  Markdown (.md)",
    noFilterMatchesTitle = "No matching documents",
    noFilterMatchesBody = "Try adjusting your title search or format filter.",
    clearFilters = "Clear filters",
    actionOpen = "Open",
    actionPin = "Pin to top",
    actionUnpin = "Unpin",
    actionRemoveRecent = "Remove from Recents",
    moreOptions = "Document options",
    settingsContentDesc = "Preferences & Language",
    settingsTitle = "Reading Preferences",
    settingsSubtitle = "Interface language & default canvas",
    languageSectionTitle = "Interface Language",
    languageSystem = "System Default",
    languageEnglish = "English",
    languageSpanish = "Español",
    defaultThemeSectionTitle = "Default Reading Theme",
    themeNormal = "Normal",
    themeNormalDesc = "Crisp paper & dark ink",
    themeNaturalDark = "Natural Dark",
    themeNaturalDarkDesc = "Dark canvas, natural colors preserved",
    themeSepia = "Sepia",
    themeSepiaDesc = "Warm vellum eye comfort",
    backupSectionTitle = "Backup & Restore",
    backupSectionDescription = "Save or restore your library, reading progress, highlights, flags, and comments in a local offline file.",
    backupExportButton = "Export Backup",
    backupRestoreButton = "Restore Backup",
    backupExportingStatus = "Exporting…",
    backupRestoringStatus = "Restoring…",
    backupExportFailedMessage = "Unable to save the backup file. Please try again.",
    backupRestoreFailedMessage = "Unable to restore backup. Please choose a valid backup file.",
    offlineBadgeTitle = "100% Offline • Realme C53 Optimized",
    offlineBadgeSubtitle = "Zero network permissions. Your documents never leave this device.",
    unsupportedFileMessage = "Please select a PDF (.pdf) or Markdown (.md) document.",
    errorOpeningFileMessage = "Unable to open the selected document.",
    openingDocumentStatus = "Opening…"
)

private val SpanishHomeStrings = HomeStrings(
    isSpanish = true,
    appTitle = "Simple Reader",
    librarySubtitle = "Biblioteca personal",
    navLibrary = "Biblioteca",
    navTools = "Herramientas",
    openDocument = "Abrir documento",
    searchPlaceholder = "Filtrar biblioteca por título…",
    clearSearch = "Limpiar búsqueda",
    filterAll = "Todos",
    filterPdf = "PDF",
    filterMarkdown = "Markdown",
    badgePdf = "PDF",
    badgeMd = "MD",
    sectionPinned = "Fijados",
    sectionRecent = "Documentos recientes",
    viewList = "Vista de lista",
    viewGrid = "Vista de cuadrícula",
    emptyTitle = "Tu espacio de lectura",
    emptyBody = "Abre cualquier documento PDF o Markdown desde tu dispositivo. Todo permanece privado y 100% sin conexión.",
    emptySupportedNote = "PDF (.pdf)  •  Markdown (.md)",
    noFilterMatchesTitle = "Sin documentos coincidentes",
    noFilterMatchesBody = "Prueba ajustando la búsqueda por título o el filtro de formato.",
    clearFilters = "Limpiar filtros",
    actionOpen = "Abrir",
    actionPin = "Fijar arriba",
    actionUnpin = "Desfijar",
    actionRemoveRecent = "Quitar de recientes",
    moreOptions = "Opciones del documento",
    settingsContentDesc = "Preferencias e idioma",
    settingsTitle = "Preferencias de lectura",
    settingsSubtitle = "Idioma de la interfaz y lienzo predeterminado",
    languageSectionTitle = "Idioma de la interfaz",
    languageSystem = "Predeterminado del sistema",
    languageEnglish = "English",
    languageSpanish = "Español",
    defaultThemeSectionTitle = "Tema de lectura predeterminado",
    themeNormal = "Normal",
    themeNormalDesc = "Papel claro y tinta oscura",
    themeNaturalDark = "Oscuro natural",
    themeNaturalDarkDesc = "Fondo oscuro conservando colores reales",
    themeSepia = "Sepia",
    themeSepiaDesc = "Pergamino cálido para descanso visual",
    backupSectionTitle = "Respaldo y restauración",
    backupSectionDescription = "Guarda o restaura tu biblioteca, progreso de lectura, resaltados, banderas y comentarios en un archivo local sin conexión.",
    backupExportButton = "Exportar respaldo",
    backupRestoreButton = "Restaurar respaldo",
    backupExportingStatus = "Exportando…",
    backupRestoringStatus = "Restaurando…",
    backupExportFailedMessage = "No se pudo guardar el archivo de respaldo. Inténtalo de nuevo.",
    backupRestoreFailedMessage = "No se pudo restaurar el respaldo. Selecciona un archivo de respaldo válido.",
    offlineBadgeTitle = "100% Sin conexión • Optimizado para Realme C53",
    offlineBadgeSubtitle = "Cero permisos de red. Tus documentos nunca salen de tu dispositivo.",
    unsupportedFileMessage = "Selecciona un documento PDF (.pdf) o Markdown (.md).",
    errorOpeningFileMessage = "No se pudo abrir el documento seleccionado.",
    openingDocumentStatus = "Abriendo…"
)

@Composable
fun rememberHomeStrings(languageOption: AppLanguageOption): HomeStrings {
    val configuration = LocalConfiguration.current
    val configLocale = ConfigurationCompat.getLocales(configuration).get(0)
    val defaultLocale = Locale.getDefault()

    return remember(languageOption, configLocale, defaultLocale) {
        val isEs = when (languageOption) {
            AppLanguageOption.SPANISH -> true
            AppLanguageOption.ENGLISH -> false
            AppLanguageOption.SYSTEM -> {
                val appLocales = AppCompatDelegate.getApplicationLocales()
                val resolvedLang = when {
                    !appLocales.isEmpty -> appLocales.get(0)?.language
                    configLocale != null -> configLocale.language
                    else -> defaultLocale.language
                }
                resolvedLang?.lowercase(Locale.ROOT)?.startsWith("es") == true
            }
        }
        if (isEs) SpanishHomeStrings else EnglishHomeStrings
    }
}
