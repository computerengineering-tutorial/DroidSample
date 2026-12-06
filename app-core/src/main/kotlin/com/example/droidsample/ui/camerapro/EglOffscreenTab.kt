package com.example.droidsample.ui.camerapro

import android.opengl.GLES20
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.camerapro.CameraProResult
import com.example.droidsample.camerapro.EglContextInfo
import com.example.droidsample.camerapro.EglFrameStats
import com.example.droidsample.camerapro.EglOffscreenRenderer
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

private const val DEFAULT_VERTEX_SHADER_TEXT = """attribute vec4 aPosition;
void main() {
    gl_Position = aPosition;
}"""

private const val DEFAULT_FRAGMENT_SHADER_TEXT = """precision mediump float;
void main() {
    gl_FragColor = vec4(0.1, 0.4, 0.7, 1.0);
}"""

/** Tab UI for configuring and running offscreen EGL14 rendering via [EglOffscreenRenderer]. */
@Composable
internal fun EglOffscreenTab(
    renderer: EglOffscreenRenderer,
    modifier: Modifier = Modifier,
) {
    val contextInfo by renderer.contextInfo.collectAsStateWithLifecycle()
    val frameStats by renderer.frameStats.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val glExecutor = remember { Executors.newSingleThreadExecutor() }
    val glDispatcher = remember(glExecutor) { glExecutor.asCoroutineDispatcher() }

    DisposableEffect(renderer, glExecutor) {
        onDispose {
            glExecutor.execute {
                renderer.release()
            }
            glExecutor.shutdown()
        }
    }

    var widthText by remember { mutableStateOf("1280") }
    var heightText by remember { mutableStateOf("720") }
    var selectedPresetIndex by remember { mutableIntStateOf(1) }

    var vertexShader by remember { mutableStateOf(DEFAULT_VERTEX_SHADER_TEXT) }
    var fragmentShader by remember { mutableStateOf(DEFAULT_FRAGMENT_SHADER_TEXT) }

    var clearRed by remember { mutableFloatStateOf(0.05f) }
    var clearGreen by remember { mutableFloatStateOf(0.08f) }
    var clearBlue by remember { mutableFloatStateOf(0.12f) }
    var clearAlpha by remember { mutableFloatStateOf(1.0f) }

    var initResult by remember { mutableStateOf<CameraProResult<EglContextInfo>?>(null) }
    var renderResult by remember { mutableStateOf<CameraProResult<EglFrameStats>?>(null) }
    var shaderTestResult by remember { mutableStateOf<CameraProResult<Int>?>(null) }
    var isBurstRunning by remember { mutableStateOf(false) }
    var showAllExtensions by remember { mutableStateOf(false) }

    val presets = remember {
        listOf(
            "640x480" to (640 to 480),
            "1280x720" to (1280 to 720),
            "1920x1080" to (1920 to 1080),
        )
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "EGL14 PBuffer Context",
                subtitle = "Runs on a dedicated single-thread GL dispatcher for EGL14 + EGLExt",
            ) {
                LabChipSelector(
                    options = presets,
                    selected = presets[selectedPresetIndex],
                    onSelect = { chosen ->
                        selectedPresetIndex = presets.indexOf(chosen).coerceAtLeast(0)
                        widthText = chosen.second.first.toString()
                        heightText = chosen.second.second.toString()
                    },
                    labelProvider = { it.first },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
                ) {
                    LabTextField(
                        value = widthText,
                        onValueChange = { widthText = it.filter { ch -> ch.isDigit() } },
                        label = "Width",
                        keyboardType = KeyboardType.Number,
                        modifier = Modifier.weight(1f),
                    )
                    LabTextField(
                        value = heightText,
                        onValueChange = { heightText = it.filter { ch -> ch.isDigit() } },
                        label = "Height",
                        keyboardType = KeyboardType.Number,
                        modifier = Modifier.weight(1f),
                    )
                }

                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Initialize PBuffer",
                            onClick = {
                                val w = (widthText.toIntOrNull() ?: 1280).coerceIn(16, 4096)
                                val h = (heightText.toIntOrNull() ?: 720).coerceIn(16, 4096)
                                scope.launch {
                                    initResult = withContext(glDispatcher) {
                                        renderer.initialize(
                                            width = w,
                                            height = h,
                                            outputSurface = null,
                                            vertexShaderSource = vertexShader,
                                            fragmentShaderSource = fragmentShader,
                                        )
                                    }
                                }
                            },
                        ),
                        LabAction(
                            label = "Release",
                            style = LabActionStyle.OUTLINED,
                            enabled = contextInfo?.isActive == true,
                            onClick = {
                                scope.launch {
                                    withContext(glDispatcher) {
                                        renderer.release()
                                    }
                                    initResult = null
                                    renderResult = null
                                }
                            },
                        ),
                    ),
                )

                CameraProResultBanner(
                    result = initResult,
                    successSummary = { info ->
                        "Initialized ${info.surfaceWidth}x${info.surfaceHeight} (${info.glRenderer})"
                    },
                )
            }
        }

        item {
            LabSectionCard(
                title = "GLES2 Clear & Frame Rendering",
                subtitle = "Calls renderFrame() with EGLExt.eglPresentationTimeANDROID()",
            ) {
                LabLabeledSlider(
                    label = "Clear Red",
                    value = clearRed,
                    onValueChange = { clearRed = it },
                    valueText = "%.2f".format(clearRed),
                )
                LabLabeledSlider(
                    label = "Clear Green",
                    value = clearGreen,
                    onValueChange = { clearGreen = it },
                    valueText = "%.2f".format(clearGreen),
                )
                LabLabeledSlider(
                    label = "Clear Blue",
                    value = clearBlue,
                    onValueChange = { clearBlue = it },
                    valueText = "%.2f".format(clearBlue),
                )
                LabLabeledSlider(
                    label = "Clear Alpha",
                    value = clearAlpha,
                    onValueChange = { clearAlpha = it },
                    valueText = "%.2f".format(clearAlpha),
                )

                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Render 1 Frame",
                            enabled = contextInfo?.isActive == true && !isBurstRunning,
                            onClick = {
                                scope.launch {
                                    renderResult = withContext(glDispatcher) {
                                        renderer.renderFrame(
                                            presentationTimeNs = System.nanoTime(),
                                            clearRed = clearRed,
                                            clearGreen = clearGreen,
                                            clearBlue = clearBlue,
                                            clearAlpha = clearAlpha,
                                        )
                                    }
                                }
                            },
                        ),
                        LabAction(
                            label = if (isBurstRunning) "Rendering..." else "30-Frame Burst",
                            style = LabActionStyle.OUTLINED,
                            enabled = contextInfo?.isActive == true && !isBurstRunning,
                            onClick = {
                                isBurstRunning = true
                                scope.launch {
                                    var last: CameraProResult<EglFrameStats>? = null
                                    repeat(30) {
                                        last = withContext(glDispatcher) {
                                            renderer.renderFrame(
                                                presentationTimeNs = System.nanoTime(),
                                                clearRed = clearRed,
                                                clearGreen = clearGreen,
                                                clearBlue = clearBlue,
                                                clearAlpha = clearAlpha,
                                            )
                                        }
                                        delay(16L)
                                    }
                                    renderResult = last
                                    isBurstRunning = false
                                }
                            },
                        ),
                    ),
                )

                CameraProResultBanner(
                    result = renderResult,
                    successSummary = { stats ->
                        "Rendered frame #${stats.renderedFrames} (${"%.1f".format(stats.estimatedFps)} FPS)"
                    },
                )
            }
        }

        item {
            LabSectionCard(
                title = "Frame Timing Telemetry",
                subtitle = "Live EglFrameStats StateFlow",
            ) {
                LabMetricGrid(
                    metrics = listOf(
                        LabMetric(
                            label = "Rendered Frames",
                            value = frameStats.renderedFrames.toString(),
                            tone = LabTone.PRIMARY,
                        ),
                        LabMetric(
                            label = "Estimated FPS",
                            value = "%.2f".format(frameStats.estimatedFps),
                            tone = LabTone.INFO,
                        ),
                    ),
                )
                LabKeyValueRow(
                    label = "Last PTS (ns)",
                    value = frameStats.lastPresentationTimeNs.toString(),
                    monospace = true,
                )
            }
        }

        item {
            LabSectionCard(
                title = "EGL14 & GLES2 Context Info",
                subtitle = "Live EglContextInfo StateFlow",
            ) {
                val info = contextInfo
                if (info == null) {
                    Text(
                        text = "Context not initialized yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LabStatusBadge(
                            text = if (info.isActive) "ACTIVE" else "RELEASED",
                            tone = if (info.isActive) LabTone.SUCCESS else LabTone.NEUTRAL,
                        )
                        LabStatusBadge(
                            text = if (info.isPBuffer) "PBUFFER" else "WINDOW_SURFACE",
                            tone = LabTone.PRIMARY,
                        )
                    }
                    LabKeyValueRow("EGL Vendor", info.eglVendor, monospace = true)
                    LabKeyValueRow("EGL Version", info.eglVersion, monospace = true)
                    LabKeyValueRow("GL Renderer", info.glRenderer, monospace = true)
                    LabKeyValueRow("GL Version", info.glVersion, monospace = true)
                    LabKeyValueRow(
                        "Surface Size",
                        "${info.surfaceWidth}x${info.surfaceHeight}",
                        monospace = true,
                    )

                    val extPreview = if (showAllExtensions || info.eglExtensions.length <= 120) {
                        info.eglExtensions
                    } else {
                        info.eglExtensions.take(120) + "..."
                    }
                    Text(
                        text = "EGL Extensions: $extPreview",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                    if (info.eglExtensions.length > 120) {
                        TextButton(onClick = { showAllExtensions = !showAllExtensions }) {
                            Text(if (showAllExtensions) "Show Less" else "Show All Extensions")
                        }
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "GLES2 Shader Editor & Compiler",
                subtitle = "Edit shaders and test compileShader() on active EGL context",
            ) {
                LabTextField(
                    value = vertexShader,
                    onValueChange = { vertexShader = it },
                    label = "Vertex Shader",
                    singleLine = false,
                    monospace = true,
                )
                LabTextField(
                    value = fragmentShader,
                    onValueChange = { fragmentShader = it },
                    label = "Fragment Shader",
                    singleLine = false,
                    monospace = true,
                )

                LabActionRow(
                    actions = listOf(
                        LabAction(
                            label = "Compile Fragment Shader",
                            style = LabActionStyle.OUTLINED,
                            enabled = contextInfo?.isActive == true,
                            onClick = {
                                scope.launch {
                                    shaderTestResult = withContext(glDispatcher) {
                                        try {
                                            val handle = renderer.compileShader(
                                                GLES20.GL_FRAGMENT_SHADER,
                                                fragmentShader,
                                            )
                                            GLES20.glDeleteShader(handle)
                                            CameraProResult.Success(handle)
                                        } catch (e: Exception) {
                                            CameraProResult.Error("Shader compile failed", e)
                                        }
                                    }
                                }
                            },
                        ),
                        LabAction(
                            label = "Reset",
                            style = LabActionStyle.TEXT,
                            onClick = {
                                vertexShader = DEFAULT_VERTEX_SHADER_TEXT
                                fragmentShader = DEFAULT_FRAGMENT_SHADER_TEXT
                                shaderTestResult = null
                            },
                        ),
                    ),
                )

                CameraProResultBanner(
                    result = shaderTestResult,
                    successSummary = { handle -> "Fragment shader compiled cleanly (handle=$handle)" },
                )
            }
        }
    }
}
