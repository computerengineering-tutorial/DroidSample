package com.example.droidsample.ui.graphics

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Shader
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.droidsample.graphics.AgslShaderLibrary
import com.example.droidsample.graphics.AgslShaderPreset
import com.example.droidsample.graphics.AgslUniformValue
import com.example.droidsample.graphics.RenderEffectFactory
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import java.util.Locale

/** AGSL RuntimeShader playground tab with an API 33+ availability gate. */
@Composable
internal fun AgslPlaygroundTab(
    modifier: Modifier = Modifier,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(DroidSpacing.lg),
        ) {
            LabBanner(
                title = "AGSL RuntimeShader Requires API 33+",
                message = "Android Graphics Shading Language (RuntimeShader) was introduced in Android 13 (API 33). " +
                    "This device is running API ${Build.VERSION.SDK_INT}.",
                tone = LabTone.WARNING,
                icon = Icons.Default.WarningAmber,
            )
        }
        return
    }

    AgslPlaygroundApi33(modifier = modifier)
}

/** Interactive AGSL shader playground UI requiring Android 13 (API 33) or higher. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslPlaygroundApi33(
    modifier: Modifier = Modifier,
) {
    val presets = remember { AgslShaderLibrary.presets }
    var selectedPresetId by remember { mutableStateOf(presets.first().id) }
    val selectedPreset = remember(selectedPresetId) {
        AgslShaderLibrary.getPreset(selectedPresetId) ?: presets.first()
    }

    var isPlaying by remember { mutableStateOf(true) }
    var timeSpeed by remember { mutableFloatStateOf(1.0f) }
    var elapsedTime by remember(selectedPreset.id) { mutableFloatStateOf(0f) }

    var intensity by remember(selectedPreset.id) {
        val default = (selectedPreset.defaultUniforms["uIntensity"] as? AgslUniformValue.FloatValue)?.value ?: 0.6f
        mutableFloatStateOf(default)
    }
    var noiseAmount by remember(selectedPreset.id) {
        val default = (selectedPreset.defaultUniforms["uNoiseAmount"] as? AgslUniformValue.FloatValue)?.value ?: 0.35f
        mutableFloatStateOf(default)
    }

    var canvasSize by remember { mutableStateOf(IntSize(800, 600)) }
    var touchPos by remember(selectedPreset.id) {
        mutableStateOf(Offset(canvasSize.width / 2f, canvasSize.height / 2f))
    }

    // Drive uTime smoothly from frame callbacks while playing.
    LaunchedEffect(isPlaying, timeSpeed, selectedPreset.id) {
        if (!isPlaying) return@LaunchedEffect
        var lastFrameNs = 0L
        while (true) {
            withFrameNanos { frameTimeNs ->
                if (lastFrameNs != 0L) {
                    val deltaSec = (frameTimeNs - lastFrameNs) / 1_000_000_000f
                    elapsedTime += deltaSec * timeSpeed
                }
                lastFrameNs = frameTimeNs
            }
        }
    }

    val shaderResult = remember(selectedPreset.id) {
        AgslShaderLibrary.createRuntimeShader(selectedPreset)
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Shader Presets (${presets.size})",
                subtitle = selectedPreset.description,
            ) {
                LabChipSelector(
                    options = presets,
                    selected = selectedPreset,
                    onSelect = { selectedPresetId = it.id },
                    labelProvider = { it.title },
                )
            }
        }

        item {
            val shader = shaderResult.getOrNull()
            val error = shaderResult.exceptionOrNull()

            if (error != null || shader == null) {
                LabBanner(
                    title = "Shader Compilation Failed",
                    message = error?.message ?: "Unknown error",
                    tone = LabTone.ERROR,
                )
            } else {
                AgslPreviewCard(
                    preset = selectedPreset,
                    shader = shader,
                    elapsedTime = elapsedTime,
                    intensity = intensity,
                    noiseAmount = noiseAmount,
                    touchPos = touchPos,
                    canvasSize = canvasSize,
                    onSizeChanged = { newSize ->
                        canvasSize = newSize
                        if (touchPos == Offset.Zero) {
                            touchPos = Offset(newSize.width / 2f, newSize.height / 2f)
                        }
                    },
                    onTouch = { offset ->
                        touchPos = offset
                        if (selectedPreset.id == AgslShaderLibrary.PRESET_TOUCH_RIPPLE) {
                            elapsedTime = 0f
                        }
                    },
                )
            }
        }

        item {
            LabSectionCard(title = "Playback & Uniforms") {
                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = if (isPlaying) "Pause uTime" else "Play uTime",
                            icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            style = LabActionStyle.FILLED,
                            onClick = { isPlaying = !isPlaying },
                        ),
                        LabAction(
                            label = "Reset",
                            icon = Icons.Default.RestartAlt,
                            style = LabActionStyle.OUTLINED,
                            onClick = { elapsedTime = 0f },
                        ),
                    ),
                )

                if (isPlaying) {
                    LabLabeledSlider(
                        label = "Animation Speed",
                        value = timeSpeed,
                        onValueChange = { timeSpeed = it },
                        valueText = String.format(Locale.US, "%.2fx", timeSpeed),
                        valueRange = 0.1f..3.0f,
                    )
                } else {
                    LabLabeledSlider(
                        label = "Manual uTime",
                        value = elapsedTime.coerceIn(0f, 10f),
                        onValueChange = { elapsedTime = it },
                        valueText = String.format(Locale.US, "%.2fs", elapsedTime),
                        valueRange = 0f..10f,
                    )
                }

                if (selectedPreset.defaultUniforms.containsKey("uIntensity")) {
                    LabLabeledSlider(
                        label = "uIntensity",
                        value = intensity,
                        onValueChange = { intensity = it },
                        valueText = String.format(Locale.US, "%.2f", intensity),
                        valueRange = 0f..2.0f,
                    )
                }

                if (selectedPreset.defaultUniforms.containsKey("uNoiseAmount")) {
                    LabLabeledSlider(
                        label = "uNoiseAmount",
                        value = noiseAmount,
                        onValueChange = { noiseAmount = it },
                        valueText = String.format(Locale.US, "%.2f", noiseAmount),
                        valueRange = 0f..1.0f,
                    )
                }

                LabKeyValueRow(
                    label = "uResolution",
                    value = "${canvasSize.width}x${canvasSize.height}px",
                    monospace = true,
                )
                if (selectedPreset.defaultUniforms.containsKey("uTouchPos")) {
                    LabKeyValueRow(
                        label = "uTouchPos",
                        value = "(${touchPos.x.toInt()}, ${touchPos.y.toInt()})",
                        monospace = true,
                    )
                }
            }
        }

        item {
            LabCollapsibleSection(
                title = "RuntimeShader Input Bindings",
                subtitle = "Exercises setInputShader, setInputBuffer, setInputColorFilter & setInputXfermode (API 36+)",
                initialExpanded = false,
            ) {
                var boundSummary by remember { mutableStateOf<String?>(null) }
                LabQuickActions(
                    "Probe Input Bindings" to {
                        val probeSource = """
                            uniform shader inputShader;
                            uniform shader inputBuffer;
                            uniform colorFilter inputColorFilter;
                            half4 main(float2 c) {
                                return inputColorFilter.eval(inputShader.eval(c) * 0.5 + inputBuffer.eval(c) * 0.5);
                            }
                        """.trimIndent()
                        val probeShader = android.graphics.RuntimeShader(probeSource)
                        val bmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
                        val bmpShader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                        val grad = LinearGradient(0f, 0f, 64f, 64f, 0xFF38BDF8.toInt(), 0xFFA855F7.toInt(), Shader.TileMode.CLAMP)
                        val cf = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.5f) })
                        val bound = AgslShaderLibrary.configureShaderInputs(
                            shader = probeShader,
                            childShader = grad,
                            bitmapShader = bmpShader,
                            colorFilter = cf,
                        )
                        bmp.recycle()
                        boundSummary = bound.joinToString(", ").ifEmpty { "None" }
                    },
                    style = LabActionStyle.TONAL,
                )
                boundSummary?.let {
                    LabKeyValueRow(label = "Bound Inputs", value = it, monospace = true)
                }
            }
        }

        item {
            LabCollapsibleSection(
                title = "AGSL Shader Source",
                icon = Icons.Default.Code,
                initialExpanded = false,
            ) {
                LabCodeBlock(
                    text = selectedPreset.agslSource,
                    title = "${selectedPreset.title}.agsl",
                    copyable = true,
                    maxHeight = 260.dp,
                )
            }
        }
    }
}

/** Renders the live AGSL shader preview card and forwards touch and size updates. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslPreviewCard(
    preset: AgslShaderPreset,
    shader: RuntimeShader,
    elapsedTime: Float,
    intensity: Float,
    noiseAmount: Float,
    touchPos: Offset,
    canvasSize: IntSize,
    onSizeChanged: (IntSize) -> Unit,
    onTouch: (Offset) -> Unit,
) {
    val currentUniforms = buildMap<String, AgslUniformValue> {
        preset.defaultUniforms.forEach { (key, value) ->
            when (key) {
                "uTime" -> put(key, AgslUniformValue.FloatValue(elapsedTime))
                "uIntensity" -> put(key, AgslUniformValue.FloatValue(intensity))
                "uNoiseAmount" -> put(key, AgslUniformValue.FloatValue(noiseAmount))
                "uResolution" -> put(
                    key,
                    AgslUniformValue.Vec2Value(
                        canvasSize.width.coerceAtLeast(1).toFloat(),
                        canvasSize.height.coerceAtLeast(1).toFloat(),
                    ),
                )
                "uTouchPos" -> put(key, AgslUniformValue.Vec2Value(touchPos.x, touchPos.y))
                else -> put(key, value)
            }
        }
    }

    Card(
        shape = RoundedCornerShape(DroidSpacing.cardCorner),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .clip(RoundedCornerShape(DroidSpacing.cardCorner))
                .onSizeChanged(onSizeChanged)
                .pointerInput(preset.id) {
                    detectTapGestures { offset -> onTouch(offset) }
                }
                .pointerInput(preset.id) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        onTouch(change.position)
                    }
                },
        ) {
            if (preset.requiresChildShader) {
                AgslShaderLibrary.applyUniforms(shader, currentUniforms)
                val childUniformName = preset.childShaderUniformName ?: "inputShader"
                val composeEffect = RenderEffectFactory
                    .createRuntimeShaderEffect(shader, childUniformName)
                    .asComposeRenderEffect()

                SampleShaderTargetContent(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            renderEffect = composeEffect
                        },
                )
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val frameUniforms = currentUniforms
                    AgslShaderLibrary.applyUniforms(shader, frameUniforms)
                    drawRect(brush = ShaderBrush(shader))
                }
            }

            if (preset.id == AgslShaderLibrary.PRESET_TOUCH_RIPPLE) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(DroidSpacing.md),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = DroidSpacing.md, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.TouchApp,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Tap or drag to trigger ripple",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}

/** Sample gradient content used as a render target for shader and effect previews. */
@Composable
internal fun SampleShaderTargetContent(
    modifier: Modifier = Modifier,
) {
    val droid = MaterialTheme.droidColors
    val palette = droid.chartPalette
    Box(
        modifier = modifier
            .background(
                Brush.linearGradient(
                    colors = listOf(palette[0], palette[3], palette[4]),
                ),
            )
            .padding(20.dp),
    ) {
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.lg),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(droid.warning, palette[2]),
                        ),
                    ),
            )
            Column(verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                Text(
                    text = "DROID SAMPLE",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = droid.onOverlaySurface,
                )
                Text(
                    text = "Hardware-accelerated GPU pipeline",
                    style = MaterialTheme.typography.bodySmall,
                    color = droid.onOverlaySurface.copy(alpha = 0.85f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(palette[1], palette[0], palette[5]).forEach { swatch ->
                        Box(
                            modifier = Modifier
                                .size(24.dp, 8.dp)
                                .clip(RoundedCornerShape(DroidSpacing.xs))
                                .background(swatch),
                        )
                    }
                }
            }
        }
    }
}
