package com.example.droidsample.ui.graphics

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.graphics.BitmapRegionTileResult
import com.example.droidsample.graphics.CanvasFilterEffectProbe
import com.example.droidsample.graphics.ColorFilterPreset
import com.example.droidsample.graphics.ColorMatrixDiagnostics
import com.example.droidsample.graphics.DrawableInspectorReport
import com.example.droidsample.graphics.GainmapInspectionResult
import com.example.droidsample.graphics.HardwareBufferRenderResult
import com.example.droidsample.graphics.HardwareRendererInspectionResult
import com.example.droidsample.graphics.ImageDecoderInspectionResult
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
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTone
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

        item {
            val context = LocalContext.current
            var tileCol by remember { mutableIntStateOf(0) }
            var tileRow by remember { mutableIntStateOf(0) }
            var tileResult by remember { mutableStateOf<BitmapRegionTileResult?>(null) }
            var canvasProbe by remember { mutableStateOf<CanvasFilterEffectProbe?>(null) }
            var drawableReport by remember { mutableStateOf<DrawableInspectorReport?>(null) }

            LabCollapsibleSection(
                title = "BitmapRegionDecoder, Canvas Filters & Drawables",
                subtitle = "Tiled decoding (API 31+), ComposePathEffect, BlurMaskFilter, ComposeShader & AdaptiveIconDrawable",
                initialExpanded = false,
            ) {
                LabChipSelector(
                    options = listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1),
                    selected = tileCol to tileRow,
                    onSelect = { (c, r) ->
                        tileCol = c
                        tileRow = r
                    },
                    labelProvider = { (c, r) -> "Tile ($c,$r)" },
                )
                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Decode Region Tile",
                            style = LabActionStyle.FILLED,
                            onClick = {
                                tileResult = RenderEffectFactory.decodeBitmapRegionTile(tileCol, tileRow, sampleSize = 1)
                            },
                        ),
                        LabAction(
                            label = "Run Canvas Filter Probe",
                            style = LabActionStyle.TONAL,
                            onClick = {
                                canvasProbe = RenderEffectFactory.renderCanvasFilterProbe()
                            },
                        ),
                        LabAction(
                            label = "Inspect Drawables",
                            style = LabActionStyle.OUTLINED,
                            onClick = {
                                drawableReport = RenderEffectFactory.inspectDrawables(context)
                            },
                        ),
                    ),
                )

                tileResult?.let { tile ->
                    Image(
                        bitmap = tile.tileBitmap.asImageBitmap(),
                        contentDescription = "Decoded region tile preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(DroidSpacing.tileCorner)),
                    )
                    LabKeyValueList(
                        "Source Size" to "${tile.sourceWidth}x${tile.sourceHeight}",
                        "Region Rect" to tile.tileRectSummary,
                        "Decoded Size" to "${tile.decodedWidth}x${tile.decodedHeight}",
                        "Sample Size" to "${tile.sampleSize}",
                        monospace = true,
                    )
                    LabBooleanList(
                        "Decoder Recycled" to tile.isRecycledAfterDecode,
                        trueLabel = "Yes",
                        falseLabel = "No",
                    )
                }

                canvasProbe?.let { probe ->
                    Image(
                        bitmap = probe.previewBitmap.asImageBitmap(),
                        contentDescription = "Canvas PathEffect and MaskFilter preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(RoundedCornerShape(DroidSpacing.tileCorner)),
                    )
                    LabKeyValueList(
                        "PathEffect" to probe.pathEffectSummary,
                        "MaskFilter" to probe.maskFilterSummary,
                        "ColorFilter" to probe.colorFilterSummary,
                        "ComposeShader" to probe.composeShaderSummary,
                        monospace = true,
                    )
                }

                drawableReport?.let { report ->
                    LabKeyValueList(
                        "AdaptiveIcon" to report.adaptiveIconSummary,
                        "AnimatedVectorDrawable" to report.animatedVectorSummary,
                        monospace = true,
                    )
                    LabBooleanList(
                        "Adaptive Background" to report.hasBackgroundLayer,
                        "Adaptive Foreground" to report.hasForegroundLayer,
                        "Monochrome API (33+)" to report.monochromeApiSupported,
                        "Monochrome Layer" to report.hasMonochromeLayer,
                        "AVD Running After Start" to report.avdRunningAfterStart,
                        "AVD Running After Stop" to report.avdRunningAfterStop,
                        trueLabel = "True",
                        falseLabel = "False",
                    )
                }
            }
        }

        item {
            val api34Supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            var gainmapResult by remember { mutableStateOf<GainmapInspectionResult?>(null) }
            var hwRenderResult by remember { mutableStateOf<HardwareBufferRenderResult?>(null) }

            LabSectionCard(
                title = "Ultra HDR Gainmap & HardwareBufferRenderer",
                subtitle = "Android 14+ (API 34+) Gainmap metadata & HardwareBufferRenderer RenderNode pipeline",
                badge = {
                    LabStatusBadge(
                        text = if (api34Supported) "API 34+ Ready" else "API 34+ Required",
                        tone = if (api34Supported) LabTone.SUCCESS else LabTone.WARNING,
                    )
                },
            ) {
                if (!api34Supported) {
                    LabBanner(
                        title = "Android 14+ (API 34+) Required",
                        message = "Gainmap and HardwareBufferRenderer require API 34+. Current API level: ${Build.VERSION.SDK_INT}.",
                        tone = LabTone.WARNING,
                    )
                } else {
                    LabActionRow(
                        actions = listOf(
                            LabAction(
                                label = "Probe Gainmap",
                                style = LabActionStyle.FILLED,
                                onClick = {
                                    gainmapResult = RenderEffectFactory.probeUltraHdrGainmap()
                                },
                            ),
                            LabAction(
                                label = "Probe HardwareBufferRenderer",
                                style = LabActionStyle.TONAL,
                                onClick = {
                                    hwRenderResult = RenderEffectFactory.probeHardwareBufferRenderer()
                                },
                            ),
                        ),
                    )
                }

                gainmapResult?.let { gm ->
                    Image(
                        bitmap = gm.previewBitmap.asImageBitmap(),
                        contentDescription = "Ultra HDR Gainmap base bitmap preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(DroidSpacing.tileCorner)),
                    )
                    LabBooleanList(
                        "Bitmap.hasGainmap()" to gm.hasGainmapOnBitmap,
                        trueLabel = "True",
                        falseLabel = "False",
                    )
                    LabKeyValueList(
                        "Direction" to "${gm.gainmapDirection}",
                        "Display Ratio Full HDR" to "${gm.displayRatioForFullHdr}",
                        "Min Ratio HDR Transition" to "${gm.minDisplayRatioForHdrTransition}",
                        "Ratio Min" to gm.ratioMinSummary,
                        "Ratio Max" to gm.ratioMaxSummary,
                        "Gamma" to gm.gammaSummary,
                        "Epsilon SDR" to gm.epsilonSdrSummary,
                        "Epsilon HDR" to gm.epsilonHdrSummary,
                        "Alternative Primaries" to gm.alternativePrimariesName,
                        "Gainmap Contents" to gm.gainmapContentsSize,
                        monospace = true,
                    )
                }

                hwRenderResult?.let { hw ->
                    LabBooleanList(
                        "Render Succeeded" to hw.renderSucceeded,
                        "SyncFence Valid" to hw.fenceValid,
                        "Closed Before close()" to hw.isClosedBeforeClose,
                        "Closed After close()" to hw.isClosedAfterClose,
                        trueLabel = "True",
                        falseLabel = "False",
                    )
                    LabKeyValueList(
                        "Buffer Size" to "${hw.bufferWidth}x${hw.bufferHeight}",
                        "Render Status" to "${hw.renderStatus}",
                        "Light Geometry" to hw.lightGeometrySummary,
                        "Light Alpha" to hw.lightAlphaSummary,
                        monospace = true,
                    )
                }
            }
        }

        item {
            val api28Supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
            val api29Supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
            var decoderResult by remember { mutableStateOf<ImageDecoderInspectionResult?>(null) }
            var hwRendererResult by remember { mutableStateOf<HardwareRendererInspectionResult?>(null) }

            LabSectionCard(
                title = "ImageDecoder & HardwareRenderer",
                subtitle = "ImageDecoder (API 28+) target sizing/allocator & HardwareRenderer (API 29+) RenderNode pipeline",
                badge = {
                    LabStatusBadge(
                        text = if (api29Supported) "API 28+/29+ Ready" else if (api28Supported) "API 28+ Ready" else "API 28+ Required",
                        tone = if (api28Supported) LabTone.SUCCESS else LabTone.WARNING,
                    )
                },
            ) {
                if (!api28Supported) {
                    LabBanner(
                        title = "Android 9+ (API 28+) Required",
                        message = "ImageDecoder requires API 28+ and HardwareRenderer requires API 29+. Current API: ${Build.VERSION.SDK_INT}.",
                        tone = LabTone.WARNING,
                    )
                } else {
                    LabActionRow(
                        actions = buildList {
                            add(
                                LabAction(
                                    label = "Probe ImageDecoder",
                                    style = LabActionStyle.FILLED,
                                    onClick = {
                                        decoderResult = RenderEffectFactory.probeImageDecoder()
                                    },
                                ),
                            )
                            if (api29Supported) {
                                add(
                                    LabAction(
                                        label = "Probe HardwareRenderer",
                                        style = LabActionStyle.TONAL,
                                        onClick = {
                                            hwRendererResult = RenderEffectFactory.probeHardwareRenderer()
                                        },
                                    ),
                                )
                            }
                        },
                    )
                }

                decoderResult?.let { dec ->
                    Image(
                        bitmap = dec.decodedBitmap.asImageBitmap(),
                        contentDescription = "ImageDecoder decoded bitmap preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(DroidSpacing.tileCorner)),
                    )
                    LabBooleanList(
                        "Is Animated" to dec.isAnimated,
                        trueLabel = "True",
                        falseLabel = "False",
                    )
                    LabKeyValueList(
                        "MIME Type" to dec.sourceMimeType,
                        "Source Size" to dec.sourceSizeSummary,
                        "Decoded Size" to dec.decodedSizeSummary,
                        "ColorSpace" to dec.colorSpaceName,
                        "Allocator ID" to "${dec.allocatorId}",
                        monospace = true,
                    )
                }

                hwRendererResult?.let { hr ->
                    LabBooleanList(
                        "Is Opaque" to hr.isOpaque,
                        "Destroyed Cleanly" to hr.destroyedCleanly,
                        trueLabel = "True",
                        falseLabel = "False",
                    )
                    LabKeyValueList(
                        "Sync Status" to "${hr.syncStatusLabel} (${hr.syncStatus})",
                        "Light Geometry" to hr.lightGeometrySummary,
                        monospace = true,
                    )
                }
            }
        }
    }
}
