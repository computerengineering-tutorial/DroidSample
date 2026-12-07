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

    /**
     * Allocates a small [HardwareBuffer] (API 26+), reads `layers`, `usage`, `format`, `width`,
     * `height`, closes it, and verifies `isClosed`.
     */
    fun probeAllocationLifecycle(
        width: Int = 64,
        height: Int = 64,
    ): HardwareBufferAllocationReport {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return HardwareBufferAllocationReport(
                width = width,
                height = height,
                format = 0,
                layers = 0,
                usage = 0L,
                isClosedAfterClose = false,
                createdSuccessfully = false,
            )
        }
        return runCatching {
            val hb = HardwareBuffer.create(
                width,
                height,
                HardwareBuffer.RGBA_8888,
                1,
                HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_CPU_READ_RARELY,
            )
            val layers = hb.layers
            val usage = hb.usage
            val format = hb.format
            val w = hb.width
            val h = hb.height
            hb.close()
            HardwareBufferAllocationReport(
                width = w,
                height = h,
                format = format,
                layers = layers,
                usage = usage,
                isClosedAfterClose = hb.isClosed,
                createdSuccessfully = true,
            )
        }.getOrElse {
            HardwareBufferAllocationReport(
                width = width,
                height = height,
                format = HardwareBuffer.RGBA_8888,
                layers = 1,
                usage = 0L,
                isClosedAfterClose = false,
                createdSuccessfully = false,
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun probeMatrixApi29(
        width: Int,
        height: Int,
        layers: Int,
    ): List<HardwareBufferSupportEntry> {
        val formats = buildList {
            add(FormatSpec("RGBA_8888", HardwareBuffer.RGBA_8888))
            add(FormatSpec("RGBX_8888", HardwareBuffer.RGBX_8888))
            add(FormatSpec("RGB_888", HardwareBuffer.RGB_888))
            add(FormatSpec("RGB_565", HardwareBuffer.RGB_565))
            add(FormatSpec("RGBA_FP16", HardwareBuffer.RGBA_FP16))
            add(FormatSpec("RGBA_1010102", HardwareBuffer.RGBA_1010102))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(FormatSpec("YCBCR_420_888", HardwareBuffer.YCBCR_420_888))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(FormatSpec("RGBA_10101010", HardwareBuffer.RGBA_10101010))
                add(FormatSpec("YCBCR_P010", HardwareBuffer.YCBCR_P010))
                add(FormatSpec("R_8", HardwareBuffer.R_8))
                add(FormatSpec("R_16", HardwareBuffer.R_16))
                add(FormatSpec("RG_1616", HardwareBuffer.RG_1616))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                add(FormatSpec("YCBCR_P210", HardwareBuffer.YCBCR_P210))
            }
            add(FormatSpec("D_16", HardwareBuffer.D_16))
            add(FormatSpec("D_24", HardwareBuffer.D_24))
            add(FormatSpec("D_FP32", HardwareBuffer.D_FP32))
            add(FormatSpec("DS_24UI8", HardwareBuffer.DS_24UI8))
            add(FormatSpec("DS_FP32UI8", HardwareBuffer.DS_FP32UI8))
            add(FormatSpec("S_UI8", HardwareBuffer.S_UI8))
            add(FormatSpec("BLOB", HardwareBuffer.BLOB))
        }

        val usages = listOf(
            UsageSpec("GPU_SAMPLED_IMAGE", HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE),
            UsageSpec("GPU_COLOR_OUTPUT", HardwareBuffer.USAGE_GPU_COLOR_OUTPUT),
            UsageSpec("CPU_READ_OFTEN", HardwareBuffer.USAGE_CPU_READ_OFTEN),
            UsageSpec("CPU_READ_RARELY", HardwareBuffer.USAGE_CPU_READ_RARELY),
            UsageSpec("CPU_WRITE_OFTEN", HardwareBuffer.USAGE_CPU_WRITE_OFTEN),
            UsageSpec("COMPOSER_OVERLAY", HardwareBuffer.USAGE_COMPOSER_OVERLAY),
            UsageSpec("GPU_CUBE_MAP", HardwareBuffer.USAGE_GPU_CUBE_MAP),
            UsageSpec("GPU_MIPMAP_COMPLETE", HardwareBuffer.USAGE_GPU_MIPMAP_COMPLETE),
            UsageSpec("VIDEO_ENCODE", HardwareBuffer.USAGE_VIDEO_ENCODE),
            UsageSpec("PROTECTED_CONTENT", HardwareBuffer.USAGE_PROTECTED_CONTENT),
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
