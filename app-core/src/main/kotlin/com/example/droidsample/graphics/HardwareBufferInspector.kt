package com.example.droidsample.graphics

import android.hardware.HardwareBuffer
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Probes [HardwareBuffer.isSupported] capabilities across pixel formats and usage flags on API 29+.
 */
object HardwareBufferInspector {

    private data class FormatSpec(val name: String, val code: Int)
    private data class UsageSpec(val name: String, val flags: Long)

    /**
     * Probes all standard [HardwareBuffer] formats (`RGBA_8888`, `RGBA_FP16`, `RGBA_1010102`,
     * `YCBCR_420_888` on API 30+, and `BLOB`) against `GPU_SAMPLED_IMAGE`, `GPU_COLOR_OUTPUT`,
     * `CPU_READ_OFTEN`, and `COMPOSER_OVERLAY`.
     *
     * Returns [HardwareBufferProbeResult.UnsupportedApiLevel] on devices below Android 10 (API 29).
     */
    fun probeAll(
        width: Int = DEFAULT_WIDTH,
        height: Int = DEFAULT_HEIGHT,
        layers: Int = DEFAULT_LAYERS,
    ): HardwareBufferProbeResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return HardwareBufferProbeResult.UnsupportedApiLevel
        }
        return HardwareBufferProbeResult.Supported(
            probeMatrixApi29(
                width = width.coerceAtLeast(1),
                height = height.coerceAtLeast(1),
                layers = layers.coerceAtLeast(1),
            )
        )
    }

    /**
     * Direct wrapper around [HardwareBuffer.isSupported] for custom format/usage queries on API 29+.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun isSupported(
        width: Int,
        height: Int,
        format: Int,
        layers: Int = DEFAULT_LAYERS,
        usage: Long,
    ): Boolean = runCatching {
        HardwareBuffer.isSupported(width, height, format, layers, usage)
    }.getOrDefault(false)

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun probeMatrixApi29(
        width: Int,
        height: Int,
        layers: Int,
    ): List<HardwareBufferSupportEntry> {
        val formats = buildList {
            add(FormatSpec("RGBA_8888", HardwareBuffer.RGBA_8888))
            add(FormatSpec("RGBA_FP16", HardwareBuffer.RGBA_FP16))
            add(FormatSpec("RGBA_1010102", HardwareBuffer.RGBA_1010102))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(FormatSpec("YCBCR_420_888", HardwareBuffer.YCBCR_420_888))
            }
            add(FormatSpec("BLOB", HardwareBuffer.BLOB))
        }

        val usages = listOf(
            UsageSpec("GPU_SAMPLED_IMAGE", HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE),
            UsageSpec("GPU_COLOR_OUTPUT", HardwareBuffer.USAGE_GPU_COLOR_OUTPUT),
            UsageSpec("CPU_READ_OFTEN", HardwareBuffer.USAGE_CPU_READ_OFTEN),
            UsageSpec("COMPOSER_OVERLAY", HardwareBuffer.USAGE_COMPOSER_OVERLAY),
        )

        return buildList(formats.size * usages.size) {
            for (format in formats) {
                // HardwareBuffer.BLOB represents a 1D byte buffer and requires height == 1.
                val effectiveHeight = if (format.code == HardwareBuffer.BLOB) 1 else height
                for (usage in usages) {
                    val supported = isSupported(
                        width = width,
                        height = effectiveHeight,
                        format = format.code,
                        layers = layers,
                        usage = usage.flags,
                    )
                    add(
                        HardwareBufferSupportEntry(
                            formatName = format.name,
                            formatCode = format.code,
                            usageName = usage.name,
                            usageFlags = usage.flags,
                            width = width,
                            height = effectiveHeight,
                            isSupported = supported,
                        )
                    )
                }
            }
        }
    }

    private const val DEFAULT_WIDTH = 256
    private const val DEFAULT_HEIGHT = 256
    private const val DEFAULT_LAYERS = 1
}
