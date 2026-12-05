package com.example.droidsample.ui.telephonypro

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.droidsample.telephonypro.CarrierConfigDeepInspector
import com.example.droidsample.telephonypro.MbmsAndEmergencyLab
import com.example.droidsample.telephonypro.SatelliteNtnCapabilityChecker
import com.example.droidsample.telephonypro.SimApduChannelLab

private val REQUIRED_TELEPHONY_PERMISSIONS = arrayOf(
    Manifest.permission.READ_PHONE_STATE,
    Manifest.permission.CALL_PHONE,
    Manifest.permission.ACCESS_FINE_LOCATION
)

/** Top-level Telephony Pro screen managing permissions and hosting carrier config, SIM/APDU, eUICC, and satellite tabs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelephonyProScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appContext = context.applicationContext

    val carrierConfigInspector = remember(appContext) { CarrierConfigDeepInspector(appContext) }
    val simApduChannelLab = remember(appContext) { SimApduChannelLab(appContext) }
    val satelliteNtnChecker = remember(appContext) { SatelliteNtnCapabilityChecker(appContext) }
    val mbmsAndEmergencyLab = remember(appContext) { MbmsAndEmergencyLab(appContext) }

    var missingPermissions by remember {
        mutableStateOf(
            REQUIRED_TELEPHONY_PERMISSIONS.filter { perm ->
                ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        missingPermissions = REQUIRED_TELEPHONY_PERMISSIONS.filter { perm ->
            results[perm] != true &&
                ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
        }
    }

    val tabs = listOf(
        "CarrierConfig",
        "eSIM / eUICC",
        "APDU / USSD / Scan",
        "Satellite NTN",
        "MBMS / Emergency"
    )
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Telephony Pro Lab") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (missingPermissions.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Missing: ${missingPermissions.joinToString { it.substringAfterLast('.') }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { permissionLauncher.launch(missingPermissions.toTypedArray()) }
                        ) {
                            Text("Grant")
                        }
                    }
                }
            }

            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 12.dp
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(title) }
                    )
                }
            }

            when (selectedTabIndex) {
                0 -> CarrierConfigAuditTab(
                    inspector = carrierConfigInspector,
                    modifier = Modifier.weight(1f)
                )
                1 -> EuiccManagerTab(
                    modifier = Modifier.weight(1f)
                )
                2 -> SimApduUssdScanTab(
                    lab = simApduChannelLab,
                    modifier = Modifier.weight(1f)
                )
                3 -> SatelliteNtnTab(
                    checker = satelliteNtnChecker,
                    modifier = Modifier.weight(1f)
                )
                4 -> MbmsEmergencyTab(
                    lab = mbmsAndEmergencyLab,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
