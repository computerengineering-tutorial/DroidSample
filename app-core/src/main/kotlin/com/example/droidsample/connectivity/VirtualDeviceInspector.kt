package com.example.droidsample.connectivity

import android.companion.virtual.VirtualDevice
import android.companion.virtual.VirtualDeviceManager
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Snapshot of an active [VirtualDevice] reported by [VirtualDeviceManager] (API 34+).
 */
data class VirtualDeviceSummary(
    val deviceId: Int,
    val name: String,
    val displayName: String?,
    val persistentDeviceId: String?,
    val displayIds: List<Int>,
    val hasCustomSensorSupport: Boolean,
)

/**
 * UI-ready state for [VirtualDeviceInspector].
 */
data class VirtualDeviceInspectorState(
    val isApi34Supported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
    val devices: List<VirtualDeviceSummary> = emptyList(),
    val statusMessage: String = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        "Tap Refresh to query VirtualDeviceManager."
    } else {
        "VirtualDeviceManager requires Android 14 (API 34+). Current API: ${Build.VERSION.SDK_INT}."
    },
    val lastUpdatedMillis: Long = 0L,
)

/**
 * Inspects active virtual devices via [android.companion.virtual.VirtualDeviceManager] on API 34+,
 * with safe fallback on earlier Android versions (`minSdk = 24`).
 */
class VirtualDeviceInspector(
    private val context: Context,
) {
    private val _state = MutableStateFlow(VirtualDeviceInspectorState())
    val state: StateFlow<VirtualDeviceInspectorState> = _state.asStateFlow()

    private var registeredListener: Any? = null

    /**
     * Queries a single [VirtualDevice] by [deviceId] via [VirtualDeviceManager.getVirtualDevice] (API 34+).
     */
    fun inspectVirtualDeviceById(deviceId: Int): VirtualDeviceSummary? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        val manager = context.getSystemService(VirtualDeviceManager::class.java) ?: return null
        val vd = manager.getVirtualDevice(deviceId) ?: return null
        return summarizeVirtualDevice(vd)
    }

    /**
     * Registers a [VirtualDeviceManager.VirtualDeviceListener] on API 35+ to observe virtual device lifecycle.
     */
    fun startListening(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return false
        if (registeredListener != null) return true
        val manager = context.getSystemService(VirtualDeviceManager::class.java) ?: return false
        val listener = object : VirtualDeviceManager.VirtualDeviceListener {
            override fun onVirtualDeviceCreated(deviceId: Int) {
                refreshVirtualDevices()
            }

            override fun onVirtualDeviceClosed(deviceId: Int) {
                refreshVirtualDevices()
            }
        }
        manager.registerVirtualDeviceListener(context.mainExecutor, listener)
        registeredListener = listener
        return true
    }

    /**
     * Unregisters the active [VirtualDeviceManager.VirtualDeviceListener] on API 35+.
     */
    fun stopListening() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val listener = registeredListener as? VirtualDeviceManager.VirtualDeviceListener ?: return
        val manager = context.getSystemService(VirtualDeviceManager::class.java) ?: return
        manager.unregisterVirtualDeviceListener(listener)
        registeredListener = null
    }

    /**
     * Queries [VirtualDeviceManager.getVirtualDevices] and updates [state].
     */
    fun refreshVirtualDevices() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            _state.update {
                it.copy(
                    isApi34Supported = false,
                    devices = emptyList(),
                    statusMessage = "VirtualDeviceManager requires API 34+ (running API ${Build.VERSION.SDK_INT}).",
                    lastUpdatedMillis = System.currentTimeMillis(),
                )
            }
            return
        }
        refreshApi34()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun refreshApi34() {
        val manager = context.getSystemService(VirtualDeviceManager::class.java)
        if (manager == null) {
            _state.update {
                it.copy(
                    isApi34Supported = true,
                    devices = emptyList(),
                    statusMessage = "VirtualDeviceManager system service unavailable.",
                    lastUpdatedMillis = System.currentTimeMillis(),
                )
            }
            return
        }

        val summaries = try {
            manager.virtualDevices.map { vd -> summarizeVirtualDevice(vd) }
        } catch (t: Throwable) {
            _state.update {
                it.copy(
                    isApi34Supported = true,
                    statusMessage = "Failed to query virtual devices: ${t.message}",
                    lastUpdatedMillis = System.currentTimeMillis(),
                )
            }
            return
        }

        _state.update {
            it.copy(
                isApi34Supported = true,
                devices = summaries,
                statusMessage = "Found ${summaries.size} virtual device(s).",
                lastUpdatedMillis = System.currentTimeMillis(),
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun summarizeVirtualDevice(vd: VirtualDevice): VirtualDeviceSummary {
        val displayIds = vd.displayIds.toList()
        val displayName = if (Build.VERSION.SDK_INT >= 35) vd.displayName?.toString() else null
        val persistentId = if (Build.VERSION.SDK_INT >= 35) vd.persistentDeviceId else null
        val customSensors = if (Build.VERSION.SDK_INT >= 35) vd.hasCustomSensorSupport() else false
        return VirtualDeviceSummary(
            deviceId = vd.deviceId,
            name = vd.name.orEmpty().ifBlank { "VirtualDevice-${vd.deviceId}" },
            displayName = displayName,
            persistentDeviceId = persistentId,
            displayIds = displayIds,
            hasCustomSensorSupport = customSensors,
        )
    }
}
