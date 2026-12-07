package com.example.droidsample.graphics

import android.content.res.AssetManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.shapes.ArcShape
import android.graphics.drawable.shapes.OvalShape
import android.graphics.drawable.shapes.PathShape
import android.graphics.drawable.shapes.RectShape
import android.graphics.drawable.shapes.RoundRectShape
import android.graphics.drawable.shapes.Shape
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import android.graphics.fonts.FontVariationAxis
import android.graphics.fonts.SystemFonts
import android.graphics.text.LineBreakConfig
import android.graphics.text.LineBreaker
import android.graphics.text.MeasuredText
import android.graphics.text.PositionedGlyphs
import android.graphics.text.TextRunShaper
import android.os.Build
import androidx.annotation.RequiresApi
import java.nio.ByteBuffer

/**
 * Summary of a system [Font] discovered via [SystemFonts.getAvailableFonts].
 *
 * @property fileName Font file name or synthetic source label.
 * @property weight Font weight (`100..900`).
 * @property isItalic Whether the font slant is italic.
 * @property ttcIndex TrueType collection index.
 * @property axesTags Comma-separated variation axis tags (`wght`, `wdth`, etc.).
 * @property localeTag Locale list string for the font.
 * @property sourceId Source identifier from `Font.getSourceIdentifier()`.
 * @property ascentPx Font ascent metric in pixels.
 * @property descentPx Font descent metric in pixels.
 * @property glyphBoundsSummary Bounds of glyph `'A'` (`RectF`).
 */
data class SystemFontSummary(
    val fileName: String,
    val weight: Int,
    val isItalic: Boolean,
    val ttcIndex: Int,
    val axesTags: String,
    val localeTag: String,
    val sourceId: Int,
    val ascentPx: Float,
    val descentPx: Float,
    val glyphBoundsSummary: String,
)

/**
 * Result of building a variable [Typeface] and inspecting [FontVariationAxis] settings.
 *
 * @property variationSettings Canonical `FontVariationAxis.toFontVariationSettings` string.
 * @property axisCount Number of parsed variation axes.
 * @property usedVariableFamily Whether API 35 `FontFamily.Builder.buildVariableFamily()` was used.
 * @property typeface Created [Typeface] ready for Canvas/Compose rendering.
 */
data class VariableTypefaceResult(
    val variationSettings: String,
    val axisCount: Int,
    val usedVariableFamily: Boolean,
    val typeface: Typeface,
)

/**
 * Result of measuring and breaking text via [MeasuredText], [LineBreaker], and [LineBreakConfig].
 *
 * @property lineCount Number of computed lines.
 * @property lineWidths Widths of each computed line in pixels.
 * @property totalWidthPx Total measured text width in pixels.
 * @property firstCharWidthPx Width of the first character via `MeasuredText.getCharWidthAt(0)`.
 * @property textBounds Bounding box string via `MeasuredText.getBounds`.
 * @property breakStrategyLabel Active break strategy & line-break style summary.
 */
data class LineBreakPreviewResult(
    val lineCount: Int,
    val lineWidths: List<Float>,
    val totalWidthPx: Float,
    val firstCharWidthPx: Float,
    val textBounds: String,
    val breakStrategyLabel: String,
)

/**
 * Result of shaping a text run via [TextRunShaper] and inspecting [PositionedGlyphs].
 *
 * @property glyphCount Number of shaped glyphs.
 * @property totalAdvance Total horizontal advance in pixels.
 * @property ascent Run ascent in pixels.
 * @property descent Run descent in pixels.
 * @property sampleGlyphs First few glyphs formatted with ID, `(x, y)`, weight/italic overrides, and font name.
 */
data class ShapedRunReport(
    val glyphCount: Int,
    val totalAdvance: Float,
    val ascent: Float,
    val descent: Float,
    val sampleGlyphs: List<String>,
)

/**
 * Preset shape types rendered using `android.graphics.drawable.shapes.*`.
 */
enum class DrawableShapeKind {
    RECT,
    ROUND_RECT,
    OVAL,
    ARC,
    PATH_STAR,
}

/**
 * Result of rendering a [Shape] into a preview [Bitmap] and inspecting its [Outline].
 *
 * @property kind Selected [DrawableShapeKind].
 * @property width Shape width in pixels.
 * @property height Shape height in pixels.
 * @property outlineSummary Summary of the computed [Outline] bounds/radius.
 * @property bitmap Rendered preview [Bitmap].
 */
data class ShapePreviewResult(
    val kind: DrawableShapeKind,
    val width: Int,
    val height: Int,
    val outlineSummary: String,
    val bitmap: Bitmap,
)

/**
 * Lab engine exercising `android.graphics.fonts.*` (API 29+/35+), `android.graphics.text.*`
 * (API 29+/31+/33+), and `android.graphics.drawable.shapes.*` (API 1+).
 */
object VariableFontsAndTextLab {

    /**
     * Queries [SystemFonts.getAvailableFonts] on API 29+ and returns up to [limit] font summaries.
     */
    fun listSystemFonts(limit: Int = 20): List<SystemFontSummary> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        return listSystemFontsApi29(limit)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun listSystemFontsApi29(limit: Int): List<SystemFontSummary> {
        val paint = Paint().apply { textSize = 48f }
        val metrics = Paint.FontMetrics()
        val rect = RectF()
        return SystemFonts.getAvailableFonts()
            .asSequence()
            .sortedBy { it.file?.name ?: "font_${it.sourceIdentifier}" }
            .take(limit.coerceAtLeast(1))
            .map { font ->
                val style = font.style
                val axes = font.axes.orEmpty()
                font.getMetrics(paint, metrics)
                font.getGlyphBounds('A'.code, paint, rect)
                SystemFontSummary(
                    fileName = font.file?.name ?: "buffer#${font.sourceIdentifier}",
                    weight = style.weight,
                    isItalic = style.slant == FontStyle.FONT_SLANT_ITALIC,
                    ttcIndex = font.ttcIndex,
                    axesTags = if (axes.isEmpty()) "static" else axes.joinToString(",") { "${it.tag}=${it.styleValue}" },
                    localeTag = font.localeList.toLanguageTags().ifEmpty { "und" },
                    sourceId = font.sourceIdentifier,
                    ascentPx = metrics.ascent,
                    descentPx = metrics.descent,
                    glyphBoundsSummary = "[${"%.1f".format(rect.left)},${"%.1f".format(rect.top)}..${"%.1f".format(rect.right)},${"%.1f".format(rect.bottom)}]",
                )
            }
            .toList()
    }

    /**
     * Builds a variable [Typeface] from a system variable font (or fallback) with `wght`, `wdth`,
     * and `slnt` axes via [FontVariationAxis], [Font.Builder], and [FontFamily.Builder].
     */
    fun buildVariableTypeface(
        weight: Int = FontStyle.FONT_WEIGHT_NORMAL,
        widthPercent: Float = 100f,
        slantDegrees: Float = 0f,
    ): VariableTypefaceResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val fallback = Typeface.create(Typeface.SANS_SERIF, if (slantDegrees < -1f) Typeface.ITALIC else Typeface.NORMAL)
            return VariableTypefaceResult(
                variationSettings = "'wght' $weight, 'wdth' $widthPercent, 'slnt' $slantDegrees",
                axisCount = 3,
                usedVariableFamily = false,
                typeface = fallback,
            )
        }
        return buildVariableTypefaceApi29(weight, widthPercent, slantDegrees)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun buildVariableTypefaceApi29(
        weight: Int,
        widthPercent: Float,
        slantDegrees: Float,
    ): VariableTypefaceResult {
        val axes = arrayOf(
            FontVariationAxis("wght", weight.coerceIn(FontStyle.FONT_WEIGHT_THIN, FontStyle.FONT_WEIGHT_BLACK).toFloat()),
            FontVariationAxis("wdth", widthPercent.coerceIn(50f, 200f)),
            FontVariationAxis("slnt", slantDegrees.coerceIn(-15f, 0f)),
        )
        val settingsStr = FontVariationAxis.toFontVariationSettings(axes)
        val parsedAxes = FontVariationAxis.fromFontVariationSettings(settingsStr).orEmpty()

        val variableFont = SystemFonts.getAvailableFonts().firstOrNull {
            !it.axes.isNullOrEmpty() && it.file != null
        }
        if (variableFont == null) {
            val tf = Typeface.create(Typeface.SANS_SERIF, if (slantDegrees < -1f) Typeface.ITALIC else Typeface.NORMAL)
            return VariableTypefaceResult(settingsStr, parsedAxes.size, false, tf)
        }

        val slantConst = if (slantDegrees < -1f) FontStyle.FONT_SLANT_ITALIC else FontStyle.FONT_SLANT_UPRIGHT
        val builtFont = Font.Builder(variableFont)
            .setWeight(weight.coerceIn(100, 900))
            .setSlant(slantConst)
            .setTtcIndex(variableFont.ttcIndex)
            .setFontVariationSettings(axes)
            .build()

        val familyBuilder = FontFamily.Builder(builtFont)
        var usedVarFamily = false
        val family = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            usedVarFamily = true
            buildVariableFamilyApi35(familyBuilder)
        } else {
            familyBuilder.build()
        }
        val typeface = Typeface.CustomFallbackBuilder(family)
            .setStyle(FontStyle(weight.coerceIn(100, 900), slantConst))
            .build()

        return VariableTypefaceResult(
            variationSettings = settingsStr,
            axisCount = parsedAxes.size,
            usedVariableFamily = usedVarFamily,
            typeface = typeface,
        )
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun buildVariableFamilyApi35(builder: FontFamily.Builder): FontFamily {
        return builder.buildVariableFamily() ?: builder.build()
    }

    /**
     * Measures [text] and computes line breaks using [MeasuredText], [LineBreaker], and
     * (on API 33+) [LineBreakConfig].
     */
    fun computeLineBreaks(
        text: String,
        maxWidthPx: Float,
        breakStrategy: Int = 1,
        lineBreakStyle: Int = 2,
        justifyInterWord: Boolean = false,
    ): LineBreakPreviewResult {
        if (text.isEmpty()) {
            return LineBreakPreviewResult(0, emptyList(), 0f, 0f, "empty", "empty")
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val paint = Paint().apply { textSize = 42f }
            val w = paint.measureText(text)
            return LineBreakPreviewResult(1, listOf(w), w, paint.measureText(text, 0, 1), "API < 29", "legacy")
        }
        return computeLineBreaksApi29(text, maxWidthPx, breakStrategy, lineBreakStyle, justifyInterWord)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun computeLineBreaksApi29(
        text: String,
        maxWidthPx: Float,
        breakStrategy: Int,
        lineBreakStyle: Int,
        justifyInterWord: Boolean,
    ): LineBreakPreviewResult {
        val paint = Paint().apply { textSize = 42f }
        val chars = text.toCharArray()
        val measuredBuilder = MeasuredText.Builder(chars)
            .setComputeHyphenation(MeasuredText.Builder.HYPHENATION_MODE_NORMAL)
            .setComputeLayout(true)

        val strategyLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val baseConfig = LineBreakConfig.Builder()
                .setLineBreakStyle(lineBreakStyle)
                .setLineBreakWordStyle(LineBreakConfig.LINE_BREAK_WORD_STYLE_PHRASE)
                .setHyphenation(LineBreakConfig.HYPHENATION_ENABLED)
                .build()
            val mergedConfig = LineBreakConfig.Builder()
                .setLineBreakStyle(LineBreakConfig.LINE_BREAK_STYLE_AUTO)
                .build()
                .let { LineBreakConfig.Builder().merge(baseConfig).merge(it).build() }
            measuredBuilder.appendStyleRun(paint, mergedConfig, chars.size, false)
            "strategy=$breakStrategy, lbStyle=$lineBreakStyle"
        } else {
            measuredBuilder.appendStyleRun(paint, chars.size, false)
            "strategy=$breakStrategy"
        }

        val measured = measuredBuilder.build()
        val bounds = Rect()
        measured.getBounds(0, chars.size, bounds)
        val totalWidth = measured.getWidth(0, chars.size)
        val firstCharWidth = measured.getCharWidthAt(0)

        val breaker = LineBreaker.Builder()
            .setBreakStrategy(breakStrategy)
            .setHyphenationFrequency(LineBreaker.HYPHENATION_FREQUENCY_NORMAL)
            .setJustificationMode(
                if (justifyInterWord) LineBreaker.JUSTIFICATION_MODE_INTER_WORD
                else LineBreaker.JUSTIFICATION_MODE_NONE
            )
            .setIndents(intArrayOf(0))
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    setUseBoundsForWidth(true)
                }
            }
            .build()

        val constraints = LineBreaker.ParagraphConstraints().apply {
            width = maxWidthPx.coerceAtLeast(80f)
        }
        val result = breaker.computeLineBreaks(measured, constraints, 0)
        val widths = (0 until result.lineCount).map { idx -> result.getLineWidth(idx) }

        return LineBreakPreviewResult(
            lineCount = result.lineCount,
            lineWidths = widths,
            totalWidthPx = totalWidth,
            firstCharWidthPx = firstCharWidth,
            textBounds = "${bounds.width()}x${bounds.height()}",
            breakStrategyLabel = strategyLabel,
        )
    }

    /**
     * Shapes [text] using [TextRunShaper.shapeTextRun] (API 31+) and inspects [PositionedGlyphs].
     */
    fun shapeTextRun(text: String, typeface: Typeface = Typeface.DEFAULT): ShapedRunReport {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || text.isEmpty()) {
            return ShapedRunReport(0, 0f, 0f, 0f, listOf("TextRunShaper requires API 31+"))
        }
        return shapeTextRunApi31(text, typeface)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun shapeTextRunApi31(text: String, typeface: Typeface): ShapedRunReport {
        val paint = Paint().apply {
            textSize = 48f
            this.typeface = typeface
        }
        val glyphs: PositionedGlyphs = TextRunShaper.shapeTextRun(
            text,
            0,
            text.length,
            0,
            text.length,
            0f,
            0f,
            false,
            paint,
        )
        val count = glyphs.glyphCount()
        val samples = (0 until count.coerceAtMost(8)).map { i ->
            val fontName = glyphs.getFont(i).file?.name ?: "sys"
            "#${glyphs.getGlyphId(i)} @(${"%.1f".format(glyphs.getGlyphX(i))},${"%.1f".format(glyphs.getGlyphY(i))}) " +
                "w=${glyphs.getWeightOverride(i)} it=${glyphs.getItalicOverride(i)} [$fontName]"
        }
        return ShapedRunReport(
            glyphCount = count,
            totalAdvance = glyphs.advance,
            ascent = glyphs.ascent,
            descent = glyphs.descent,
            sampleGlyphs = samples,
        )
    }

    /**
     * Renders a [DrawableShapeKind] via `android.graphics.drawable.shapes.*` into a [Bitmap]
     * and extracts its [Outline] summary.
     */
    fun renderShapePreview(
        kind: DrawableShapeKind,
        width: Int = 240,
        height: Int = 240,
        colorInt: Int = 0xFF38BDF8.toInt(),
    ): ShapePreviewResult {
        val shape: Shape = when (kind) {
            DrawableShapeKind.RECT -> RectShape()
            DrawableShapeKind.ROUND_RECT -> RoundRectShape(
                floatArrayOf(36f, 36f, 36f, 36f, 12f, 12f, 12f, 12f),
                RectF(12f, 12f, 12f, 12f),
                floatArrayOf(18f, 18f, 18f, 18f, 6f, 6f, 6f, 6f),
            )
            DrawableShapeKind.OVAL -> OvalShape()
            DrawableShapeKind.ARC -> ArcShape(-45f, 270f)
            DrawableShapeKind.PATH_STAR -> {
                val path = Path().apply {
                    moveTo(50f, 5f)
                    lineTo(63f, 38f)
                    lineTo(98f, 38f)
                    lineTo(70f, 59f)
                    lineTo(80f, 94f)
                    lineTo(50f, 73f)
                    lineTo(20f, 94f)
                    lineTo(30f, 59f)
                    lineTo(2f, 38f)
                    lineTo(37f, 38f)
                    close()
                }
                PathShape(path, 100f, 100f)
            }
        }
        shape.resize(width.toFloat(), height.toFloat())
        val outline = Outline()
        shape.getOutline(outline)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorInt
            style = Paint.Style.FILL
        }
        shape.draw(canvas, paint)

        val outRect = Rect()
        val hasRect = outline.getRect(outRect)
        val summary = "size=${shape.width.toInt()}x${shape.height.toInt()}, " +
            "outline=${if (hasRect) outRect.toShortString() else "path/empty"}, r=${"%.1f".format(outline.radius)}"

        return ShapePreviewResult(
            kind = kind,
            width = width,
            height = height,
            outlineSummary = summary,
            bitmap = bitmap,
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun createFontFromBufferOrNull(buffer: ByteBuffer): Font? {
        if (!buffer.hasRemaining()) return null
        return runCatching { Font.Builder(buffer).build() }.getOrNull()
    }
}
