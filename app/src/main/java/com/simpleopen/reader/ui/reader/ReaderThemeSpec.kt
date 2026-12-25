package com.simpleopen.reader.ui.reader

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import com.simpleopen.reader.domain.model.ReadingTheme

/**
 * Editorial reading palette and GPU-accelerated PDF ColorFilter for Simple Reader's 3 reading themes:
 * - [ReadingTheme.NORMAL]: Crisp white paper with warm alabaster chrome (#FAF8F5) & deep charcoal ink.
 * - [ReadingTheme.DARK]: Natural Dark View (#121211 / #141413) with soft parchment ink (#ECE8E1) and
 *   hue-preserving luminance inversion (invert + 180° hue rotation) so diagrams, photos, and highlights
 *   keep their true colors.
 * - [ReadingTheme.SEPIA]: Warm vellum paper (#F3EAD8) with espresso ink (#2B231A) for eye comfort.
 */
@Immutable
data class ReaderPalette(
    val theme: ReadingTheme,
    val canvasBackground: Color,
    val pageBackground: Color,
    val chromeBackground: Color,
    val elevatedSurface: Color,
    val primaryInk: Color,
    val secondaryInk: Color,
    val hairline: Color,
    val accent: Color,
    val onAccent: Color,
    val accentContainer: Color,
    val onAccentContainer: Color,
    val codeBackground: Color,
    val quoteBar: Color,
    val searchHighlightBg: Color,
    val searchHighlightActiveBg: Color,
    val searchHighlightInk: Color,
    val errorColor: Color,
    val pdfColorFilter: ColorFilter?
)

object ReaderThemeSpec {

    /**
     * Hardware-accelerated 4x5 ColorMatrix combining RGB inversion + 180° luminance-preserving
     * hue rotation (using perceptual luma weights wR=0.299, wG=0.587, wB=0.114), remapped cleanly
     * from [0..255] onto softened warm dark page #141413 (20, 20, 19) through soft parchment
     * ink #ECE8E1 (236, 232, 225):
     * - Pure White (255, 255, 255) -> #141413 (20, 20, 19)
     * - Pure Black (0, 0, 0)       -> #ECE8E1 (236, 232, 225)
     * - Colored graphics, links & highlights preserve their natural hue (blue stays blue,
     *   green stays green, red stays coral-red, yellow highlights become warm dark amber).
     */
    private val NaturalDarkPdfColorFilter: ColorFilter by lazy {
        val scaleR = (236f - 20f) / 255f // 0.84705883f
        val scaleG = (232f - 20f) / 255f // 0.83137256f
        val scaleB = (225f - 19f) / 255f // 0.80784315f

        val matrix = ColorMatrix(
            floatArrayOf(
                0.402f * scaleR, -1.174f * scaleR, -0.228f * scaleR, 0f, 255f * scaleR + 20f,
                -0.598f * scaleG, -0.174f * scaleG, -0.228f * scaleG, 0f, 255f * scaleG + 20f,
                -0.598f * scaleB, -1.174f * scaleB, 0.772f * scaleB, 0f, 255f * scaleB + 19f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        ColorFilter.colorMatrix(matrix)
    }

    /**
     * Warm vellum sepia 4x5 ColorMatrix mapping pure white (#FFFFFF) to #F3EAD8 (243, 234, 216)
     * and pure black (#000000) to espresso ink #2B231A (43, 35, 26) while preserving gentle color
     * distinction in figures and links.
     */
    private val SepiaPdfColorFilter: ColorFilter by lazy {
        val scaleR = (243f - 43f) / 255f // 200 / 255
        val scaleG = (234f - 35f) / 255f // 199 / 255
        val scaleB = (216f - 26f) / 255f // 190 / 255

        val matrix = ColorMatrix(
            floatArrayOf(
                0.85f * scaleR, 0.12f * scaleR, 0.03f * scaleR, 0f, 43f,
                0.08f * scaleG, 0.86f * scaleG, 0.06f * scaleG, 0f, 35f,
                0.05f * scaleB, 0.13f * scaleB, 0.82f * scaleB, 0f, 26f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        ColorFilter.colorMatrix(matrix)
    }

    private val NormalPalette = ReaderPalette(
        theme = ReadingTheme.NORMAL,
        canvasBackground = Color(0xFFFAF8F5),
        pageBackground = Color(0xFFFFFFFF),
        chromeBackground = Color(0xF7FAF8F5),
        elevatedSurface = Color(0xFFF2EDE6),
        primaryInk = Color(0xFF191816),
        secondaryInk = Color(0xFF5C5852),
        hairline = Color(0xFFE2DDD5),
        accent = Color(0xFF2C3E50),
        onAccent = Color(0xFFFAF8F5),
        accentContainer = Color(0xFFDCE3EA),
        onAccentContainer = Color(0xFF182532),
        codeBackground = Color(0xFFF2EFE9),
        quoteBar = Color(0xFF8C6D46),
        searchHighlightBg = Color(0xFFF5E09B),
        searchHighlightActiveBg = Color(0xFFE8B44C),
        searchHighlightInk = Color(0xFF191816),
        errorColor = Color(0xFF9E3A33),
        pdfColorFilter = null
    )

    private val NaturalDarkPalette = ReaderPalette(
        theme = ReadingTheme.DARK,
        canvasBackground = Color(0xFF121211),
        pageBackground = Color(0xFF141413),
        chromeBackground = Color(0xF7191816),
        elevatedSurface = Color(0xFF23211E),
        primaryInk = Color(0xFFECE8E1),
        secondaryInk = Color(0xFFA09A90),
        hairline = Color(0xFF2E2C28),
        accent = Color(0xFFC5A47E),
        onAccent = Color(0xFF1F170E),
        accentContainer = Color(0xFF3A2E20),
        onAccentContainer = Color(0xFFF0E4D4),
        codeBackground = Color(0xFF1D1C1A),
        quoteBar = Color(0xFFC5A47E),
        searchHighlightBg = Color(0xFF52421E),
        searchHighlightActiveBg = Color(0xFF8C6B23),
        searchHighlightInk = Color(0xFFFFF8E8),
        errorColor = Color(0xFFE08A82),
        pdfColorFilter = NaturalDarkPdfColorFilter
    )

    private val SepiaPalette = ReaderPalette(
        theme = ReadingTheme.SEPIA,
        canvasBackground = Color(0xFFEBE1CD),
        pageBackground = Color(0xFFF3EAD8),
        chromeBackground = Color(0xF7EFE5D2),
        elevatedSurface = Color(0xFFE5D9C2),
        primaryInk = Color(0xFF2B231A),
        secondaryInk = Color(0xFF665746),
        hairline = Color(0xFFD6C8B0),
        accent = Color(0xFF7A5530),
        onAccent = Color(0xFFFBF6EC),
        accentContainer = Color(0xFFDFCFB5),
        onAccentContainer = Color(0xFF2B1D0E),
        codeBackground = Color(0xFFE8DEC9),
        quoteBar = Color(0xFF8C663E),
        searchHighlightBg = Color(0xFFE8C974),
        searchHighlightActiveBg = Color(0xFFD9A33A),
        searchHighlightInk = Color(0xFF221A12),
        errorColor = Color(0xFF96352E),
        pdfColorFilter = SepiaPdfColorFilter
    )

    fun paletteFor(theme: ReadingTheme): ReaderPalette = when (theme) {
        ReadingTheme.NORMAL -> NormalPalette
        ReadingTheme.DARK -> NaturalDarkPalette
        ReadingTheme.SEPIA -> SepiaPalette
    }
}
