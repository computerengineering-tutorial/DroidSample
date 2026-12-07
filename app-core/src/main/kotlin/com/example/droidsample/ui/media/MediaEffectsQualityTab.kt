package com.example.droidsample.ui.media

import android.media.effect.EffectFactory
import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.media.MediaEffectAndQualityLab
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Tab UI for probing `android.media.effect.*` GL effects and inspecting Android 16 (API 36)
 * `android.media.quality.*` (`MediaQualityManager`) picture, sound, and ambient backlight capabilities.
 */
@Composable
fun MediaEffectsQualityTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lab = remember(context) { MediaEffectAndQualityLab(context) }

    var effects by remember { mutableStateOf(lab.probeAllEffects()) }
    var selectedEffectId by remember { mutableStateOf(EffectFactory.EFFECT_BRIGHTNESS) }
    var glTestResult by remember { mutableStateOf<MediaEffectAndQualityLab.EffectContextTestResult?>(null) }
    var qualitySnapshot by remember { mutableStateOf(lab.inspectMediaQuality()) }
    var qualityTestLog by remember { mutableStateOf<String?>(null) }
    var profileNameInput by remember { mutableStateOf("DroidSampleLab") }
    var crudResult by remember { mutableStateOf<MediaEffectAndQualityLab.QualityProfileCrudResult?>(null) }

    val supportedCount = effects.count { it.isSupported }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "MediaQualityManager (API 36)",
                subtitle = "Picture/Sound profiles, Super Resolution & Ambient Backlight",
                icon = Icons.Default.Tune,
                badge = {
                    LabStatusBadge(
                        text = if (qualitySnapshot.isApiSupported) "API ${Build.VERSION.SDK_INT}" else "API 36+ Required",
                        tone = if (qualitySnapshot.serviceAvailable) LabTone.SUCCESS else LabTone.WARNING,
                    )
                },
                headerAction = {
                    LabActionRow(
                        listOf(
                            LabAction("Refresh", { qualitySnapshot = lab.inspectMediaQuality() }, Icons.Default.Refresh, LabActionStyle.OUTLINED),
                        ),
                    )
                },
            ) {
                LabBooleanRow("API 36+ Supported", qualitySnapshot.isApiSupported, trueLabel = "Yes", falseLabel = "No")
                LabBooleanRow("Service Available", qualitySnapshot.serviceAvailable, trueLabel = "Available", falseLabel = "Unavailable")
                LabBooleanRow("Ambient Backlight", qualitySnapshot.ambientBacklightEnabled, trueLabel = "Enabled", falseLabel = "Disabled")
                LabBooleanRow("Auto Picture Quality", qualitySnapshot.autoPictureQualityEnabled, trueLabel = "Enabled", falseLabel = "Disabled")
                LabBooleanRow("Auto Sound Quality", qualitySnapshot.autoSoundQualityEnabled, trueLabel = "Enabled", falseLabel = "Disabled")
                LabBooleanRow("Super Resolution", qualitySnapshot.superResolutionEnabled, trueLabel = "Enabled", falseLabel = "Disabled")
                LabMetricGrid(
                    metrics = listOf(
                        LabMetric("Picture Profiles", qualitySnapshot.pictureProfileCount.toString()),
                        LabMetric("Sound Profiles", qualitySnapshot.soundProfileCount.toString()),
                    ),
                )
                LabKeyValueList(
                    "Parameter Capabilities" to qualitySnapshot.parameterCapabilitiesSummary,
                    "Backlight Settings" to qualitySnapshot.backlightSettingsSummary,
                    "Note" to qualitySnapshot.note,
                )
                LabActionRow(
                    listOf(
                        LabAction("Probe Profiles & Backlight", {
                            qualityTestLog = lab.testQualityProfilesAndBacklight(enableBacklight = true)
                        }, Icons.Default.PlayArrow, LabActionStyle.FILLED),
                        LabAction("Run Profile CRUD & Callbacks", {
                            crudResult = lab.exerciseQualityProfileCrudAndCallbacks(profileNameInput)
                        }, Icons.Default.Tune, LabActionStyle.TONAL),
                    ),
                )
                LabTextField(
                    value = profileNameInput,
                    onValueChange = { profileNameInput = it },
                    label = "Quality Profile Name",
                    placeholder = "DroidSampleLab",
                )
                qualityTestLog?.let { log ->
                    LabBanner(message = log, tone = LabTone.INFO)
                }
                crudResult?.let { res ->
                    LabBooleanRow("CRUD API 36+ Supported", res.isApiSupported, trueLabel = "Yes", falseLabel = "No")
                    LabBooleanRow("CRUD Service Available", res.serviceAvailable, trueLabel = "Available", falseLabel = "Unavailable")
                    LabKeyValueList(
                        "Picture Profile CRUD" to res.pictureProfileSummary,
                        "Sound Profile CRUD" to res.soundProfileSummary,
                        "Callback Events" to res.callbackEventsSummary,
                        "Active Processing Pictures" to res.activeProcessingCount.toString(),
                    )
                    LabLogConsole(title = "MediaQualityManager CRUD Logs", logs = res.logs)
                }
            }
        }

        item {
            LabSectionCard(
                title = "GL EffectContext Runner (android.media.effect)",
                subtitle = "Create offscreen EGL14 context & apply EffectFactory effect",
                icon = Icons.Default.AutoFixHigh,
                badge = { LabStatusBadge("$supportedCount/${effects.size} Supported", LabTone.INFO) },
            ) {
                val quickEffectOptions = remember(effects) { effects.take(6) }
                val selectedEntry = quickEffectOptions.firstOrNull { it.effectId == selectedEffectId }
                    ?: quickEffectOptions.first()
                LabChipSelector(
                    options = quickEffectOptions,
                    selected = selectedEntry,
                    onSelect = { selectedEffectId = it.effectId },
                    labelProvider = { it.displayName },
                )
                LabActionRow(
                    listOf(
                        LabAction("Run GL Effect", {
                            glTestResult = lab.runGlEffectTest(selectedEffectId)
                        }, Icons.Default.PlayArrow, LabActionStyle.FILLED),
                        LabAction("Re-probe Effects", {
                            effects = lab.probeAllEffects()
                        }, Icons.Default.Refresh, LabActionStyle.OUTLINED),
                    ),
                )
                glTestResult?.let { res ->
                    LabBooleanRow("GL Execution", res.success, trueLabel = "Success", falseLabel = "Failed")
                    LabBooleanRow("Update Callback Fired", res.appliedOutputUpdated, trueLabel = "Yes", falseLabel = "No")
                    LabKeyValueRow("Tested Effect", res.testedEffectName ?: "None", monospace = true)
                    LabKeyValueRow("Summary", res.summary)
                }
            }
        }

        item {
            LabCollapsibleSection(
                title = "EffectFactory Support Matrix (${effects.size})",
                subtitle = "EffectFactory.isEffectSupported() probe results",
                icon = Icons.Default.AutoFixHigh,
                initialExpanded = true,
            ) {
                effects.forEach { entry ->
                    LabBooleanRow(
                        label = "${entry.displayName} (${entry.effectId})",
                        enabled = entry.isSupported,
                        trueLabel = "Supported",
                        falseLabel = "Unsupported",
                    )
                }
            }
        }
    }
}
