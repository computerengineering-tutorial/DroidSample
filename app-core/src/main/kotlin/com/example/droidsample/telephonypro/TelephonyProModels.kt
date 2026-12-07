package com.example.droidsample.telephonypro

/**
 * Snapshot of deep carrier configuration flags for a specific subscription.
 */
data class CarrierConfigAudit(
    val subId: Int,
    val isIdentifiedCarrier: Boolean,
    val volteAvailable: Boolean,
    val vonrEnabled: Boolean,
    val vonrOnByDefault: Boolean,
    val wfcAvailable: Boolean,
    val wfcDefaultMode: Int?,
    val callComposerSupported: Boolean,
    val businessCallComposerSupported: Boolean,
    val rcsConfigUrl: String?,
    val useAcsForRcs: Boolean,
    val satelliteAttachSupported: Boolean,
    val satelliteEntitlementSupported: Boolean,
    val rawKeysCount: Int,
    val errorMessage: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Snapshot of [android.service.carrier.CarrierService],
 * [android.service.carrier.CarrierMessagingClientService],
 * [android.service.carrier.CarrierIdentifier], and
 * [android.telephony.ims.stub.ImsRegistrationImplBase] capabilities.
 */
data class CarrierAndImsSnapshot(
    val carrierServiceInterface: String,
    val carrierIdentifierSummary: String,
    val carrierMessagingClientSupported: Boolean,
    val imsRegistrationTechsSummary: String,
    val hasCarrierPrivileges: Boolean,
    val simCarrierId: Int,
)

/**
 * Event emitted when carrier configuration changes on API 34+.
 */
data class CarrierConfigChangeEvent(
    val slotIndex: Int,
    val subId: Int,
    val carrierId: Int,
    val specificCarrierId: Int,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Metadata for an individual UICC / eUICC card from TelephonyManager.getUiccCardsInfo() (API 29+).
 */
data class UiccCardMetadata(
    val cardId: Int,
    val slotIndex: Int,
    val physicalSlotIndex: Int,
    val isEuicc: Boolean,
    val isRemovable: Boolean,
    val isMultipleEnabledProfilesSupported: Boolean,
    val eid: String?
)

/**
 * Snapshot of eUICC (eSIM) hardware and profile manager status.
 */
data class EuiccStatusSnapshot(
    val isEnabled: Boolean,
    val eid: String?,
    val osVersion: String?,
    val availableMemoryBytes: Long?,
    val isOtaUpdatable: Boolean,
    val cardId: Int? = null,
    val uiccCards: List<UiccCardMetadata> = emptyList(),
    val errorMessage: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Snapshot of [android.service.carrier.CarrierService],
 * [android.service.carrier.CarrierMessagingClientService],
 * [android.service.carrier.CarrierIdentifier], and
 * [android.telephony.ims.stub.ImsRegistrationImplBase] capabilities.
 */
data class CarrierAndImsSnapshot(
    val carrierServiceInterface: String,
    val carrierIdentifierSummary: String,
    val carrierMessagingClientSupported: Boolean,
    val imsRegistrationTechsSummary: String,
    val hasCarrierPrivileges: Boolean,
    val simCarrierId: Int,
)

/**
 * Result of transmitting an APDU command over a SIM logical channel.
 */
data class SimApduResult(
    val channelId: Int,
    val responseHex: String,
    val payloadHex: String,
    val statusWord1: Int,
    val statusWord2: Int,
    val statusWordHex: String,
    val isSuccess: Boolean
)

/**
 * Result of opening a SIM logical channel.
 */
data class SimLogicalChannelOpenResult(
    val channelId: Int,
    val status: Int,
    val selectResponseHex: String?
)

/**
 * Result of a USSD request sent via TelephonyManager.sendUssdRequest (API 26+).
 */
sealed interface UssdResponse {
    data class Success(
        val request: String,
        val response: String
    ) : UssdResponse

    data class Failure(
        val request: String,
        val failureCode: Int,
        val message: String
    ) : UssdResponse
}

/**
 * Status of an active or completed cellular network scan.
 */
enum class NetworkScanStatus {
    SCANNING,
    RESULTS_RECEIVED,
    COMPLETED,
    ERROR,
    UNAVAILABLE
}

/**
 * Simplified cell information discovered during a network scan.
 */
data class ScannedCellInfo(
    val radioType: String,
    val mcc: String?,
    val mnc: String?,
    val operatorAlphaLong: String?,
    val signalStrengthDbm: Int?,
    val isRegistered: Boolean
)

/**
 * Snapshot emitted during a TelephonyManager.requestNetworkScan session (API 28+).
 */
data class NetworkScanSnapshot(
    val status: NetworkScanStatus,
    val cells: List<ScannedCellInfo> = emptyList(),
    val errorCode: Int? = null,
    val errorMessage: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Snapshot of [android.service.carrier.CarrierService],
 * [android.service.carrier.CarrierMessagingClientService],
 * [android.service.carrier.CarrierIdentifier], and
 * [android.telephony.ims.stub.ImsRegistrationImplBase] capabilities.
 */
data class CarrierAndImsSnapshot(
    val carrierServiceInterface: String,
    val carrierIdentifierSummary: String,
    val carrierMessagingClientSupported: Boolean,
    val imsRegistrationTechsSummary: String,
    val hasCarrierPrivileges: Boolean,
    val simCarrierId: Int,
)

/**
 * Handover type for carrier roaming NTN emergency calls to satellite.
 */
enum class SatelliteEmergencyHandoverType(val rawValue: Int) {
    UNKNOWN(-1),
    SOS(1),
    T911(2);

    companion object {
        fun fromRaw(value: Int?): SatelliteEmergencyHandoverType = when (value) {
            1 -> SOS
            2 -> T911
            else -> UNKNOWN
        }
    }
}

/**
 * Preview of a parsed [android.telephony.euicc.DownloadableSubscription] built from an LPA activation code.
 */
data class DownloadableSubscriptionPreview(
    val encodedActivationCode: String?,
    val confirmationCode: String?,
    val isValid: Boolean,
    val errorMessage: String? = null
)

/**
 * Snapshot of Satellite / Non-Terrestrial Network (NTN) carrier config & modem capabilities.
 */
data class SatelliteNtnSnapshot(
    val subId: Int,
    val isApi35Supported: Boolean,
    val isApi36Supported: Boolean,
    val isSatelliteManagerAvailable: Boolean = false,
    val satelliteAttachSupported: Boolean,
    val satelliteEntitlementSupported: Boolean,
    val satelliteRoamingP2pSmsSupported: Boolean,
    val emergencyCallHandoverType: SatelliteEmergencyHandoverType,
    val isCurrentlyUsingNonTerrestrialNetwork: Boolean,
    val signalLevel: Int?,
    val errorMessage: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Snapshot of [android.service.carrier.CarrierService],
 * [android.service.carrier.CarrierMessagingClientService],
 * [android.service.carrier.CarrierIdentifier], and
 * [android.telephony.ims.stub.ImsRegistrationImplBase] capabilities.
 */
data class CarrierAndImsSnapshot(
    val carrierServiceInterface: String,
    val carrierIdentifierSummary: String,
    val carrierMessagingClientSupported: Boolean,
    val imsRegistrationTechsSummary: String,
    val hasCarrierPrivileges: Boolean,
    val simCarrierId: Int,
)
