package com.example.droidsample

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.example.droidsample.ui.appsearch.AppSearchAiScreen
import com.example.droidsample.ui.audio.AudioScreen
import com.example.droidsample.ui.audiopro.AudioProScreen
import com.example.droidsample.ui.blepro.BleProScreen
import com.example.droidsample.ui.calling.CallingScreen
import com.example.droidsample.ui.camera.CameraScreen
import com.example.droidsample.ui.camerapro.CameraProScreen
import com.example.droidsample.ui.connectivity.ConnectivityScreen
import com.example.droidsample.ui.diagnostics.DeviceDnaScreen
import com.example.droidsample.ui.display.DisplayFoldablesScreen
import com.example.droidsample.ui.documents.DocumentsWebScreen
import com.example.droidsample.ui.enterprise.EnterpriseBackupImsScreen
import com.example.droidsample.ui.gnsspro.GnssProScreen
import com.example.droidsample.ui.graphics.GraphicsAgslScreen
import com.example.droidsample.ui.home.HomeScreen
import com.example.droidsample.ui.identity.IdentityPasskeysScreen
import com.example.droidsample.ui.input.InputHapticsScreen
import com.example.droidsample.ui.localnet.LocalNetScreen
import com.example.droidsample.ui.location.LocationScreen
import com.example.droidsample.ui.media.MediaScreen
import com.example.droidsample.ui.media3lab.Media3LabScreen
import com.example.droidsample.ui.network.NetworkScreen
import com.example.droidsample.ui.nfc.NfcHceScreen
import com.example.droidsample.ui.persistence.PersistenceRoomScreen
import com.example.droidsample.ui.platform36.Platform36HealthScreen
import com.example.droidsample.ui.ranging.RangingLabScreen
import com.example.droidsample.ui.security.SecurityKeystoreScreen
import com.example.droidsample.ui.sensors.SensorsScreen
import com.example.droidsample.ui.sms.SmsScreen
import com.example.droidsample.ui.speech.SpeechMediaSessionScreen
import com.example.droidsample.ui.storage.StorageSecurityScreen
import com.example.droidsample.ui.storagepro.StorageProScreen
import com.example.droidsample.ui.surfaces.SurfacesWidgetScreen
import com.example.droidsample.ui.system.SystemScreen
import com.example.droidsample.ui.systempro.SystemProScreen
import com.example.droidsample.ui.telephony.TelephonyScreen
import com.example.droidsample.ui.telephonypro.TelephonyProScreen

/**
 * Top-level application navigation router.
 * Connects all 32 native Android capability screens to their respective [NavKey] entries
 * with backstack support via Jetpack Navigation 3.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainNavigation() {
    val backStack = rememberNavBackStack(HomeNavKey)

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryProvider = entryProvider {
            // Master Dashboard
            entry<HomeNavKey> {
                HomeScreen(
                    onNavigate = { destinationKey ->
                        backStack.add(destinationKey)
                    }
                )
            }

            // Module 01: Camera Lab
            entry<CameraNavKey> {
                CameraScreen(
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 02: Audio Studio
            entry<AudioNavKey> {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("Audio Studio") },
                            navigationIcon = {
                                IconButton(onClick = { backStack.removeLastOrNull() }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Navigate Back"
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                titleContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                ) { innerPadding ->
                    AudioScreen(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                }
            }

            // Module 03: Video & Media Pipeline
            entry<MediaNavKey> {
                MediaScreen(
                    onNavigateBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 04: Telephony & Multi-SIM
            entry<TelephonyNavKey> {
                TelephonyScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 05: Calling & Telecom
            entry<CallingNavKey> {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("Calling & Telecom") },
                            navigationIcon = {
                                IconButton(onClick = { backStack.removeLastOrNull() }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Navigate Back"
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                titleContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                ) { innerPadding ->
                    CallingScreen(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                }
            }

            // Module 06: SMS & Messaging
            entry<SmsNavKey> {
                SmsScreen(
                    onNavigateUp = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 07: Location & GNSS
            entry<LocationNavKey> {
                LocationScreen(
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 08: Sensor Suite
            entry<SensorsNavKey> {
                SensorsScreen(
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 09: Bluetooth & USB Connectivity
            entry<ConnectivityNavKey> {
                ConnectivityScreen(
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 10: Network & Wi-Fi
            entry<NetworkNavKey> {
                NetworkScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 11: System Events & Notifications
            entry<SystemNavKey> {
                SystemScreen(
                    onBackClick = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 12: Storage, Security & Test Runner
            entry<StorageSecurityNavKey> {
                StorageSecurityScreen(
                    onNavigateBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 13: NFC & Host Card Emulation
            entry<NfcHceNavKey> {
                NfcHceScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 14: Local Network & Proximity
            entry<LocalNetNavKey> {
                LocalNetScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 15: BLE Pro & LE Audio
            entry<BleProNavKey> {
                BleProScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 16: Audio Pro & Spatializer
            entry<AudioProNavKey> {
                AudioProScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 17: GNSS Pro & Activity Recognition
            entry<GnssProNavKey> {
                GnssProScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 18: Camera Pro & ML Kit
            entry<CameraProNavKey> {
                CameraProScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 19: Media3 Lab & Transformer
            entry<Media3LabNavKey> {
                Media3LabScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 20: Storage Pro & Photo Picker
            entry<StorageProNavKey> {
                StorageProScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 21: Security & Keystore Pro
            entry<SecurityKeystoreNavKey> {
                SecurityKeystoreScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 22: Identity & Passkeys
            entry<IdentityPasskeysNavKey> {
                IdentityPasskeysScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 23: Persistence & Room
            entry<PersistenceRoomNavKey> {
                PersistenceRoomScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 24: Telephony Pro & eSIM
            entry<TelephonyProNavKey> {
                TelephonyProScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 25: System Pro & Profiling
            entry<SystemProNavKey> {
                SystemProScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 26: Display & Foldables
            entry<DisplayFoldablesNavKey> {
                DisplayFoldablesScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 27: Graphics & AGSL Shaders
            entry<GraphicsAgslNavKey> {
                GraphicsAgslScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 28: Input, Stylus & Haptics
            entry<InputHapticsNavKey> {
                InputHapticsScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 29: Surfaces, PiP & Widgets
            entry<SurfacesWidgetNavKey> {
                SurfacesWidgetScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 30: Documents, PDF & WebView
            entry<DocumentsWebNavKey> {
                DocumentsWebScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 31: Android 16 & Health Connect
            entry<Platform36HealthNavKey> {
                Platform36HealthScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 32: Device DNA Diagnostics
            entry<DeviceDnaNavKey> {
                DeviceDnaScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 33: Unified Ranging Lab
            entry<RangingLabNavKey> {
                RangingLabScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 34: AppSearch, AppFunctions & ContentCapture
            entry<AppSearchAiNavKey> {
                AppSearchAiScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 35: Speech Recognition, TTS & MediaSession
            entry<SpeechMediaSessionNavKey> {
                SpeechMediaSessionScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Module 36: Enterprise DevicePolicy, Backup & IMS
            entry<EnterpriseBackupImsNavKey> {
                EnterpriseBackupImsScreen(
                    onBack = { backStack.removeLastOrNull() },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    )
}
