package com.example.droidsample.graphics

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Factory for constructing [android.graphics.RenderEffect] instances on Android 12+ (API 31+).
 */
@RequiresApi(Build.VERSION_CODES.S)
object RenderEffectFactory {

    /**
     * Creates a Gaussian blur [RenderEffect] with independent X/Y radii and edge tiling mode.
     */
    fun createBlurEffect(
        radiusX: Float,
        radiusY: Float = radiusX,
        edgeTreatment: Shader.TileMode = Shader.TileMode.CLAMP,
    ): RenderEffect = RenderEffect.createBlurEffect(
        radiusX.coerceAtLeast(0f),
        radiusY.coerceAtLeast(0f),
        edgeTreatment,
    )

    /**
     * Creates a color-filtered [RenderEffect] using one of the built-in [ColorFilterPreset] matrices.
     */
    fun createColorFilterEffect(preset: ColorFilterPreset): RenderEffect {
        val matrix = createColorMatrix(preset)
        return createColorFilterEffect(matrix)
    }

    /**
     * Creates a color-filtered [RenderEffect] from an arbitrary [ColorMatrix].
     */
    fun createColorFilterEffect(colorMatrix: ColorMatrix): RenderEffect =
        RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(colorMatrix))

    /**
     * Creates a translation/offset [RenderEffect].
     */
    fun createOffsetEffect(offsetX: Float, offsetY: Float): RenderEffect =
        RenderEffect.createOffsetEffect(offsetX, offsetY)

    /**
     * Chains two [RenderEffect] instances, applying [inner] first and [outer] to its output.
     */
    fun createChainEffect(outer: RenderEffect, inner: RenderEffect): RenderEffect =
        RenderEffect.createChainEffect(outer, inner)

    /**
     * Wraps an AGSL [RuntimeShader] into a [RenderEffect] on Android 13+ (API 33+).
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createRuntimeShaderEffect(
        shader: RuntimeShader,
        uniformShaderName: String = "inputShader",
    ): RenderEffect = RenderEffect.createRuntimeShaderEffect(shader, uniformShaderName)

    /**
     * Creates a [RenderEffect] that renders [bitmap] directly via [RenderEffect.createBitmapEffect].
     */
    fun createBitmapRenderEffect(bitmap: Bitmap): RenderEffect =
        RenderEffect.createBitmapEffect(bitmap)

    /**
     * Blends two [RenderEffect] nodes ([dst] and [src]) using the specified [blendMode].
     */
    fun createBlendModeRenderEffect(
        dst: RenderEffect,
        src: RenderEffect,
        blendMode: BlendMode = BlendMode.SRC_OVER,
    ): RenderEffect = RenderEffect.createBlendModeEffect(dst, src, blendMode)

    /**
     * Wraps a [Shader] into a [RenderEffect], optionally reading and applying a local [Matrix].
     */
    fun createShaderRenderEffect(
        shader: Shader,
        transformMatrix: Matrix? = null,
    ): RenderEffect {
        if (transformMatrix != null) {
            val existing = Matrix()
            shader.getLocalMatrix(existing)
            existing.postConcat(transformMatrix)
            shader.setLocalMatrix(existing)
        }
        return RenderEffect.createShaderEffect(shader)
    }

    /**
     * Exercises [ColorMatrix] operations (`getArray`, `reset`, `set`, `setScale`, `setRotate`,
     * `setConcat`, `preConcat`, `postConcat`, `setRGB2YUV`, `setYUV2RGB`) and verifies
     * [ColorMatrixColorFilter.getColorMatrix] round-trip fidelity.
     */
    fun inspectColorMatrixAndFilter(preset: ColorFilterPreset): ColorMatrixDiagnostics {
        val base = createColorMatrix(preset)
        val filter = ColorMatrixColorFilter(base)
        val readBack = ColorMatrix()
        filter.getColorMatrix(readBack)
        val roundTripOk = base.array.contentEquals(readBack.array)

        val scaled = ColorMatrix().apply { setScale(1.1f, 0.95f, 1.0f, 1.0f) }
        val rotated = ColorMatrix().apply { setRotate(0, 18f) }
        val concat = ColorMatrix().apply {
            setConcat(base, scaled)
            preConcat(rotated)
            postConcat(ColorMatrix().apply { set(base) })
        }
        val yuv = ColorMatrix().apply {
            reset()
            setRGB2YUV()
            postConcat(ColorMatrix().apply { setYUV2RGB() })
        }

        return ColorMatrixDiagnostics(
            presetName = preset.name,
            arrayPreview = base.array.take(5).joinToString(", ") { "%.2f".format(it) },
            scaleSummary = scaled.array.take(5).joinToString(", ") { "%.2f".format(it) },
            rotatedSummary = rotated.array.take(5).joinToString(", ") { "%.2f".format(it) },
            concatSummary = concat.array.take(5).joinToString(", ") { "%.2f".format(it) },
            yuvSample = yuv.array.take(5).joinToString(", ") { "%.2f".format(it) },
            filterRoundTripOk = roundTripOk,
        )
    }

    /**
     * Builds the [ColorMatrix] corresponding to [preset].
     */
    fun createColorMatrix(preset: ColorFilterPreset): ColorMatrix = when (preset) {
        ColorFilterPreset.GRAYSCALE -> ColorMatrix().apply {
            setSaturation(0f)
        }
        ColorFilterPreset.SEPIA -> ColorMatrix(
            floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        ColorFilterPreset.HIGH_CONTRAST -> {
            val contrast = 1.6f
            val translate = (-0.5f * contrast + 0.5f) * 255f
            ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, translate,
                    0f, contrast, 0f, 0f, translate,
                    0f, 0f, contrast, 0f, translate,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        }
    }
}
