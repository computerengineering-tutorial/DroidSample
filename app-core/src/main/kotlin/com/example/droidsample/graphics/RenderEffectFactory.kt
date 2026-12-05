package com.example.droidsample.graphics

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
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
