package com.example.droidsample

import android.app.Application
import com.example.droidsample.crash.CrashManager

/**
 * Custom [Application] entry point for DroidSample.
 * Installs [CrashManager] before any Activity, Service, or BroadcastReceiver starts.
 */
class DroidSampleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashManager.install(this)
    }
}
