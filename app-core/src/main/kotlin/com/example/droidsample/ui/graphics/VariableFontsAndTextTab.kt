package com.example.droidsample.ui.graphics

import android.graphics.Paint
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.example.droidsample.graphics.DrawableShapeKind
import com.example.droidsample.graphics.LineBreakPreviewResult
import com.example.droidsample.graphics.ShapedRunReport
import com.example.droidsample.graphics.SystemFontSummary
import com.example.droidsample.graphics.VariableFontsAndTextLab
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField

/**
 * Interactive tab for `android.graphics.fonts.*`, `android.graphics.text.*`,
 * and `android.graphics.drawable.shapes.*`.
 */
@Composable
internal fun VariableFontsAndTextTab(
    modifier: Modifier = Modifier,
) {
    var weight by remember { mutableIntStateOf(400) }
    var widthPercent by remember { mutableFloatStateOf(100f) }
    var slantDegrees by remember { mutableFloatStateOf(0f) }
    var sampleText by remember { mutableStateOf("DroidSample Typography: 1234567890 & Variable Axes!") }

    val typefaceResult = remember(weight, widthPercent, slantDegrees) {
        VariableFontsAndTextLab.buildVariableTypeface(weight, widthPercent, slantDegrees)
    }

    var systemFonts by remember { mutableStateOf<List<SystemFontSummary>>(emptyList()) }
    var lineBreakWidth by remember { mutableFloatStateOf(480f) }
    var breakStrategy by remember { mutableIntStateOf(1) }
    var lineBreakStyle by remember { mutableIntStateOf(2) }
    var justifyInterWord by remember { mutableStateOf(false) }
    var lineBreakResult by remember { mutableStateOf<LineBreakPreviewResult?>(null) }
    var shapedReport by remember { mutableStateOf<ShapedRunReport?>(null) }
    var selectedShape by remember { mutableStateOf(DrawableShapeKind.ROUND_RECT) }

    val primaryColorInt = MaterialTheme.colorScheme.primary.toArgb()
    val onSurfaceColorInt = MaterialTheme.colorScheme.onSurface.toArgb()
    val shapePreview = remember(selectedShape, primaryColorInt) {
        VariableFontsAndTextLab.renderShapePreview(selectedShape, colorInt = primaryColorInt)
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Variable Fonts & Axes (API 29+ / 35+)",
                subtitle = "Adjust wght, wdth, and slnt axes via FontVariationAxis & FontFamily.Builder",
            ) {
                LabTextField(
                    value = sampleText,
                    onValueChange = { sampleText = it },
                    label = "Sample Text",
                    singleLine = true,
                )
                LabLabeledSlider(
                    label = "Weight (wght)",
                    value = weight.toFloat(),
                    onValueChange = { weight = it.toInt() },
                    valueText = weight.toString(),
                    valueRange = 100f..900f,
                )
                LabLabeledSlider(
                    label = "Width (wdth)",
                    value = widthPercent,
                    onValueChange = { widthPercent = it },
                    valueText = "${widthPercent.toInt()}%",
                    valueRange = 60f..150f,
                )
                LabLabeledSlider(
                    label = "Slant (slnt)",
                    value = slantDegrees,
                    onValueChange = { slantDegrees = it },
                    valueText = "${"%.1f".format(slantDegrees)} deg",
                    valueRange = -15f..0f,
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp),
                ) {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = onSurfaceColorInt
                        textSize = 48f
                        typeface = typefaceResult.typeface
                    }
                    drawContext.canvas.nativeCanvas.drawText(sampleText, 16f, 52f, paint)
                }
                LabBooleanList(
                    "API 35 buildVariableFamily()" to typefaceResult.usedVariableFamily,
                    trueLabel = "Used",
                    falseLabel = "Fallback",
                )
                LabKeyValueList(
                    "Variation Settings" to typefaceResult.variationSettings,
                    "Parsed Axis Count" to typefaceResult.axisCount.toString(),
                    "Typeface Hash" to typefaceResult.typeface.hashCode().toString(),
                    monospace = true,
                )
            }
        }

        item {
            LabSectionCard(
                title = "MeasuredText, LineBreaker & TextRunShaper",
                subtitle = "Exercises LineBreakConfig (API 33+), LineBreaker (API 29+), and PositionedGlyphs (API 31+)",
            ) {
                LabLabeledSlider(
                    label = "Paragraph Width",
                    value = lineBreakWidth,
                    onValueChange = { lineBreakWidth = it },
                    valueText = "${lineBreakWidth.toInt()} px",
                    valueRange = 160f..960f,
                )
                LabChipSelector(
                    options = listOf(0 to "SIMPLE", 1 to "HIGH_QUALITY", 2 to "BALANCED"),
                    selected = listOf(0 to "SIMPLE", 1 to "HIGH_QUALITY", 2 to "BALANCED").first { it.first == breakStrategy },
                    onSelect = { breakStrategy = it.first },
                    labelProvider = { it.second },
                )
                LabChipSelector(
                    options = listOf(0 to "LB_NONE", 1 to "LB_LOOSE", 2 to "LB_NORMAL", 3 to "LB_STRICT"),
                    selected = listOf(0 to "LB_NONE", 1 to "LB_LOOSE", 2 to "LB_NORMAL", 3 to "LB_STRICT").first { it.first == lineBreakStyle },
                    onSelect = { lineBreakStyle = it.first },
                    labelProvider = { it.second },
                )
                LabSwitchRow(
                    title = "Inter-Word Justification",
                    checked = justifyInterWord,
                    onCheckedChange = { justifyInterWord = it },
                )
                LabQuickActions(
                    "Compute Line Breaks" to {
                        lineBreakResult = VariableFontsAndTextLab.computeLineBreaks(
                            text = sampleText,
                            maxWidthPx = lineBreakWidth,
                            breakStrategy = breakStrategy,
                            lineBreakStyle = lineBreakStyle,
                            justifyInterWord = justifyInterWord,
                        )
                    },
                    "Shape Text Run" to {
                        shapedReport = VariableFontsAndTextLab.shapeTextRun(sampleText, typefaceResult.typeface)
                    },
                    style = LabActionStyle.TONAL,
                )
                lineBreakResult?.let { lb ->
                    LabKeyValueList(
                        "Line Count" to lb.lineCount.toString(),
                        "Line Widths (px)" to lb.lineWidths.joinToString(", ") { "%.1f".format(it) },
                        "Total Width (px)" to "%.1f".format(lb.totalWidthPx),
                        "First Char Width (px)" to "%.1f".format(lb.firstCharWidthPx),
                        "Text Bounds" to lb.textBounds,
                        "Strategy" to lb.breakStrategyLabel,
                        monospace = true,
                    )
                }
                shapedReport?.let { sr ->
                    LabKeyValueList(
                        "Shaped Glyphs" to sr.glyphCount.toString(),
                        "Total Advance" to "%.1f".format(sr.totalAdvance),
                        "Ascent / Descent" to "${"%.1f".format(sr.ascent)} / ${"%.1f".format(sr.descent)}",
                        "Sample Glyphs" to sr.sampleGlyphs.joinToString("\n"),
                        monospace = true,
                    )
                }
            }
        }

        item {
            LabSectionCard(
                title = "Drawable Shapes & Outline Preview",
                subtitle = "android.graphics.drawable.shapes.* (RectShape, RoundRectShape, OvalShape, ArcShape, PathShape)",
            ) {
                LabChipSelector(
                    options = DrawableShapeKind.entries,
                    selected = selectedShape,
                    onSelect = { selectedShape = it },
                    labelProvider = { it.name },
                )
                Image(
                    bitmap = shapePreview.bitmap.asImageBitmap(),
                    contentDescription = "Shape preview for ${shapePreview.kind.name}",
                    modifier = Modifier.size(120.dp),
                )
                LabKeyValueList(
                    "Shape Kind" to shapePreview.kind.name,
                    "Dimensions" to "${shapePreview.width}x${shapePreview.height}",
                    "Outline" to shapePreview.outlineSummary,
                    monospace = true,
                )
            }
        }

        item {
            LabCollapsibleSection(
                title = "SystemFonts Browser (API 29+)",
                subtitle = "Enumerates SystemFonts.getAvailableFonts() metrics & glyph bounds",
                initialExpanded = false,
            ) {
                LabQuickActions(
                    "Load System Fonts" to {
                        systemFonts = VariableFontsAndTextLab.listSystemFonts(limit = 16)
                    },
                    style = LabActionStyle.OUTLINED,
                )
                if (systemFonts.isEmpty()) {
                    Text(
                        text = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                            "SystemFonts requires Android 10 (API 29+)."
                        } else {
                            "Tap 'Load System Fonts' to inspect available system font files."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    systemFonts.forEach { font ->
                        LabKeyValueRow(
                            label = font.fileName,
                            value = "w=${font.weight} italic=${font.isItalic} ttc=${font.ttcIndex} id=${font.sourceId} " +
                                "loc=${font.localeTag} axes=${font.axesTags} asc=${"%.1f".format(font.ascentPx)} " +
                                "desc=${"%.1f".format(font.descentPx)} A=${font.glyphBoundsSummary}",
                            monospace = true,
                            maxLines = 4,
                        )
                    }
                }
            }
        }
    }
}
