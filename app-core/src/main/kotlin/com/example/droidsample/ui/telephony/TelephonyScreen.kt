package com.example.droidsample.ui.telephony

import android.Manifest
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.telephony.CellInfoScanner
import com.example.droidsample.telephony.CellScanResult
import com.example.droidsample.telephony.CellularNetworkManager
import com.example.droidsample.telephony.PhoneNumberHelper
import com.example.droidsample.telephony.RestrictedTelephonyAuditor
import com.example.droidsample.telephony.SimSubscriptionData
import com.example.droidsample.telephony.SubscriptionInfoManager
import com.example.droidsample.telephony.TelephonyCapabilitiesInspector
import com.example.droidsample.telephony.TelephonyExtendedApiManager
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.rememberLabPermissionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val TELEPHONY_PERMISSIONS = listOf(
    Manifest.permission.READ_PHONE_STATE,
    Manifest.permission.READ_PHONE_NUMBERS,
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

/**
 * Tabs available in [TelephonyScreen] for inspecting SIMs, cellular signal, phone numbers, and security audits.
 */
enum class TelephonyTab(val title: String, val icon: ImageVector) {
    /** Active, opportunistic, and accessible eSIM subscription inspection. */
    SIM_CARDS("SIM Cards", Icons.Default.SimCard),

    /** Real-time cellular signal metrics and nearby cell tower scan. */
    CELLULAR_SIGNAL("Signal", Icons.Default.SignalCellularAlt),

    /** Line 1 phone number, formatting, and equality tools. */
    PHONE_NUMBER("Numbers", Icons.Default.Phone),

    /** Modem, radio, SIM slot, and carrier capabilities. */
    CAPABILITIES("Modem", Icons.Default.Info),

    /** Interactive extended TelephonyManager API diagnostics. */
    EXTENDED_APIS("APIs", Icons.Default.Settings),

    /** Restricted telephony identifier security audit. */
    SECURITY_AUDIT("Security", Icons.Default.Security),
}

/**
 * Top-level tabbed screen for inspecting SIM subscriptions, cellular signal and cell towers,
 * phone number formatting, modem capabilities, extended APIs, and telephony security audits.
 */
@Composable
fun TelephonyScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val subscriptionManager = remember { SubscriptionInfoManager(context) }
    val networkManager = remember { CellularNetworkManager(context) }
    val cellScanner = remember { CellInfoScanner(context) }
    val auditor = remember { RestrictedTelephonyAuditor(context) }
    val capabilitiesInspector = remember { TelephonyCapabilitiesInspector(context) }
    val extendedApiManager = remember { TelephonyExtendedApiManager(context) }

    var subscriptionsState by remember { mutableStateOf(subscriptionManager.getSubscriptionsState()) }
    var opportunisticSubscriptions by remember { mutableStateOf<List<SimSubscriptionData>>(emptyList()) }
    var accessibleSubscriptions by remember { mutableStateOf(subscriptionManager.getAccessibleSubscriptions()) }
    var hasPhoneStatePermission by remember { mutableStateOf(subscriptionManager.hasReadPhoneStatePermission()) }
    var hasPhoneNumbersPermission by remember { mutableStateOf(subscriptionManager.hasReadPhoneNumbersPermission()) }
    var signalInfo by remember { mutableStateOf(networkManager.getCurrentSignalInfo()) }
    var cellScanResult by remember { mutableStateOf(CellScanResult()) }
    var isScanningTowers by remember { mutableStateOf(false) }
    var securityReport by remember { mutableStateOf(auditor.auditRestrictedIdentifiers()) }
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(TelephonyTab.SIM_CARDS.ordinal) }

    val detectedCountryIso = remember { PhoneNumberHelper.detectDeviceCountryIso(context) }
    val defaultSubId = subscriptionsState.activeSubscriptions.firstOrNull()?.subscriptionId
    val deviceLine1 = remember(subscriptionsState) { PhoneNumberHelper.getLine1Number(context, defaultSubId) }

    var capabilitiesSnapshot by remember { mutableStateOf(capabilitiesInspector.inspectCapabilities(defaultSubId)) }
    var hasTelephonyHardware by remember { mutableStateOf(capabilitiesInspector.hasTelephonyHardware()) }
    var hasInspectorPhoneStatePerm by remember { mutableStateOf(capabilitiesInspector.hasReadPhoneStatePermission()) }
    var carrierRestrictionStatus by remember { mutableStateOf("Checking...") }
    var subscriptionScopedOperator by remember { mutableStateOf<String?>(null) }
    var slotModemStates by remember { mutableStateOf<Map<Int, Boolean>>(emptyMap()) }

    fun refreshCapabilities(subId: Int?) {
        val snap = capabilitiesInspector.inspectCapabilities(subId)
        capabilitiesSnapshot = snap
        hasTelephonyHardware = capabilitiesInspector.hasTelephonyHardware()
        hasInspectorPhoneStatePerm = capabilitiesInspector.hasReadPhoneStatePermission()
        val scopedTm = subId?.let { capabilitiesInspector.forSubscription(it) }
        subscriptionScopedOperator = scopedTm?.simOperatorName?.takeIf { it.isNotBlank() }
            ?: scopedTm?.networkOperatorName?.takeIf { it.isNotBlank() }
        slotModemStates = (0 until snap.activeModemCount.coerceAtLeast(1)).associateWith {
            capabilitiesInspector.isModemEnabledForSlot(it)
        }
        capabilitiesInspector.queryCarrierRestrictionStatus { carrierRestrictionStatus = it }
    }

    fun refreshSubscriptions() {
        subscriptionsState = subscriptionManager.getSubscriptionsState()
        accessibleSubscriptions = subscriptionManager.getAccessibleSubscriptions()
        hasPhoneStatePermission = subscriptionManager.hasReadPhoneStatePermission()
        hasPhoneNumbersPermission = subscriptionManager.hasReadPhoneNumbersPermission()
    }

    fun scanTowersAsync() {
        coroutineScope.launch {
            isScanningTowers = true
            cellScanResult = withContext(Dispatchers.IO) { cellScanner.scanCellTowers() }
            isScanningTowers = false
        }
    }

    val permissionState = rememberLabPermissionState(TELEPHONY_PERMISSIONS) {
        refreshSubscriptions()
        signalInfo = networkManager.getCurrentSignalInfo()
        securityReport = auditor.auditRestrictedIdentifiers()
        refreshCapabilities(subscriptionsState.activeSubscriptions.firstOrNull()?.subscriptionId)
        scanTowersAsync()
    }

    val subscriptionDetailsById = remember(subscriptionsState, opportunisticSubscriptions, accessibleSubscriptions) {
        (subscriptionsState.activeSubscriptions + opportunisticSubscriptions + accessibleSubscriptions)
            .distinctBy { it.subscriptionId }
            .associate { sim ->
                val subId = sim.subscriptionId
                val resolvedSlot = subscriptionManager.getSlotIndexForSubscription(subId)
                val slotSubIds = if (resolvedSlot >= 0) subscriptionManager.getSubscriptionIdsForSlot(resolvedSlot) else emptyList()
                subId to SimSubscriptionDetails(
                    isActive = subscriptionManager.isSubscriptionActive(subId),
                    isValidAndUsable = subscriptionManager.isSubscriptionIdValidAndUsable(subId),
                    resolvedSlotIndex = resolvedSlot,
                    slotSubscriptionIds = slotSubIds,
                    plans = subscriptionManager.getSubscriptionPlansForId(subId),
                )
            }
    }

    LaunchedEffect(Unit) {
        launch {
            subscriptionManager.subscriptionsFlow().collect { state ->
                subscriptionsState = state
                accessibleSubscriptions = subscriptionManager.getAccessibleSubscriptions()
                hasPhoneStatePermission = subscriptionManager.hasReadPhoneStatePermission()
                hasPhoneNumbersPermission = subscriptionManager.hasReadPhoneNumbersPermission()
            }
        }
        launch { subscriptionManager.opportunisticSubscriptionsFlow().collect { opportunisticSubscriptions = it } }
        launch { networkManager.cellularSignalFlow().collect { signalInfo = it } }
        launch { refreshCapabilities(defaultSubId) }
        launch { scanTowersAsync() }
    }

    LaunchedEffect(defaultSubId) { refreshCapabilities(defaultSubId) }

    DroidLabScaffold(
        title = "Telephony & SIM Cards",
        subtitle = "SIM Subscriptions, Signal, Numbers, Modem & Security",
        onBack = onBack,
        modifier = modifier,
        tabs = TelephonyTab.entries.map { LabTab(it.title, it.icon) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        topBanner = {
            LabPermissionBanner(
                state = permissionState,
                title = "Telephony & Location Permissions",
                description = "Missing: ${permissionState.missingPermissions.joinToString { it.substringAfterLast('.') }}",
                optional = true,
            )
        },
    ) {
        when (TelephonyTab.entries[selectedTabIndex]) {
            TelephonyTab.SIM_CARDS -> SimCardsView(
                subscriptionsState = subscriptionsState,
                onRefresh = ::refreshSubscriptions,
                onRequestPermission = { permissionState.launchRequest() },
                opportunisticSubscriptions = opportunisticSubscriptions,
                accessibleSubscriptions = accessibleSubscriptions,
                hasPhoneStatePermission = hasPhoneStatePermission,
                hasPhoneNumbersPermission = hasPhoneNumbersPermission,
                subscriptionDetailsById = subscriptionDetailsById,
                modifier = Modifier.fillMaxSize(),
            )
            TelephonyTab.CELLULAR_SIGNAL -> CellularSignalView(
                signalInfo = signalInfo,
                scanResult = cellScanResult,
                isScanning = isScanningTowers,
                onScanTowers = ::scanTowersAsync,
                onRequestLocationPermission = { permissionState.launchRequest() },
                modifier = Modifier.fillMaxSize(),
            )
            TelephonyTab.PHONE_NUMBER -> PhoneNumberView(
                deviceLine1Number = deviceLine1,
                detectedCountryIso = detectedCountryIso,
                modifier = Modifier.fillMaxSize(),
            )
            TelephonyTab.CAPABILITIES -> TelephonyCapabilitiesView(
                snapshot = capabilitiesSnapshot,
                hasTelephonyHardware = hasTelephonyHardware,
                hasReadPhoneStatePermission = hasInspectorPhoneStatePerm,
                slotModemStates = slotModemStates,
                carrierRestrictionStatus = carrierRestrictionStatus,
                subscriptionScopedOperator = subscriptionScopedOperator,
                onRefresh = { refreshCapabilities(defaultSubId) },
                modifier = Modifier.fillMaxSize(),
            )
            TelephonyTab.EXTENDED_APIS -> TelephonyExtendedApiView(
                manager = extendedApiManager,
                defaultSubId = defaultSubId ?: -1,
                modifier = Modifier.fillMaxSize(),
            )
            TelephonyTab.SECURITY_AUDIT -> TelephonySecurityView(
                securityReport = securityReport,
                onRerunAudit = { securityReport = auditor.auditRestrictedIdentifiers() },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
