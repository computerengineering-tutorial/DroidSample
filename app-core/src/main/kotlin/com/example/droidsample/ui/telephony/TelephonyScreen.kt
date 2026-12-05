package com.example.droidsample.ui.telephony

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.example.droidsample.telephony.CellInfoScanner
import com.example.droidsample.telephony.CellScanResult
import com.example.droidsample.telephony.CellularNetworkManager
import com.example.droidsample.telephony.CellularSignalInfo
import com.example.droidsample.telephony.PhoneNumberHelper
import com.example.droidsample.telephony.RestrictedTelephonyAuditor
import com.example.droidsample.telephony.SimSubscriptionData
import com.example.droidsample.telephony.SubscriptionInfoManager
import com.example.droidsample.telephony.SubscriptionsState
import com.example.droidsample.telephony.TelephonyCapabilitiesInspector
import com.example.droidsample.telephony.TelephonyExtendedApiManager
import com.example.droidsample.telephony.TelephonySecurityReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tabs available in [TelephonyScreen] for inspecting SIMs, cellular signal, phone numbers, and security audits.
 */
enum class TelephonyTab(val title: String) {
    SIM_CARDS("SIM Cards"),
    CELLULAR_SIGNAL("Signal"),
    PHONE_NUMBER("Numbers"),
    CAPABILITIES("Modem"),
    EXTENDED_APIS("APIs"),
    SECURITY_AUDIT("Security")
}

/**
 * Top-level tabbed screen for inspecting SIM subscriptions, cellular signal and cell towers, phone number formatting, and telephony security audits.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelephonyScreen(
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // Instantiate Managers
    val subscriptionManager = remember { SubscriptionInfoManager(context) }
    val networkManager = remember { CellularNetworkManager(context) }
    val cellScanner = remember { CellInfoScanner(context) }
    val auditor = remember { RestrictedTelephonyAuditor(context) }
    val capabilitiesInspector = remember { TelephonyCapabilitiesInspector(context) }
    val extendedApiManager = remember { TelephonyExtendedApiManager(context) }

    // State bindings
    var subscriptionsState by remember { mutableStateOf(subscriptionManager.getSubscriptionsState()) }
    var opportunisticSubscriptions by remember { mutableStateOf<List<SimSubscriptionData>>(emptyList()) }
    var accessibleSubscriptions by remember { mutableStateOf(subscriptionManager.getAccessibleSubscriptions()) }
    var hasPhoneStatePermission by remember { mutableStateOf(subscriptionManager.hasReadPhoneStatePermission()) }
    var hasPhoneNumbersPermission by remember { mutableStateOf(subscriptionManager.hasReadPhoneNumbersPermission()) }
    var signalInfo by remember { mutableStateOf(networkManager.getCurrentSignalInfo()) }
    var cellScanResult by remember { mutableStateOf(CellScanResult()) }
    var isScanningTowers by remember { mutableStateOf(false) }
    var securityReport by remember { mutableStateOf(auditor.auditRestrictedIdentifiers()) }

    var selectedTabIndex by remember { mutableIntStateOf(TelephonyTab.SIM_CARDS.ordinal) }

    // Detected device phone number & country ISO
    val detectedCountryIso = remember { PhoneNumberHelper.detectDeviceCountryIso(context) }
    val defaultSubId = subscriptionsState.activeSubscriptions.firstOrNull()?.subscriptionId
    val deviceLine1 = remember(subscriptionsState) {
        PhoneNumberHelper.getLine1Number(context, defaultSubId)
    }

    // Capabilities Inspector state
    var capabilitiesSnapshot by remember {
        mutableStateOf(capabilitiesInspector.inspectCapabilities(defaultSubId))
    }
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
        slotModemStates = (0 until snap.activeModemCount.coerceAtLeast(1)).associateWith { slot ->
            capabilitiesInspector.isModemEnabledForSlot(slot)
        }
        capabilitiesInspector.queryCarrierRestrictionStatus { status ->
            carrierRestrictionStatus = status
        }
    }

    fun refreshSubscriptions() {
        subscriptionsState = subscriptionManager.getSubscriptionsState()
        accessibleSubscriptions = subscriptionManager.getAccessibleSubscriptions()
        hasPhoneStatePermission = subscriptionManager.hasReadPhoneStatePermission()
        hasPhoneNumbersPermission = subscriptionManager.hasReadPhoneNumbersPermission()
    }

    val subscriptionDetailsById = remember(subscriptionsState, opportunisticSubscriptions, accessibleSubscriptions) {
        val allSubs = subscriptionsState.activeSubscriptions + opportunisticSubscriptions + accessibleSubscriptions
        allSubs.distinctBy { it.subscriptionId }.associate { sim ->
            val subId = sim.subscriptionId
            val resolvedSlot = subscriptionManager.getSlotIndexForSubscription(subId)
            val slotSubIds = if (resolvedSlot >= 0) {
                subscriptionManager.getSubscriptionIdsForSlot(resolvedSlot)
            } else {
                emptyList()
            }
            subId to SimSubscriptionDetails(
                isActive = subscriptionManager.isSubscriptionActive(subId),
                isValidAndUsable = subscriptionManager.isSubscriptionIdValidAndUsable(subId),
                resolvedSlotIndex = resolvedSlot,
                slotSubscriptionIds = slotSubIds,
                plans = subscriptionManager.getSubscriptionPlansForId(subId)
            )
        }
    }

    // Permission launcher for Telephony & Location permissions
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        refreshSubscriptions()
        signalInfo = networkManager.getCurrentSignalInfo()
        securityReport = auditor.auditRestrictedIdentifiers()
        refreshCapabilities(subscriptionsState.activeSubscriptions.firstOrNull()?.subscriptionId)

        // Scan towers after permission granted
        coroutineScope.launch {
            isScanningTowers = true
            cellScanResult = withContext(Dispatchers.IO) { cellScanner.scanCellTowers() }
            isScanningTowers = false
        }
    }

    // Subscribe to reactive flows
    LaunchedEffect(Unit) {
        launch {
            subscriptionManager.subscriptionsFlow().collect { state ->
                subscriptionsState = state
                accessibleSubscriptions = subscriptionManager.getAccessibleSubscriptions()
                hasPhoneStatePermission = subscriptionManager.hasReadPhoneStatePermission()
                hasPhoneNumbersPermission = subscriptionManager.hasReadPhoneNumbersPermission()
            }
        }
        launch {
            subscriptionManager.opportunisticSubscriptionsFlow().collect { list ->
                opportunisticSubscriptions = list
            }
        }
        launch {
            networkManager.cellularSignalFlow().collect { info ->
                signalInfo = info
            }
        }
        launch {
            refreshCapabilities(defaultSubId)
        }
        // Initial scan of cell towers in background
        launch {
            isScanningTowers = true
            cellScanResult = withContext(Dispatchers.IO) { cellScanner.scanCellTowers() }
            isScanningTowers = false
        }
    }

    LaunchedEffect(defaultSubId) {
        refreshCapabilities(defaultSubId)
    }

    fun requestAllTelephonyPermissions() {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.READ_PHONE_NUMBERS,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Telephony & SIM Cards",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Tab Header Row
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                TelephonyTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = {
                            Text(
                                text = tab.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        icon = {
                            when (tab) {
                                TelephonyTab.SIM_CARDS -> Icon(Icons.Default.SimCard, contentDescription = null)
                                TelephonyTab.CELLULAR_SIGNAL -> Icon(Icons.Default.SignalCellularAlt, contentDescription = null)
                                TelephonyTab.PHONE_NUMBER -> Icon(Icons.Default.Phone, contentDescription = null)
                                TelephonyTab.CAPABILITIES -> Icon(Icons.Default.Info, contentDescription = null)
                                TelephonyTab.EXTENDED_APIS -> Icon(Icons.Default.Settings, contentDescription = null)
                                TelephonyTab.SECURITY_AUDIT -> Icon(Icons.Default.Security, contentDescription = null)
                            }
                        }
                    )
                }
            }

            // Tab Content Body
            Box(modifier = Modifier.fillMaxSize()) {
                when (TelephonyTab.entries[selectedTabIndex]) {
                    TelephonyTab.SIM_CARDS -> {
                        SimCardsView(
                            subscriptionsState = subscriptionsState,
                            onRefresh = { refreshSubscriptions() },
                            onRequestPermission = ::requestAllTelephonyPermissions,
                            opportunisticSubscriptions = opportunisticSubscriptions,
                            accessibleSubscriptions = accessibleSubscriptions,
                            hasPhoneStatePermission = hasPhoneStatePermission,
                            hasPhoneNumbersPermission = hasPhoneNumbersPermission,
                            subscriptionDetailsById = subscriptionDetailsById
                        )
                    }
                    TelephonyTab.CELLULAR_SIGNAL -> {
                        CellularSignalView(
                            signalInfo = signalInfo,
                            scanResult = cellScanResult,
                            isScanning = isScanningTowers,
                            onScanTowers = {
                                coroutineScope.launch {
                                    isScanningTowers = true
                                    cellScanResult = withContext(Dispatchers.IO) { cellScanner.scanCellTowers() }
                                    isScanningTowers = false
                                }
                            },
                            onRequestLocationPermission = ::requestAllTelephonyPermissions
                        )
                    }
                    TelephonyTab.PHONE_NUMBER -> {
                        PhoneNumberView(
                            deviceLine1Number = deviceLine1,
                            detectedCountryIso = detectedCountryIso
                        )
                    }
                    TelephonyTab.CAPABILITIES -> {
                        TelephonyCapabilitiesView(
                            snapshot = capabilitiesSnapshot,
                            hasTelephonyHardware = hasTelephonyHardware,
                            hasReadPhoneStatePermission = hasInspectorPhoneStatePerm,
                            slotModemStates = slotModemStates,
                            carrierRestrictionStatus = carrierRestrictionStatus,
                            subscriptionScopedOperator = subscriptionScopedOperator,
                            onRefresh = { refreshCapabilities(defaultSubId) }
                        )
                    }
                    TelephonyTab.EXTENDED_APIS -> {
                        TelephonyExtendedApiView(
                            manager = extendedApiManager,
                            defaultSubId = defaultSubId ?: -1
                        )
                    }
                    TelephonyTab.SECURITY_AUDIT -> {
                        TelephonySecurityView(
                            securityReport = securityReport,
                            onRerunAudit = {
                                securityReport = auditor.auditRestrictedIdentifiers()
                            }
                        )
                    }
                }
            }
        }
    }
}
