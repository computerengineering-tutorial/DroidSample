package com.example.droidsample

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Root navigation destinations representing the 32 native Android capability domains
 * plus the master Home catalog dashboard.
 */
@Serializable
sealed interface AppNavKey : NavKey

/**
 * Root home dashboard showcasing the feature catalog, metrics strip, and search.
 */
@Serializable
data object HomeNavKey : AppNavKey

/**
 * Legacy alias for initial project scaffold compatibility.
 */
typealias Main = HomeNavKey

/**
 * Module 01: Camera Lab (CameraX, Camera2, Camera1, NDK Bridge, Hardware Intents)
 */
@Serializable
data object CameraNavKey : AppNavKey

/**
 * Module 02: Audio Studio (PCM Recording, Routing, Effects DSP, Hardware Mics)
 */
@Serializable
data object AudioNavKey : AppNavKey

/**
 * Module 03: Video & Media Pipeline (MediaCodec, MediaMuxer, Screen Recording, Playback)
 */
@Serializable
data object MediaNavKey : AppNavKey

/**
 * Module 04: Telephony & Multi-SIM (Cellular Subscriptions, Cell Scanner, Carrier Config)
 */
@Serializable
data object TelephonyNavKey : AppNavKey

/**
 * Module 05: Calling & Telecom (TelecomManager, ConnectionService, Call Screening, Call Logs)
 */
@Serializable
data object CallingNavKey : AppNavKey

/**
 * Module 06: SMS & Messaging (SmsManager, Default SMS Role, Retriever, ContentProvider)
 */
@Serializable
data object SmsNavKey : AppNavKey

/**
 * Module 07: Location, GPS & GNSS (LocationManager, Raw GNSS, Geofencing, Geocoding)
 */
@Serializable
data object LocationNavKey : AppNavKey

/**
 * Module 08: Sensor Suite (Motion, Environmental, Position, Health, DSP Filters)
 */
@Serializable
data object SensorsNavKey : AppNavKey

/**
 * Module 09: Connectivity (BLE Scanner, GATT Server/Client, Bluetooth Classic, USB Host)
 */
@Serializable
data object ConnectivityNavKey : AppNavKey

/**
 * Module 10: Network & Wi-Fi (ConnectivityManager, Wi-Fi Info, TrafficStats, Diagnostics)
 */
@Serializable
data object NetworkNavKey : AppNavKey

/**
 * Module 11: System Events & Notifications (Battery, Doze, Foreground Services, Alarms, WorkManager)
 */
@Serializable
data object SystemNavKey : AppNavKey

/**
 * Module 12: Storage, Security & Test Runner (SAF, MediaStore, Biometrics, KeyStore, Diagnostic Suite)
 */
@Serializable
data object StorageSecurityNavKey : AppNavKey

/**
 * Module 13: NFC & Host Card Emulation (NfcAdapter, NDEF Reader/Writer, HCE APDU)
 */
@Serializable
data object NfcHceNavKey : AppNavKey

/**
 * Module 14: Local Network & Proximity (NSD, Wi-Fi Direct, Wi-Fi Aware, Wi-Fi RTT, UWB)
 */
@Serializable
data object LocalNetNavKey : AppNavKey

/**
 * Module 15: BLE Pro & LE Audio (BLE 5.0 Extended Adv, CompanionDevice, LE Audio, MIDI)
 */
@Serializable
data object BleProNavKey : AppNavKey

/**
 * Module 16: Audio Pro & Spatializer (Spatializer, Head Tracking, AudioFocus, MIDI, Oboe/AAudio)
 */
@Serializable
data object AudioProNavKey : AppNavKey

/**
 * Module 17: GNSS Pro & Activity Recognition (Raw GNSS Measurements, Navigation Msg, Fused/Activity)
 */
@Serializable
data object GnssProNavKey : AppNavKey

/**
 * Module 18: Camera Pro & ML Kit (Ultra HDR, Night Extension, Barcode, Face, Text Recognition)
 */
@Serializable
data object CameraProNavKey : AppNavKey

/**
 * Module 19: Media3 Lab & Transformer (ExoPlayer, MediaSession, Transformer Transcoding, HDR)
 */
@Serializable
data object Media3LabNavKey : AppNavKey

/**
 * Module 20: Storage Pro & Photo Picker (Photo Picker, App-Specific Quotas, MediaStore Scoped)
 */
@Serializable
data object StorageProNavKey : AppNavKey

/**
 * Module 21: Security & Keystore Pro (StrongBox, Attestation, EncryptedFile, Biometric CryptoObject)
 */
@Serializable
data object SecurityKeystoreNavKey : AppNavKey

/**
 * Module 22: Identity & Passkeys (Credential Manager, FIDO2 Passkeys, Autofill, Play Integrity)
 */
@Serializable
data object IdentityPasskeysNavKey : AppNavKey

/**
 * Module 23: Persistence & Room (Room Database, DataStore Proto/Preferences, WorkManager Sync)
 */
@Serializable
data object PersistenceRoomNavKey : AppNavKey

/**
 * Module 24: Telephony Pro & eSIM (EuiccManager, 5G NR Slice, CallRedirection, VoIP Telecom)
 */
@Serializable
data object TelephonyProNavKey : AppNavKey

/**
 * Module 25: System Pro & Profiling (ProfilingManager, AppExitInfo, Thermal, StrictMode, AppOps)
 */
@Serializable
data object SystemProNavKey : AppNavKey

/**
 * Module 26: Display & Foldables (WindowInfoTracker, Hinge Angle, HDR Capabilities, Refresh Rate)
 */
@Serializable
data object DisplayFoldablesNavKey : AppNavKey

/**
 * Module 27: Graphics & AGSL Shaders (RuntimeShader AGSL, RenderEffect Blur, Vulkan/GPU Info)
 */
@Serializable
data object GraphicsAgslNavKey : AppNavKey

/**
 * Module 28: Input, Stylus & Haptics (MotionPrediction, VibrationEffect Composition, Game Controller)
 */
@Serializable
data object InputHapticsNavKey : AppNavKey

/**
 * Module 29: Surfaces, PiP & Widgets (Picture-in-Picture, Glance AppWidget, Bubbles, AppShortcuts)
 */
@Serializable
data object SurfacesWidgetNavKey : AppNavKey

/**
 * Module 30: Documents, PDF & WebView (PdfRenderer, PrintManager, WebView/CustomTabs, ShareSheet)
 */
@Serializable
data object DocumentsWebNavKey : AppNavKey

/**
 * Module 31: Android 16 & Health Connect (Health Connect Records, Predictive Back, Live Updates)
 */
@Serializable
data object Platform36HealthNavKey : AppNavKey

/**
 * Module 32: Device DNA Diagnostics (Hardware/OS Snapshot, JSON & Markdown Export)
 */
@Serializable
data object DeviceDnaNavKey : AppNavKey

/**
 * Module 33: Unified Ranging Lab (API 36 UWB, BLE CS, BLE RSSI, Wi-Fi NAN RTT)
 */
@Serializable
data object RangingLabNavKey : AppNavKey

/**
 * Module 34: AppSearch, AppFunctions & ContentCapture
 */
@Serializable
data object AppSearchAiNavKey : AppNavKey

/**
 * Module 35: Speech Recognition, TTS & MediaSession
 */
@Serializable
data object SpeechMediaSessionNavKey : AppNavKey

/**
 * Module 36: Enterprise DevicePolicy, Backup & IMS Telephony
 */
@Serializable
data object EnterpriseBackupImsNavKey : AppNavKey
