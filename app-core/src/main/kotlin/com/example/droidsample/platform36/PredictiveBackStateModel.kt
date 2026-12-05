package com.example.droidsample.platform36

import androidx.activity.BackEventCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.max

/**
 * Edge from which a predictive back gesture originated.
 */
enum class PredictiveBackSwipeEdge {
    LEFT,
    RIGHT,
    NONE,
    UNKNOWN
}

/**
 * Lifecycle phase of a predictive back gesture.
 */
enum class PredictiveBackPhase {
    IDLE,
    IN_PROGRESS,
    COMMITTED,
    CANCELLED
}

/**
 * Immutable telemetry snapshot for Android 14/15 Predictive Back gestures.
 */
data class PredictiveBackState(
    val phase: PredictiveBackPhase = PredictiveBackPhase.IDLE,
    val progress: Float = 0f,
    val touchX: Float = 0f,
    val touchY: Float = 0f,
    val swipeEdge: PredictiveBackSwipeEdge = PredictiveBackSwipeEdge.UNKNOWN,
    val peakProgress: Float = 0f,
    val completedGesturesCount: Int = 0,
    val cancelledGesturesCount: Int = 0,
    val lastEventTimestampMs: Long = 0L
)

/**
 * State holder and gesture telemetry tracker for Android 14/15 Predictive Back.
 * Ready to bind directly to Compose's `PredictiveBackHandler` via [trackBackGesture]
 * or imperative `OnBackPressedCallback` callbacks.
 */
class PredictiveBackStateModel {
    private val _state = MutableStateFlow(PredictiveBackState())

    /** Observable predictive back gesture state and telemetry counters. */
    val state: StateFlow<PredictiveBackState> = _state.asStateFlow()

    /**
     * Collects a [Flow] of [BackEventCompat] from `PredictiveBackHandler`, updating progress
     * in real time and recording either commit or cancellation on completion.
     */
    suspend fun trackBackGesture(progressFlow: Flow<BackEventCompat>) {
        var started = false
        try {
            progressFlow.collect { event ->
                if (!started) {
                    started = true
                    onBackStarted(event)
                } else {
                    onBackProgressed(event)
                }
            }
            onBackCommitted()
        } catch (ce: CancellationException) {
            onBackCancelled()
            throw ce
        }
    }

    /** Records the start of a predictive back gesture. */
    fun onBackStarted(event: BackEventCompat) {
        val clampedProgress = event.progress.coerceIn(0f, 1f)
        _state.update { current ->
            current.copy(
                phase = PredictiveBackPhase.IN_PROGRESS,
                progress = clampedProgress,
                touchX = event.touchX,
                touchY = event.touchY,
                swipeEdge = mapSwipeEdge(event.swipeEdge),
                peakProgress = clampedProgress,
                lastEventTimestampMs = System.currentTimeMillis()
            )
        }
    }

    /** Updates telemetry with an in-flight predictive back progress event. */
    fun onBackProgressed(event: BackEventCompat) {
        val clampedProgress = event.progress.coerceIn(0f, 1f)
        _state.update { current ->
            current.copy(
                phase = PredictiveBackPhase.IN_PROGRESS,
                progress = clampedProgress,
                touchX = event.touchX,
                touchY = event.touchY,
                swipeEdge = mapSwipeEdge(event.swipeEdge),
                peakProgress = max(current.peakProgress, clampedProgress),
                lastEventTimestampMs = System.currentTimeMillis()
            )
        }
    }

    /** Records that the user committed the back navigation gesture. */
    fun onBackCommitted() {
        _state.update { current ->
            current.copy(
                phase = PredictiveBackPhase.COMMITTED,
                progress = 1f,
                peakProgress = max(current.peakProgress, 1f),
                completedGesturesCount = current.completedGesturesCount + 1,
                lastEventTimestampMs = System.currentTimeMillis()
            )
        }
    }

    /** Records that the user cancelled the back navigation gesture. */
    fun onBackCancelled() {
        _state.update { current ->
            current.copy(
                phase = PredictiveBackPhase.CANCELLED,
                progress = 0f,
                cancelledGesturesCount = current.cancelledGesturesCount + 1,
                lastEventTimestampMs = System.currentTimeMillis()
            )
        }
    }

    /** Resets all gesture state and telemetry counters back to initial defaults. */
    fun resetTelemetry() {
        _state.value = PredictiveBackState()
    }

    private fun mapSwipeEdge(swipeEdge: Int): PredictiveBackSwipeEdge = when (swipeEdge) {
        BackEventCompat.EDGE_LEFT -> PredictiveBackSwipeEdge.LEFT
        BackEventCompat.EDGE_RIGHT -> PredictiveBackSwipeEdge.RIGHT
        BackEventCompat.EDGE_NONE -> PredictiveBackSwipeEdge.NONE
        else -> PredictiveBackSwipeEdge.UNKNOWN
    }
}
