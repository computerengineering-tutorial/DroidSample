package com.example.droidsample.enterprise

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import android.service.restrictions.RestrictionsReceiver

/**
 * Sample [DeviceAdminReceiver] subclass demonstrating standard admin lifecycle callbacks
 * and metadata/action constants.
 */
class SampleDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
    }
}

/**
 * Sample [RestrictionsReceiver] subclass handling managed-profile permission requests
 * delivered via [android.content.RestrictionsManager].
 */
class SampleRestrictionsReceiver : RestrictionsReceiver() {
    override fun onRequestPermission(
        context: Context,
        packageName: String,
        requestType: String,
        requestId: String,
        request: PersistableBundle,
    ) {
        // Sample receiver hook for managed-configuration permission requests.
    }
}
