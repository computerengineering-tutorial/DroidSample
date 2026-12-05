package com.example.droidsample.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MotionPhotosOn
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.PermDeviceInformation
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.droidsample.AppNavKey
import com.example.droidsample.AppSearchAiNavKey
import com.example.droidsample.AudioNavKey
import com.example.droidsample.AudioProNavKey
import com.example.droidsample.BleProNavKey
import com.example.droidsample.CallingNavKey
import com.example.droidsample.CameraNavKey
import com.example.droidsample.CameraProNavKey
import com.example.droidsample.ConnectivityNavKey
import com.example.droidsample.DeviceDnaNavKey
import com.example.droidsample.DisplayFoldablesNavKey
import com.example.droidsample.DocumentsWebNavKey
import com.example.droidsample.EnterpriseBackupImsNavKey
import com.example.droidsample.GnssProNavKey
import com.example.droidsample.GraphicsAgslNavKey
import com.example.droidsample.IdentityPasskeysNavKey
import com.example.droidsample.InputHapticsNavKey
import com.example.droidsample.LocalNetNavKey
import com.example.droidsample.LocationNavKey
import com.example.droidsample.Media3LabNavKey
import com.example.droidsample.MediaNavKey
import com.example.droidsample.NetworkNavKey
import com.example.droidsample.NfcHceNavKey
import com.example.droidsample.PersistenceRoomNavKey
import com.example.droidsample.Platform36HealthNavKey
import com.example.droidsample.RangingLabNavKey
import com.example.droidsample.SecurityKeystoreNavKey
import com.example.droidsample.SensorsNavKey
import com.example.droidsample.SmsNavKey
import com.example.droidsample.SpeechMediaSessionNavKey
import com.example.droidsample.StorageProNavKey
import com.example.droidsample.StorageSecurityNavKey
import com.example.droidsample.SurfacesWidgetNavKey
import com.example.droidsample.SystemNavKey
import com.example.droidsample.SystemProNavKey
import com.example.droidsample.TelephonyNavKey
import com.example.droidsample.TelephonyProNavKey

/**
 * High-level category grouping for the 32 Android subsystem domains.
 */
enum class FeatureCategory(val displayName: String, val icon: ImageVector) {
    ALL("All Domains", Icons.Default.Apps),
    HARDWARE("Hardware", Icons.Default.Sensors),
    TELEPHONY_COMMS("Telephony & Comms", Icons.Default.Call),
    CONNECTIVITY("Connectivity", Icons.Default.Wifi),
    SYSTEM_OS("System & OS", Icons.Default.Security)
}

/**
 * Representation of a specific Android SDK or NDK capability.
 */
data class NativeApiItem(
    val name: String,
    val description: String,
    val minApi: Int = 24
)

/**
 * Descriptor defining a feature module within the DroidSample application.
 */
data class ModuleDescriptor(
    val id: String,
    val moduleNumber: Int,
    val name: String,
    val subtitle: String,
    val category: FeatureCategory,
    val description: String,
    val navKey: AppNavKey,
    val icon: ImageVector,
    val keyApis: List<NativeApiItem>
) {
    val apiCount: Int get() = keyApis.size
}

/**
 * Master catalog registry of all 32 modules and native Android APIs.
 */
object FeatureCatalog {

    val modules: List<ModuleDescriptor> = listOf(
        // 01: Camera Lab
        ModuleDescriptor(
            id = "camera",
            moduleNumber = 1,
            name = "Camera Lab",
            subtitle = "CameraX, Camera2 Pro & NDK Imaging",
            category = FeatureCategory.HARDWARE,
            description = "CameraX preview, high-res captures, concurrent cameras, Camera2 manual controls, sensor metadata, and native C++ NDK image processing.",
            navKey = CameraNavKey,
            icon = Icons.Default.CameraAlt,
            keyApis = listOf(
                NativeApiItem("CameraX Preview & ImageCapture", "Modern lifecycle-aware viewfinder and HDR/flash image capture", 24),
                NativeApiItem("CameraX VideoCapture (Recorder)", "Hardware-accelerated MP4 recording with audio sync", 24),
                NativeApiItem("CameraX ImageAnalysis", "Real-time luminance and computer-vision frame analyzer pipeline", 24),
                NativeApiItem("CameraX Vendor Extensions", "OEM-specific Night, Bokeh, Face Retouch, and HDR modes", 30),
                NativeApiItem("CameraX Concurrent Dual Camera", "Simultaneous front & back multi-camera streaming", 30),
                NativeApiItem("Camera2 CameraManager & Device", "Low-level pipeline session configuration and capture requests", 24),
                NativeApiItem("Camera2 Characteristics Inspector", "Sensor optical stabilization, lens apertures, and active arrays", 24),
                NativeApiItem("Camera2 Manual Exposure & Focus", "Hardware manual ISO, shutter speed, and focus distance", 24),
                NativeApiItem("Camera2 RAW DNG Capture", "Uncompressed Bayer sensor raw image capture to disk", 24),
                NativeApiItem("Camera1 Legacy API", "android.hardware.Camera backward compatibility verification", 24),
                NativeApiItem("Camera NDK Native Bridge", "libcamera2ndk C/C++ low-latency capture pipeline", 24),
                NativeApiItem("Camera Hardware Intents", "MediaStore.ACTION_IMAGE_CAPTURE & ACTION_VIDEO_CAPTURE", 24)
            )
        ),

        // 02: Audio Studio
        ModuleDescriptor(
            id = "audio",
            moduleNumber = 2,
            name = "Audio Studio",
            subtitle = "PCM Streaming, Effects DSP & Routing",
            category = FeatureCategory.HARDWARE,
            description = "Raw PCM 16-bit audio recording, AudioTrack low-latency playback, DSP effects console, acoustic echo cancellation, and hardware mic polar patterns.",
            navKey = AudioNavKey,
            icon = Icons.Default.Mic,
            keyApis = listOf(
                NativeApiItem("AudioRecord PCM Capture", "Direct uncompressed 16-bit / float audio stream recording", 24),
                NativeApiItem("AudioTrack Low-Latency Playback", "Direct buffer audio synthesis and wave playback", 24),
                NativeApiItem("MediaRecorder AAC / Opus", "Compressed multi-format file recording with metadata", 24),
                NativeApiItem("AudioRoutingManager", "AudioDeviceInfo enumeration and dynamic route assignment", 24),
                NativeApiItem("MicrophoneCharacteristics", "Polar direction patterns, frequency responses, and sensitivity", 28),
                NativeApiItem("AcousticEchoCanceler (AEC)", "Hardware-assisted echo cancellation DSP", 24),
                NativeApiItem("AutomaticGainControl (AGC)", "Hardware mic auto gain compensation", 24),
                NativeApiItem("NoiseSuppressor (NS)", "Hardware background noise reduction filter", 24),
                NativeApiItem("Equalizer 5/10-Band DSP", "Real-time parametric audio equalizer filtering", 24),
                NativeApiItem("BassBoost & Reverb Console", "Acoustic bass enhancement and environmental reverberation", 24),
                NativeApiItem("DynamicsProcessing", "Multiband compression and limiter stage (API 28+)", 28),
                NativeApiItem("AudioPlaybackCapture API", "Internal system audio loopback capture (API 29+)", 29),
                NativeApiItem("AAudio Native Bridge", "C/C++ ultra low-latency audio stream integration", 26)
            )
        ),

        // 03: Video & Media Pipeline
        ModuleDescriptor(
            id = "media",
            moduleNumber = 3,
            name = "Media Pipeline",
            subtitle = "MediaCodec, Muxer & Screen Recording",
            category = FeatureCategory.HARDWARE,
            description = "Asynchronous MediaCodec hardware video transcoding, MediaExtractor/Muxer demuxing, MediaProjection virtual display capture, and ExoPlayer playback.",
            navKey = MediaNavKey,
            icon = Icons.Default.VideoLibrary,
            keyApis = listOf(
                NativeApiItem("MediaCodec Asynchronous Video Encoder", "H.264/AVC & H.265/HEVC hardware encoder pipeline", 24),
                NativeApiItem("MediaCodec Hardware Video Decoder", "Hardware-accelerated decoding directly to Surface", 24),
                NativeApiItem("MediaCodec Surface Transcoding", "Input Surface to Output Surface frame pipeline", 24),
                NativeApiItem("MediaCodec Audio Processing", "Raw PCM to AAC/Opus audio codec encoding", 24),
                NativeApiItem("MediaExtractor Demuxer", "Track extraction and sample timestamp indexing", 24),
                NativeApiItem("MediaMuxer Multiplexer", "Interleaved audio/video MP4 container generation", 24),
                NativeApiItem("MediaProjection Screen Recording", "VirtualDisplay capture of device screen to video", 24),
                NativeApiItem("Camera2 + MediaRecorder Pipeline", "Combined camera streaming directly to recording session", 24),
                NativeApiItem("MediaPlayer Video Player", "Hardware SurfaceView playback with playback lifecycle controls", 24),
                NativeApiItem("MediaCodecList Capabilities", "Device codec profiles, color formats, and bitrate levels", 24),
                NativeApiItem("MediaFormat Configuration", "Dynamic mime-type, bitrate, keyframe interval specification", 24)
            )
        ),

        // 04: Telephony & Multi-SIM
        ModuleDescriptor(
            id = "telephony",
            moduleNumber = 4,
            name = "Telephony & SIM",
            subtitle = "Multi-SIM, Cell Towers & Carrier Config",
            category = FeatureCategory.TELEPHONY_COMMS,
            description = "SubscriptionManager multi-SIM detection, CellInfoScanner for 5G NR and LTE towers, TelephonyCallback signal monitors, and carrier configurations.",
            navKey = TelephonyNavKey,
            icon = Icons.Default.SimCard,
            keyApis = listOf(
                NativeApiItem("SubscriptionManager Multi-SIM", "Active SIM card slot enumeration and default voice/data detection", 24),
                NativeApiItem("TelephonyManager Hardware State", "Device SIM state, network operator, and data network type", 24),
                NativeApiItem("TelephonyCallback (API 31+)", "Modern listener for call state, data connection, and signal changes", 31),
                NativeApiItem("PhoneStateListener Legacy Fallback", "Backward compatible radio and service state tracking", 24),
                NativeApiItem("CellInfoScanner (5G NR / LTE / GSM)", "Real-time cell tower identity (PCI, TAC, CID, ARFCN)", 24),
                NativeApiItem("CellSignalStrength Metric Analysis", "RSRP, RSRQ, RSSNR, CQI, and SINR signal values", 24),
                NativeApiItem("ServiceState & Registration Info", "Roaming status, duplex mode, and operator PLMN", 24),
                NativeApiItem("CarrierConfigManager Overrides", "Carrier feature flags, VoLTE, and VoWiFi provisioning", 24),
                NativeApiItem("PhoneNumberUtils Formatter", "E.164 phone number formatting and country code validation", 24),
                NativeApiItem("Restricted Telephony Auditor", "Privacy barrier inspection for IMEI, IMSI, and device IDs", 29)
            )
        ),

        // 05: Calling & Telecom
        ModuleDescriptor(
            id = "calling",
            moduleNumber = 5,
            name = "Calling & Telecom",
            subtitle = "TelecomManager, VoIP & Call Screening",
            category = FeatureCategory.TELEPHONY_COMMS,
            description = "Telecom framework integration, custom ConnectionService for VoIP calling, CallScreeningService for spam identification, and CallLog auditing.",
            navKey = CallingNavKey,
            icon = Icons.Default.Call,
            keyApis = listOf(
                NativeApiItem("TelecomManager Dialer Integration", "System dialer registration, default dialer check and handoff", 24),
                NativeApiItem("TelecomManager.placeCall()", "Direct intent and Telecom URI dialing integration", 24),
                NativeApiItem("ConnectionService VoIP Engine", "Self-managed ConnectionService for standalone calling", 26),
                NativeApiItem("CallScreeningService Spam Filter", "Real-time incoming call blocking and caller identification", 29),
                NativeApiItem("CallAudioState Dynamic Routing", "Switching between earpiece, speaker, and Bluetooth SCO", 24),
                NativeApiItem("InCallService Custom Interface", "Native in-call display and active call management", 24),
                NativeApiItem("CallLog.Calls Provider Querying", "Historical call log querying with duration, timestamp, and type", 24),
                NativeApiItem("CallLog Insertion & Modification", "Programmatic call record registration", 24),
                NativeApiItem("Call Recording Legal Auditor", "Platform call recording policy and capability inspection", 24)
            )
        ),

        // 06: SMS & Messaging
        ModuleDescriptor(
            id = "sms",
            moduleNumber = 6,
            name = "SMS & Messaging",
            subtitle = "SmsManager, Retriever & MMS",
            category = FeatureCategory.TELEPHONY_COMMS,
            description = "SmsManager text and multipart dispatch, Sent/Delivered PendingIntents, SmsRetriever zero-permission OTP extraction, and Default SMS App role handling.",
            navKey = SmsNavKey,
            icon = Icons.Default.Sms,
            keyApis = listOf(
                NativeApiItem("SmsManager Text Dispatch", "Direct single-part SMS transmission via cellular radio", 24),
                NativeApiItem("SmsManager Multipart Dispatch", "Automatic 160-character message chunking and delivery", 24),
                NativeApiItem("Sent & Delivery PendingIntents", "Granular transmission receipts and radio confirmation status", 24),
                NativeApiItem("SmsReceiver Broadcast Listener", "SMS_RECEIVED intent filter parsing PDU messages", 24),
                NativeApiItem("Default SMS Deliver Receiver", "SMS_DELIVER system handler for default SMS role", 24),
                NativeApiItem("SmsRetriever One-Time Code", "Zero-permission automated OTP extraction via Play Services", 24),
                NativeApiItem("SmsUserConsent API", "One-click user consent dialog for incoming SMS verification", 24),
                NativeApiItem("RoleManager ROLE_SMS Provider", "Modern Android RoleManager integration for default SMS handler", 29),
                NativeApiItem("Telephony.Sms ContentProvider", "Inbox, Sent, and Draft database queries and search", 24),
                NativeApiItem("WAP Push MMS Receiver", "vnd.wap.mms-message raw payload decoder", 24)
            )
        ),

        // 07: Location, GPS & GNSS
        ModuleDescriptor(
            id = "location",
            moduleNumber = 7,
            name = "Location & GNSS",
            subtitle = "Satellites, Geofencing & Geocoding",
            category = FeatureCategory.CONNECTIVITY,
            description = "Fused and GPS location providers, raw GnssStatus constellation telemetry, circular geofencing triggers, reverse geocoding, and mock provider detection.",
            navKey = LocationNavKey,
            icon = Icons.Default.LocationOn,
            keyApis = listOf(
                NativeApiItem("LocationManager Fused Provider", "High-accuracy GPS, Wi-Fi, and Cell fused coordinates", 24),
                NativeApiItem("LocationRequest Dynamic Polling", "Configurable update intervals, displacement, and power priorities", 31),
                NativeApiItem("LocationManager.getCurrentLocation()", "Single fresh location retrieval with cancellation tokens", 30),
                NativeApiItem("GnssStatus Satellite Callback", "GPS, GLONASS, Galileo, Beidou satellite signal and azimuth", 24),
                NativeApiItem("GnssMeasurements Listener", "Raw pseudoranges, carrier phase, and Doppler shift", 24),
                NativeApiItem("GnssNavigationMessage Decoder", "Raw satellite broadcast ephemeris and clock frames", 24),
                NativeApiItem("Proximity Alerts & Geofences", "PendingIntent circular boundary entry and exit notifications", 24),
                NativeApiItem("Geocoder Reverse Geocoding", "Translating coordinates to human-readable street addresses", 24),
                NativeApiItem("Geocoder Forward Geocoding", "Searching street addresses to obtain latitude and longitude", 24),
                NativeApiItem("Mock Location Detector", "Security inspection for spoofed or test GPS providers", 24)
            )
        ),

        // 08: Sensor Suite
        ModuleDescriptor(
            id = "sensors",
            moduleNumber = 8,
            name = "Sensor Suite",
            subtitle = "Motion, Environment & DSP Filters",
            category = FeatureCategory.HARDWARE,
            description = "Complete SensorManager inventory, 3-axis accelerometer and gyroscope, ambient light, barometer, step counter, rotation vectors, and low-pass DSP filters.",
            navKey = SensorsNavKey,
            icon = Icons.Default.MotionPhotosOn,
            keyApis = listOf(
                NativeApiItem("SensorManager Complete Inventory", "Dynamic hardware sensor enumeration and manufacturer capabilities", 24),
                NativeApiItem("3-Axis Accelerometer", "Raw linear acceleration including gravitational pull", 24),
                NativeApiItem("3-Axis Gyroscope", "Angular rotation velocity in radians per second", 24),
                NativeApiItem("Geomagnetic Field Magnetometer", "Earth magnetic field measurement in microteslas", 24),
                NativeApiItem("Gravity & Linear Acceleration", "Software-fused gravity separation and pure movement vectors", 24),
                NativeApiItem("Rotation Vector & Orientation", "Quaternion 3D orientation and heading calculation", 24),
                NativeApiItem("Step Counter & Step Detector", "Hardware pedometer step detection and counter accumulation", 24),
                NativeApiItem("Significant Motion Trigger", "Low-power TriggerEventListener wake-up detector", 24),
                NativeApiItem("Ambient Light Lux Meter", "Photometer light sensor for ambient illumination", 24),
                NativeApiItem("Proximity Distance Sensor", "Hardware infrared proximity distance detection", 24),
                NativeApiItem("Barometer Pressure Sensor", "Atmospheric pressure in hPa and barometric altitude calculation", 24),
                NativeApiItem("Heart Rate & Body Sensors", "Optical PPG heart rate monitoring and body contact state", 24),
                NativeApiItem("Digital Signal Processing (DSP)", "Low-pass and high-pass filtering algorithms for sensor stabilization", 24)
            )
        ),

        // 09: Connectivity (Bluetooth & USB)
        ModuleDescriptor(
            id = "connectivity",
            moduleNumber = 9,
            name = "Bluetooth & USB",
            subtitle = "BLE Scanner, GATT Server & USB Host",
            category = FeatureCategory.CONNECTIVITY,
            description = "Bluetooth Low Energy peripheral scanner, GATT client characteristic read/writes, GATT server hosting, classic RFCOMM sockets, and USB Host mode.",
            navKey = ConnectivityNavKey,
            icon = Icons.Default.VpnLock,
            keyApis = listOf(
                NativeApiItem("BluetoothAdapter Hardware State", "Bluetooth radio state, LE 2M PHY, and coded PHY support", 24),
                NativeApiItem("BluetoothLeScanner BLE Scanner", "Filter-based scanning for BLE beacons and peripherals", 24),
                NativeApiItem("ScanFilter & ScanSettings", "Low-latency and low-power BLE scanning policies", 24),
                NativeApiItem("BluetoothGatt Client", "Connecting to peripherals and discovering GATT services", 24),
                NativeApiItem("GATT Characteristic Read/Write", "Subscribing to notifications and writing descriptors", 24),
                NativeApiItem("BluetoothGattServer BLE Hosting", "Hosting local GATT services and advertising peripheral packets", 24),
                NativeApiItem("Bluetooth Classic RFCOMM", "SPP serial port Bluetooth socket connections", 24),
                NativeApiItem("Bluetooth Profile Proxies", "Headset (HFP) and A2DP profile connection queries", 24),
                NativeApiItem("CompanionDeviceManager", "Zero-location-permission Bluetooth device pairing association", 26),
                NativeApiItem("UsbManager USB Host Mode", "Enumeration of connected USB peripherals and OTG devices", 24),
                NativeApiItem("UsbDeviceConnection Transfers", "Bulk, interrupt, and control endpoint data transfers", 24),
                NativeApiItem("UsbInterface Descriptor Parser", "Class, subclass, and protocol descriptor inspector", 24)
            )
        ),

        // 10: Network & Wi-Fi
        ModuleDescriptor(
            id = "network",
            moduleNumber = 10,
            name = "Network & Wi-Fi",
            subtitle = "NetworkCapabilities, Wi-Fi 7 & Traffic",
            category = FeatureCategory.CONNECTIVITY,
            description = "ConnectivityManager real-time NetworkCallback, Wi-Fi 6/7 standards and frequency detection, TrafficStats bandwidth counters, and ping diagnostics.",
            navKey = NetworkNavKey,
            icon = Icons.Default.Wifi,
            keyApis = listOf(
                NativeApiItem("ConnectivityManager NetworkCallback", "Real-time network availability, loss, and capability changes", 24),
                NativeApiItem("NetworkCapabilities Inspector", "NET_CAPABILITY_INTERNET, VALIDATED, NOT_METERED status", 24),
                NativeApiItem("Multi-Transport Detection", "Wi-Fi, Cellular, Ethernet, Bluetooth, and VPN transports", 24),
                NativeApiItem("WifiManager & WifiInfo", "SSID, BSSID, RSSI signal strength, and link speed", 24),
                NativeApiItem("Wi-Fi Standard Detection", "Wi-Fi 4 (802.11n), Wi-Fi 5 (ac), Wi-Fi 6 (ax), Wi-Fi 7 (be)", 30),
                NativeApiItem("Dynamic NetworkRequest Builder", "Custom network routing requests for specific transports", 24),
                NativeApiItem("TrafficStats RX/TX Counters", "Per-UID and total interface bytes and packets transmitted", 24),
                NativeApiItem("NetworkStatsManager Historical Data", "Querying cellular and Wi-Fi historical usage buckets", 24),
                NativeApiItem("NetworkInterface Inspector", "Listing IPv4, IPv6, MAC, MTU, and loopback flags", 24),
                NativeApiItem("Socket & Ping Latency Probe", "ICMP latency diagnostic probe and DNS resolution benchmark", 24),
                NativeApiItem("Captive Portal Verification", "Detection of restricted Wi-Fi login splash portals", 24)
            )
        ),

        // 11: System Events & Notifications
        ModuleDescriptor(
            id = "system",
            moduleNumber = 11,
            name = "System & Power",
            subtitle = "Battery, Notifications & Background",
            category = FeatureCategory.SYSTEM_OS,
            description = "BatteryManager temperature and charging state, PowerManager Doze mode, Android 13+ NotificationChannels, exact Alarms, and WorkManager jobs.",
            navKey = SystemNavKey,
            icon = Icons.Default.PermDeviceInformation,
            keyApis = listOf(
                NativeApiItem("BatteryManager State & Health", "Live battery percentage, voltage, temperature, and technology", 24),
                NativeApiItem("BatteryManager Charging Status", "AC, USB, Wireless, and Dock charging source identification", 24),
                NativeApiItem("PowerManager Doze & Power Save", "Device idle mode and battery saver status auditing", 24),
                NativeApiItem("PowerManager WakeLocks", "Partial wake lock CPU keep-alive management", 24),
                NativeApiItem("NotificationManager Channels", "NotificationChannel and ChannelGroup configuration", 26),
                NativeApiItem("NotificationCompat Rich Builder", "BigTextStyle, messaging styles, progress bars, and actions", 24),
                NativeApiItem("POST_NOTIFICATIONS Permission", "Runtime notification permission management for Android 13+", 33),
                NativeApiItem("ForegroundService Multi-Types", "Camera, microphone, location, and dataSync service types", 29),
                NativeApiItem("WorkManager Constraints Engine", "Periodic and one-time background jobs with battery/network gating", 24),
                NativeApiItem("AlarmManager Exact Scheduling", "setExactAndAllowWhileIdle() precise clock-driven execution", 24),
                NativeApiItem("BroadcastReceiver System Triggers", "BOOT_COMPLETED, POWER_CONNECTED, and AIRPLANE_MODE events", 24)
            )
        ),

        // 12: Storage, Security & Test Runner
        ModuleDescriptor(
            id = "storage",
            moduleNumber = 12,
            name = "Storage & Security",
            subtitle = "SAF, MediaStore, Biometrics & Tests",
            category = FeatureCategory.SYSTEM_OS,
            description = "Storage Access Framework (SAF) folder picker, MediaStore collection queries, BiometricPrompt authentication, hardware KeyStore AES-256, and test runner.",
            navKey = StorageSecurityNavKey,
            icon = Icons.Default.FolderShared,
            keyApis = listOf(
                NativeApiItem("StorageManager Volume Inspector", "Internal, external, and adopted storage partition byte metrics", 24),
                NativeApiItem("MediaStore ContentProvider", "Scoped storage media queries for Images, Video, Audio, Downloads", 29),
                NativeApiItem("SAF (Storage Access Framework)", "OPEN_DOCUMENT, CREATE_DOCUMENT, and file tree pickers", 24),
                NativeApiItem("Persistent SAF URI Permissions", "takePersistableUriPermission for permanent folder access", 24),
                NativeApiItem("FileProvider Secure Sharing", "Scoped content:// URI generation with grant-read permissions", 24),
                NativeApiItem("BiometricPrompt Authentication", "Strong/Weak fingerprint, face, and device credential unlock", 28),
                NativeApiItem("AndroidKeyStore Hardware Cryptography", "Hardware-backed AES-256-GCM cryptographic key generation", 24),
                NativeApiItem("EncryptedSharedPreferences", "AES-256-SIV key and file encryption", 24),
                NativeApiItem("Device Hardware Specs Inspector", "Manufacturer, device model, hardware board, and build tags", 24),
                NativeApiItem("Comprehensive Diagnostic Test Runner", "Automated native subsystem validation and health check suite", 24)
            )
        ),

        // 13: NFC & HCE
        ModuleDescriptor(
            id = "nfc_hce",
            moduleNumber = 13,
            name = "NFC & HCE",
            subtitle = "NDEF Reader/Writer & Host Card Emulation",
            category = FeatureCategory.CONNECTIVITY,
            description = "NfcAdapter reader mode, NDEF record parsing and writing, ISO-DEP/MIFARE tag inspection, and HostApduService smartcard emulation.",
            navKey = NfcHceNavKey,
            icon = Icons.Default.Nfc,
            keyApis = listOf(
                NativeApiItem("NfcAdapter Reader Mode", "Low-latency NFC-A/B/F/V tag discovery and polling", 24),
                NativeApiItem("NDEF Message & Record Codec", "URI, Text, MIME, and AAR NDEF payload encoding/decoding", 24),
                NativeApiItem("HostApduService (HCE)", "ISO-7816-4 APDU command/response card emulation", 24),
                NativeApiItem("Secure NFC & CardEmulation", "Preferred payment service and foreground HCE routing", 29)
            )
        ),

        // 14: Local Network & Proximity
        ModuleDescriptor(
            id = "localnet",
            moduleNumber = 14,
            name = "Local Net & Proximity",
            subtitle = "NSD, Wi-Fi Direct, Aware, RTT & UWB",
            category = FeatureCategory.CONNECTIVITY,
            description = "mDNS/NSD service discovery, Wi-Fi Direct P2P groups, Wi-Fi Aware NAN sessions, IEEE 802.11mc Wi-Fi RTT ranging, and Ultra-Wideband ranging.",
            navKey = LocalNetNavKey,
            icon = Icons.Default.Devices,
            keyApis = listOf(
                NativeApiItem("NsdManager (mDNS / Bonjour)", "Local network service registration and discovery", 24),
                NativeApiItem("WifiP2pManager (Wi-Fi Direct)", "Peer-to-peer group formation and socket transfer", 24),
                NativeApiItem("WifiAwareManager (NAN)", "Neighbor Awareness Networking publish/subscribe sessions", 26),
                NativeApiItem("WifiRttManager (802.11mc)", "Fine-timing Wi-Fi RTT distance and ranging", 28),
                NativeApiItem("UWB Ranging (Jetpack UWB)", "Ultra-Wideband azimuth, elevation, and distance ranging", 31)
            )
        ),

        // 15: BLE Pro & LE Audio
        ModuleDescriptor(
            id = "blepro",
            moduleNumber = 15,
            name = "BLE Pro & LE Audio",
            subtitle = "Extended Advertising, Companion & LE Audio",
            category = FeatureCategory.CONNECTIVITY,
            description = "BLE 5.0 Extended Advertising, 2M/Coded PHY inspection, CompanionDeviceManager associations, and LE Audio / Auracast capability probing.",
            navKey = BleProNavKey,
            icon = Icons.Default.Bluetooth,
            keyApis = listOf(
                NativeApiItem("AdvertisingSetParameters (BLE 5)", "Extended advertising sets, 2M PHY, and periodic beacons", 26),
                NativeApiItem("CompanionDeviceManager", "System-mediated BLE/Wi-Fi device pairing association", 26),
                NativeApiItem("BluetoothLeAudio & Broadcast", "LE Audio unicast/broadcast profile and status inspection", 33),
                NativeApiItem("GATT Characteristic Notifications", "Reliable writes, MTU negotiation, and PHY read/set", 26)
            )
        ),

        // 16: Audio Pro & Spatializer
        ModuleDescriptor(
            id = "audiopro",
            moduleNumber = 16,
            name = "Audio Pro & Spatializer",
            subtitle = "Spatializer, Head Tracking, Focus & MIDI",
            category = FeatureCategory.HARDWARE,
            description = "Spatializer availability and head-tracking state, AudioFocusRequest ducking, MidiManager device routing, and low-latency audio session diagnostics.",
            navKey = AudioProNavKey,
            icon = Icons.Default.Mic,
            keyApis = listOf(
                NativeApiItem("Spatializer & HeadTracker", "Spatial audio rendering and IMU head-tracking probes", 32),
                NativeApiItem("AudioFocusRequest Builder", "Transient, ducking, and delayed audio focus lifecycle", 26),
                NativeApiItem("MidiManager Transport API", "MIDI 1.0/2.0 universal packet device enumeration", 24),
                NativeApiItem("AudioDeviceCallback Routing", "Hot-plug USB/BLE/wired audio endpoint monitoring", 24)
            )
        ),

        // 17: GNSS Pro & Activity
        ModuleDescriptor(
            id = "gnsspro",
            moduleNumber = 17,
            name = "GNSS Pro & Activity",
            subtitle = "Raw GNSS, Navigation Messages & Fused",
            category = FeatureCategory.CONNECTIVITY,
            description = "Raw GnssMeasurement carrier-phase and pseudorange telemetry, GnssNavigationMessage frames, satellite constellation breakdown, and activity transitions.",
            navKey = GnssProNavKey,
            icon = Icons.Default.LocationOn,
            keyApis = listOf(
                NativeApiItem("GnssMeasurementsEvent", "Raw pseudorange rate, AGC, and carrier-to-noise (C/N0)", 24),
                NativeApiItem("GnssNavigationMessage", "Satellite ephemeris and almanac subframe capture", 24),
                NativeApiItem("GnssStatus Constellation", "Multi-band L1/L5 GPS, Galileo, GLONASS, BeiDou tracking", 24),
                NativeApiItem("Activity Recognition & Sleep", "Physical activity state and transition monitoring", 29)
            )
        ),

        // 18: Camera Pro & ML Kit
        ModuleDescriptor(
            id = "camerapro",
            moduleNumber = 18,
            name = "Camera Pro & ML Kit",
            subtitle = "Ultra HDR, Extensions & Vision",
            category = FeatureCategory.HARDWARE,
            description = "CameraX Vendor Extensions (Night, Bokeh, HDR), Ultra HDR JPEG_R capability inspection, and real-time ML Kit barcode/text/face pipelines.",
            navKey = CameraProNavKey,
            icon = Icons.Default.CameraAlt,
            keyApis = listOf(
                NativeApiItem("CameraX ExtensionsManager", "Hardware Bokeh, Night, Face Retouch, and Auto extensions", 24),
                NativeApiItem("Ultra HDR (JPEG_R) Output", "10-bit HDR gainmap capture capability detection", 34),
                NativeApiItem("ML Kit Barcode & QR Scanner", "Real-time multi-format 1D/2D barcode decoding", 24),
                NativeApiItem("ML Kit Text & Face Detection", "On-device OCR text blocks and facial landmark analysis", 24)
            )
        ),

        // 19: Media3 & Transformer
        ModuleDescriptor(
            id = "media3lab",
            moduleNumber = 19,
            name = "Media3 & Transformer",
            subtitle = "ExoPlayer, MediaSession & Transcoding",
            category = FeatureCategory.HARDWARE,
            description = "Jetpack Media3 ExoPlayer adaptive streaming, MediaSession background playback controls, and Media3 Transformer hardware transcoding.",
            navKey = Media3LabNavKey,
            icon = Icons.Default.VideoLibrary,
            keyApis = listOf(
                NativeApiItem("Media3 ExoPlayer", "Adaptive DASH/HLS/MP4 playback with surface rendering", 24),
                NativeApiItem("Media3 MediaSession", "System media notification and transport controller", 24),
                NativeApiItem("Media3 Transformer", "Hardware-accelerated video/audio transcode and trim", 24),
                NativeApiItem("HDR Tone-Mapping & Codecs", "HEVC/AV1 decoder capabilities and HDR output checks", 29)
            )
        ),

        // 20: Storage Pro & Picker
        ModuleDescriptor(
            id = "storagepro",
            moduleNumber = 20,
            name = "Storage Pro & Picker",
            subtitle = "Photo Picker, Quotas & Scoped Storage",
            category = FeatureCategory.SYSTEM_OS,
            description = "Android Photo Picker (PickVisualMedia), StorageManager app-specific cache quotas, tombstone/allocateBytes, and MediaStore scoped queries.",
            navKey = StorageProNavKey,
            icon = Icons.Default.FolderShared,
            keyApis = listOf(
                NativeApiItem("ActivityResultContracts.PickVisualMedia", "Privacy-preserving system Photo & Video Picker", 24),
                NativeApiItem("StorageManager.getAllocatableBytes", "App-specific cache quota and allocatable space checks", 26),
                NativeApiItem("StorageStatsManager", "App APK, data, and cache storage breakdown", 26),
                NativeApiItem("MediaStore.createWriteRequest", "Scoped batch modification user consent dialogs", 30)
            )
        ),

        // 21: Security & Keystore Pro
        ModuleDescriptor(
            id = "security_keystore",
            moduleNumber = 21,
            name = "Security & Keystore",
            subtitle = "StrongBox, Attestation & Biometric Crypto",
            category = FeatureCategory.SYSTEM_OS,
            description = "Hardware-backed KeyStore AES/ECDSA key generation, StrongBox confirmation, Key Attestation certificate chains, and BiometricPrompt CryptoObject.",
            navKey = SecurityKeystoreNavKey,
            icon = Icons.Default.Security,
            keyApis = listOf(
                NativeApiItem("StrongBox Keymaster", "Dedicated HSM-backed key generation and signing", 28),
                NativeApiItem("Key Attestation Chain", "X.509 certificate chain verification for hardware keys", 24),
                NativeApiItem("BiometricPrompt.CryptoObject", "Biometric-bound Cipher/Signature authentication", 28),
                NativeApiItem("Package SigningInfo", "APK v2/v3/v4 signing certificate digest verification", 28)
            )
        ),

        // 22: Identity & Passkeys
        ModuleDescriptor(
            id = "identity_passkeys",
            moduleNumber = 22,
            name = "Identity & Passkeys",
            subtitle = "Credential Manager, FIDO2 & Autofill",
            category = FeatureCategory.SYSTEM_OS,
            description = "Jetpack CredentialManager for FIDO2 Passkeys and passwords, AutofillManager status inspection, and device lock/credential readiness.",
            navKey = IdentityPasskeysNavKey,
            icon = Icons.Default.Fingerprint,
            keyApis = listOf(
                NativeApiItem("CredentialManager (Passkeys)", "FIDO2 WebAuthn passkey creation and assertion", 28),
                NativeApiItem("CreatePasswordRequest", "Unified system password saving and retrieval", 24),
                NativeApiItem("AutofillManager Diagnostics", "System autofill service status and compatibility", 26),
                NativeApiItem("KeyguardManager Auth State", "Device lock, PIN/biometric enrollment verification", 24)
            )
        ),

        // 23: Persistence & Room
        ModuleDescriptor(
            id = "persistence_room",
            moduleNumber = 23,
            name = "Persistence & Room",
            subtitle = "Room SQLite, DataStore & WorkManager",
            category = FeatureCategory.SYSTEM_OS,
            description = "Room SQLite database CRUD with reactive Flow queries, Jetpack DataStore Preferences persistence, and WorkManager background sync inspection.",
            navKey = PersistenceRoomNavKey,
            icon = Icons.Default.Storage,
            keyApis = listOf(
                NativeApiItem("RoomDatabase & DAO Flows", "Type-safe SQLite queries with reactive Kotlin Flows", 24),
                NativeApiItem("Preferences DataStore", "Transactional coroutine-based key-value persistence", 24),
                NativeApiItem("WorkManager WorkQuery", "Inspecting and scheduling constrained background work", 24),
                NativeApiItem("SQLite WAL & Vacuum", "Database journal mode, page size, and integrity check", 24)
            )
        ),

        // 24: Telephony Pro & eSIM
        ModuleDescriptor(
            id = "telephonypro",
            moduleNumber = 24,
            name = "Telephony Pro & eSIM",
            subtitle = "EuiccManager, 5G NR & Call Redirection",
            category = FeatureCategory.TELEPHONY_COMMS,
            description = "EuiccManager eSIM provisioning status, 5G NR radio capability and network slicing checks, CallRedirectionService, and VoIP Telecom integration.",
            navKey = TelephonyProNavKey,
            icon = Icons.Default.SimCard,
            keyApis = listOf(
                NativeApiItem("EuiccManager (eSIM)", "Embedded SIM hardware availability and OS support", 28),
                NativeApiItem("5G NR & Bandwidth Probing", "NR standalone/non-standalone and TelephonyDisplayInfo", 30),
                NativeApiItem("CallRedirectionService", "Outgoing call routing and number rewriting inspection", 29),
                NativeApiItem("SubscriptionManager Opportunistic", "Multi-SIM data switching and eSIM profile metadata", 29)
            )
        ),

        // 25: System Pro & Profiling
        ModuleDescriptor(
            id = "systempro",
            moduleNumber = 25,
            name = "System Pro & Profiling",
            subtitle = "ProfilingManager, AppExitInfo & Thermal",
            category = FeatureCategory.SYSTEM_OS,
            description = "Android 15 ProfilingManager traces, ApplicationExitInfo crash/ANR history, PowerManager thermal headroom, StrictMode policies, and AppOps auditing.",
            navKey = SystemProNavKey,
            icon = Icons.Default.Memory,
            keyApis = listOf(
                NativeApiItem("ApplicationExitInfo", "Historical process exit reasons, ANRs, and RSS/PSS", 30),
                NativeApiItem("PowerManager Thermal Status", "Thermal throttling status and thermal headroom forecast", 29),
                NativeApiItem("ProfilingManager (API 35+)", "System-managed heap, stack, and Perfetto profiling", 35),
                NativeApiItem("StrictMode & AppOpsManager", "Thread/VM violation detection and runtime op auditing", 24)
            )
        ),

        // 26: Display & Foldables
        ModuleDescriptor(
            id = "display_foldables",
            moduleNumber = 26,
            name = "Display & Foldables",
            subtitle = "WindowInfoTracker, Hinge, HDR & Refresh",
            category = FeatureCategory.HARDWARE,
            description = "Jetpack WindowManager WindowInfoTracker for folding features and hinge posture, WindowMetrics, Display.Mode refresh rates, and HDR capabilities.",
            navKey = DisplayFoldablesNavKey,
            icon = Icons.Default.DisplaySettings,
            keyApis = listOf(
                NativeApiItem("WindowInfoTracker (Foldables)", "FoldingFeature state (FLAT/HALF_OPENED) and occlusion", 24),
                NativeApiItem("WindowMetricsCalculator", "Current and maximum window bounds across multi-window", 24),
                NativeApiItem("Display.Mode Refresh Rates", "Supported refresh rates (60/90/120Hz) and resolution", 24),
                NativeApiItem("HDR & Wide Color Gamut", "Dolby Vision, HDR10, HLG, and P3 color gamut checks", 26)
            )
        ),

        // 27: Graphics & AGSL Shaders
        ModuleDescriptor(
            id = "graphics_agsl",
            moduleNumber = 27,
            name = "Graphics & AGSL",
            subtitle = "RuntimeShader AGSL, RenderEffect & GPU",
            category = FeatureCategory.HARDWARE,
            description = "Interactive Android Graphics Shading Language (AGSL) RuntimeShader playgrounds, RenderEffect hardware blur/chain, and OpenGL ES / Vulkan GPU info.",
            navKey = GraphicsAgslNavKey,
            icon = Icons.Default.AutoAwesome,
            keyApis = listOf(
                NativeApiItem("RuntimeShader (AGSL)", "Programmable fragment shaders on API 33+ Canvas/Compose", 33),
                NativeApiItem("RenderEffect Blur & Shader", "Hardware-accelerated blur and chained render effects", 31),
                NativeApiItem("Vulkan & OpenGL ES Info", "GPU vendor, renderer, Vulkan version, and extensions", 24),
                NativeApiItem("HardwareBuffer & Surface", "Direct GPU-backed buffer allocation capabilities", 26)
            )
        ),

        // 28: Input, Stylus & Haptics
        ModuleDescriptor(
            id = "input_haptics",
            moduleNumber = 28,
            name = "Input, Stylus & Haptics",
            subtitle = "MotionPrediction, Haptics & Controllers",
            category = FeatureCategory.HARDWARE,
            description = "Stylus pressure/tilt/palm-rejection telemetry, MotionEventPredictor, VibrationEffect compositions and primitives, and InputDevice gamepads.",
            navKey = InputHapticsNavKey,
            icon = Icons.Default.Vibration,
            keyApis = listOf(
                NativeApiItem("VibrationEffect.Composition", "Rich primitive haptics (CLICK, THUD, SPIN, TICK)", 30),
                NativeApiItem("VibratorManager Capabilities", "Amplitude control, frequency profile, and multi-vibrator", 31),
                NativeApiItem("Stylus & MotionPrediction", "Pressure, tilt, orientation, and low-latency prediction", 24),
                NativeApiItem("InputDevice Inventory", "Keyboards, mice, touchscreens, and game controllers", 24)
            )
        ),

        // 29: Surfaces, PiP & Widgets
        ModuleDescriptor(
            id = "surfaces_widget",
            moduleNumber = 29,
            name = "Surfaces, PiP & Widgets",
            subtitle = "Picture-in-Picture, Glance & Shortcuts",
            category = FeatureCategory.SYSTEM_OS,
            description = "Picture-in-Picture (PiP) seamless resize and aspect ratio controls, Jetpack Glance AppWidget state, ShortcutManager dynamic shortcuts, and Bubbles.",
            navKey = SurfacesWidgetNavKey,
            icon = Icons.Default.PictureInPictureAlt,
            keyApis = listOf(
                NativeApiItem("PictureInPictureParams", "Aspect ratio, auto-enter, and seamless PiP transitions", 26),
                NativeApiItem("Glance AppWidget Framework", "Compose-style home screen widget state and updates", 24),
                NativeApiItem("ShortcutManager Dynamic/Pinned", "App launcher shortcuts and pinned shortcut requests", 25),
                NativeApiItem("Notification Bubbles", "Floating conversation bubble capability and metadata", 30)
            )
        ),

        // 30: Documents, PDF & Web
        ModuleDescriptor(
            id = "documents_web",
            moduleNumber = 30,
            name = "Documents, PDF & Web",
            subtitle = "PdfRenderer, PrintManager & CustomTabs",
            category = FeatureCategory.SYSTEM_OS,
            description = "Native PdfRenderer page rasterization, PrintManager HTML/PDF print spooler, Chrome Custom Tabs warming, and system ShareSheet intents.",
            navKey = DocumentsWebNavKey,
            icon = Icons.Default.Description,
            keyApis = listOf(
                NativeApiItem("PdfRenderer & PdfDocument", "In-app PDF generation and hardware bitmap rendering", 24),
                NativeApiItem("PrintManager Spooler", "Native Android print dialog for documents and web", 24),
                NativeApiItem("CustomTabsIntent", "In-app browser tabs with toolbar theming and warmup", 24),
                NativeApiItem("WebView & SafeBrowsing", "Modern WebSettings, JS bridge, and WebView version", 24)
            )
        ),

        // 31: Android 16 & Health Connect
        ModuleDescriptor(
            id = "platform36_health",
            moduleNumber = 31,
            name = "Android 16 & Health",
            subtitle = "Health Connect, Predictive Back & Live",
            category = FeatureCategory.SYSTEM_OS,
            description = "Health Connect SDK availability and record types, Android 16 (API 36) Live Updates / Rich Ongoing Notifications, and Predictive Back gestures.",
            navKey = Platform36HealthNavKey,
            icon = Icons.Default.HealthAndSafety,
            keyApis = listOf(
                NativeApiItem("HealthConnectClient", "Unified Steps, HeartRate, Sleep, and Nutrition records", 28),
                NativeApiItem("Predictive Back (OnBackInvoked)", "System back-to-home and cross-activity animations", 33),
                NativeApiItem("Android 16 Live Updates", "ProgressStyle ongoing notifications and API 36 checks", 36),
                NativeApiItem("GrammaticalInflectionManager", "Per-app grammatical gender and locale configuration", 34)
            )
        ),

        // 32: Device DNA Diagnostics
        ModuleDescriptor(
            id = "device_dna",
            moduleNumber = 32,
            name = "Device DNA Diagnostics",
            subtitle = "Hardware/OS Snapshot, JSON & Markdown",
            category = FeatureCategory.SYSTEM_OS,
            description = "Comprehensive Device DNA profiler aggregating SoC, memory, display HDR, camera, audio spatializer, sensors, telephony, radios, and security.",
            navKey = DeviceDnaNavKey,
            icon = Icons.Default.PhoneAndroid,
            keyApis = listOf(
                NativeApiItem("DeviceDnaReportManager", "9-domain hardware, OS, and capability snapshot collector", 24),
                NativeApiItem("JSON & Markdown Exporter", "Structured diagnostic report serialization", 24),
                NativeApiItem("Clipboard & ShareSheet", "One-tap copy and Intent.ACTION_SEND report export", 24)
            )
        ),

        // 33: Unified Ranging Lab
        ModuleDescriptor(
            id = "ranging",
            moduleNumber = 33,
            name = "Unified Ranging Lab",
            subtitle = "API 36 UWB, BLE CS, BLE RSSI & Wi-Fi RTT",
            category = FeatureCategory.CONNECTIVITY,
            description = "Android 16 unified RangingManager capabilities inspector and multi-technology ranging session telemetry.",
            navKey = RangingLabNavKey,
            icon = Icons.Default.Wifi,
            keyApis = listOf(
                NativeApiItem("RangingManager", "Unified API 36 UWB, BLE Channel Sounding, BLE RSSI, and Wi-Fi NAN RTT", 36),
                NativeApiItem("RangingSession", "Initiator/responder session lifecycle and interval reconfiguration", 36),
                NativeApiItem("RangingCapabilities", "Per-technology hardware and regulatory availability inspection", 36)
            )
        ),

        // 34: AppSearch, AppFunctions & ContentCapture
        ModuleDescriptor(
            id = "appsearch",
            moduleNumber = 34,
            name = "AppSearch & AI Indexing",
            subtitle = "AppSearch, AppFunctions & ContentCapture",
            category = FeatureCategory.SYSTEM_OS,
            description = "On-device structured search indexing, Android 16 AppFunctionManager controls, and ContentCaptureManager diagnostics.",
            navKey = AppSearchAiNavKey,
            icon = Icons.Default.AutoAwesome,
            keyApis = listOf(
                NativeApiItem("AppSearchManager", "Local AppSearchSession schema, indexing, prefix/ranking search", 31),
                NativeApiItem("AppFunctionManager", "API 36 app function enablement and execution bridge", 36),
                NativeApiItem("ContentCaptureManager", "Content capture status, conditions, and data removal", 29)
            )
        ),

        // 35: Speech, TTS & MediaSession
        ModuleDescriptor(
            id = "speech",
            moduleNumber = 35,
            name = "Speech, TTS & MediaSession",
            subtitle = "SpeechRecognizer, TextToSpeech & MediaController",
            category = FeatureCategory.HARDWARE,
            description = "On-device and cloud speech recognition, TextToSpeech synthesis controls, and active MediaSession inspection.",
            navKey = SpeechMediaSessionNavKey,
            icon = Icons.Default.Mic,
            keyApis = listOf(
                NativeApiItem("SpeechRecognizer", "Standard and on-device speech recognition with confidence scores", 24),
                NativeApiItem("TextToSpeech", "Multi-engine voice synthesis with pitch and rate controls", 24),
                NativeApiItem("MediaSessionManager", "Active MediaController playback state, metadata, and key session", 24)
            )
        ),

        // 36: Enterprise DevicePolicy, Backup & IMS
        ModuleDescriptor(
            id = "enterprise",
            moduleNumber = 36,
            name = "Enterprise, Backup & IMS",
            subtitle = "DevicePolicyManager, BackupManager & ImsManager",
            category = FeatureCategory.TELEPHONY_COMMS,
            description = "Enterprise device policy and encryption status, BackupManager triggers, and IMS VoLTE/VoWiFi/RCS diagnostics.",
            navKey = EnterpriseBackupImsNavKey,
            icon = Icons.Default.Security,
            keyApis = listOf(
                NativeApiItem("DevicePolicyManager", "Encryption status, active admins, and enterprise policy flags", 24),
                NativeApiItem("BackupManager", "Backup dataChanged triggers and ancestral serial inspection", 24),
                NativeApiItem("ImsManager", "ImsMmTelManager VoLTE/VoWiFi/VT and ImsRcsManager UCE state", 30)
            )
        )
    )

    /**
     * Flat list of all registered native APIs paired with their parent module.
     */
    fun getAllApis(): List<Pair<ModuleDescriptor, NativeApiItem>> {
        return modules.flatMap { module ->
            module.keyApis.map { api -> module to api }
        }
    }

    /**
     * Total number of cataloged native Android APIs across all 12 modules.
     */
    fun totalApiCount(): Int {
        return modules.sumOf { it.apiCount }
    }

    /**
     * Filter modules by high-level category.
     */
    fun findByCategory(category: FeatureCategory): List<ModuleDescriptor> {
        if (category == FeatureCategory.ALL) return modules
        return modules.filter { it.category == category }
    }

    /**
     * Search modules by keyword across name, subtitle, description, and individual API items.
     */
    fun search(query: String, category: FeatureCategory = FeatureCategory.ALL): List<ModuleDescriptor> {
        val baseList = findByCategory(category)
        if (query.isBlank()) return baseList

        val trimmed = query.trim()
        return baseList.filter { module ->
            module.name.contains(trimmed, ignoreCase = true) ||
            module.subtitle.contains(trimmed, ignoreCase = true) ||
            module.description.contains(trimmed, ignoreCase = true) ||
            module.keyApis.any { api ->
                api.name.contains(trimmed, ignoreCase = true) ||
                api.description.contains(trimmed, ignoreCase = true)
            }
        }
    }

    /**
     * Search specific individual native APIs across all modules.
     */
    fun searchApis(query: String): List<Pair<ModuleDescriptor, NativeApiItem>> {
        if (query.isBlank()) return getAllApis()
        val trimmed = query.trim()
        return getAllApis().filter { (module, api) ->
            api.name.contains(trimmed, ignoreCase = true) ||
            api.description.contains(trimmed, ignoreCase = true) ||
            module.name.contains(trimmed, ignoreCase = true)
        }
    }
}
