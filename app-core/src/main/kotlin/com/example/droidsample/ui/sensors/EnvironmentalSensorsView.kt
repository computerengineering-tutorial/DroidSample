package com.example.droidsample.ui.sensors

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.DeviceThermostat
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.droidsample.sensors.ConsumerIrLab
import com.example.droidsample.sensors.ConsumerIrSnapshot
import com.example.droidsample.sensors.EnvironmentalData
import com.example.droidsample.sensors.EnvironmentalSensorManager
import com.example.droidsample.sensors.LightCondition
import com.example.droidsample.sensors.SamplingDelay
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Displays real-time ambient light, barometric pressure, temperature, and humidity readings
 * from [EnvironmentalSensorManager].
 */
@Composable
fun EnvironmentalSensorsView(
    samplingDelay: SamplingDelay,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val envManager = remember(context) { EnvironmentalSensorManager(context) }
    var envData by remember { mutableStateOf(EnvironmentalData()) }

    val hasLight = remember(envManager) { envManager.hasLightSensor() }
    val hasPressure = remember(envManager) { envManager.hasPressureSensor() }
    val hasTemperature = remember(envManager) { envManager.hasTemperatureSensor() }
    val hasHumidity = remember(envManager) { envManager.hasHumiditySensor() }
    var useIndividualStreams by remember { mutableStateOf(false) }

    val irLab = remember(context) { ConsumerIrLab(context) }
    var irSnapshot by remember(irLab) { mutableStateOf(irLab.inspect()) }
    var carrierInput by remember { mutableStateOf("38000") }
    var patternInput by remember { mutableStateOf("9000,4500,560,560,560,1690") }

    LaunchedEffect(samplingDelay, useIndividualStreams) {
        if (!useIndividualStreams) {
            envManager.observeAllEnvironmental(samplingDelay).collectLatest { data ->
                envData = data
            }
        } else {
            launch {
                envManager.observeLight(samplingDelay).collectLatest { lux ->
                    envData = envData.copy(lightLux = lux)
                }
            }
            launch {
                envManager.observePressureAndAltitude(samplingDelay).collectLatest { (pressure, altitude) ->
                    envData = envData.copy(pressureHpa = pressure, estimatedAltitudeMeters = altitude)
                }
            }
            launch {
                envManager.observeAmbientTemperature(samplingDelay).collectLatest { temp ->
                    envData = envData.copy(ambientTemperatureCelsius = temp)
                }
            }
            launch {
                envManager.observeRelativeHumidity(samplingDelay).collectLatest { humidity ->
                    envData = envData.copy(relativeHumidityPercent = humidity)
                }
            }
        }
    }

    val droid = MaterialTheme.droidColors
    val lightCondition: LightCondition? = envData.lightLux?.let {
        EnvironmentalSensorManager.classifyLightCondition(it)
    }

    LabScrollPage(modifier = modifier) {
        LabSectionCard(
            title = "Environmental Gauges",
            subtitle = "Real-time atmospheric and ambient environment monitoring",
        ) {
            LabChipSelector(
                options = listOf(false, true),
                selected = useIndividualStreams,
                onSelect = { useIndividualStreams = it },
                labelProvider = { if (it) "Individual Streams" else "Combined Stream" },
            )
        }

        EnvironmentalGaugeCard(
            title = "Ambient Illuminance",
            valueText = envData.lightLux?.let { "${String.format(Locale.US, "%.1f", it)} Lux" } ?: "No reading",
            statusLabel = lightCondition?.let { "${it.displayName} (≤ ${it.maxLuxThreshold.toInt()} lx)" }
                ?: if (hasLight) "Waiting..." else "Sensor Absent",
            icon = Icons.Default.WbSunny,
            accentColor = droid.warning,
            tone = LabTone.WARNING,
            isAvailable = hasLight,
            fraction = envData.lightLux?.let { (it / 10000f).coerceIn(0f, 1f) } ?: 0f,
            minMaxLabel = "0 lx  —  10,000+ lx (Direct Sun)",
        )

        EnvironmentalGaugeCard(
            title = "Atmospheric Pressure",
            valueText = envData.pressureHpa?.let { "${String.format(Locale.US, "%.2f", it)} hPa" } ?: "No reading",
            statusLabel = envData.pressureHpa?.let { classifyPressure(it) }
                ?: if (hasPressure) "Waiting..." else "Sensor Absent",
            icon = Icons.Default.Air,
            accentColor = droid.chartPalette[4],
            tone = LabTone.INFO,
            isAvailable = hasPressure,
            fraction = envData.pressureHpa?.let { ((it - 900f) / (1100f - 900f)).coerceIn(0f, 1f) } ?: 0.5f,
            minMaxLabel = "900 hPa (Low/Storm)  —  1100 hPa (High/Clear)",
        )

        EnvironmentalGaugeCard(
            title = "Estimated Barometric Altitude",
            valueText = envData.estimatedAltitudeMeters?.let { "${String.format(Locale.US, "%.1f", it)} m" } ?: "No reading",
            statusLabel = if (hasPressure) "Derived from standard sea level (1013.25 hPa)" else "Requires Barometer",
            icon = Icons.Default.Terrain,
            accentColor = droid.chartPalette[3],
            tone = LabTone.PRIMARY,
            isAvailable = hasPressure,
            fraction = envData.estimatedAltitudeMeters?.let { (it / 5000f).coerceIn(0f, 1f) } ?: 0f,
            minMaxLabel = "0 m (Sea Level)  —  5,000 m",
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DroidSpacing.md),
        ) {
            CompactEnvCard(
                title = "Ambient Temp",
                valueText = envData.ambientTemperatureCelsius?.let { "${String.format(Locale.US, "%.1f", it)} °C" } ?: "N/A",
                icon = Icons.Default.DeviceThermostat,
                tone = LabTone.WARNING,
                isAvailable = hasTemperature,
                modifier = Modifier.weight(1f),
            )

            CompactEnvCard(
                title = "Humidity",
                valueText = envData.relativeHumidityPercent?.let { "${String.format(Locale.US, "%.1f", it)} %" } ?: "N/A",
                icon = Icons.Default.WaterDrop,
                tone = LabTone.INFO,
                isAvailable = hasHumidity,
                modifier = Modifier.weight(1f),
            )
        }

        ConsumerIrSection(
            snapshot = irSnapshot,
            carrierInput = carrierInput,
            patternInput = patternInput,
            onCarrierChange = { carrierInput = it },
            onPatternChange = { patternInput = it },
            onRefresh = {
                irSnapshot = irLab.inspect(
                    lastCarrierHz = irSnapshot.lastCarrierHz,
                    lastPatternSummary = irSnapshot.lastPatternSummary,
                    lastTransmitStatus = irSnapshot.lastTransmitStatus,
                )
            },
            onTransmit = {
                val carrierHz = carrierInput.trim().toIntOrNull() ?: 38000
                val pattern = patternInput
                    .split(",")
                    .mapNotNull { it.trim().toIntOrNull() }
                    .filter { it > 0 }
                    .toIntArray()
                irSnapshot = irLab.transmit(carrierHz, pattern)
            },
        )
    }
}

/**
 * Displays [android.hardware.ConsumerIrManager] hardware capability, supported carrier frequency
 * ranges, and controls to transmit a microsecond infrared pulse pattern.
 */
@Composable
private fun ConsumerIrSection(
    snapshot: ConsumerIrSnapshot,
    carrierInput: String,
    patternInput: String,
    onCarrierChange: (String) -> Unit,
    onPatternChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onTransmit: () -> Unit,
) {
    val rangesText = if (snapshot.carrierRanges.isEmpty()) {
        "None reported"
    } else {
        snapshot.carrierRanges.joinToString(separator = ", ") { range ->
            "${range.minFrequencyHz}–${range.maxFrequencyHz} Hz"
        }
    }

    LabSectionCard(
        title = "Consumer IR Blaster",
        subtitle = "ConsumerIrManager emitter & carrier frequency lab",
        icon = Icons.Default.Sensors,
        tone = if (snapshot.hasIrEmitter) LabTone.SUCCESS else LabTone.NEUTRAL,
        badge = {
            LabStatusBadge(
                text = if (snapshot.hasIrEmitter) "IR Ready" else "No Emitter",
                tone = if (snapshot.hasIrEmitter) LabTone.SUCCESS else LabTone.WARNING,
            )
        },
    ) {
        LabBooleanRow(
            label = "IR Service",
            enabled = snapshot.serviceAvailable,
            trueLabel = "Available",
            falseLabel = "Unavailable",
        )
        LabBooleanRow(
            label = "IR Emitter",
            enabled = snapshot.hasIrEmitter,
            trueLabel = "Present",
            falseLabel = "Absent",
        )
        LabKeyValueList(
            items = listOf(
                "Carrier Ranges" to rangesText,
                "Last Carrier" to if (snapshot.lastCarrierHz > 0) "${snapshot.lastCarrierHz} Hz" else "None",
                "Last Pattern" to snapshot.lastPatternSummary,
                "Transmit Status" to snapshot.lastTransmitStatus,
            ),
            monospace = true,
        )
        LabTextField(
            value = carrierInput,
            onValueChange = onCarrierChange,
            label = "Carrier Frequency (Hz)",
            placeholder = "38000",
            monospace = true,
            keyboardType = KeyboardType.Number,
        )
        LabTextField(
            value = patternInput,
            onValueChange = onPatternChange,
            label = "Pulse Pattern (μs, comma-separated)",
            placeholder = "9000,4500,560,560",
            monospace = true,
        )
        LabActionRow(
            actions = listOf(
                LabAction(
                    label = "Refresh",
                    onClick = onRefresh,
                    style = LabActionStyle.OUTLINED,
                ),
                LabAction(
                    label = "Transmit Pattern",
                    onClick = onTransmit,
                    style = LabActionStyle.FILLED,
                ),
            ),
        )
    }
}

/**
 * Card displaying an environmental sensor's current reading, status classification, availability
 * badge, and a normalized progress bar between minimum and maximum bounds.
 */
@Composable
private fun EnvironmentalGaugeCard(
    title: String,
    valueText: String,
    statusLabel: String,
    icon: ImageVector,
    accentColor: Color,
    tone: LabTone,
    isAvailable: Boolean,
    fraction: Float,
    minMaxLabel: String,
) {
    LabSectionCard(
        title = title,
        subtitle = statusLabel,
        icon = icon,
        tone = tone,
        badge = {
            LabStatusBadge(
                text = if (isAvailable) "Active" else "Unavailable",
                tone = if (isAvailable) LabTone.SUCCESS else LabTone.ERROR,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = if (isAvailable) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                },
            )
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(DroidSpacing.xs)),
                color = accentColor,
                trackColor = accentColor.copy(alpha = 0.15f),
            )
            Text(
                text = minMaxLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

/**
 * Compact card showing a secondary environmental sensor's title, reading, icon, and hardware
 * availability status.
 */
@Composable
private fun CompactEnvCard(
    title: String,
    valueText: String,
    icon: ImageVector,
    tone: LabTone,
    isAvailable: Boolean,
    modifier: Modifier = Modifier,
) {
    LabSectionCard(
        title = title,
        icon = icon,
        tone = tone,
        modifier = modifier,
    ) {
        Text(
            text = valueText,
            style = MaterialTheme.typography.titleLarge,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = if (isAvailable) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
        )
        LabKeyValueRow(
            label = "Hardware",
            value = if (isAvailable) "Online" else "Missing",
            tone = if (isAvailable) LabTone.SUCCESS else LabTone.NEUTRAL,
        )
    }
}

/**
 * Classifies a barometric pressure reading in hPa into a descriptive weather condition label.
 */
private fun classifyPressure(hPa: Float): String {
    return when {
        hPa < 990f -> "Low Pressure (Stormy / Rain)"
        hPa in 990f..1010f -> "Changeable / Moderate Weather"
        hPa in 1010f..1025f -> "Standard Atmospheric / Fair"
        else -> "High Pressure (Very Dry / Settled)"
    }
}
