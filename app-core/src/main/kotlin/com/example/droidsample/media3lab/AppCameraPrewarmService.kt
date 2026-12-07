package com.example.droidsample.media3lab

import android.service.media.CameraPrewarmService

/**
 * Platform [CameraPrewarmService] implementation that receives camera prewarm and cooldown
 * signals from the system before camera launch.
 */
class AppCameraPrewarmService : CameraPrewarmService() {

    override fun onPrewarm() {
        prewarmCount += 1
        lastState = "Prewarmed (#$prewarmCount)"
    }

    override fun onCooldown(cameraIntentFired: Boolean) {
        cooldownCount += 1
        lastCameraIntentFired = cameraIntentFired
        lastState = "Cooldown (intentFired=$cameraIntentFired)"
    }

    companion object {
        /** Number of times [onPrewarm] has been invoked. */
        @Volatile
        var prewarmCount: Int = 0
            private set

        /** Number of times [onCooldown] has been invoked. */
        @Volatile
        var cooldownCount: Int = 0
            private set

        /** Last `cameraIntentFired` flag delivered to [onCooldown]. */
        @Volatile
        var lastCameraIntentFired: Boolean? = null
            private set

        /** Human-readable summary of the latest lifecycle callback. */
        @Volatile
        var lastState: String = "Idle (awaiting system bind)"
            private set
    }
}
