package com.example.droidsample.ui.camerapro

import android.opengl.GLES20
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.camerapro.CameraProResult
import com.example.droidsample.camerapro.EglContextInfo
import com.example.droidsample.camerapro.EglFrameStats
import com.example.droidsample.camerapro.EglOffscreenRenderer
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
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EglOffscreenTab(
    renderer: EglOffscreenRenderer,
    modifier: Modifier = Modifier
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
            "1920x1080" to (1920 to 1080)
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(
                title = "EGL14 PBuffer Context",
                subtitle = "Runs on a dedicated single-thread GL dispatcher for EGL14 + EGLExt"
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    presets.forEachIndexed { index, (label, dims) ->
                        FilterChip(
                            selected = selectedPresetIndex == index,
                            onClick = {
                                selectedPresetIndex = index
                                widthText = dims.first.toString()
                                heightText = dims.second.toString()
                            },
                            label = { Text(label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = widthText,
                        onValueChange = { widthText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Width") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = heightText,
                        onValueChange = { heightText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Height") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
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
                                        fragmentShaderSource = fragmentShader
                                    )
                                }
                            }
                        }
                    ) {
                        Text("Initialize PBuffer")
                    }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                withContext(glDispatcher) {
                                    renderer.release()
                                }
                                initResult = null
                                renderResult = null
                            }
                        },
                        enabled = contextInfo?.isActive == true
                    ) {
                        Text("Release")
                    }
                }

                CameraProResultBanner(
                    result = initResult,
                    successSummary = { info ->
                        "Initialized ${info.surfaceWidth}x${info.surfaceHeight} (${info.glRenderer})"
                    }
                )
            }
        }

        item {
            SectionCard(
                title = "GLES2 Clear & Frame Rendering",
                subtitle = "Calls renderFrame() with EGLExt.eglPresentationTimeANDROID()"
            ) {
                Text("Clear Red: ${"%.2f".format(clearRed)}", style = MaterialTheme.typography.bodySmall)
                Slider(value = clearRed, onValueChange = { clearRed = it }, valueRange = 0f..1f)

                Text("Clear Green: ${"%.2f".format(clearGreen)}", style = MaterialTheme.typography.bodySmall)
                Slider(value = clearGreen, onValueChange = { clearGreen = it }, valueRange = 0f..1f)

                Text("Clear Blue: ${"%.2f".format(clearBlue)}", style = MaterialTheme.typography.bodySmall)
                Slider(value = clearBlue, onValueChange = { clearBlue = it }, valueRange = 0f..1f)

                Text("Clear Alpha: ${"%.2f".format(clearAlpha)}", style = MaterialTheme.typography.bodySmall)
                Slider(value = clearAlpha, onValueChange = { clearAlpha = it }, valueRange = 0f..1f)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            scope.launch {
                                renderResult = withContext(glDispatcher) {
                                    renderer.renderFrame(
                                        presentationTimeNs = System.nanoTime(),
                                        clearRed = clearRed,
                                        clearGreen = clearGreen,
                                        clearBlue = clearBlue,
                                        clearAlpha = clearAlpha
                                    )
                                }
                            }
                        },
                        enabled = contextInfo?.isActive == true && !isBurstRunning
                    ) {
                        Text("Render 1 Frame")
                    }

                    OutlinedButton(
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
                                            clearAlpha = clearAlpha
                                        )
                                    }
                                    delay(16L)
                                }
                                renderResult = last
                                isBurstRunning = false
                            }
                        },
                        enabled = contextInfo?.isActive == true && !isBurstRunning
                    ) {
                        Text(if (isBurstRunning) "Rendering..." else "30-Frame Burst")
                    }
                }

                CameraProResultBanner(
                    result = renderResult,
                    successSummary = { stats ->
                        "Rendered frame #${stats.renderedFrames} (${"%.1f".format(stats.estimatedFps)} FPS)"
                    }
                )
            }
        }

        item {
            SectionCard(
                title = "Frame Timing Telemetry",
                subtitle = "Live EglFrameStats StateFlow"
            ) {
                KeyValueRow("Rendered Frames", frameStats.renderedFrames.toString())
                KeyValueRow("Last PTS (ns)", frameStats.lastPresentationTimeNs.toString())
                KeyValueRow("Estimated FPS", "${"%.2f".format(frameStats.estimatedFps)}")
            }
        }

        item {
            SectionCard(
                title = "EGL14 & GLES2 Context Info",
                subtitle = "Live EglContextInfo StateFlow"
            ) {
                val info = contextInfo
                if (info == null) {
                    Text(
                        text = "Context not initialized yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(
                            text = if (info.isActive) "ACTIVE" else "RELEASED",
                            highlighted = info.isActive
                        )
                        StatusBadge(
                            text = if (info.isPBuffer) "PBUFFER" else "WINDOW_SURFACE",
                            highlighted = true
                        )
                    }
                    KeyValueRow("EGL Vendor", info.eglVendor)
                    KeyValueRow("EGL Version", info.eglVersion)
                    KeyValueRow("GL Renderer", info.glRenderer)
                    KeyValueRow("GL Version", info.glVersion)
                    KeyValueRow("Surface Size", "${info.surfaceWidth}x${info.surfaceHeight}")

                    val extPreview = if (showAllExtensions || info.eglExtensions.length <= 120) {
                        info.eglExtensions
                    } else {
                        info.eglExtensions.take(120) + "..."
                    }
                    Text(
                        text = "EGL Extensions: $extPreview",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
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
            SectionCard(
                title = "GLES2 Shader Editor & Compiler",
                subtitle = "Edit shaders and test compileShader() on active EGL context"
            ) {
                OutlinedTextField(
                    value = vertexShader,
                    onValueChange = { vertexShader = it },
                    label = { Text("Vertex Shader") },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
                OutlinedTextField(
                    value = fragmentShader,
                    onValueChange = { fragmentShader = it },
                    label = { Text("Fragment Shader") },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                shaderTestResult = withContext(glDispatcher) {
                                    try {
                                        val handle = renderer.compileShader(
                                            GLES20.GL_FRAGMENT_SHADER,
                                            fragmentShader
                                        )
                                        GLES20.glDeleteShader(handle)
                                        CameraProResult.Success(handle)
                                    } catch (e: Exception) {
                                        CameraProResult.Error("Shader compile failed", e)
                                    }
                                }
                            }
                        },
                        enabled = contextInfo?.isActive == true
                    ) {
                        Text("Compile Fragment Shader")
                    }

                    TextButton(
                        onClick = {
                            vertexShader = DEFAULT_VERTEX_SHADER_TEXT
                            fragmentShader = DEFAULT_FRAGMENT_SHADER_TEXT
                            shaderTestResult = null
                        }
                    ) {
                        Text("Reset")
                    }
                }

                CameraProResultBanner(
                    result = shaderTestResult,
                    successSummary = { handle -> "Fragment shader compiled cleanly (handle=$handle)" }
                )
            }
        }
    }
}
