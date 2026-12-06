package com.example.droidsample.connectivity

import android.annotation.SuppressLint
import android.app.Activity
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.BluetoothLeDeviceFilter
import android.companion.CompanionDeviceManager
import android.companion.CompanionException
import android.companion.DeviceId
import android.companion.ObservingDevicePresenceRequest
import android.companion.WifiDeviceFilter
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.os.Build
import android.os.OutcomeReceiver
import android.os.ParcelUuid
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.UUID
import java.util.regex.Pattern

/** Device profiles supported by [AssociationRequest.Builder.setDeviceProfile]. */
enum class CompanionDeviceProfile(val label: String) {
    NONE("None"),
    WATCH("Watch"),
    GLASSES("Glasses"),
    COMPUTER("Computer"),
    APP_STREAMING("App Streaming"),
    NEARBY_STREAMING("Nearby Streaming"),
}

/** Represents a companion device association registered with Android's [CompanionDeviceManager]. */
data class CompanionAssociation(
    val id: Int,
    val deviceAddress: String,
    val displayName: String,
    val isSelfManaged: Boolean = false,
    val deviceProfile: String? = null,
    val isPermissionTransferConsented: Boolean = false,
)

/** Wraps [CompanionDeviceManager] to list existing associations and launch Classic Bluetooth or BLE association requests. */
class CompanionDeviceHelper(private val context: Context) {

    private val companionManager: CompanionDeviceManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(CompanionDeviceManager::class.java)
        } else null

    private val _associations = MutableStateFlow<List<CompanionAssociation>>(emptyList())
    /** Current list of [CompanionAssociation]s registered with the system. */
    val associations: StateFlow<List<CompanionAssociation>> = _associations.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    /** Latest status or error message from companion device operations. */
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    /** Presence events delivered to [AppCompanionDeviceService]. */
    val presenceEvents: StateFlow<List<CompanionPresenceEvent>> = CompanionDeviceServiceState.events

    /** Latest presence event summary from [AppCompanionDeviceService]. */
    val latestPresenceSummary: StateFlow<String?> = CompanionDeviceServiceState.latestSummary

    private val _bleFilterSummary = MutableStateFlow<String?>(null)
    /** Diagnostic summary of the most recently built [BluetoothLeDeviceFilter]. */
    val bleFilterSummary: StateFlow<String?> = _bleFilterSummary.asStateFlow()

    init {
        refreshAssociations()
    }

    /** Returns `true` if [CompanionDeviceManager] is available on this device (API 26+). */
    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && companionManager != null

    /** Refreshes [associations] from [CompanionDeviceManager]. */
    @SuppressLint("NewApi")
    fun refreshAssociations() {
        if (!isSupported()) {
            _statusMessage.value = "CompanionDeviceManager requires Android 8.0 (API 26)+"
            return
        }
        val cdm = companionManager ?: return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val list = cdm.myAssociations.map { info ->
                    val consented = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        try {
                            cdm.isPermissionTransferUserConsented(info.id)
                        } catch (_: Throwable) {
                            false
                        }
                    } else {
                        false
                    }
                    CompanionAssociation(
                        id = info.id,
                        deviceAddress = info.deviceMacAddress?.toString() ?: "Unknown",
                        displayName = info.displayName?.toString() ?: "Associated Companion",
                        isSelfManaged = info.isSelfManaged,
                        deviceProfile = info.deviceProfile,
                        isPermissionTransferConsented = consented,
                    )
                }
                _associations.value = list
            } else {
                @Suppress("DEPRECATION")
                val oldList = cdm.associations.mapIndexed { index, mac ->
                    CompanionAssociation(
                        id = index,
                        deviceAddress = mac,
                        displayName = "Companion Device $mac",
                        isSelfManaged = false
                    )
                }
                _associations.value = oldList
            }
        } catch (e: Exception) {
            _statusMessage.value = "Error reading associations: ${e.message}"
        }
    }

    /** Requests a Classic Bluetooth [AssociationRequest] with an optional [CompanionDeviceProfile]. */
    @SuppressLint("NewApi")
    fun requestClassicBluetoothAssociation(
        activityLauncher: ActivityResultLauncher<IntentSenderRequest>,
        namePattern: String? = null,
        singleDevice: Boolean = true,
        profile: CompanionDeviceProfile = CompanionDeviceProfile.NONE
    ) {
        if (!isSupported()) {
            _statusMessage.value = "CompanionDeviceManager not supported on this OS version."
            return
        }

        val filterBuilder = BluetoothDeviceFilter.Builder()
        if (!namePattern.isNullOrBlank()) {
            filterBuilder.setNamePattern(Pattern.compile(namePattern, Pattern.CASE_INSENSITIVE))
        }

        val filter = filterBuilder.build()
        _bleFilterSummary.value = buildBleFilterSummary(filter)

        val requestBuilder = AssociationRequest.Builder()
            .addDeviceFilter(filter)
            .setSingleDevice(singleDevice)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestBuilder.setForceConfirmation(false)
        }
        applyDeviceProfile(requestBuilder, profile)

        executeAssociationRequest(requestBuilder.build(), activityLauncher)
    }

    /**
     * Builds and inspects a [BluetoothLeDeviceFilter] without launching an association dialog,
     * updating [bleFilterSummary] with `BluetoothLeDeviceFilter.getRenamePrefixLengthLimit()` and filter details.
     */
    @SuppressLint("NewApi")
    fun inspectBleDeviceFilter(
        namePattern: String? = null,
        serviceUuid: UUID? = null,
        rawDataFilter: ByteArray? = null,
        rawDataFilterMask: ByteArray? = null,
    ): String {
        if (!isSupported()) return "CompanionDeviceManager requires API 26+"
        val builder = BluetoothLeDeviceFilter.Builder()
        if (!namePattern.isNullOrBlank()) {
            builder.setNamePattern(Pattern.compile(namePattern, Pattern.CASE_INSENSITIVE))
        }
        if (serviceUuid != null) {
            val scanFilter = android.bluetooth.le.ScanFilter.Builder()
                .setServiceUuid(ParcelUuid(serviceUuid))
                .build()
            builder.setScanFilter(scanFilter)
        }
        if (rawDataFilter != null && rawDataFilter.isNotEmpty()) {
            builder.setRawDataFilter(rawDataFilter, rawDataFilterMask)
        }
        val filter = builder.build()
        val summary = buildBleFilterSummary(filter)
        _bleFilterSummary.value = summary
        return summary
    }

    /**
     * Builds and inspects a [WifiDeviceFilter] without launching an association dialog.
     */
    @SuppressLint("NewApi")
    fun inspectWifiDeviceFilter(namePattern: String? = null): String {
        if (!isSupported()) return "CompanionDeviceManager requires API 26+"
        val builder = WifiDeviceFilter.Builder()
        if (!namePattern.isNullOrBlank()) {
            builder.setNamePattern(Pattern.compile(namePattern, Pattern.CASE_INSENSITIVE))
        }
        val filter = builder.build()
        val summary = "WifiDeviceFilter(${filter})"
        _bleFilterSummary.value = summary
        return summary
    }

    /**
     * Requests a Wi-Fi [AssociationRequest] using [WifiDeviceFilter] on API 26+.
     */
    @SuppressLint("NewApi")
    fun requestWifiAssociation(
        activityLauncher: ActivityResultLauncher<IntentSenderRequest>,
        namePattern: String? = null,
        singleDevice: Boolean = true,
        profile: CompanionDeviceProfile = CompanionDeviceProfile.NONE,
        forceConfirmation: Boolean = false,
    ) {
        if (!isSupported()) {
            _statusMessage.value = "CompanionDeviceManager not supported on this OS version."
            return
        }
        val filterBuilder = WifiDeviceFilter.Builder()
        if (!namePattern.isNullOrBlank()) {
            filterBuilder.setNamePattern(Pattern.compile(namePattern, Pattern.CASE_INSENSITIVE))
        }
        val requestBuilder = AssociationRequest.Builder()
            .addDeviceFilter(filterBuilder.build())
            .setSingleDevice(singleDevice)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestBuilder.setForceConfirmation(forceConfirmation)
        }
        applyDeviceProfile(requestBuilder, profile)
        executeAssociationRequest(requestBuilder.build(), activityLauncher)
    }

    /**
     * Associates a custom [DeviceId] with [associationId] on API 36+
     * via [CompanionDeviceManager.setDeviceId].
     */
    fun setAssociationDeviceId(associationId: Int, customId: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            _statusMessage.value = "setDeviceId requires Android 16 (API 36)+"
            return false
        }
        val cdm = companionManager ?: return false
        return try {
            val deviceId = DeviceId.Builder().setCustomId(customId).build()
            cdm.setDeviceId(associationId, deviceId)
            _statusMessage.value = "Set DeviceId='$customId' on assoc#$associationId"
            true
        } catch (e: Exception) {
            _statusMessage.value = "setDeviceId failed: ${e.message}"
            false
        }
    }

    /**
     * Starts observing device presence using [ObservingDevicePresenceRequest] on API 36+.
     */
    fun startObservingPresenceRequest(associationId: Int, serviceUuid: UUID? = null): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            _statusMessage.value = "ObservingDevicePresenceRequest requires Android 16 (API 36)+"
            return false
        }
        val cdm = companionManager ?: return false
        return try {
            val builder = ObservingDevicePresenceRequest.Builder()
                .setAssociationId(associationId)
            if (serviceUuid != null) {
                builder.setUuid(ParcelUuid(serviceUuid))
            }
            val request = builder.build()
            cdm.startObservingDevicePresence(request)
            _statusMessage.value = "Observing presence request for assoc#$associationId"
            true
        } catch (e: Exception) {
            _statusMessage.value = "startObservingDevicePresence(request) failed: ${e.message}"
            false
        }
    }

    /**
     * Stops observing device presence using [ObservingDevicePresenceRequest] on API 36+.
     */
    fun stopObservingPresenceRequest(associationId: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return false
        val cdm = companionManager ?: return false
        return try {
            val request = ObservingDevicePresenceRequest.Builder()
                .setAssociationId(associationId)
                .build()
            cdm.stopObservingDevicePresence(request)
            _statusMessage.value = "Stopped presence request for assoc#$associationId"
            true
        } catch (e: Exception) {
            _statusMessage.value = "stopObservingDevicePresence(request) failed: ${e.message}"
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildBleFilterSummary(filter: BluetoothLeDeviceFilter): String {
        val renameLimit = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            BluetoothLeDeviceFilter.getRenamePrefixLengthLimit()
        } else {
            0
        }
        return "renamePrefixLimit=$renameLimit · ${filter.toString()}"
    }

    /**
     * Starts observing device presence for [deviceAddress] via [CompanionDeviceManager.startObservingDevicePresence]
     * on API 31+, routing callbacks to [AppCompanionDeviceService].
     */
    @SuppressLint("NewApi")
    fun startObservingPresence(deviceAddress: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            _statusMessage.value = "Presence observation requires Android 12 (API 31)+"
            return false
        }
        val cdm = companionManager ?: return false
        return try {
            cdm.startObservingDevicePresence(deviceAddress)
            _statusMessage.value = "Observing presence for $deviceAddress"
            true
        } catch (e: Exception) {
            _statusMessage.value = "startObservingDevicePresence failed: ${e.message}"
            false
        }
    }

    /**
     * Stops observing device presence for [deviceAddress] on API 31+.
     */
    @SuppressLint("NewApi")
    fun stopObservingPresence(deviceAddress: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val cdm = companionManager ?: return false
        return try {
            cdm.stopObservingDevicePresence(deviceAddress)
            _statusMessage.value = "Stopped observing presence for $deviceAddress"
            true
        } catch (e: Exception) {
            _statusMessage.value = "stopObservingDevicePresence failed: ${e.message}"
            false
        }
    }

    /** Clears recorded [AppCompanionDeviceService] presence events. */
    fun clearPresenceEvents() {
        CompanionDeviceServiceState.clear()
    }

    /** Requests a BLE [AssociationRequest] with an optional [CompanionDeviceProfile]. */
    @SuppressLint("NewApi")
    fun requestBleAssociation(
        activityLauncher: ActivityResultLauncher<IntentSenderRequest>,
        namePattern: String? = null,
        serviceUuid: UUID? = null,
        singleDevice: Boolean = true,
        profile: CompanionDeviceProfile = CompanionDeviceProfile.NONE
    ) {
        if (!isSupported()) {
            _statusMessage.value = "CompanionDeviceManager not supported on this OS version."
            return
        }

        val filterBuilder = BluetoothLeDeviceFilter.Builder()
        if (!namePattern.isNullOrBlank()) {
            filterBuilder.setNamePattern(Pattern.compile(namePattern, Pattern.CASE_INSENSITIVE))
        }
        if (serviceUuid != null) {
            val scanFilter = android.bluetooth.le.ScanFilter.Builder()
                .setServiceUuid(ParcelUuid(serviceUuid))
                .build()
            filterBuilder.setScanFilter(scanFilter)
        }

        val filter = filterBuilder.build()
        _bleFilterSummary.value = buildBleFilterSummary(filter)

        val requestBuilder = AssociationRequest.Builder()
            .addDeviceFilter(filter)
            .setSingleDevice(singleDevice)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestBuilder.setForceConfirmation(false)
        }
        applyDeviceProfile(requestBuilder, profile)

        executeAssociationRequest(requestBuilder.build(), activityLauncher)
    }

    /**
     * Builds and inspects a [BluetoothLeDeviceFilter] without launching an association dialog,
     * updating [bleFilterSummary] with `BluetoothLeDeviceFilter.getRenamePrefixLengthLimit()` and filter details.
     */
    @SuppressLint("NewApi")
    fun inspectBleDeviceFilter(
        namePattern: String? = null,
        serviceUuid: UUID? = null,
        rawDataFilter: ByteArray? = null,
        rawDataFilterMask: ByteArray? = null,
    ): String {
        if (!isSupported()) return "CompanionDeviceManager requires API 26+"
        val builder = BluetoothLeDeviceFilter.Builder()
        if (!namePattern.isNullOrBlank()) {
            builder.setNamePattern(Pattern.compile(namePattern, Pattern.CASE_INSENSITIVE))
        }
        if (serviceUuid != null) {
            val scanFilter = android.bluetooth.le.ScanFilter.Builder()
                .setServiceUuid(ParcelUuid(serviceUuid))
                .build()
            builder.setScanFilter(scanFilter)
        }
        if (rawDataFilter != null && rawDataFilter.isNotEmpty()) {
            builder.setRawDataFilter(rawDataFilter, rawDataFilterMask)
        }
        val filter = builder.build()
        val summary = buildBleFilterSummary(filter)
        _bleFilterSummary.value = summary
        return summary
    }

    /**
     * Builds and inspects a [WifiDeviceFilter] without launching an association dialog.
     */
    @SuppressLint("NewApi")
    fun inspectWifiDeviceFilter(namePattern: String? = null): String {
        if (!isSupported()) return "CompanionDeviceManager requires API 26+"
        val builder = WifiDeviceFilter.Builder()
        if (!namePattern.isNullOrBlank()) {
            builder.setNamePattern(Pattern.compile(namePattern, Pattern.CASE_INSENSITIVE))
        }
        val filter = builder.build()
        val summary = "WifiDeviceFilter(${filter})"
        _bleFilterSummary.value = summary
        return summary
    }

    /**
     * Requests a Wi-Fi [AssociationRequest] using [WifiDeviceFilter] on API 26+.
     */
    @SuppressLint("NewApi")
    fun requestWifiAssociation(
        activityLauncher: ActivityResultLauncher<IntentSenderRequest>,
        namePattern: String? = null,
        singleDevice: Boolean = true,
        profile: CompanionDeviceProfile = CompanionDeviceProfile.NONE,
        forceConfirmation: Boolean = false,
    ) {
        if (!isSupported()) {
            _statusMessage.value = "CompanionDeviceManager not supported on this OS version."
            return
        }
        val filterBuilder = WifiDeviceFilter.Builder()
        if (!namePattern.isNullOrBlank()) {
            filterBuilder.setNamePattern(Pattern.compile(namePattern, Pattern.CASE_INSENSITIVE))
        }
        val requestBuilder = AssociationRequest.Builder()
            .addDeviceFilter(filterBuilder.build())
            .setSingleDevice(singleDevice)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestBuilder.setForceConfirmation(forceConfirmation)
        }
        applyDeviceProfile(requestBuilder, profile)
        executeAssociationRequest(requestBuilder.build(), activityLauncher)
    }

    /**
     * Associates a custom [DeviceId] with [associationId] on API 36+
     * via [CompanionDeviceManager.setDeviceId].
     */
    fun setAssociationDeviceId(associationId: Int, customId: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            _statusMessage.value = "setDeviceId requires Android 16 (API 36)+"
            return false
        }
        val cdm = companionManager ?: return false
        return try {
            val deviceId = DeviceId.Builder().setCustomId(customId).build()
            cdm.setDeviceId(associationId, deviceId)
            _statusMessage.value = "Set DeviceId='$customId' on assoc#$associationId"
            true
        } catch (e: Exception) {
            _statusMessage.value = "setDeviceId failed: ${e.message}"
            false
        }
    }

    /**
     * Starts observing device presence using [ObservingDevicePresenceRequest] on API 36+.
     */
    fun startObservingPresenceRequest(associationId: Int, serviceUuid: UUID? = null): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            _statusMessage.value = "ObservingDevicePresenceRequest requires Android 16 (API 36)+"
            return false
        }
        val cdm = companionManager ?: return false
        return try {
            val builder = ObservingDevicePresenceRequest.Builder()
                .setAssociationId(associationId)
            if (serviceUuid != null) {
                builder.setUuid(ParcelUuid(serviceUuid))
            }
            val request = builder.build()
            cdm.startObservingDevicePresence(request)
            _statusMessage.value = "Observing presence request for assoc#$associationId"
            true
        } catch (e: Exception) {
            _statusMessage.value = "startObservingDevicePresence(request) failed: ${e.message}"
            false
        }
    }

    /**
     * Stops observing device presence using [ObservingDevicePresenceRequest] on API 36+.
     */
    fun stopObservingPresenceRequest(associationId: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return false
        val cdm = companionManager ?: return false
        return try {
            val request = ObservingDevicePresenceRequest.Builder()
                .setAssociationId(associationId)
                .build()
            cdm.stopObservingDevicePresence(request)
            _statusMessage.value = "Stopped presence request for assoc#$associationId"
            true
        } catch (e: Exception) {
            _statusMessage.value = "stopObservingDevicePresence(request) failed: ${e.message}"
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildBleFilterSummary(filter: BluetoothLeDeviceFilter): String {
        val renameLimit = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            BluetoothLeDeviceFilter.getRenamePrefixLengthLimit()
        } else {
            0
        }
        return "renamePrefixLimit=$renameLimit · ${filter.toString()}"
    }

    /**
     * Attaches a piped system data transport to [associationId] on API 34+
     * (`CompanionDeviceManager.attachSystemDataTransport`).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun attachSystemDataTransportLoopback(associationId: Int): Boolean {
        val cdm = companionManager ?: return false
        return try {
            val input = PipedInputStream()
            val output = PipedOutputStream(input)
            cdm.attachSystemDataTransport(associationId, input, output)
            _statusMessage.value = "Attached system data transport for association $associationId"
            true
        } catch (e: Exception) {
            _statusMessage.value = "attachSystemDataTransport failed: ${e.message}"
            false
        }
    }

    /**
     * Launches the permission transfer user consent dialog for [associationId] on API 33+
     * (`CompanionDeviceManager.buildPermissionTransferUserConsentIntent`).
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun requestPermissionTransferConsent(
        associationId: Int,
        launcher: ActivityResultLauncher<IntentSenderRequest>,
    ) {
        val cdm = companionManager ?: return
        try {
            val sender = cdm.buildPermissionTransferUserConsentIntent(associationId)
            if (sender != null) {
                launcher.launch(IntentSenderRequest.Builder(sender).build())
                _statusMessage.value = "Launched permission transfer consent for $associationId"
            } else {
                _statusMessage.value = "No permission transfer intent returned for $associationId"
            }
        } catch (e: Exception) {
            _statusMessage.value = "buildPermissionTransferUserConsentIntent failed: ${e.message}"
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun applyDeviceProfile(
        builder: AssociationRequest.Builder,
        profile: CompanionDeviceProfile,
    ) {
        if (profile == CompanionDeviceProfile.NONE || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val profileString = when (profile) {
            CompanionDeviceProfile.NONE -> null
            CompanionDeviceProfile.WATCH -> AssociationRequest.DEVICE_PROFILE_WATCH
            CompanionDeviceProfile.GLASSES ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) AssociationRequest.DEVICE_PROFILE_GLASSES else null
            CompanionDeviceProfile.COMPUTER ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) AssociationRequest.DEVICE_PROFILE_COMPUTER else null
            CompanionDeviceProfile.APP_STREAMING ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) AssociationRequest.DEVICE_PROFILE_APP_STREAMING else null
            CompanionDeviceProfile.NEARBY_STREAMING ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) AssociationRequest.DEVICE_PROFILE_NEARBY_DEVICE_STREAMING else null
        }
        if (profileString != null) {
            builder.setDeviceProfile(profileString)
        }
    }

    @SuppressLint("NewApi")
    private fun executeAssociationRequest(
        request: AssociationRequest,
        launcher: ActivityResultLauncher<IntentSenderRequest>
    ) {
        val cdm = companionManager ?: return
        _statusMessage.value = "Requesting device association..."

        val callback = object : CompanionDeviceManager.Callback() {
            // Android 13+ (API 33)
            override fun onAssociationPending(intentSender: IntentSender) {
                _statusMessage.value = "Association dialog pending..."
                launcher.launch(IntentSenderRequest.Builder(intentSender).build())
            }

            // Android 8.0 - 12L (API 26 - 32)
            @Deprecated("Deprecated in Java")
            @Suppress("DEPRECATION")
            override fun onDeviceFound(chooserLauncher: IntentSender) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    _statusMessage.value = "Companion device found, launching selector..."
                    launcher.launch(IntentSenderRequest.Builder(chooserLauncher).build())
                }
            }

            override fun onFailure(error: CharSequence?) {
                _statusMessage.value = "Association failed: $error"
            }
        }

        try {
            cdm.associate(request, callback, null)
        } catch (e: Exception) {
            _statusMessage.value = "Association invocation failed: ${e.message}"
        }
    }

    /** Disassociates [association] from [CompanionDeviceManager] and refreshes [associations]. */
    @SuppressLint("NewApi")
    fun disassociateDevice(association: CompanionAssociation): Boolean {
        if (!isSupported()) return false
        val cdm = companionManager ?: return false

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                cdm.disassociate(association.id)
            } else {
                @Suppress("DEPRECATION")
                cdm.disassociate(association.deviceAddress)
            }
            refreshAssociations()
            _statusMessage.value = "Disassociated ${association.displayName}"
            true
        } catch (e: Exception) {
            _statusMessage.value = "Disassociate failed: ${e.message}"
            false
        }
    }

    /**
     * Builds an [IntentSender] to cancel an in-flight association on API 34+
     * (`CompanionDeviceManager.buildAssociationCancellationIntent`).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun buildCancellationIntentSender(): IntentSender? {
        val cdm = companionManager ?: return null
        return try {
            cdm.buildAssociationCancellationIntent().also {
                _statusMessage.value = "Built association cancellation IntentSender"
            }
        } catch (e: Exception) {
            _statusMessage.value = "buildAssociationCancellationIntent failed: ${e.message}"
            null
        }
    }

    /**
     * Detaches a previously attached system data transport on API 34+
     * (`CompanionDeviceManager.detachSystemDataTransport`).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun detachSystemDataTransport(associationId: Int): Boolean {
        val cdm = companionManager ?: return false
        return try {
            cdm.detachSystemDataTransport(associationId)
            _statusMessage.value = "Detached system data transport for association $associationId"
            true
        } catch (e: Exception) {
            _statusMessage.value = "detachSystemDataTransport failed: ${e.message}"
            false
        }
    }

    /**
     * Enables or disables call metadata system data sync for [associationId] on API 34+
     * (`enableSystemDataSyncForTypes` / `disableSystemDataSyncForTypes` with `FLAG_CALL_METADATA`).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun setCallMetadataSyncEnabled(associationId: Int, enabled: Boolean): Boolean {
        val cdm = companionManager ?: return false
        return try {
            if (enabled) {
                cdm.enableSystemDataSyncForTypes(associationId, CompanionDeviceManager.FLAG_CALL_METADATA)
            } else {
                cdm.disableSystemDataSyncForTypes(associationId, CompanionDeviceManager.FLAG_CALL_METADATA)
            }
            _statusMessage.value = "Call metadata sync ${if (enabled) "enabled" else "disabled"} for $associationId"
            true
        } catch (e: Exception) {
            _statusMessage.value = "System data sync update failed: ${e.message}"
            false
        }
    }

    /**
     * Checks whether notification listener access is granted for [componentName] on API 26+
     * (`CompanionDeviceManager.hasNotificationAccess`).
     */
    fun hasNotificationAccess(componentName: ComponentName): Boolean {
        if (!isSupported()) return false
        val cdm = companionManager ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                cdm.hasNotificationAccess(componentName)
            } else {
                false
            }
        } catch (e: Exception) {
            _statusMessage.value = "hasNotificationAccess failed: ${e.message}"
            false
        }
    }

    /**
     * Requests notification listener access for [componentName] on API 26+
     * (`CompanionDeviceManager.requestNotificationAccess`).
     */
    fun requestNotificationAccess(componentName: ComponentName): Boolean {
        if (!isSupported()) return false
        val cdm = companionManager ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                cdm.requestNotificationAccess(componentName)
                _statusMessage.value = "Requested notification access for ${componentName.shortClassName}"
                true
            } else {
                false
            }
        } catch (e: Exception) {
            _statusMessage.value = "requestNotificationAccess failed: ${e.message}"
            false
        }
    }

    /**
     * Removes the Bluetooth bond for [associationId] on API 36+
     * (`CompanionDeviceManager.removeBond`).
     */
    fun removeBond(associationId: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            _statusMessage.value = "removeBond requires Android 16 (API 36)+"
            return false
        }
        val cdm = companionManager ?: return false
        return try {
            val removed = cdm.removeBond(associationId)
            _statusMessage.value = "removeBond($associationId) -> $removed"
            removed
        } catch (e: Exception) {
            _statusMessage.value = "removeBond failed: ${e.message}"
            false
        }
    }

    /**
     * Starts a system data transfer for [associationId] on API 33+
     * (`CompanionDeviceManager.startSystemDataTransfer`).
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun startSystemDataTransfer(associationId: Int) {
        val cdm = companionManager ?: return
        try {
            cdm.startSystemDataTransfer(
                associationId,
                context.mainExecutor,
                object : OutcomeReceiver<Void, CompanionException> {
                    override fun onResult(result: Void?) {
                        _statusMessage.value = "System data transfer completed for $associationId"
                    }

                    override fun onError(error: CompanionException) {
                        _statusMessage.value = "System data transfer error: ${error.message}"
                    }
                },
            )
        } catch (e: Exception) {
            _statusMessage.value = "startSystemDataTransfer failed: ${e.message}"
        }
    }

    /**
     * Decodes a [CompanionDeviceManager] association activity result code and extras
     * (`RESULT_*`, `EXTRA_ASSOCIATION`, `EXTRA_DEVICE`).
     */
    fun decodeAssociationActivityResult(resultCode: Int, data: Intent?): String {
        val codeLabel = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                resultCode == CompanionDeviceManager.RESULT_OK -> "RESULT_OK"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                resultCode == CompanionDeviceManager.RESULT_CANCELED -> "RESULT_CANCELED"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                resultCode == CompanionDeviceManager.RESULT_USER_REJECTED -> "RESULT_USER_REJECTED"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                resultCode == CompanionDeviceManager.RESULT_DISCOVERY_TIMEOUT -> "RESULT_DISCOVERY_TIMEOUT"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                resultCode == CompanionDeviceManager.RESULT_INTERNAL_ERROR -> "RESULT_INTERNAL_ERROR"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
                resultCode == CompanionDeviceManager.RESULT_SECURITY_ERROR -> "RESULT_SECURITY_ERROR"
            resultCode == Activity.RESULT_OK -> "RESULT_OK"
            resultCode == Activity.RESULT_CANCELED -> "RESULT_CANCELED"
            else -> "RESULT($resultCode)"
        }
        val extraSummary = if (data != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val assoc = data.getParcelableExtra(CompanionDeviceManager.EXTRA_ASSOCIATION, AssociationInfo::class.java)
            @Suppress("DEPRECATION")
            val hasDevice = data.hasExtra(CompanionDeviceManager.EXTRA_DEVICE)
            "assoc=${assoc?.id}, hasDevice=$hasDevice"
        } else {
            @Suppress("DEPRECATION")
            "hasDevice=${data?.hasExtra(CompanionDeviceManager.EXTRA_DEVICE) == true}"
        }
        return "$codeLabel ($extraSummary)".also { _statusMessage.value = it }
    }
}
