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
import com.example.droidsample.camerapro.Egl15ProbeReport
import com.example.droidsample.camerapro.EglContextInfo
import com.example.droidsample.camerapro.EglDiagnosticsReport
import com.example.droidsample.camerapro.EglFrameStats
import com.example.droidsample.camerapro.EglOffscreenRenderer
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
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
internal fun EglOffscreenTab(renderer: EglOffscreenRenderer, modifier: Modifier = Modifier) {
    val contextInfo by renderer.contextInfo.collectAsStateWithLifecycle()
    val frameStats by renderer.frameStats.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val glExecutor = remember { Executors.newSingleThreadExecutor() }
    val glDispatcher = remember(glExecutor) { glExecutor.asCoroutineDispatcher() }
    DisposableEffect(renderer, glExecutor) { onDispose { glExecutor.execute { renderer.release() }; glExecutor.shutdown() } }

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
    var diagnosticsResult by remember { mutableStateOf<CameraProResult<EglDiagnosticsReport>?>(null) }
    var probeResult by remember { mutableStateOf<CameraProResult<String>?>(null) }
    var egl15Result by remember { mutableStateOf<CameraProResult<Egl15ProbeReport>?>(null) }
    var preferEs3 by remember { mutableStateOf(false) }
    var isBurstRunning by remember { mutableStateOf(false) }
    var showAllExtensions by remember { mutableStateOf(false) }
    val presets = remember { listOf("640x480" to (640 to 480), "1280x720" to (1280 to 720), "1920x1080" to (1920 to 1080)) }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "Frame Timing Telemetry",
                subtitle = "Live EglFrameStats StateFlow",
                metrics = listOf(
                    LabMetric("Rendered Frames", frameStats.renderedFrames.toString(), tone = LabTone.PRIMARY),
                    LabMetric("Estimated FPS", "%.2f".format(frameStats.estimatedFps), tone = LabTone.INFO),
                ),
            )
        }
        item {
            LabSectionCard("EGL14 PBuffer Context", subtitle = "Runs on a dedicated single-thread GL dispatcher for EGL14 + EGLExt") {
                LabChipSelector(presets, presets[selectedPresetIndex], { chosen ->
                    selectedPresetIndex = presets.indexOf(chosen).coerceAtLeast(0)
                    widthText = chosen.second.first.toString(); heightText = chosen.second.second.toString()
                }, { it.first })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    LabTextField(widthText, { widthText = it.filter(Char::isDigit) }, "Width", keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
                    LabTextField(heightText, { heightText = it.filter(Char::isDigit) }, "Height", keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
                }
                LabSwitchRow("Prefer ES 3.0 Context (EGLExt)", preferEs3, { preferEs3 = it })
                LabActionRow(listOf(
                    LabAction("Initialize PBuffer", {
                        val w = (widthText.toIntOrNull() ?: 1280).coerceIn(16, 4096)
                        val h = (heightText.toIntOrNull() ?: 720).coerceIn(16, 4096)
                        scope.launch { initResult = withContext(glDispatcher) { renderer.initialize(w, h, null, vertexShader, fragmentShader, preferEs3 = preferEs3) } }
                    }),
                    LabAction("Release", { scope.launch { withContext(glDispatcher) { renderer.release() }; initResult = null; renderResult = null; diagnosticsResult = null; probeResult = null } }, style = LabActionStyle.OUTLINED, enabled = contextInfo?.isActive == true),
                ))
                CameraProResultBanner(initResult, { "Initialized ${it.surfaceWidth}x${it.surfaceHeight} (${it.glRenderer})" })
            }
        }
        item {
            LabSectionCard("GLES2 Clear & Frame Rendering", subtitle = "Calls renderFrame() with EGLExt.eglPresentationTimeANDROID()") {
                listOf(
                    Triple("Clear Red", clearRed) { v: Float -> clearRed = v },
                    Triple("Clear Green", clearGreen) { v: Float -> clearGreen = v },
                    Triple("Clear Blue", clearBlue) { v: Float -> clearBlue = v },
                    Triple("Clear Alpha", clearAlpha) { v: Float -> clearAlpha = v },
                ).forEach { (label, value, onChange) -> LabLabeledSlider(label, value, onChange, "%.2f".format(value)) }

                LabQuickActions(
                    "Render 1 Frame" to {
                        scope.launch { renderResult = withContext(glDispatcher) { renderer.renderFrame(System.nanoTime(), clearRed, clearGreen, clearBlue, clearAlpha) } }; Unit
                    },
                    (if (isBurstRunning) "Rendering..." else "30-Frame Burst") to {
                        isBurstRunning = true
                        scope.launch {
                            var last: CameraProResult<EglFrameStats>? = null
                            repeat(30) {
                                last = withContext(glDispatcher) { renderer.renderFrame(System.nanoTime(), clearRed, clearGreen, clearBlue, clearAlpha) }
                                delay(16L)
                            }
                            renderResult = last; isBurstRunning = false
                        }; Unit
                    },
                    style = LabActionStyle.TONAL,
                    enabled = contextInfo?.isActive == true && !isBurstRunning,
                )
                CameraProResultBanner(renderResult, { "Rendered frame #${it.renderedFrames} (${"%.1f".format(it.estimatedFps)} FPS)" })
                LabKeyValueRow("Last PTS (ns)", frameStats.lastPresentationTimeNs.toString(), monospace = true)
            }
        }
        item {
            LabCollapsibleSection("EGL14 & GLES2 Context Info", subtitle = "Live EglContextInfo StateFlow", initialExpanded = true) {
                val info = contextInfo
                if (info == null) {
                    Text("Context not initialized yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        LabStatusBadge(if (info.isActive) "ACTIVE" else "RELEASED", if (info.isActive) LabTone.SUCCESS else LabTone.NEUTRAL)
                        LabStatusBadge(if (info.isPBuffer) "PBUFFER" else "WINDOW_SURFACE", LabTone.PRIMARY)
                    }
                    LabKeyValueList("EGL Vendor" to info.eglVendor, "EGL Version" to info.eglVersion, "GL Renderer" to info.glRenderer, "GL Version" to info.glVersion, "Surface Size" to "${info.surfaceWidth}x${info.surfaceHeight}", monospace = true)
                    val extPreview = if (showAllExtensions || info.eglExtensions.length <= 120) info.eglExtensions else info.eglExtensions.take(120) + "..."
                    Text("EGL Extensions: $extPreview", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    if (info.eglExtensions.length > 120) {
                        TextButton(onClick = { showAllExtensions = !showAllExtensions }) { Text(if (showAllExtensions) "Show Less" else "Show All Extensions") }
                    }
                }
            }
        }
        item {
            LabCollapsibleSection("GLES2 Shader Editor & Compiler", subtitle = "Edit shaders and test compileShader() on active EGL context", initialExpanded = false) {
                LabTextField(vertexShader, { vertexShader = it }, "Vertex Shader", singleLine = false, monospace = true)
                LabTextField(fragmentShader, { fragmentShader = it }, "Fragment Shader", singleLine = false, monospace = true)
                LabActionRow(listOf(
                    LabAction("Compile Fragment Shader", {
                        scope.launch {
                            shaderTestResult = withContext(glDispatcher) {
                                try {
                                    val handle = renderer.compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentShader)
                                    GLES20.glDeleteShader(handle)
                                    CameraProResult.Success(handle)
                                } catch (e: Exception) { CameraProResult.Error("Shader compile failed", e) }
                            }
                        }
                    }, style = LabActionStyle.OUTLINED, enabled = contextInfo?.isActive == true),
                    LabAction("Reset", { vertexShader = DEFAULT_VERTEX_SHADER_TEXT; fragmentShader = DEFAULT_FRAGMENT_SHADER_TEXT; shaderTestResult = null }, style = LabActionStyle.TEXT),
                ))
                CameraProResultBanner(shaderTestResult, { "Fragment shader compiled cleanly (handle=$it)" })
            }
        }
        item {
            LabCollapsibleSection("EGL14 Diagnostics & Surface Probe", subtitle = "Query EGLConfigs, context/surface attributes, barriers & SyncFence", initialExpanded = false) {
                LabQuickActions(
                    "Inspect EGL14 State" to {
                        scope.launch { diagnosticsResult = withContext(glDispatcher) { renderer.inspectEglDiagnostics() } }; Unit
                    },
                    "Probe Surface Ops" to {
                        scope.launch { probeResult = withContext(glDispatcher) { renderer.probeAdvancedEglSurfaceOps() } }; Unit
                    },
                    "Probe EGL15 Sync/Image" to {
                        scope.launch { egl15Result = withContext(glDispatcher) { renderer.probeEgl15Ops() } }; Unit
                    },
                    style = LabActionStyle.TONAL,
                    enabled = contextInfo?.isActive == true,
                )
                CameraProResultBanner(diagnosticsResult, { "Queried ${it.totalConfigCount} EGLConfigs (API=0x${Integer.toHexString(it.boundApi)})" })
                (diagnosticsResult as? CameraProResult.Success)?.data?.let { diag ->
                    LabBooleanList(
                        "Current Context" to diag.hasCurrentContext,
                        "Current Display" to diag.hasCurrentDisplay,
                        "Current Draw Surface" to diag.hasCurrentDrawSurface,
                        trueLabel = "Bound",
                        falseLabel = "None",
                    )
                    LabKeyValueList(
                        "Bound API" to "0x${Integer.toHexString(diag.boundApi)}",
                        "Client Version" to diag.contextClientVersion.toString(),
                        "Client Type" to "0x${Integer.toHexString(diag.contextClientType)}",
                        "Surface Size" to "${diag.surfaceWidth}x${diag.surfaceHeight}",
                        "Render Buffer" to "0x${Integer.toHexString(diag.renderBuffer)}",
                        "Swap Behavior" to "0x${Integer.toHexString(diag.swapBehavior)}",
                        "Total Configs" to diag.totalConfigCount.toString(),
                        "Native Fence FD" to diag.nativeFenceFdStatus,
                        monospace = true,
                    )
                    diag.sampleConfigs.forEach { cfg ->
                        LabKeyValueRow(
                            label = "Config #${cfg.configId}",
                            value = "RGBA=${cfg.redBits}/${cfg.greenBits}/${cfg.blueBits}/${cfg.alphaBits} D=${cfg.depthBits} S=${cfg.stencilBits} surf=0x${Integer.toHexString(cfg.surfaceTypeFlags)} rend=0x${Integer.toHexString(cfg.renderableTypeFlags)}",
                            monospace = true,
                        )
                    }
                }
                CameraProResultBanner(probeResult, { it })
                CameraProResultBanner(egl15Result, { "EGL15 Sync (${it.clientWaitResult}) & Image (${it.eglImageStatus})" })
                (egl15Result as? CameraProResult.Success)?.data?.let { e15 ->
                    LabBooleanList(
                        "Platform Display" to e15.platformDisplayValid,
                        "Sync Created" to e15.syncCreated,
                        "Wait Sync OK" to e15.waitSyncOk,
                        "Sync Destroyed" to e15.syncDestroyed,
                        trueLabel = "OK",
                        falseLabel = "No",
                    )
                    LabKeyValueList(
                        "Sync Type / Status / Cond" to "0x${Integer.toHexString(e15.syncType)} / 0x${Integer.toHexString(e15.syncStatus)} / 0x${Integer.toHexString(e15.syncCondition)}",
                        "Client Wait Result" to e15.clientWaitResult,
                        "EGLImage Probe" to e15.eglImageStatus,
                        monospace = true,
                    )
                }
            }
        }
    }
}
