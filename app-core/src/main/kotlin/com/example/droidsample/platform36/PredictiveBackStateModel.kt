package com.example.droidsample.platform36

import android.app.Activity
import android.os.Build
import android.os.Parcel
import android.view.View
import android.window.BackEvent
import android.window.InputTransferToken
import android.window.OnBackAnimationCallback
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import android.window.SystemOnBackInvokedCallbacks
import androidx.activity.BackEventCompat
import androidx.annotation.RequiresApi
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
    val lastEventTimestampMs: Long = 0L,
    val isOnBackInvokedSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
    val isOnBackAnimationSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
    val isInputTransferTokenSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM,
    val isSystemCallbacksSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA,
    val platformDispatcherRegistered: Boolean = false,
    val platformPriorityLabel: String = "PRIORITY_DEFAULT",
    val lastFrameTimeMillis: Long = 0L,
    val lastSystemCallbackInfo: String = "Not triggered",
    val inputTransferTokenSummary: String = "Not inspected"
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

    private var registeredPlatformCallback: Any? = null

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
        _state.value = PredictiveBackState(
            platformDispatcherRegistered = registeredPlatformCallback != null
        )
    }

    /**
     * Registers a platform [OnBackInvokedCallback] (API 33+) or [OnBackAnimationCallback] (API 34+)
     * on the [activity]'s [OnBackInvokedDispatcher] with the selected priority.
     */
    fun registerPlatformDispatcher(activity: Activity?, priorityIndex: Int = 0): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return Result.failure(UnsupportedOperationException("OnBackInvokedDispatcher requires API 33+"))
        }
        if (activity == null) {
            return Result.failure(IllegalStateException("Activity context required"))
        }
        return registerPlatformDispatcherApi33(activity, priorityIndex)
    }

    /**
     * Unregisters any previously registered platform [OnBackInvokedCallback] from [activity].
     */
    fun unregisterPlatformDispatcher(activity: Activity?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && activity != null) {
            unregisterPlatformDispatcherApi33(activity)
        }
    }

    /**
     * Constructs and dispatches a platform [BackEvent] (API 34+) to update frame timing and edge telemetry.
     */
    fun simulatePlatformBackEvent(progress: Float, edge: PredictiveBackSwipeEdge): Result<Long> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("android.window.BackEvent requires API 34+"))
        }
        return simulatePlatformBackEventApi34(progress, edge)
    }

    /**
     * Creates (and optionally registers/invokes) a [SystemOnBackInvokedCallbacks] callback (API 36+):
     * either `finishAndRemoveTaskCallback` or `moveTaskToBackCallback`.
     */
    fun createSystemBackCallback(
        activity: Activity?,
        finishAndRemoveTask: Boolean,
        invokeImmediately: Boolean = false
    ): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return Result.failure(UnsupportedOperationException("SystemOnBackInvokedCallbacks requires API 36+"))
        }
        if (activity == null) {
            return Result.failure(IllegalStateException("Activity context required"))
        }
        return createSystemBackCallbackApi36(activity, finishAndRemoveTask, invokeImmediately)
    }

    /**
     * Inspects the [InputTransferToken] (API 35+) from [view]'s root surface control if available.
     */
    fun inspectInputTransferToken(view: View?): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val msg = "InputTransferToken requires API 35+"
            _state.update { it.copy(inputTransferTokenSummary = msg) }
            return msg
        }
        return inspectInputTransferTokenApi35(view)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun registerPlatformDispatcherApi33(activity: Activity, priorityIndex: Int): Result<String> = runCatching {
        unregisterPlatformDispatcherApi33(activity)
        val (priority, label) = when (priorityIndex) {
            1 -> OnBackInvokedDispatcher.PRIORITY_OVERLAY to "PRIORITY_OVERLAY"
            2 -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                OnBackInvokedDispatcher.PRIORITY_SYSTEM_NAVIGATION_OBSERVER to "PRIORITY_SYSTEM_NAVIGATION_OBSERVER"
            } else {
                OnBackInvokedDispatcher.PRIORITY_DEFAULT to "PRIORITY_DEFAULT"
            }
            else -> OnBackInvokedDispatcher.PRIORITY_DEFAULT to "PRIORITY_DEFAULT"
        }
        val callback: OnBackInvokedCallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            createAnimationCallbackApi34()
        } else {
            OnBackInvokedCallback { onBackCommitted() }
        }
        activity.onBackInvokedDispatcher.registerOnBackInvokedCallback(priority, callback)
        registeredPlatformCallback = callback
        _state.update {
            it.copy(
                platformDispatcherRegistered = true,
                platformPriorityLabel = label
            )
        }
        label
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun unregisterPlatformDispatcherApi33(activity: Activity) {
        val callback = registeredPlatformCallback as? OnBackInvokedCallback ?: return
        runCatching { activity.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(callback) }
        registeredPlatformCallback = null
        _state.update { it.copy(platformDispatcherRegistered = false) }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun createAnimationCallbackApi34(): OnBackAnimationCallback = object : OnBackAnimationCallback {
        override fun onBackStarted(backEvent: BackEvent) {
            recordPlatformBackEventApi34(backEvent, isStart = true)
        }

        override fun onBackProgressed(backEvent: BackEvent) {
            recordPlatformBackEventApi34(backEvent, isStart = false)
        }

        override fun onBackInvoked() {
            onBackCommitted()
        }

        override fun onBackCancelled() {
            onBackCancelled()
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun simulatePlatformBackEventApi34(
        progress: Float,
        edge: PredictiveBackSwipeEdge
    ): Result<Long> = runCatching {
        val edgeInt = when (edge) {
            PredictiveBackSwipeEdge.LEFT -> BackEvent.EDGE_LEFT
            PredictiveBackSwipeEdge.RIGHT -> BackEvent.EDGE_RIGHT
            PredictiveBackSwipeEdge.NONE, PredictiveBackSwipeEdge.UNKNOWN -> BackEvent.EDGE_NONE
        }
        val touchX = when (edge) {
            PredictiveBackSwipeEdge.LEFT -> 32f + progress * 280f
            PredictiveBackSwipeEdge.RIGHT -> 980f - progress * 280f
            else -> 500f
        }
        val frameTime = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            System.currentTimeMillis()
        } else {
            0L
        }
        val event = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            BackEvent(touchX, 620f, progress.coerceIn(0f, 1f), edgeInt, frameTime)
        } else {
            BackEvent(touchX, 620f, progress.coerceIn(0f, 1f), edgeInt)
        }
        recordPlatformBackEventApi34(event, isStart = _state.value.phase != PredictiveBackPhase.IN_PROGRESS)
        _state.value.lastFrameTimeMillis
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun recordPlatformBackEventApi34(event: BackEvent, isStart: Boolean) {
        val clamped = event.progress.coerceIn(0f, 1f)
        val mappedEdge = when (event.swipeEdge) {
            BackEvent.EDGE_LEFT -> PredictiveBackSwipeEdge.LEFT
            BackEvent.EDGE_RIGHT -> PredictiveBackSwipeEdge.RIGHT
            BackEvent.EDGE_NONE -> PredictiveBackSwipeEdge.NONE
            else -> PredictiveBackSwipeEdge.UNKNOWN
        }
        val frameTime = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            event.frameTimeMillis
        } else {
            System.currentTimeMillis()
        }
        _state.update { current ->
            current.copy(
                phase = PredictiveBackPhase.IN_PROGRESS,
                progress = clamped,
                touchX = event.touchX,
                touchY = event.touchY,
                swipeEdge = mappedEdge,
                peakProgress = if (isStart) clamped else max(current.peakProgress, clamped),
                lastEventTimestampMs = System.currentTimeMillis(),
                lastFrameTimeMillis = frameTime
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun createSystemBackCallbackApi36(
        activity: Activity,
        finishAndRemoveTask: Boolean,
        invokeImmediately: Boolean
    ): Result<String> = runCatching {
        val callback = if (finishAndRemoveTask) {
            SystemOnBackInvokedCallbacks.finishAndRemoveTaskCallback(activity)
        } else {
            SystemOnBackInvokedCallbacks.moveTaskToBackCallback(activity)
        }
        val label = if (finishAndRemoveTask) {
            "finishAndRemoveTaskCallback"
        } else {
            "moveTaskToBackCallback"
        }
        if (invokeImmediately) {
            callback.onBackInvoked()
        }
        val summary = "$label (${callback::class.java.simpleName})"
        _state.update { it.copy(lastSystemCallbackInfo = summary) }
        summary
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun inspectInputTransferTokenApi35(view: View?): String {
        val token: InputTransferToken? = runCatching {
            view?.rootSurfaceControl?.inputTransferToken
        }.getOrNull()
        val summary = if (token != null) {
            val parcel = Parcel.obtain()
            val bytes = try {
                token.writeToParcel(parcel, 0)
                parcel.dataSize()
            } finally {
                parcel.recycle()
            }
            "InputTransferToken(hash=${token.hashCode()}, contents=${token.describeContents()}, parcel=${bytes}B)"
        } else {
            "No rootSurfaceControl InputTransferToken on current window"
        }
        _state.update { it.copy(inputTransferTokenSummary = summary) }
        return summary
    }

    private fun mapSwipeEdge(swipeEdge: Int): PredictiveBackSwipeEdge = when (swipeEdge) {
        BackEventCompat.EDGE_LEFT -> PredictiveBackSwipeEdge.LEFT
        BackEventCompat.EDGE_RIGHT -> PredictiveBackSwipeEdge.RIGHT
        BackEventCompat.EDGE_NONE -> PredictiveBackSwipeEdge.NONE
        else -> PredictiveBackSwipeEdge.UNKNOWN
    }
}
