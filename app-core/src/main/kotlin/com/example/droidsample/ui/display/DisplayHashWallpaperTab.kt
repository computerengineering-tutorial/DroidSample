package com.example.droidsample.ui.display

import android.graphics.Color
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.display.DisplayHashAndWallpaperLab
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone

/**
 * Interactive tab for [android.view.displayhash.DisplayHashManager] live view hashing &
 * verification (API 31+), [android.app.WallpaperManager] / [android.app.wallpaper.WallpaperDescription]
 * (API 36), and [android.service.dreams.DreamService] telemetry.
 */
@Composable
internal fun DisplayHashWallpaperTab(
    lab: DisplayHashAndWallpaperLab,
    modifier: Modifier = Modifier,
) {
    val hashState by lab.hashState.collectAsStateWithLifecycle()
    val wallpaperState by lab.wallpaperState.collectAsStateWithLifecycle()
    val surfaceLutsState by lab.surfaceAndLutsState.collectAsStateWithLifecycle()
    var targetViewRef by remember { mutableStateOf<View?>(null) }
    var observeColors by remember { mutableStateOf(false) }
    var observeRotation by remember { mutableStateOf(false) }

    DisposableEffect(lab, observeColors) {
        if (observeColors) {
            lab.startObservingWallpaperColors()
        } else {
            lab.stopObservingWallpaperColors()
        }
        onDispose {
            lab.stopObservingWallpaperColors()
        }
    }

    DisposableEffect(lab, observeRotation) {
        if (observeRotation) {
            lab.startProposedRotationListener()
        } else {
            lab.stopProposedRotationListener()
        }
        onDispose {
            lab.stopProposedRotationListener()
        }
    }

    LabTabPage(modifier = modifier) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            item {
                LabBanner(
                    title = "DisplayHash Requires Android 12+ (API 31+)",
                    message = "DisplayHashManager and View.generateDisplayHash are available on API 31+.",
                    tone = LabTone.INFO,
                )
            }
        }

        item {
            LabMetricCard(
                title = "DisplayHash & Wallpaper Telemetry",
                columns = 3,
                metrics = listOf(
                    LabMetric("DisplayHash", if (hashState.isSupported) "Supported" else "Unavailable", Icons.Default.Fingerprint, if (hashState.isSupported) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("Algorithms", "${hashState.supportedAlgorithms.size}", Icons.Default.Fingerprint, LabTone.INFO),
                    LabMetric("Color Events", "${wallpaperState.colorChangeEventsCount}", Icons.Default.Wallpaper, LabTone.PRIMARY),
                ),
            )
        }

        item {
            LabSectionCard(title = "DisplayHashManager (API 31+)", icon = Icons.Default.Fingerprint) {
                if (hashState.supportedAlgorithms.isNotEmpty()) {
                    LabChipSelector(
                        options = hashState.supportedAlgorithms,
                        selected = hashState.selectedAlgorithm,
                        onSelect = { lab.selectHashAlgorithm(it) },
                        labelProvider = { it },
                        scrollable = true,
                    )
                }

                AndroidView(
                    factory = { ctx ->
                        TextView(ctx).apply {
                            text = "DroidSample DisplayHash Target View"
                            gravity = Gravity.CENTER
                            setBackgroundColor(Color.parseColor("#1E3A5F"))
                            setTextColor(Color.WHITE)
                            textSize = 15f
                        }.also { targetViewRef = it }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp),
                )

                LabKeyValueList(
                    "Hash Summary" to hashState.lastHashSummary,
                    "Verified Algorithm" to hashState.verifiedAlgorithm,
                    "Verified Bounds" to hashState.verifiedBounds,
                    "Verified Time" to if (hashState.verifiedTimeMs > 0L) LabFormatters.formatTimestamp(hashState.verifiedTimeMs) else "N/A",
                    "Image Hash (Hex)" to hashState.verifiedImageHashHex,
                    monospace = true,
                )

                if (hashState.lastError != null) {
                    LabBanner(message = hashState.lastError.orEmpty(), tone = LabTone.ERROR)
                }

                LabActionRow(
                    listOf(
                        LabAction("Generate & Verify Hash", {
                            targetViewRef?.let { lab.generateAndVerifyHash(it) }
                        }, Icons.Default.Fingerprint, enabled = hashState.isSupported && targetViewRef != null),
                        LabAction("Refresh Algorithms", {
                            lab.refreshDisplayHashSupport()
                        }, Icons.Default.Refresh, LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        item {
            LabSectionCard(title = "WallpaperManager & DreamService", icon = Icons.Default.Wallpaper) {
                LabBooleanList(
                    "Wallpaper Supported" to wallpaperState.isWallpaperSupported,
                    "Set Wallpaper Allowed" to wallpaperState.isSetWallpaperAllowed,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabKeyValueList(
                    "System Wallpaper ID" to wallpaperState.systemWallpaperId.toString(),
                    "Lock Wallpaper ID" to wallpaperState.lockWallpaperId.toString(),
                    "Desired Min Size" to "${wallpaperState.desiredMinWidth} × ${wallpaperState.desiredMinHeight} px",
                    "System Wallpaper Info" to wallpaperState.systemWallpaperInfoLabel,
                    "Lock Wallpaper Info" to wallpaperState.lockWallpaperInfoLabel,
                    "System Colors" to wallpaperState.systemColorsSummary,
                    "Built-In Drawable" to wallpaperState.builtInDrawableSize,
                    "Wallpaper File" to wallpaperState.wallpaperFileStatus,
                    "WallpaperDescription (API 36)" to wallpaperState.wallpaperDescriptionSummary,
                    "WallpaperService Metadata" to wallpaperState.wallpaperServiceSummary,
                    "DreamService Metadata" to wallpaperState.dreamServiceSummary,
                    monospace = true,
                )
                LabSwitchRow(
                    title = "Observe Wallpaper Colors (API 27+)",
                    subtitle = "Registers WallpaperManager.OnColorsChangedListener",
                    checked = observeColors,
                    onCheckedChange = { observeColors = it },
                )
                LabActionRow(
                    listOf(
                        LabAction("Refresh Wallpaper & Dream", {
                            lab.refreshWallpaperAndDream()
                        }, Icons.Default.Refresh, LabActionStyle.TONAL),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "AttachedSurfaceControl, WindowMetrics & DisplayLuts",
                subtitle = "API 30–36 surface, window, blur, and LUT probes",
                icon = Icons.Default.DisplaySettings,
            ) {
                LabBooleanList(
                    "AttachedSurfaceControl Available" to surfaceLutsState.isAttachedSurfaceSupported,
                    "Cross-Window Blur Enabled" to surfaceLutsState.isCrossWindowBlurEnabled,
                    trueLabel = "Yes",
                    falseLabel = "No",
                )
                LabKeyValueList(
                    "Current WindowMetrics" to surfaceLutsState.currentWindowBounds,
                    "Maximum WindowMetrics" to surfaceLutsState.maxWindowBounds,
                    "Proposed Rotation (API 34+)" to surfaceLutsState.proposedRotationSummary,
                    "Buffer Transform Hint" to surfaceLutsState.bufferTransformHint.toString(),
                    "InputTransferToken (API 35+)" to surfaceLutsState.inputTransferTokenSummary,
                    "Touchable Region" to surfaceLutsState.touchableRegionStatus,
                    "Reparent Transaction" to surfaceLutsState.reparentTransactionStatus,
                    "LUT Properties Count" to surfaceLutsState.lutPropertiesCount.toString(),
                    "DisplayLuts (API 36)" to surfaceLutsState.displayLutsSummary,
                    monospace = true,
                )
                LabSwitchRow(
                    title = "Proposed Rotation Listener (API 34+)",
                    subtitle = "Registers WindowManager.addProposedRotationListener",
                    checked = observeRotation,
                    onCheckedChange = { observeRotation = it },
                )
                LabActionRow(
                    listOf(
                        LabAction("Inspect Surface & Window", {
                            lab.inspectAttachedSurfaceAndWindow(targetViewRef)
                        }, Icons.Default.DisplaySettings, LabActionStyle.TONAL),
                        LabAction("Probe DisplayLuts (36)", {
                            lab.probeDisplayLuts()
                        }, Icons.Default.Refresh, LabActionStyle.OUTLINED),
                    ),
                )
            }
        }
    }
}
