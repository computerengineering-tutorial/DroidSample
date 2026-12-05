package com.example.droidsample.display

import android.app.Activity
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowLayoutInfo
import androidx.window.layout.WindowMetricsCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Tracks foldable device posture and window metrics using Jetpack WindowManager.
 *
 * Wraps [WindowInfoTracker] to emit [FoldablePostureState] updates distinguishing
 * `FLAT`, `BOOK`, `TABLETOP`, and `HALF_OPENED` postures, and uses [WindowMetricsCalculator]
 * to compute current and maximum window bounds.
 */
class FoldablePostureTracker {

    /**
     * Observes [WindowLayoutInfo] for [activity] and maps folding features into [FoldablePostureState].
     *
     * Emits [FoldablePosture.NOT_FOLDABLE] when no [FoldingFeature] is present or if layout
     * tracking encounters an error.
     */
    fun observePosture(activity: Activity): Flow<FoldablePostureState> {
        val tracker = WindowInfoTracker.getOrCreate(activity)
        return tracker.windowLayoutInfo(activity)
            .map { layoutInfo ->
                val metrics = computeWindowMetrics(activity).getOrNull()
                mapLayoutInfoToPostureState(layoutInfo, metrics)
            }
            .distinctUntilChanged()
            .catch {
                emit(
                    FoldablePostureState(
                        isFoldable = false,
                        posture = FoldablePosture.NOT_FOLDABLE,
                        postureName = FoldablePosture.NOT_FOLDABLE.label,
                        windowMetrics = computeWindowMetrics(activity).getOrNull()
                    )
                )
            }
    }

    /**
     * Computes current and maximum window metrics for [activity] via [WindowMetricsCalculator].
     */
    fun computeWindowMetrics(activity: Activity): Result<WindowMetricsSnapshot> = runCatching {
        val calculator = WindowMetricsCalculator.getOrCreate()
        val currentBounds = calculator.computeCurrentWindowMetrics(activity).bounds
        val maxBounds = calculator.computeMaximumWindowMetrics(activity).bounds
        val density = activity.resources.displayMetrics.density

        WindowMetricsSnapshot(
            currentWidthPx = currentBounds.width(),
            currentHeightPx = currentBounds.height(),
            maxWidthPx = maxBounds.width(),
            maxHeightPx = maxBounds.height(),
            density = density
        )
    }

    internal fun mapLayoutInfoToPostureState(
        layoutInfo: WindowLayoutInfo,
        windowMetrics: WindowMetricsSnapshot? = null
    ): FoldablePostureState {
        val foldingFeature = layoutInfo.displayFeatures
            .filterIsInstance<FoldingFeature>()
            .firstOrNull()
            ?: return FoldablePostureState(
                isFoldable = false,
                posture = FoldablePosture.NOT_FOLDABLE,
                postureName = FoldablePosture.NOT_FOLDABLE.label,
                orientation = "NONE",
                occlusionType = "NONE",
                isSeparating = false,
                hingeBounds = null,
                windowMetrics = windowMetrics
            )

        val posture = classifyPosture(foldingFeature)
        val bounds = foldingFeature.bounds

        return FoldablePostureState(
            isFoldable = true,
            postureName = posture.label,
            orientation = formatOrientation(foldingFeature.orientation),
            occlusionType = formatOcclusionType(foldingFeature.occlusionType),
            isSeparating = foldingFeature.isSeparating,
            hingeBounds = HingeBounds(
                left = bounds.left,
                top = bounds.top,
                right = bounds.right,
                bottom = bounds.bottom
            ),
            posture = posture,
            windowMetrics = windowMetrics
        )
    }

    private fun classifyPosture(feature: FoldingFeature): FoldablePosture {
        return when (feature.state) {
            FoldingFeature.State.FLAT -> FoldablePosture.FLAT
            FoldingFeature.State.HALF_OPENED -> when (feature.orientation) {
                FoldingFeature.Orientation.HORIZONTAL -> FoldablePosture.TABLETOP
                FoldingFeature.Orientation.VERTICAL -> FoldablePosture.BOOK
                else -> FoldablePosture.HALF_OPENED
            }
            else -> FoldablePosture.HALF_OPENED
        }
    }

    private fun formatOrientation(orientation: FoldingFeature.Orientation): String {
        return when (orientation) {
            FoldingFeature.Orientation.HORIZONTAL -> "HORIZONTAL"
            FoldingFeature.Orientation.VERTICAL -> "VERTICAL"
            else -> "UNKNOWN"
        }
    }

    private fun formatOcclusionType(occlusionType: FoldingFeature.OcclusionType): String {
        return when (occlusionType) {
            FoldingFeature.OcclusionType.NONE -> "NONE"
            FoldingFeature.OcclusionType.FULL -> "FULL"
            else -> "UNKNOWN"
        }
    }
}
