package com.example.droidsample.graphics

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.BlendMode
import android.graphics.BlendModeColorFilter
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ColorSpace
import android.graphics.ComposePathEffect
import android.graphics.ComposeShader
import android.graphics.CornerPathEffect
import android.graphics.DashPathEffect
import android.graphics.Gainmap
import android.graphics.HardwareBufferRenderer
import android.graphics.HardwareRenderer
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.AnimatedVectorDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.hardware.HardwareBuffer
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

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

    /**
     * Generates a 256x256 4-quadrant test bitmap, encodes it to PNG, and decodes a single 128x128 tile
     * via [BitmapRegionDecoder.newInstance] (API 31+) and [BitmapRegionDecoder.decodeRegion].
     */
    fun decodeBitmapRegionTile(
        tileCol: Int,
        tileRow: Int,
        sampleSize: Int = 1,
    ): BitmapRegionTileResult {
        val fullSize = 256
        val tileSize = 128
        val col = tileCol.coerceIn(0, 1)
        val row = tileRow.coerceIn(0, 1)
        val clampedSample = sampleSize.coerceIn(1, 4)

        val sourceBitmap = Bitmap.createBitmap(fullSize, fullSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sourceBitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val quadrantColors = intArrayOf(
            0xFF0EA5E9.toInt(),
            0xFF8B5CF6.toInt(),
            0xFF10B981.toInt(),
            0xFFF59E0B.toInt(),
        )
        for (r in 0..1) {
            for (c in 0..1) {
                paint.color = quadrantColors[r * 2 + c]
                canvas.drawRect(
                    c * tileSize.toFloat(),
                    r * tileSize.toFloat(),
                    (c + 1) * tileSize.toFloat(),
                    (r + 1) * tileSize.toFloat(),
                    paint,
                )
            }
        }
        paint.color = 0xFFFFFFFF.toInt()
        paint.strokeWidth = 4f
        paint.style = Paint.Style.STROKE
        canvas.drawCircle(fullSize / 2f, fullSize / 2f, 72f, paint)

        val pngBytes = ByteArrayOutputStream().use { out ->
            sourceBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
        sourceBitmap.recycle()

        val decoder = BitmapRegionDecoder.newInstance(pngBytes, 0, pngBytes.size)
        val srcW = decoder.width
        val srcH = decoder.height
        val regionRect = Rect(
            col * tileSize,
            row * tileSize,
            (col + 1) * tileSize,
            (row + 1) * tileSize,
        )
        val options = BitmapFactory.Options().apply {
            inSampleSize = clampedSample
        }
        val tileBitmap = decoder.decodeRegion(regionRect, options)
        decoder.recycle()

        return BitmapRegionTileResult(
            sourceWidth = srcW,
            sourceHeight = srcH,
            tileRectSummary = "Rect(${regionRect.left},${regionRect.top},${regionRect.right},${regionRect.bottom})",
            decodedWidth = tileBitmap.width,
            decodedHeight = tileBitmap.height,
            sampleSize = clampedSample,
            isRecycledAfterDecode = decoder.isRecycled,
            tileBitmap = tileBitmap,
        )
    }

    /**
     * Renders a Canvas preview combining [ComposePathEffect] ([DashPathEffect] + [CornerPathEffect]),
     * [BlurMaskFilter], [BlendModeColorFilter], and [ComposeShader].
     */
    fun renderCanvasFilterProbe(
        dashLength: Float = 18f,
        cornerRadius: Float = 12f,
        blurRadius: Float = 8f,
    ): CanvasFilterEffectProbe {
        val width = 240
        val height = 120
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF0F172A.toInt())

        val dash = DashPathEffect(floatArrayOf(dashLength, dashLength * 0.5f), 0f)
        val corner = CornerPathEffect(cornerRadius.coerceAtLeast(1f))
        val composedPath = ComposePathEffect(dash, corner)
        val maskFilter = BlurMaskFilter(blurRadius.coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
        val colorFilter = BlendModeColorFilter(0xFF38BDF8.toInt(), BlendMode.SRC_ATOP)

        val shaderA = LinearGradient(
            0f, 0f, width.toFloat(), 0f,
            0xFF38BDF8.toInt(), 0xFFA855F7.toInt(),
            Shader.TileMode.CLAMP,
        )
        val shaderB = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            0x80F59E0B.toInt(), 0x8010B981.toInt(),
            Shader.TileMode.CLAMP,
        )
        val composedShader = ComposeShader(shaderA, shaderB, BlendMode.SCREEN)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = composedShader
            this.maskFilter = maskFilter
            this.colorFilter = colorFilter
        }
        canvas.drawRoundRect(20f, 20f, width - 20f, height - 20f, 18f, 18f, fillPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
            color = 0xFFFFFFFF.toInt()
            pathEffect = composedPath
        }
        val path = Path().apply {
            moveTo(28f, height / 2f)
            lineTo(width / 2f, 26f)
            lineTo(width - 28f, height / 2f)
            lineTo(width / 2f, height - 26f)
            close()
        }
        canvas.drawPath(path, strokePaint)

        return CanvasFilterEffectProbe(
            pathEffectSummary = "ComposePathEffect(Dash(${dashLength.toInt()}px), Corner(${cornerRadius.toInt()}px))",
            maskFilterSummary = "BlurMaskFilter(radius=${blurRadius.toInt()}px, NORMAL)",
            colorFilterSummary = "BlendModeColorFilter(#${Integer.toHexString(colorFilter.color).uppercase()}, ${colorFilter.mode.name})",
            composeShaderSummary = "ComposeShader(LinearGradient x2, BlendMode.SCREEN)",
            previewBitmap = bitmap,
        )
    }

    /**
     * Inspects [AdaptiveIconDrawable] layers (including [AdaptiveIconDrawable.getMonochrome] on API 33+)
     * and exercises [AnimatedVectorDrawable] start/stop/reset lifecycle methods.
     */
    fun inspectDrawables(context: Context): DrawableInspectorReport {
        val appIcon = runCatching {
            context.packageManager.getApplicationIcon(context.packageName)
        }.getOrNull()

        val adaptive = (appIcon as? AdaptiveIconDrawable)
            ?: AdaptiveIconDrawable(
                ColorDrawable(0xFF0EA5E9.toInt()),
                ColorDrawable(0xFF0F172A.toInt()),
            )
        val sourceKind = if (appIcon is AdaptiveIconDrawable) "App Launcher Icon" else "Synthetic AdaptiveIconDrawable"

        val hasBg = adaptive.background != null
        val hasFg = adaptive.foreground != null
        val monochromeSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val hasMonochrome = if (monochromeSupported) {
            getMonochromeApi33(adaptive) != null
        } else {
            false
        }

        val avd = AnimatedVectorDrawable()
        avd.start()
        val runningAfterStart = avd.isRunning
        avd.stop()
        avd.reset()
        val runningAfterStop = avd.isRunning

        return DrawableInspectorReport(
            adaptiveIconSummary = "$sourceKind (${adaptive.intrinsicWidth}x${adaptive.intrinsicHeight})",
            hasBackgroundLayer = hasBg,
            hasForegroundLayer = hasFg,
            hasMonochromeLayer = hasMonochrome,
            monochromeApiSupported = monochromeSupported,
            animatedVectorSummary = "AnimatedVectorDrawable start/stop/reset probed",
            avdRunningAfterStart = runningAfterStart,
            avdRunningAfterStop = runningAfterStop,
        )
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun getMonochromeApi33(drawable: AdaptiveIconDrawable): Drawable? =
        drawable.monochrome

    /**
     * Constructs, configures, and attaches an Ultra HDR [Gainmap] (API 34+) to a synthetic
     * [Bitmap], then reads back all gainmap ratios, gamma, epsilon, and primaries metadata.
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun probeUltraHdrGainmap(): GainmapInspectionResult {
        val baseBitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val baseCanvas = Canvas(baseBitmap)
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 128f, 128f,
                intArrayOf(0xFF0F172A.toInt(), 0xFF0284C7.toInt(), 0xFF38BDF8.toInt()),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        baseCanvas.drawRect(0f, 0f, 128f, 128f, basePaint)

        val gainmapBitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val gmCanvas = Canvas(gainmapBitmap)
        val gmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 64f, 64f,
                intArrayOf(0xFF202020.toInt(), 0xFFFFFFFF.toInt()),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        gmCanvas.drawRect(0f, 0f, 64f, 64f, gmPaint)

        val gainmap = Gainmap(gainmapBitmap).apply {
            gainmapDirection = Gainmap.GAINMAP_DIRECTION_SDR_TO_HDR
            displayRatioForFullHdr = 4.0f
            minDisplayRatioForHdrTransition = 1.0f
            setRatioMin(1.0f, 1.0f, 1.0f)
            setRatioMax(4.0f, 4.0f, 4.0f)
            setGamma(1.0f, 1.0f, 1.0f)
            setEpsilonSdr(0.01f, 0.01f, 0.01f)
            setEpsilonHdr(0.01f, 0.01f, 0.01f)
            alternativeImagePrimaries = ColorSpace.get(ColorSpace.Named.BT2020)
        }

        baseBitmap.gainmap = gainmap
        val attached = baseBitmap.gainmap ?: gainmap
        val contents = attached.gainmapContents

        return GainmapInspectionResult(
            hasGainmapOnBitmap = baseBitmap.hasGainmap(),
            gainmapDirection = attached.gainmapDirection,
            displayRatioForFullHdr = attached.displayRatioForFullHdr,
            minDisplayRatioForHdrTransition = attached.minDisplayRatioForHdrTransition,
            ratioMinSummary = formatVec3(attached.ratioMin),
            ratioMaxSummary = formatVec3(attached.ratioMax),
            gammaSummary = formatVec3(attached.gamma),
            epsilonSdrSummary = formatVec3(attached.epsilonSdr),
            epsilonHdrSummary = formatVec3(attached.epsilonHdr),
            alternativePrimariesName = attached.alternativeImagePrimaries?.name ?: "None",
            gainmapContentsSize = "${contents.width}x${contents.height}",
            previewBitmap = baseBitmap,
        )
    }

    /**
     * Renders a [RenderNode] into a [HardwareBuffer] using [HardwareBufferRenderer] (API 34+),
     * configuring light geometry/alpha and verifying `RenderRequest.draw(...)` and `close()`.
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun probeHardwareBufferRenderer(): HardwareBufferRenderResult {
        val width = 128
        val height = 128
        val usage = HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT
        val buffer = HardwareBuffer.create(width, height, HardwareBuffer.RGBA_8888, 1, usage)
        val renderer = HardwareBufferRenderer(buffer)

        return try {
            val rootNode = RenderNode("HardwareBufferProbe").apply {
                setPosition(0, 0, width, height)
                val canvas = beginRecording()
                canvas.drawColor(0xFF0EA5E9.toInt())
                endRecording()
            }
            renderer.setContentRoot(rootNode)
            renderer.setLightSourceGeometry(width / 2f, 0f, 600f, 200f)
            renderer.setLightSourceAlpha(0.15f, 0.25f)

            val latch = CountDownLatch(1)
            var renderStatus = HardwareBufferRenderer.RenderResult.ERROR_UNKNOWN
            var fenceValid = false

            renderer.obtainRenderRequest()
                .setColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                .draw(Executor { it.run() }) { result ->
                    renderStatus = result.status
                    val fence = result.fence
                    fenceValid = fence.isValid
                    fence.close()
                    latch.countDown()
                }

            latch.await(2, TimeUnit.SECONDS)

            val closedBefore = renderer.isClosed
            renderer.close()
            val closedAfter = renderer.isClosed

            HardwareBufferRenderResult(
                bufferWidth = width,
                bufferHeight = height,
                renderStatus = renderStatus,
                renderSucceeded = renderStatus == HardwareBufferRenderer.RenderResult.SUCCESS,
                fenceValid = fenceValid,
                isClosedBeforeClose = closedBefore,
                isClosedAfterClose = closedAfter,
                lightGeometrySummary = "(64.0, 0.0, z=600.0, r=200.0)",
                lightAlphaSummary = "ambient=0.15, spot=0.25",
            )
        } finally {
            if (!renderer.isClosed) {
                renderer.close()
            }
            buffer.close()
        }
    }

    private fun formatVec3(values: FloatArray): String =
        values.joinToString(prefix = "[", postfix = "]", separator = ", ") { "%.2f".format(it) }

    /**
     * Exercises [ImageDecoder.createSource], [ImageDecoder.decodeBitmap],
     * [ImageDecoder.OnHeaderDecodedListener], [ImageDecoder.ImageInfo],
     * [ImageDecoder.setTargetSize], and [ImageDecoder.setAllocator] on Android 9+ (API 28+).
     */
    @RequiresApi(Build.VERSION_CODES.P)
    fun probeImageDecoder(): ImageDecoderInspectionResult {
        val srcBitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(srcBitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 128f, 128f,
                intArrayOf(0xFF1E293B.toInt(), 0xFF0EA5E9.toInt(), 0xFF22C55E.toInt()),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, 128f, 128f, paint)
        val bytes = ByteArrayOutputStream().use { out ->
            srcBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
        srcBitmap.recycle()

        var mimeType = "unknown"
        var sourceSize = "0x0"
        var colorSpaceName = "Unknown"
        var animated = false
        var allocatorId = ImageDecoder.ALLOCATOR_DEFAULT

        val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            mimeType = info.mimeType
            sourceSize = "${info.size.width}x${info.size.height}"
            colorSpaceName = info.colorSpace?.name ?: "Unknown"
            animated = info.isAnimated
            decoder.setTargetSize(64, 64)
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)
            allocatorId = decoder.allocator
        }

        return ImageDecoderInspectionResult(
            sourceMimeType = mimeType,
            sourceSizeSummary = sourceSize,
            colorSpaceName = colorSpaceName,
            isAnimated = animated,
            allocatorId = allocatorId,
            decodedSizeSummary = "${decoded.width}x${decoded.height}",
            decodedBitmap = decoded,
        )
    }

    /**
     * Exercises [HardwareRenderer], `setContentRoot(RenderNode)`, `setLightSourceGeometry`,
     * `setOpaque`, `createRenderRequest()`, and `destroy()` on Android 10+ (API 29+).
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun probeHardwareRenderer(): HardwareRendererInspectionResult {
        val renderer = HardwareRenderer()
        var destroyed = false
        return try {
            val rootNode = RenderNode("HardwareRendererProbe").apply {
                setPosition(0, 0, 128, 128)
                val c = beginRecording()
                c.drawColor(0xFF0284C7.toInt())
                endRecording()
            }
            renderer.setContentRoot(rootNode)
            renderer.setLightSourceGeometry(64f, 0f, 600f, 200f)
            renderer.setOpaque(true)
            val isOpaque = renderer.isOpaque

            val request = renderer.createRenderRequest()
                .setWaitForPresent(false)
            val syncStatus = request.syncAndDraw()

            renderer.destroy()
            destroyed = true

            val syncLabel = when (syncStatus) {
                HardwareRenderer.SYNC_OK -> "SYNC_OK"
                HardwareRenderer.SYNC_REDRAW_REQUESTED -> "SYNC_REDRAW_REQUESTED"
                HardwareRenderer.SYNC_LOST_SURFACE_REWARD_IF_FOUND -> "SYNC_LOST_SURFACE_REWARD_IF_FOUND"
                HardwareRenderer.SYNC_CONTEXT_IS_STOPPED -> "SYNC_CONTEXT_IS_STOPPED"
                HardwareRenderer.SYNC_FRAME_DROPPED -> "SYNC_FRAME_DROPPED"
                else -> "SYNC_CODE($syncStatus)"
            }

            HardwareRendererInspectionResult(
                isOpaque = isOpaque,
                syncStatus = syncStatus,
                syncStatusLabel = syncLabel,
                lightGeometrySummary = "(64.0, 0.0, z=600.0, r=200.0)",
                destroyedCleanly = destroyed,
            )
        } finally {
            if (!destroyed) {
                renderer.destroy()
            }
        }
    }
}
