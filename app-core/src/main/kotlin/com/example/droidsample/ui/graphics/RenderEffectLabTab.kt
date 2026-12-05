package com.example.droidsample.ui.graphics

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.graphics.ColorFilterPreset
import com.example.droidsample.graphics.RenderEffectFactory
import java.util.Locale

/** Selectable `RenderEffect` preview modes in [RenderEffectLabApi31]. */
private enum class RenderEffectMode(val label: String) {
    NONE("Original"),
    BLUR("Blur"),
    COLOR_FILTER("Color Filter"),
    OFFSET("Offset"),
    CHAIN("Chain (Color + Blur)"),
}

/** RenderEffect lab tab gated for Android 12 (API 31) and higher. */
@Composable
internal fun RenderEffectLabTab(
    modifier: Modifier = Modifier,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        ApiRequirementCard(
            title = "RenderEffect Requires API 31+",
            description = "android.graphics.RenderEffect was introduced in Android 12 (API 31). " +
                "This device is running API ${Build.VERSION.SDK_INT}.",
            modifier = modifier.padding(16.dp),
        )
        return
    }

    RenderEffectLabApi31(modifier = modifier)
}

/** Interactive `RenderEffect` configuration and preview UI for API 31+. */
@OptIn(ExperimentalLayoutApi::class)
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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Live graphicsLayer preview
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp)),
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

        // Effect Mode Selector
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "RenderEffect Pipeline",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RenderEffectMode.entries.forEach { entry ->
                        FilterChip(
                            selected = mode == entry,
                            onClick = { mode = entry },
                            label = { Text(entry.label) },
                        )
                    }
                }
            }
        }

        // Mode-specific controls
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (mode == RenderEffectMode.BLUR || mode == RenderEffectMode.CHAIN) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Lock X/Y Blur Radius",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Switch(
                                checked = lockBlurAxes,
                                onCheckedChange = { locked ->
                                    lockBlurAxes = locked
                                    if (locked) blurRadiusY = blurRadiusX
                                },
                            )
                        }

                        LabeledSlider(
                            label = "Blur Radius X",
                            valueText = String.format(Locale.US, "%.1f px", blurRadiusX),
                            value = blurRadiusX,
                            onValueChange = { value ->
                                blurRadiusX = value
                                if (lockBlurAxes) blurRadiusY = value
                            },
                            valueRange = 0f..40f,
                        )

                        if (!lockBlurAxes) {
                            LabeledSlider(
                                label = "Blur Radius Y",
                                valueText = String.format(Locale.US, "%.1f px", blurRadiusY),
                                value = blurRadiusY,
                                onValueChange = { blurRadiusY = it },
                                valueRange = 0f..40f,
                            )
                        }

                        Text(
                            text = "Edge TileMode",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Shader.TileMode.entries.forEach { entry ->
                                FilterChip(
                                    selected = tileMode == entry,
                                    onClick = { tileMode = entry },
                                    label = { Text(entry.name) },
                                )
                            }
                        }
                    }

                    if (mode == RenderEffectMode.COLOR_FILTER || mode == RenderEffectMode.CHAIN) {
                        Text(
                            text = "ColorFilterPreset",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ColorFilterPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = colorPreset == preset,
                                    onClick = { colorPreset = preset },
                                    label = { Text(preset.name.replace('_', ' ')) },
                                )
                            }
                        }

                        val matrix = remember(colorPreset) {
                            RenderEffectFactory.createColorMatrix(colorPreset).array
                        }
                        Text(
                            text = "4x5 ColorMatrix: ${matrix.take(5).joinToString { String.format(Locale.US, "%.2f", it) }} ...",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (mode == RenderEffectMode.OFFSET) {
                        LabeledSlider(
                            label = "Offset X",
                            valueText = String.format(Locale.US, "%.0f px", offsetX),
                            value = offsetX,
                            onValueChange = { offsetX = it },
                            valueRange = -48f..48f,
                        )
                        LabeledSlider(
                            label = "Offset Y",
                            valueText = String.format(Locale.US, "%.0f px", offsetY),
                            value = offsetY,
                            onValueChange = { offsetY = it },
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

                    OutlinedButton(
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
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Reset Effect Parameters")
                    }
                }
            }
        }
    }
}
