package com.example.droidsample.graphics

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PerformanceHintManager
import android.os.Process
import android.view.Choreographer
import android.view.Display
import android.view.WindowManager
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Real-time frame-pacing and jank monitor backed by [Choreographer], with optional
 * Android Dynamic Performance Framework (ADPF) [PerformanceHintManager] integration on API 31+.
 */
class FramePacingMonitor(
    context: Context,
    private val windowSize: Int = DEFAULT_WINDOW_SIZE,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val recentFrameTimesNs = ArrayDeque<Long>(windowSize)

    private var choreographer: Choreographer? = null
    private var lastFrameTimeNanos: Long = 0L
    private var totalFrames: Long = 0L
    private var jankFramesCount: Long = 0L
    private var isMonitoring: Boolean = false

    private val initialRefreshRate = resolveDisplayRefreshRate(appContext)
    private val initialVsyncPeriodNs = (NANOS_PER_SECOND / initialRefreshRate).toLong()

    private val _metrics = MutableStateFlow(
        FramePacingMetrics(
            targetFps = initialRefreshRate,
            vsyncPeriodNs = initialVsyncPeriodNs,
        )
    )

    /**
     * Stream of real-time frame pacing and ADPF status metrics.
     */
    val metrics: StateFlow<FramePacingMetrics> = _metrics.asStateFlow()

    private var adpfHolder: Any? = null

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isMonitoring) return

            if (lastFrameTimeNanos != 0L && frameTimeNanos > lastFrameTimeNanos) {
                val intervalNs = frameTimeNanos - lastFrameTimeNanos
                recordFrameInterval(intervalNs)
            }
            lastFrameTimeNanos = frameTimeNanos
            choreographer?.postFrameCallback(this)
        }
    }

    /**
     * Starts observing frame callbacks on the main Choreographer.
     */
    fun start() {
        runOnMainThread {
            if (isMonitoring) return@runOnMainThread
            isMonitoring = true
            lastFrameTimeNanos = 0L
            val refreshRate = resolveDisplayRefreshRate(appContext)
            val vsyncNs = (NANOS_PER_SECOND / refreshRate).toLong()
            _metrics.update {
                it.copy(
                    targetFps = refreshRate,
                    vsyncPeriodNs = vsyncNs,
                    isMonitoring = true,
                )
            }
            val instance = choreographer ?: Choreographer.getInstance().also { choreographer = it }
            instance.postFrameCallback(frameCallback)
            instance.postFrameCallbackDelayed(delayedSampleCallback, 16L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerVsyncCallbackApi33(instance)
            }
        }
    }

    /**
     * Stops observing frame callbacks.
     */
    fun stop() {
        runOnMainThread {
            if (!isMonitoring) return@runOnMainThread
            isMonitoring = false
            choreographer?.removeFrameCallback(frameCallback)
            choreographer?.removeFrameCallback(delayedSampleCallback)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                choreographer?.let { unregisterVsyncCallbackApi33(it) }
            }
            lastFrameTimeNanos = 0L
            _metrics.update { it.copy(isMonitoring = false) }
        }
    }

    /**
     * Resets accumulated frame and jank counters while preserving current monitoring/ADPF state.
     */
    fun reset() {
        runOnMainThread {
            recentFrameTimesNs.clear()
            lastFrameTimeNanos = 0L
            totalFrames = 0L
            jankFramesCount = 0L
            _metrics.update {
                it.copy(
                    currentFps = 0f,
                    avgFrameTimeMs = 0f,
                    jankFramesCount = 0L,
                    totalFrames = 0L,
                )
            }
        }
    }

    /**
     * Returns `true` if the device supports ADPF [PerformanceHintManager] (API 31+).
     */
    fun isAdpfSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /**
     * Starts an ADPF [PerformanceHintManager.Session] on API 31+.
     *
     * @return `true` if the session was created successfully, `false` if unsupported or unavailable.
     */
    fun startAdpfSession(
        targetWorkDurationNanos: Long = _metrics.value.vsyncPeriodNs,
        tids: IntArray = intArrayOf(Process.myTid()),
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return false
        }
        closeAdpfSession()
        val holder = AdpfSessionHolder.create(appContext, tids, targetWorkDurationNanos)
            ?: return false
        adpfHolder = holder
        _metrics.update { it.copy(adpfSessionActive = true) }
        return true
    }

    /**
     * Reports actual frame/work duration in nanoseconds to the active ADPF session (API 31+).
     */
    fun reportActualWorkDuration(actualDurationNanos: Long) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || actualDurationNanos <= 0L) return
        (adpfHolder as? AdpfSessionHolder)?.reportActualWorkDuration(actualDurationNanos)
    }

    /**
     * Updates the target work duration in nanoseconds on the active ADPF session (API 31+).
     */
    fun updateTargetWorkDuration(targetDurationNanos: Long) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || targetDurationNanos <= 0L) return
        (adpfHolder as? AdpfSessionHolder)?.updateTargetWorkDuration(targetDurationNanos)
    }

    /**
     * Closes any active ADPF [PerformanceHintManager.Session].
     */
    fun closeAdpfSession() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (adpfHolder as? AdpfSessionHolder)?.close()
        }
        adpfHolder = null
        _metrics.update { it.copy(adpfSessionActive = false) }
    }

    /**
     * Inspects ADPF [PerformanceHintManager.getPreferredUpdateRateNanos], optionally applies
     * API 34+ power-efficiency & thread-binding hints on the active session, and returns
     * [AdpfSessionDiagnostics].
     */
    fun inspectAdpfDiagnostics(preferPowerEfficiency: Boolean = false): AdpfSessionDiagnostics {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return AdpfSessionDiagnostics(
                preferredUpdateRateNanos = -1L,
                sessionActive = false,
                powerEfficiencyApplied = false,
                threadsUpdated = false,
                vsyncCallbackCount = vsyncCallbackCount,
            )
        }
        val manager = appContext.getSystemService(PerformanceHintManager::class.java)
        val preferredRate = manager?.preferredUpdateRateNanos ?: -1L
        val holder = adpfHolder as? AdpfSessionHolder
        var powerOk = false
        var threadsOk = false
        if (holder != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            powerOk = holder.setPreferPowerEfficiencyApi34(preferPowerEfficiency)
            threadsOk = holder.setThreadsApi34(intArrayOf(Process.myTid()))
        }
        return AdpfSessionDiagnostics(
            preferredUpdateRateNanos = preferredRate,
            sessionActive = holder != null,
            powerEfficiencyApplied = powerOk,
            threadsUpdated = threadsOk,
            vsyncCallbackCount = vsyncCallbackCount,
        )
    }

    private var vsyncCallbackCount: Int = 0
    private var vsyncCallbackObj: Any? = null

    private val delayedSampleCallback = Choreographer.FrameCallback {
        // Delayed probe callback exercises postFrameCallbackDelayed.
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun registerVsyncCallbackApi33(instance: Choreographer) {
        val cb = vsyncCallbackObj as? Choreographer.VsyncCallback ?: Choreographer.VsyncCallback {
            vsyncCallbackCount += 1
        }.also { vsyncCallbackObj = it }
        instance.postVsyncCallback(cb)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun unregisterVsyncCallbackApi33(instance: Choreographer) {
        val cb = vsyncCallbackObj as? Choreographer.VsyncCallback ?: return
        instance.removeVsyncCallback(cb)
    }

    private fun recordFrameInterval(intervalNs: Long) {
        totalFrames += 1L
        val vsyncNs = _metrics.value.vsyncPeriodNs
        if (intervalNs > DEFAULT_JANK_THRESHOLD_NS || intervalNs > vsyncNs) {
            jankFramesCount += 1L
        }

        if (recentFrameTimesNs.size >= windowSize) {
            recentFrameTimesNs.removeFirst()
        }
        recentFrameTimesNs.addLast(intervalNs)

        val avgNs = recentFrameTimesNs.average()
        val avgMs = (avgNs / NANOS_PER_MILLIS).toFloat()
        val fps = if (avgNs > 0.0) (NANOS_PER_SECOND / avgNs).toFloat() else 0f

        _metrics.update {
            it.copy(
                currentFps = fps,
                avgFrameTimeMs = avgMs,
                jankFramesCount = jankFramesCount,
                totalFrames = totalFrames,
            )
        }
    }

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun resolveDisplayRefreshRate(context: Context): Float {
        val rate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val displayManager = context.getSystemService(DisplayManager::class.java)
            displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate
        } else {
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
                ?.defaultDisplay
                ?.refreshRate
        }
        return rate?.takeIf { it > 0f } ?: DEFAULT_REFRESH_RATE_HZ
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private class AdpfSessionHolder(
        private val session: PerformanceHintManager.Session,
    ) {
        fun reportActualWorkDuration(actualDurationNanos: Long) {
            session.reportActualWorkDuration(actualDurationNanos)
        }

        fun updateTargetWorkDuration(targetDurationNanos: Long) {
            session.updateTargetWorkDuration(targetDurationNanos)
        }

        @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        fun setPreferPowerEfficiencyApi34(enabled: Boolean): Boolean = runCatching {
            session.setPreferPowerEfficiency(enabled)
            true
        }.getOrDefault(false)

        @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        fun setThreadsApi34(tids: IntArray): Boolean = runCatching {
            session.setThreads(tids)
            true
        }.getOrDefault(false)

        fun close() {
            session.close()
        }

        companion object {
            fun create(
                context: Context,
                tids: IntArray,
                targetWorkDurationNanos: Long,
            ): AdpfSessionHolder? {
                val manager = context.getSystemService(PerformanceHintManager::class.java)
                    ?: return null
                val session = runCatching {
                    manager.createHintSession(tids, targetWorkDurationNanos.coerceAtLeast(1L))
                }.getOrNull() ?: return null
                return AdpfSessionHolder(session)
            }
        }
    }

    companion object {
        private const val DEFAULT_WINDOW_SIZE = 60
        private const val DEFAULT_REFRESH_RATE_HZ = 60f
        private const val NANOS_PER_SECOND = 1_000_000_000.0
        private const val NANOS_PER_MILLIS = 1_000_000.0
        private const val DEFAULT_JANK_THRESHOLD_NS = 16_670_000L
    }
}
