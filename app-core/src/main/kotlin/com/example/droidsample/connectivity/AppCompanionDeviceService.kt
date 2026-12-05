package com.example.droidsample.connectivity

import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Snapshot of a companion device appearance, disappearance, or presence event
 * delivered to [AppCompanionDeviceService].
 */
data class CompanionPresenceEvent(
    val timestampMillis: Long,
    val associationId: Int,
    val eventLabel: String,
    val deviceName: String?,
    val macAddress: String?,
    val profile: String?,
    val isSelfManaged: Boolean,
    val serviceUuid: String? = null
)

/**
 * Process-wide state holder for presence events received by [AppCompanionDeviceService].
 * Kept separate from the [CompanionDeviceService] subclass so UI and helpers on API 24–30
 * can observe it safely without loading API 31+ service classes.
 */
object CompanionDeviceServiceState {
    private val _events = MutableStateFlow<List<CompanionPresenceEvent>>(emptyList())

    /** Chronological list (newest first) of companion presence events observed by [AppCompanionDeviceService]. */
    val events: StateFlow<List<CompanionPresenceEvent>> = _events.asStateFlow()

    private val _latestSummary = MutableStateFlow<String?>(null)

    /** Human-readable summary of the most recent companion presence event, or `null` if none yet. */
    val latestSummary: StateFlow<String?> = _latestSummary.asStateFlow()

    /** Records a new [CompanionPresenceEvent] and updates [latestSummary]. */
    fun recordEvent(event: CompanionPresenceEvent) {
        _events.update { current -> (listOf(event) + current).take(25) }
        val target = event.deviceName ?: event.macAddress ?: "assoc#${event.associationId}"
        _latestSummary.value = "${event.eventLabel}: $target"
    }

    /** Clears all recorded presence events and resets [latestSummary]. */
    fun clear() {
        _events.value = emptyList()
        _latestSummary.value = null
    }
}

/**
 * [CompanionDeviceService] implementation (API 31+) that receives companion device
 * appearance/disappearance callbacks (API 31–35) and [DevicePresenceEvent]s (API 36+),
 * publishing them to [CompanionDeviceServiceState].
 */
@RequiresApi(Build.VERSION_CODES.S)
class AppCompanionDeviceService : CompanionDeviceService() {

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onDeviceAppeared(address: String) {
        CompanionDeviceServiceState.recordEvent(
            CompanionPresenceEvent(
                timestampMillis = System.currentTimeMillis(),
                associationId = -1,
                eventLabel = "Device Appeared (Legacy)",
                deviceName = null,
                macAddress = address,
                profile = null,
                isSelfManaged = false
            )
        )
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onDeviceDisappeared(address: String) {
        CompanionDeviceServiceState.recordEvent(
            CompanionPresenceEvent(
                timestampMillis = System.currentTimeMillis(),
                associationId = -1,
                eventLabel = "Device Disappeared (Legacy)",
                deviceName = null,
                macAddress = address,
                profile = null,
                isSelfManaged = false
            )
        )
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onDeviceAppeared(associationInfo: AssociationInfo) {
        CompanionDeviceServiceState.recordEvent(
            associationInfo.toPresenceEvent(eventLabel = "Device Appeared")
        )
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onDeviceDisappeared(associationInfo: AssociationInfo) {
        CompanionDeviceServiceState.recordEvent(
            associationInfo.toPresenceEvent(eventLabel = "Device Disappeared")
        )
    }

    @RequiresApi(36)
    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        val label = when (event.event) {
            DevicePresenceEvent.EVENT_BLE_APPEARED -> "BLE Appeared"
            DevicePresenceEvent.EVENT_BLE_DISAPPEARED -> "BLE Disappeared"
            DevicePresenceEvent.EVENT_BT_CONNECTED -> "BT Connected"
            DevicePresenceEvent.EVENT_BT_DISCONNECTED -> "BT Disconnected"
            DevicePresenceEvent.EVENT_SELF_MANAGED_APPEARED -> "Self-Managed Appeared"
            DevicePresenceEvent.EVENT_SELF_MANAGED_DISAPPEARED -> "Self-Managed Disappeared"
            else -> "Presence Event (${event.event})"
        }
        val assocId = if (event.associationId == DevicePresenceEvent.NO_ASSOCIATION) -1 else event.associationId
        CompanionDeviceServiceState.recordEvent(
            CompanionPresenceEvent(
                timestampMillis = System.currentTimeMillis(),
                associationId = assocId,
                eventLabel = label,
                deviceName = null,
                macAddress = null,
                profile = null,
                isSelfManaged = event.event == DevicePresenceEvent.EVENT_SELF_MANAGED_APPEARED ||
                    event.event == DevicePresenceEvent.EVENT_SELF_MANAGED_DISAPPEARED,
                serviceUuid = event.uuid?.toString()
            )
        )
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun AssociationInfo.toPresenceEvent(eventLabel: String): CompanionPresenceEvent {
        return CompanionPresenceEvent(
            timestampMillis = System.currentTimeMillis(),
            associationId = id,
            eventLabel = eventLabel,
            deviceName = displayName?.toString(),
            macAddress = deviceMacAddress?.toString(),
            profile = deviceProfile,
            isSelfManaged = isSelfManaged
        )
    }
}
