package com.example.droidsample.ui.graphics

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.graphics.ColorFilterPreset
import com.example.droidsample.graphics.ColorMatrixDiagnostics
import com.example.droidsample.graphics.RenderEffectFactory
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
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
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/**
 * Selectable `RenderEffect` preview modes in [RenderEffectLabApi31].
 *
 * @property label Human-readable chip caption.
 */
private enum class RenderEffectMode(val label: String) {
    /** Bypass all render effects. */
    NONE("Original"),

    /** Gaussian blur effect with configurable X/Y radii and edge tile mode. */
    BLUR("Blur"),

    /** 4x5 color matrix filter preset. */
    COLOR_FILTER("Color Filter"),

    /** Pixel translation offset effect. */
    OFFSET("Offset"),

    /** Chained color filter followed by Gaussian blur. */
    CHAIN("Chain (Color + Blur)"),
}

/** RenderEffect lab tab gated for Android 12 (API 31) and higher. */
@Composable
internal fun RenderEffectLabTab(
    modifier: Modifier = Modifier,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(DroidSpacing.lg),
        ) {
            LabBanner(
                title = "RenderEffect Requires API 31+",
                message = "android.graphics.RenderEffect was introduced in Android 12 (API 31). " +
                    "This device is running API ${Build.VERSION.SDK_INT}.",
                tone = LabTone.WARNING,
                icon = Icons.Default.WarningAmber,
            )
        }
        return
    }

    RenderEffectLabApi31(modifier = modifier)
}

/** Interactive `RenderEffect` configuration and preview UI for API 31+. */
@RequiresApi(Build.VERSION_CODES.S)
@Composable
private fun RenderEffectLabApi31(
    modifier: Modifier = Modifier,
) {
    var mode by remember { mutableStateOf(RenderEffectMode.BLUR) }
    var blurRadiusX by remember { mutableFloatStateOf(16f) }
    var blurRadiusY by remember { mutableFloatStateOf(16f) }
    var lockBlurAxes by remember { mutableStateOf(true) }
    var tileMode by remember { mutableStateOf(Shader.TileMode.CLAMP) }
    var colorPreset by remember { mutableStateOf(ColorFilterPreset.GRAYSCALE) }
    var offsetX by remember { mutableFloatStateOf(12f) }
    var offsetY by remember { mutableFloatStateOf(-8f) }

    val activeRenderEffect: RenderEffect? = remember(
        mode,
        blurRadiusX,
        blurRadiusY,
        tileMode,
        colorPreset,
        offsetX,
        offsetY,
    ) {
        when (mode) {
            RenderEffectMode.NONE -> null
            RenderEffectMode.BLUR -> {
                if (blurRadiusX <= 0f && blurRadiusY <= 0f) {
                    null
                } else {
                    RenderEffectFactory.createBlurEffect(
                        radiusX = blurRadiusX,
                        radiusY = blurRadiusY,
                        edgeTreatment = tileMode,
                    )
                }
            }
            RenderEffectMode.COLOR_FILTER -> RenderEffectFactory.createColorFilterEffect(colorPreset)
            RenderEffectMode.OFFSET -> RenderEffectFactory.createOffsetEffect(offsetX, offsetY)
            RenderEffectMode.CHAIN -> {
                val colorEffect = RenderEffectFactory.createColorFilterEffect(colorPreset)
                val blurEffect = RenderEffectFactory.createBlurEffect(
                    radiusX = blurRadiusX.coerceAtLeast(1f),
                    radiusY = blurRadiusY.coerceAtLeast(1f),
                    edgeTreatment = tileMode,
                )
                RenderEffectFactory.createChainEffect(outer = blurEffect, inner = colorEffect)
            }
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            Card(
                shape = RoundedCornerShape(DroidSpacing.cardCorner),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(DroidSpacing.cardCorner)),
                ) {
                    SampleShaderTargetContent(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                renderEffect = activeRenderEffect?.asComposeRenderEffect()
                            },
                    )
                }
            }
        }

        item {
            LabSectionCard(title = "RenderEffect Pipeline") {
                LabChipSelector(
                    options = RenderEffectMode.entries,
                    selected = mode,
                    onSelect = { mode = it },
                    labelProvider = { it.label },
                )
            }
        }

        item {
            LabSectionCard(title = "Effect Parameters") {
                if (mode == RenderEffectMode.BLUR || mode == RenderEffectMode.CHAIN) {
                    LabSwitchRow(
                        title = "Lock X/Y Blur Radius",
                        checked = lockBlurAxes,
                        onCheckedChange = { locked ->
                            lockBlurAxes = locked
                            if (locked) blurRadiusY = blurRadiusX
                        },
                    )

                    LabLabeledSlider(
                        label = "Blur Radius X",
                        value = blurRadiusX,
                        onValueChange = { value ->
                            blurRadiusX = value
                            if (lockBlurAxes) blurRadiusY = value
                        },
                        valueText = String.format(Locale.US, "%.1f px", blurRadiusX),
                        valueRange = 0f..40f,
                    )

                    if (!lockBlurAxes) {
                        LabLabeledSlider(
                            label = "Blur Radius Y",
                            value = blurRadiusY,
                            onValueChange = { blurRadiusY = it },
                            valueText = String.format(Locale.US, "%.1f px", blurRadiusY),
                            valueRange = 0f..40f,
                        )
                    }

                    Text(
                        text = "Edge TileMode",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    LabChipSelector(
                        options = Shader.TileMode.entries,
                        selected = tileMode,
                        onSelect = { tileMode = it },
                        labelProvider = { it.name },
                    )
                }

                if (mode == RenderEffectMode.COLOR_FILTER || mode == RenderEffectMode.CHAIN) {
                    Text(
                        text = "ColorFilterPreset",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    LabChipSelector(
                        options = ColorFilterPreset.entries,
                        selected = colorPreset,
                        onSelect = { colorPreset = it },
                        labelProvider = { it.name.replace('_', ' ') },
                    )

                    val matrix = remember(colorPreset) {
                        RenderEffectFactory.createColorMatrix(colorPreset).array
                    }
                    LabKeyValueRow(
                        label = "4x5 ColorMatrix",
                        value = "${matrix.take(5).joinToString { String.format(Locale.US, "%.2f", it) }} ...",
                        monospace = true,
                    )
                }

                if (mode == RenderEffectMode.OFFSET) {
                    LabLabeledSlider(
                        label = "Offset X",
                        value = offsetX,
                        onValueChange = { offsetX = it },
                        valueText = String.format(Locale.US, "%.0f px", offsetX),
                        valueRange = -48f..48f,
                    )
                    LabLabeledSlider(
                        label = "Offset Y",
                        value = offsetY,
                        onValueChange = { offsetY = it },
                        valueText = String.format(Locale.US, "%.0f px", offsetY),
                        valueRange = -48f..48f,
                    )
                }

                if (mode == RenderEffectMode.NONE) {
                    Text(
                        text = "No RenderEffect applied. Select Blur, Color Filter, Offset, or Chain above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Reset Effect Parameters",
                            icon = Icons.Default.RestartAlt,
                            style = LabActionStyle.OUTLINED,
                            onClick = {
                                mode = RenderEffectMode.NONE
                                blurRadiusX = 16f
                                blurRadiusY = 16f
                                lockBlurAxes = true
                                tileMode = Shader.TileMode.CLAMP
                                colorPreset = ColorFilterPreset.GRAYSCALE
                                offsetX = 12f
                                offsetY = -8f
                            },
                        ),
                    ),
                )
            }
        }

        item {
            var matrixDiag by remember { mutableStateOf<ColorMatrixDiagnostics?>(null) }
            var compositeSummary by remember { mutableStateOf<String?>(null) }
            LabCollapsibleSection(
                title = "ColorMatrix & Composite RenderEffect Probe",
                subtitle = "Exercises ColorMatrix, ColorMatrixColorFilter, BitmapEffect, BlendModeEffect & ShaderEffect",
                initialExpanded = false,
            ) {
                LabQuickActions(
                    "Inspect ColorMatrix" to {
                        matrixDiag = RenderEffectFactory.inspectColorMatrixAndFilter(colorPreset)
                    },
                    "Build Composite Effects" to {
                        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
                        val bmpFx = RenderEffectFactory.createBitmapRenderEffect(bmp)
                        val shader = LinearGradient(0f, 0f, 32f, 32f, 0xFF38BDF8.toInt(), 0xFFA855F7.toInt(), Shader.TileMode.CLAMP)
                        val matrix = Matrix().apply { postRotate(30f) }
                        val shaderFx = RenderEffectFactory.createShaderRenderEffect(shader, matrix)
                        val blendedFx = RenderEffectFactory.createBlendModeRenderEffect(bmpFx, shaderFx, BlendMode.SCREEN)
                        bmp.recycle()
                        compositeSummary = "Built Bitmap + Shader(Matrix) + BlendMode(SCREEN) -> $blendedFx"
                    },
                    style = LabActionStyle.TONAL,
                )
                matrixDiag?.let { diag ->
                    LabBooleanList("ColorMatrixColorFilter Round-Trip" to diag.filterRoundTripOk, trueLabel = "Matched", falseLabel = "Mismatch")
                    LabKeyValueList(
                        "Preset" to diag.presetName,
                        "Base Row 0" to diag.arrayPreview,
                        "Scale Row 0" to diag.scaleSummary,
                        "Rotate Row 0" to diag.rotatedSummary,
                        "Concat Row 0" to diag.concatSummary,
                        "RGB->YUV->RGB Row 0" to diag.yuvSample,
                        monospace = true,
                    )
                }
                compositeSummary?.let {
                    LabKeyValueRow(label = "Composite Effect", value = it, monospace = true, maxLines = 4)
                }
            }
        }
    }
}
