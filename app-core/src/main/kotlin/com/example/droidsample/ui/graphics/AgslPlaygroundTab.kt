package com.example.droidsample.ui.graphics

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.droidsample.graphics.AgslShaderLibrary
import com.example.droidsample.graphics.AgslShaderPreset
import com.example.droidsample.graphics.AgslUniformValue
import com.example.droidsample.graphics.RenderEffectFactory
import java.util.Locale

/** AGSL RuntimeShader playground tab with an API 33+ availability gate. */
@Composable
internal fun AgslPlaygroundTab(
    modifier: Modifier = Modifier,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        ApiRequirementCard(
            title = "AGSL RuntimeShader Requires API 33+",
            description = "Android Graphics Shading Language (RuntimeShader) was introduced in Android 13 (API 33). " +
                "This device is running API ${Build.VERSION.SDK_INT}.",
            modifier = modifier.padding(16.dp),
        )
        return
    }

    AgslPlaygroundApi33(modifier = modifier)
}

/** Interactive AGSL shader playground UI requiring Android 13 (API 33) or higher. */
@OptIn(ExperimentalLayoutApi::class)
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
    var showSource by remember { mutableStateOf(false) }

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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Preset Selector
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Shader Presets (${presets.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = preset.id == selectedPreset.id,
                            onClick = { selectedPresetId = preset.id },
                            label = { Text(preset.title) },
                        )
                    }
                }
                Text(
                    text = selectedPreset.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Shader Preview Surface
        item {
            val shader = shaderResult.getOrNull()
            val error = shaderResult.exceptionOrNull()

            if (error != null || shader == null) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Text(
                        text = "Failed to compile shader: ${error?.message ?: "Unknown error"}",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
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

        // Playback & Uniform Controls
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { isPlaying = !isPlaying },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = null,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isPlaying) "Pause uTime" else "Play uTime")
                        }
                        OutlinedButton(
                            onClick = { elapsedTime = 0f },
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = "Reset uTime",
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Reset")
                        }
                    }

                    // Time speed or manual scrub
                    if (isPlaying) {
                        LabeledSlider(
                            label = "Animation Speed",
                            valueText = String.format(Locale.US, "%.2fx", timeSpeed),
                            value = timeSpeed,
                            onValueChange = { timeSpeed = it },
                            valueRange = 0.1f..3.0f,
                        )
                    } else {
                        LabeledSlider(
                            label = "Manual uTime",
                            valueText = String.format(Locale.US, "%.2fs", elapsedTime),
                            value = elapsedTime.coerceIn(0f, 10f),
                            onValueChange = { elapsedTime = it },
                            valueRange = 0f..10f,
                        )
                    }

                    if (selectedPreset.defaultUniforms.containsKey("uIntensity")) {
                        LabeledSlider(
                            label = "uIntensity",
                            valueText = String.format(Locale.US, "%.2f", intensity),
                            value = intensity,
                            onValueChange = { intensity = it },
                            valueRange = 0f..2.0f,
                        )
                    }

                    if (selectedPreset.defaultUniforms.containsKey("uNoiseAmount")) {
                        LabeledSlider(
                            label = "uNoiseAmount",
                            valueText = String.format(Locale.US, "%.2f", noiseAmount),
                            value = noiseAmount,
                            onValueChange = { noiseAmount = it },
                            valueRange = 0f..1.0f,
                        )
                    }

                    Text(
                        text = buildString {
                            append("uResolution: ${canvasSize.width}x${canvasSize.height}px")
                            if (selectedPreset.defaultUniforms.containsKey("uTouchPos")) {
                                append("  |  uTouchPos: (${touchPos.x.toInt()}, ${touchPos.y.toInt()})")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // AGSL Source Viewer Toggle
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showSource = !showSource },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Code, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (showSource) "Hide AGSL Source" else "Inspect AGSL Source")
                }

                AnimatedVisibility(visible = showSource) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = selectedPreset.agslSource,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp),
                        )
                    }
                }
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
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .clip(RoundedCornerShape(16.dp))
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
                // Apply RuntimeShader as a RenderEffect wrapping colorful Compose sample content.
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
                // Direct Canvas ShaderBrush rendering.
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Read elapsedTime & uniform values inside draw scope so every frame invalidates.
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
                        .padding(12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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
    Box(
        modifier = modifier
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF1A237E),
                        Color(0xFF6A1B9A),
                        Color(0xFF00838F),
                    ),
                ),
            )
            .padding(20.dp),
    ) {
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFFFFEA00), Color(0xFFFF3D00)),
                        ),
                    ),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "DROID SAMPLE",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                )
                Text(
                    text = "Hardware-accelerated GPU pipeline",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Color(0xFF00E676), Color(0xFF00B0FF), Color(0xFFFF4081)).forEach { swatch ->
                        Box(
                            modifier = Modifier
                                .size(24.dp, 8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(swatch),
                        )
                    }
                }
            }
        }
    }
}

/** Slider control paired with a descriptive label and formatted value readout. */
@Composable
internal fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
        )
    }
}

/** Informational card displayed when the device API level does not meet a lab requirement. */
@Composable
internal fun ApiRequirementCard(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}
