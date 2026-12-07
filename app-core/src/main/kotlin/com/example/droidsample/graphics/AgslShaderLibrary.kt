package com.example.droidsample.graphics

import android.graphics.BitmapShader
import android.graphics.ColorFilter
import android.graphics.RuntimeShader
import android.graphics.RuntimeXfermode
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Library of ready-to-use AGSL [RuntimeShader] presets for Android 13+ (API 33+).
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
object AgslShaderLibrary {

    const val PRESET_PLASMA_GRADIENT = "plasma_gradient"
    const val PRESET_TOUCH_RIPPLE = "touch_ripple"
    const val PRESET_CHROMATIC_ABERRATION = "chromatic_aberration"
    const val PRESET_FROSTED_GRAIN = "frosted_grain"
    const val PRESET_NEON_GRID = "neon_grid"
    const val PRESET_COLOR_TINT = "color_tint"

    private val plasmaGradientSource = """
        uniform float uTime;
        uniform float2 uResolution;

        half4 main(float2 fragCoord) {
            float2 res = max(uResolution, float2(1.0, 1.0));
            float2 uv = fragCoord / res;
            float v1 = sin(uv.x * 6.0 + uTime * 1.4);
            float v2 = sin(uv.y * 6.0 - uTime * 1.1);
            float v3 = sin((uv.x + uv.y) * 5.0 + uTime * 0.9);
            float v4 = sin(length(uv - float2(0.5, 0.5)) * 10.0 - uTime * 2.0);
            float plasma = (v1 + v2 + v3 + v4) * 0.25;

            half r = half(0.5 + 0.5 * sin(plasma * 3.14159 + 0.0));
            half g = half(0.5 + 0.5 * sin(plasma * 3.14159 + 2.094));
            half b = half(0.5 + 0.5 * sin(plasma * 3.14159 + 4.188));
            return half4(r, g, b, 1.0);
        }
    """.trimIndent()

    private val touchRippleSource = """
        uniform float uTime;
        uniform float2 uTouchPos;
        uniform float2 uResolution;

        half4 main(float2 fragCoord) {
            float2 res = max(uResolution, float2(1.0, 1.0));
            float2 uv = fragCoord / res;
            float2 touchUv = uTouchPos / res;
            float dist = length(uv - touchUv);

            float waveFront = uTime * 0.65;
            float ring = sin((dist - waveFront) * 36.0) * exp(-abs(dist - waveFront) * 14.0);
            float attenuation = exp(-uTime * 0.9);
            float intensity = clamp(ring * attenuation * 0.5 + 0.5, 0.0, 1.0);

            half3 baseColor = half3(0.08, 0.14, 0.28);
            half3 rippleColor = half3(0.25, 0.78, 0.98);
            half3 finalColor = mix(baseColor, rippleColor, half(intensity));
            return half4(finalColor, 1.0);
        }
    """.trimIndent()

    private val chromaticAberrationSource = """
        uniform shader inputShader;
        uniform float uIntensity;
        uniform float2 uResolution;

        half4 main(float2 fragCoord) {
            float2 res = max(uResolution, float2(1.0, 1.0));
            float2 center = res * 0.5;
            float2 dir = (fragCoord - center) / max(res.x, 1.0);
            float2 offset = dir * uIntensity * 24.0;

            half4 centerSample = inputShader.eval(fragCoord);
            half r = inputShader.eval(fragCoord + offset).r;
            half g = centerSample.g;
            half b = inputShader.eval(fragCoord - offset).b;
            return half4(r, g, b, centerSample.a);
        }
    """.trimIndent()

    private val frostedGrainSource = """
        uniform float uNoiseAmount;
        uniform float uTime;

        half4 main(float2 fragCoord) {
            float2 seed = fragCoord + float2(uTime * 53.17, uTime * 29.41);
            float noise = fract(sin(dot(seed, float2(12.9898, 78.233))) * 43758.5453);
            float grain = (noise - 0.5) * clamp(uNoiseAmount, 0.0, 1.0);
            half lum = half(clamp(0.88 + grain, 0.0, 1.0));
            half alpha = half(clamp(0.18 + abs(grain) * 0.6, 0.0, 1.0));
            return half4(lum, lum, lum, alpha);
        }
    """.trimIndent()

    private val neonGridSource = """
        uniform float uTime;
        uniform float2 uResolution;

        half4 main(float2 fragCoord) {
            float2 res = max(uResolution, float2(1.0, 1.0));
            float2 uv = fragCoord / res;
            float2 gridUv = uv * float2(12.0, 12.0) + float2(0.0, uTime * 1.5);

            float gx = abs(fract(gridUv.x) - 0.5);
            float gy = abs(fract(gridUv.y) - 0.5);
            float lineX = 1.0 - smoothstep(0.0, 0.06, gx);
            float lineY = 1.0 - smoothstep(0.0, 0.06, gy);
            float grid = max(lineX, lineY);

            float scanline = 0.85 + 0.15 * sin(fragCoord.y * 1.5 + uTime * 8.0);
            half3 bg = half3(0.04, 0.02, 0.10);
            half3 neon = mix(half3(0.0, 0.95, 1.0), half3(1.0, 0.15, 0.75), half(uv.y));
            half3 color = mix(bg, neon, half(grid)) * half(scanline);
            return half4(color, 1.0);
        }
    """.trimIndent()

    private val colorTintSource = """
        layout(color) uniform half4 uTintColor;
        uniform int uMode;
        uniform float2 uResolution;

        half4 main(float2 fragCoord) {
            float2 res = max(uResolution, float2(1.0, 1.0));
            float2 uv = fragCoord / res;
            half grad = half(0.35 + 0.65 * uv.y);
            if (uMode == 1) {
                return half4(uTintColor.rgb * grad, 1.0);
            }
            half radial = half(1.0 - clamp(length(uv - float2(0.5, 0.5)) * 1.4, 0.0, 1.0));
            return half4(mix(uTintColor.rgb * 0.25, uTintColor.rgb, radial), 1.0);
        }
    """.trimIndent()

    /**
     * All built-in AGSL shader presets.
     */
    val presets: List<AgslShaderPreset> = listOf(
        AgslShaderPreset(
            id = PRESET_PLASMA_GRADIENT,
            title = "Animated Plasma Gradient",
            description = "Multi-wave sinusoidal interference plasma animated over uTime.",
            agslSource = plasmaGradientSource,
            defaultUniforms = mapOf(
                "uTime" to AgslUniformValue.FloatValue(0f),
                "uResolution" to AgslUniformValue.Vec2Value(1080f, 1920f),
            ),
        ),
        AgslShaderPreset(
            id = PRESET_TOUCH_RIPPLE,
            title = "Touch Ripple Wave",
            description = "Damped radial shockwave expanding from uTouchPos.",
            agslSource = touchRippleSource,
            defaultUniforms = mapOf(
                "uTime" to AgslUniformValue.FloatValue(0.4f),
                "uTouchPos" to AgslUniformValue.Vec2Value(540f, 960f),
                "uResolution" to AgslUniformValue.Vec2Value(1080f, 1920f),
            ),
        ),
        AgslShaderPreset(
            id = PRESET_CHROMATIC_ABERRATION,
            title = "Chromatic Aberration Lens",
            description = "Radial RGB channel dispersion applied over an input shader.",
            agslSource = chromaticAberrationSource,
            requiresChildShader = true,
            childShaderUniformName = "inputShader",
            defaultUniforms = mapOf(
                "uIntensity" to AgslUniformValue.FloatValue(0.6f),
                "uResolution" to AgslUniformValue.Vec2Value(1080f, 1920f),
            ),
        ),
        AgslShaderPreset(
            id = PRESET_FROSTED_GRAIN,
            title = "Frosted Grain Noise",
            description = "Procedural high-frequency film/frost grain overlay.",
            agslSource = frostedGrainSource,
            defaultUniforms = mapOf(
                "uNoiseAmount" to AgslUniformValue.FloatValue(0.35f),
                "uTime" to AgslUniformValue.FloatValue(0f),
            ),
        ),
        AgslShaderPreset(
            id = PRESET_NEON_GRID,
            title = "Neon Grid / Scanlines",
            description = "Scrolling synthwave neon grid with CRT horizontal scanlines.",
            agslSource = neonGridSource,
            defaultUniforms = mapOf(
                "uTime" to AgslUniformValue.FloatValue(0f),
                "uResolution" to AgslUniformValue.Vec2Value(1080f, 1920f),
            ),
        ),
        AgslShaderPreset(
            id = PRESET_COLOR_TINT,
            title = "Color & Int Uniform Tint",
            description = "Demonstrates setColorUniform and setIntUniform mode switching.",
            agslSource = colorTintSource,
            defaultUniforms = mapOf(
                "uTintColor" to AgslUniformValue.ColorValue(0xFF38BDF8.toInt()),
                "uMode" to AgslUniformValue.IntValue(0),
                "uResolution" to AgslUniformValue.Vec2Value(1080f, 1920f),
            ),
        ),
    )

    /**
     * Looks up a preset by its [id], or returns `null` if not found.
     */
    fun getPreset(id: String): AgslShaderPreset? = presets.firstOrNull { it.id == id }

    /**
     * Compiles [preset] into a [RuntimeShader] and applies its [AgslShaderPreset.defaultUniforms].
     */
    fun createRuntimeShader(preset: AgslShaderPreset): Result<RuntimeShader> = runCatching {
        RuntimeShader(preset.agslSource).also { shader ->
            applyUniforms(shader, preset.defaultUniforms)
        }
    }

    /**
     * Applies typed [uniforms] onto an existing [RuntimeShader] instance.
     */
    fun applyUniforms(shader: RuntimeShader, uniforms: Map<String, AgslUniformValue>) {
        uniforms.forEach { (name, value) ->
            when (value) {
                is AgslUniformValue.FloatValue -> shader.setFloatUniform(name, value.value)
                is AgslUniformValue.Vec2Value -> shader.setFloatUniform(name, value.x, value.y)
                is AgslUniformValue.ColorValue -> shader.setColorUniform(name, value.colorInt)
                is AgslUniformValue.IntValue -> shader.setIntUniform(name, value.value)
            }
        }
    }

    /**
     * Binds optional child [Shader], [BitmapShader], [ColorFilter], and (API 36+) [RuntimeXfermode]
     * inputs onto [shader], returning a summary of bound input names.
     */
    fun configureShaderInputs(
        shader: RuntimeShader,
        childShader: Shader? = null,
        childShaderName: String = "inputShader",
        bitmapShader: BitmapShader? = null,
        bitmapBufferName: String = "inputBuffer",
        colorFilter: ColorFilter? = null,
        colorFilterName: String = "inputColorFilter",
        xfermodeSource: String? = null,
        xfermodeName: String = "inputXfermode",
    ): List<String> {
        val bound = mutableListOf<String>()
        if (childShader != null) {
            runCatching {
                shader.setInputShader(childShaderName, childShader)
                bound.add("setInputShader($childShaderName)")
            }
        }
        if (bitmapShader != null) {
            runCatching {
                shader.setInputBuffer(bitmapBufferName, bitmapShader)
                bound.add("setInputBuffer($bitmapBufferName)")
            }
        }
        if (colorFilter != null) {
            runCatching {
                shader.setInputColorFilter(colorFilterName, colorFilter)
                bound.add("setInputColorFilter($colorFilterName)")
            }
        }
        if (xfermodeSource != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            bindXfermodeApi36(shader, xfermodeName, xfermodeSource)?.let { bound.add(it) }
        }
        return bound
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun bindXfermodeApi36(
        shader: RuntimeShader,
        name: String,
        agslXfermodeSource: String,
    ): String? {
        return runCatching {
            val xfer = RuntimeXfermode(agslXfermodeSource)
            shader.setInputXfermode(name, xfer)
            "setInputXfermode($name)"
        }.getOrNull()
    }
}
