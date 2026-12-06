package com.example.droidsample.ui.telephonypro

import android.Manifest
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.telephonypro.CarrierConfigDeepInspector
import com.example.droidsample.telephonypro.MbmsAndEmergencyLab
import com.example.droidsample.telephonypro.SatelliteNtnCapabilityChecker
import com.example.droidsample.telephonypro.SimApduChannelLab
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.rememberLabPermissionState

private val REQUIRED_TELEPHONY_PERMISSIONS = listOf(
    Manifest.permission.READ_PHONE_STATE,
    Manifest.permission.CALL_PHONE,
    Manifest.permission.ACCESS_FINE_LOCATION,
)

private val TELEPHONY_PRO_TABS = listOf(
    LabTab("CarrierConfig"),
    LabTab("eSIM / eUICC"),
    LabTab("APDU / USSD / Scan"),
    LabTab("Satellite NTN"),
    LabTab("MBMS / Emergency"),
)

/**
 * Top-level Telephony Pro screen managing permissions and hosting carrier config,
 * eUICC, SIM/APDU, satellite NTN, and MBMS/emergency diagnostic tabs.
 */
@Composable
fun TelephonyProScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val appContext = LocalContext.current.applicationContext
    val carrierConfigInspector = remember(appContext) { CarrierConfigDeepInspector(appContext) }
    val simApduChannelLab = remember(appContext) { SimApduChannelLab(appContext) }
    val satelliteNtnChecker = remember(appContext) { SatelliteNtnCapabilityChecker(appContext) }
    val mbmsAndEmergencyLab = remember(appContext) { MbmsAndEmergencyLab(appContext) }
    val permissionState = rememberLabPermissionState(REQUIRED_TELEPHONY_PERMISSIONS)
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }

    DroidLabScaffold(
        title = "Telephony Pro Lab",
        subtitle = "CarrierConfig, eUICC, APDU, Satellite NTN & MBMS",
        onBack = onBack,
        modifier = modifier,
        tabs = TELEPHONY_PRO_TABS,
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        topBanner = {
            LabPermissionBanner(
                state = permissionState,
                title = "Missing Telephony Permissions",
                description = "Missing: ${permissionState.missingPermissions.joinToString { it.substringAfterLast('.') }}",
                optional = true,
            )
        },
    ) {
        when (selectedTabIndex) {
            0 -> CarrierConfigAuditTab(inspector = carrierConfigInspector, modifier = Modifier.fillMaxSize())
            1 -> EuiccManagerTab(modifier = Modifier.fillMaxSize())
            2 -> SimApduUssdScanTab(lab = simApduChannelLab, modifier = Modifier.fillMaxSize())
            3 -> SatelliteNtnTab(checker = satelliteNtnChecker, modifier = Modifier.fillMaxSize())
            4 -> MbmsEmergencyTab(lab = mbmsAndEmergencyLab, modifier = Modifier.fillMaxSize())
        }
    }
}
