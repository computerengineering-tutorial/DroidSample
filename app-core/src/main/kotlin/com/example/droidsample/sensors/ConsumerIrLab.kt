package com.example.droidsample.sensors

import android.content.Context
import android.hardware.ConsumerIrManager

/**
 * Supported infrared carrier frequency range reported by [ConsumerIrManager.CarrierFrequencyRange].
 *
 * @property minFrequencyHz Minimum supported carrier frequency in Hz.
 * @property maxFrequencyHz Maximum supported carrier frequency in Hz.
 */
data class IrCarrierRange(
    val minFrequencyHz: Int,
    val maxFrequencyHz: Int,
)

/**
 * Snapshot of device infrared blaster capabilities, carrier frequency ranges, and last transmit status.
 *
 * @property serviceAvailable Whether the [ConsumerIrManager] system service is present.
 * @property hasIrEmitter Whether the device has an infrared emitter ([ConsumerIrManager.hasIrEmitter]).
 * @property carrierRanges Supported carrier frequency ranges in Hz.
 * @property lastCarrierHz Last carrier frequency used in a transmit attempt, or `0` if none.
 * @property lastPatternSummary Summary of the last transmitted microsecond pulse pattern.
 * @property lastTransmitStatus Human-readable result of the latest inspection or transmit call.
 */
data class ConsumerIrSnapshot(
    val serviceAvailable: Boolean = false,
    val hasIrEmitter: Boolean = false,
    val carrierRanges: List<IrCarrierRange> = emptyList(),
    val lastCarrierHz: Int = 0,
    val lastPatternSummary: String = "None",
    val lastTransmitStatus: String = "Not transmitted yet",
)

/**
 * Lab wrapper around [ConsumerIrManager] for inspecting IR emitter support,
 * supported carrier frequency ranges, and triggering safe infrared pulse patterns.
 */
class ConsumerIrLab(private val context: Context) {

    private val irManager: ConsumerIrManager? by lazy {
        context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
    }

    /**
     * Inspects IR hardware availability and supported carrier frequency ranges.
     */
    fun inspect(
        lastCarrierHz: Int = 0,
        lastPatternSummary: String = "None",
        lastTransmitStatus: String = "Ready",
    ): ConsumerIrSnapshot {
        val manager = irManager ?: return ConsumerIrSnapshot(
            serviceAvailable = false,
            hasIrEmitter = false,
            carrierRanges = emptyList(),
            lastCarrierHz = lastCarrierHz,
            lastPatternSummary = lastPatternSummary,
            lastTransmitStatus = "ConsumerIrManager service unavailable",
        )

        val hasEmitter = runCatching { manager.hasIrEmitter() }.getOrDefault(false)
        val ranges = if (hasEmitter) {
            runCatching {
                manager.carrierFrequencies?.map { range ->
                    IrCarrierRange(
                        minFrequencyHz = range.minFrequency,
                        maxFrequencyHz = range.maxFrequency,
                    )
                }.orEmpty()
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        return ConsumerIrSnapshot(
            serviceAvailable = true,
            hasIrEmitter = hasEmitter,
            carrierRanges = ranges,
            lastCarrierHz = lastCarrierHz,
            lastPatternSummary = lastPatternSummary,
            lastTransmitStatus = if (hasEmitter) lastTransmitStatus else "No IR emitter hardware detected",
        )
    }

    /**
     * Transmits an infrared pulse pattern (alternating on/off durations in microseconds)
     * at [carrierHz] via [ConsumerIrManager.transmit], returning an updated [ConsumerIrSnapshot].
     */
    fun transmit(carrierHz: Int, pattern: IntArray): ConsumerIrSnapshot {
        val patternSummary = if (pattern.isEmpty()) {
            "Empty"
        } else {
            "${pattern.size} pulses (${pattern.take(4).joinToString(",")}… μs)"
        }
        val manager = irManager ?: return inspect(
            lastCarrierHz = carrierHz,
            lastPatternSummary = patternSummary,
            lastTransmitStatus = "ConsumerIrManager service unavailable",
        )

        val hasEmitter = runCatching { manager.hasIrEmitter() }.getOrDefault(false)
        if (!hasEmitter) {
            return inspect(
                lastCarrierHz = carrierHz,
                lastPatternSummary = patternSummary,
                lastTransmitStatus = "Transmit skipped: device has no IR emitter",
            )
        }

        if (carrierHz <= 0 || pattern.isEmpty()) {
            return inspect(
                lastCarrierHz = carrierHz,
                lastPatternSummary = patternSummary,
                lastTransmitStatus = "Invalid carrier frequency or empty pattern",
            )
        }

        val status = try {
            manager.transmit(carrierHz, pattern)
            "Transmitted ${pattern.size} pulses @ $carrierHz Hz"
        } catch (t: Throwable) {
            "Transmit failed: ${t.javaClass.simpleName}: ${t.message ?: "error"}"
        }

        return inspect(
            lastCarrierHz = carrierHz,
            lastPatternSummary = patternSummary,
            lastTransmitStatus = status,
        )
    }
}
