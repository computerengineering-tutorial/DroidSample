package com.example.droidsample.location

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.GnssCapabilities
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Encapsulates detailed telemetry information from Android [Location].
 */
data class LocationData(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double? = null,
    val verticalAccuracyMeters: Float? = null,
    val speedMetersPerSecond: Float? = null,
    val speedAccuracyMps: Float? = null,
    val bearingDegrees: Float? = null,
    val bearingAccuracyDegrees: Float? = null,
    val horizontalAccuracyMeters: Float? = null,
    val timeMillis: Long = 0L,
    val elapsedRealtimeNanos: Long = 0L,
    val provider: String = "",
    val isMock: Boolean = false,
    val isComplete: Boolean = false,
    val elapsedRealtimeAgeMillis: Long? = null,
    val elapsedRealtimeUncertaintyNanos: Double? = null,
    val mslAltitudeMeters: Double? = null,
    val mslAltitudeAccuracyMeters: Float? = null
) {
    val speedKmh: Float?
        get() = speedMetersPerSecond?.times(3.6f)

    val speedMph: Float?
        get() = speedMetersPerSecond?.times(2.23694f)
}

/**
 * Capabilities and cost/power characteristics of a location provider.
 */
data class ProviderPropertiesInfo(
    val provider: String,
    val accuracy: Int,
    val powerUsage: Int,
    val requiresNetwork: Boolean,
    val requiresSatellite: Boolean,
    val requiresCell: Boolean,
    val hasMonetaryCost: Boolean,
    val supportsAltitude: Boolean,
    val supportsSpeed: Boolean,
    val supportsBearing: Boolean
)

/**
 * Status information for all supported location providers.
 */
data class ProviderStatus(
    val provider: String,
    val isEnabled: Boolean,
    val lastKnownLocation: LocationData? = null
)

/**
 * Snapshot of Android [SystemClock] monotonic, GNSS, and network time clocks.
 *
 * @property elapsedRealtimeMs Milliseconds since boot, including time spent in sleep.
 * @property elapsedRealtimeNanos Nanoseconds since boot, including time spent in sleep.
 * @property gnssTimeClockMillis Current GNSS clock time in epoch milliseconds (API 29+), or `null` if unavailable.
 * @property networkTimeClockMillis Current network-synchronized clock time in epoch milliseconds (API 33+), or `null` if unavailable.
 */
data class SystemClockSnapshot(
    val elapsedRealtimeMs: Long,
    val elapsedRealtimeNanos: Long,
    val gnssTimeClockMillis: Long?,
    val networkTimeClockMillis: Long?
)

/**
 * Manages Android Native [LocationManager] interactions for GPS, Network, and Passive providers.
 */
class NativeLocationManager(private val context: Context) {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val executor = Executors.newSingleThreadExecutor()

    private val _currentLocation = MutableStateFlow<LocationData?>(null)
    val currentLocation: StateFlow<LocationData?> = _currentLocation.asStateFlow()

    private val _isTracking = MutableStateFlow(false)
    val isTracking: StateFlow<Boolean> = _isTracking.asStateFlow()

    private val _providerStatuses = MutableStateFlow<Map<String, ProviderStatus>>(emptyMap())
    val providerStatuses: StateFlow<Map<String, ProviderStatus>> = _providerStatuses.asStateFlow()

    private val _activeProvider = MutableStateFlow(LocationManager.GPS_PROVIDER)
    val activeProvider: StateFlow<String> = _activeProvider.asStateFlow()

    private val _lastFlushRequestCode = MutableStateFlow<Int?>(null)
    val lastFlushRequestCode: StateFlow<Int?> = _lastFlushRequestCode.asStateFlow()

    private val _isGlobalLocationEnabled = MutableStateFlow(false)
    val isGlobalLocationEnabled: StateFlow<Boolean> = _isGlobalLocationEnabled.asStateFlow()

    private var providerChangeReceiver: BroadcastReceiver? = null

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val data = mapLocationToData(location)
            _currentLocation.value = data
            refreshProviderStatuses()
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
            refreshProviderStatuses()
        }

        override fun onProviderEnabled(provider: String) {
            refreshProviderStatuses()
        }

        override fun onProviderDisabled(provider: String) {
            refreshProviderStatuses()
        }

        override fun onFlushComplete(requestCode: Int) {
            _lastFlushRequestCode.value = requestCode
        }
    }

    init {
        _isGlobalLocationEnabled.value = isLocationEnabled()
        refreshProviderStatuses()
    }

    /**
     * Inspects available providers: GPS_PROVIDER, NETWORK_PROVIDER, PASSIVE_PROVIDER,
     * and FUSED_PROVIDER on Android 12+ (API 31+).
     */
    fun getAvailableProviders(): List<String> {
        val providers = locationManager?.allProviders ?: emptyList()
        val standard = buildList {
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
        }
        return (standard + providers).distinct()
    }

    /**
     * Checks if location is enabled globally on the device.
     * Uses [LocationManager.isLocationEnabled] on Android 9+ (API 28+).
     */
    fun isLocationEnabled(): Boolean {
        val lm = locationManager ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                lm.isLocationEnabled
            } else {
                isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Checks if the specified location provider exists on this device.
     * Uses [LocationManager.hasProvider] on Android 12+ (API 31+).
     */
    fun hasProvider(provider: String): Boolean {
        val lm = locationManager ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                lm.hasProvider(provider)
            } else {
                lm.allProviders.contains(provider)
            }
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Retrieves hardware and capability properties for the given provider.
     * Uses [LocationManager.getProviderProperties] on Android 12+ (API 31+) with
     * fallback to [LocationManager.getProvider] on older API levels.
     */
    @Suppress("DEPRECATION")
    fun getProviderProperties(provider: String): ProviderPropertiesInfo? {
        val lm = locationManager ?: return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val props: ProviderProperties = lm.getProviderProperties(provider) ?: return null
                ProviderPropertiesInfo(
                    provider = provider,
                    accuracy = props.accuracy,
                    powerUsage = props.powerUsage,
                    requiresNetwork = props.hasNetworkRequirement(),
                    requiresSatellite = props.hasSatelliteRequirement(),
                    requiresCell = props.hasCellRequirement(),
                    hasMonetaryCost = props.hasMonetaryCost(),
                    supportsAltitude = props.hasAltitudeSupport(),
                    supportsSpeed = props.hasSpeedSupport(),
                    supportsBearing = props.hasBearingSupport()
                )
            } else {
                val legacy = lm.getProvider(provider) ?: return null
                ProviderPropertiesInfo(
                    provider = provider,
                    accuracy = legacy.accuracy,
                    powerUsage = legacy.powerRequirement,
                    requiresNetwork = legacy.requiresNetwork(),
                    requiresSatellite = legacy.requiresSatellite(),
                    requiresCell = legacy.requiresCell(),
                    hasMonetaryCost = legacy.hasMonetaryCost(),
                    supportsAltitude = legacy.supportsAltitude(),
                    supportsSpeed = legacy.supportsSpeed(),
                    supportsBearing = legacy.supportsBearing()
                )
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Checks if a specific provider is currently enabled in device settings.
     */
    fun isProviderEnabled(provider: String): Boolean {
        return try {
            locationManager?.isProviderEnabled(provider) == true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Switches the active provider (e.g. GPS_PROVIDER, NETWORK_PROVIDER, PASSIVE_PROVIDER).
     */
    fun setActiveProvider(provider: String) {
        _activeProvider.value = provider
        if (_isTracking.value) {
            stopLocationUpdates()
            startLocationUpdates(provider)
        }
    }

    /**
     * Refreshes the cached status and last known location for standard providers.
     */
    @SuppressLint("MissingPermission")
    fun refreshProviderStatuses() {
        if (locationManager == null) return
        val map = mutableMapOf<String, ProviderStatus>()
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        for (provider in providers) {
            val enabled = isProviderEnabled(provider)
            val lastLoc = try {
                locationManager.getLastKnownLocation(provider)?.let { mapLocationToData(it) }
            } catch (e: SecurityException) {
                null
            }
            map[provider] = ProviderStatus(provider, enabled, lastLoc)
        }
        _providerStatuses.value = map
    }

    /**
     * Retrieves the last known location for a specified provider or the active provider.
     */
    @SuppressLint("MissingPermission")
    fun getLastKnownLocation(provider: String = _activeProvider.value): LocationData? {
        if (locationManager == null) return null
        return try {
            val loc = locationManager.getLastKnownLocation(provider)
            loc?.let {
                val data = mapLocationToData(it)
                if (_currentLocation.value == null) {
                    _currentLocation.value = data
                }
                data
            }
        } catch (e: SecurityException) {
            null
        }
    }

    /**
     * Requests a single fresh current location fix.
     * Uses Android 11+ (API 30+) [LocationManager.getCurrentLocation] when available,
     * falling back to last known location or quick single update.
     */
    @SuppressLint("MissingPermission")
    fun requestCurrentLocation(
        provider: String = _activeProvider.value,
        onResult: (LocationData?) -> Unit
    ) {
        val lm = locationManager ?: run {
            onResult(null)
            return
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val cancellationSignal = CancellationSignal()
                lm.getCurrentLocation(
                    provider,
                    cancellationSignal,
                    ContextCompat.getMainExecutor(context)
                ) { location ->
                    val data = location?.let { mapLocationToData(it) }
                    if (data != null) {
                        _currentLocation.value = data
                    }
                    onResult(data)
                }
            } else {
                val lastKnown = getLastKnownLocation(provider)
                if (lastKnown != null) {
                    onResult(lastKnown)
                } else {
                    @Suppress("DEPRECATION")
                    lm.requestSingleUpdate(
                        provider,
                        { location ->
                            val data = mapLocationToData(location)
                            _currentLocation.value = data
                            onResult(data)
                        },
                        null
                    )
                }
            }
        } catch (e: SecurityException) {
            onResult(null)
        } catch (e: Exception) {
            onResult(getLastKnownLocation(provider))
        }
    }

    /**
     * Begins continuous location updates using the specified provider.
     *
     * @param provider The provider name (default: activeProvider)
     * @param minTimeMs Minimum time interval between updates in milliseconds
     * @param minDistanceMeters Minimum distance between updates in meters
     */
    @SuppressLint("MissingPermission")
    fun startLocationUpdates(
        provider: String = _activeProvider.value,
        minTimeMs: Long = 1000L,
        minDistanceMeters: Float = 0f
    ) {
        val lm = locationManager ?: return
        try {
            lm.requestLocationUpdates(
                provider,
                minTimeMs,
                minDistanceMeters,
                locationListener
            )
            _isTracking.value = true
            _activeProvider.value = provider
            refreshProviderStatuses()
        } catch (e: SecurityException) {
            _isTracking.value = false
        } catch (e: Exception) {
            _isTracking.value = false
        }
    }

    /**
     * Stops receiving continuous location updates.
     */
    fun stopLocationUpdates() {
        val lm = locationManager ?: return
        try {
            lm.removeUpdates(locationListener)
        } catch (e: Exception) {
            // Ignored
        } finally {
            _isTracking.value = false
        }
    }

    /**
     * Requests a flush of any batched locations for the given provider on Android 12+ (API 31+).
     * Completion is reported via [LocationListener.onFlushComplete] and [lastFlushRequestCode].
     */
    fun requestFlush(provider: String = _activeProvider.value, requestCode: Int = 1): Boolean {
        val lm = locationManager ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return try {
            lm.requestFlush(provider, locationListener, requestCode)
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Sends a provider-specific extra command (e.g. `"delete_aiding_data"` or `"force_xtra_injection"`
     * for [LocationManager.GPS_PROVIDER]).
     */
    fun sendExtraCommand(
        provider: String = LocationManager.GPS_PROVIDER,
        command: String,
        extras: Bundle? = null
    ): Boolean {
        val lm = locationManager ?: return false
        return try {
            lm.sendExtraCommand(provider, command, extras)
        } catch (e: SecurityException) {
            false
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Registers a [BroadcastReceiver] for [LocationManager.MODE_CHANGED_ACTION],
     * [LocationManager.PROVIDERS_CHANGED_ACTION], and [LocationManager.ACTION_GNSS_CAPABILITIES_CHANGED] (API 30+).
     */
    fun registerProviderChangeReceiver(
        onGnssCapabilitiesChanged: ((GnssCapabilities?) -> Unit)? = null
    ) {
        if (providerChangeReceiver != null) return
        val filter = IntentFilter().apply {
            addAction(LocationManager.MODE_CHANGED_ACTION)
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                addAction(LocationManager.ACTION_GNSS_CAPABILITIES_CHANGED)
            }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    LocationManager.MODE_CHANGED_ACTION -> {
                        val enabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                            intent.hasExtra(LocationManager.EXTRA_LOCATION_ENABLED)
                        ) {
                            intent.getBooleanExtra(LocationManager.EXTRA_LOCATION_ENABLED, false)
                        } else {
                            isLocationEnabled()
                        }
                        _isGlobalLocationEnabled.value = enabled
                        refreshProviderStatuses()
                    }
                    LocationManager.PROVIDERS_CHANGED_ACTION -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            intent.getStringExtra(LocationManager.EXTRA_PROVIDER_NAME)
                            intent.getBooleanExtra(LocationManager.EXTRA_PROVIDER_ENABLED, false)
                        }
                        refreshProviderStatuses()
                    }
                    else -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                            intent?.action == LocationManager.ACTION_GNSS_CAPABILITIES_CHANGED
                        ) {
                            @Suppress("DEPRECATION")
                            val caps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                intent.getParcelableExtra(
                                    LocationManager.EXTRA_GNSS_CAPABILITIES,
                                    GnssCapabilities::class.java
                                )
                            } else {
                                intent.getParcelableExtra(LocationManager.EXTRA_GNSS_CAPABILITIES)
                            }
                            onGnssCapabilitiesChanged?.invoke(caps)
                        }
                    }
                }
            }
        }
        providerChangeReceiver = receiver
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    /**
     * Unregisters the provider/mode change [BroadcastReceiver] if registered.
     */
    fun unregisterProviderChangeReceiver() {
        val receiver = providerChangeReceiver ?: return
        try {
            context.unregisterReceiver(receiver)
        } catch (e: Exception) {
            // Ignored
        } finally {
            providerChangeReceiver = null
        }
    }

    /**
     * Extracts and maps all telemetry fields from an Android [Location] instance.
     */
    fun mapLocationToData(location: Location): LocationData {
        val isMock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock
        } else {
            @Suppress("DEPRECATION")
            location.isFromMockProvider
        }

        val vertAcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && location.hasVerticalAccuracy()) {
            location.verticalAccuracyMeters
        } else null

        val speedAcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && location.hasSpeedAccuracy()) {
            location.speedAccuracyMetersPerSecond
        } else null

        val bearingAcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && location.hasBearingAccuracy()) {
            location.bearingAccuracyDegrees
        } else null

        val elapsedAgeMs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            location.elapsedRealtimeAgeMillis
        } else null

        val elapsedUncertaintyNs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            location.hasElapsedRealtimeUncertaintyNanos()
        ) {
            location.elapsedRealtimeUncertaintyNanos
        } else null

        val mslAlt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            location.hasMslAltitude()
        ) {
            location.mslAltitudeMeters
        } else null

        val mslAltAcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            location.hasMslAltitudeAccuracy()
        ) {
            location.mslAltitudeAccuracyMeters
        } else null

        return LocationData(
            latitude = location.latitude,
            longitude = location.longitude,
            altitudeMeters = if (location.hasAltitude()) location.altitude else null,
            verticalAccuracyMeters = vertAcc,
            speedMetersPerSecond = if (location.hasSpeed()) location.speed else null,
            speedAccuracyMps = speedAcc,
            bearingDegrees = if (location.hasBearing()) location.bearing else null,
            bearingAccuracyDegrees = bearingAcc,
            horizontalAccuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
            timeMillis = location.time,
            elapsedRealtimeNanos = location.elapsedRealtimeNanos,
            provider = location.provider ?: "",
            isMock = isMock,
            isComplete = location.isComplete,
            elapsedRealtimeAgeMillis = elapsedAgeMs,
            elapsedRealtimeUncertaintyNanos = elapsedUncertaintyNs,
            mslAltitudeMeters = mslAlt,
            mslAltitudeAccuracyMeters = mslAltAcc
        )
    }

    /**
     * Captures a [SystemClockSnapshot] reading [SystemClock.elapsedRealtime],
     * [SystemClock.elapsedRealtimeNanos], [SystemClock.currentGnssTimeClock] (API 29+),
     * and [SystemClock.currentNetworkTimeClock] (API 33+).
     */
    fun getSystemClockSnapshot(): SystemClockSnapshot {
        val gnssMs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { SystemClock.currentGnssTimeClock().millis() }.getOrNull()
        } else {
            null
        }
        val networkMs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { SystemClock.currentNetworkTimeClock().millis() }.getOrNull()
        } else {
            null
        }
        return SystemClockSnapshot(
            elapsedRealtimeMs = SystemClock.elapsedRealtime(),
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(),
            gnssTimeClockMillis = gnssMs,
            networkTimeClockMillis = networkMs
        )
    }

    /**
     * Formats a latitude or longitude coordinate using [Location.convert] with
     * [Location.FORMAT_DEGREES], [Location.FORMAT_MINUTES], or [Location.FORMAT_SECONDS].
     */
    fun formatCoordinate(coordinate: Double, format: Int = Location.FORMAT_DEGREES): String {
        return runCatching { Location.convert(coordinate, format) }
            .getOrElse { coordinate.toString() }
    }

    /**
     * Queries [LocationManager.getBestProvider] using [android.location.Criteria] accuracy.
     */
    @Suppress("DEPRECATION")
    fun getBestProvider(
        accuracy: Int = android.location.Criteria.ACCURACY_FINE,
        enabledOnly: Boolean = true
    ): String? {
        val lm = locationManager ?: return null
        return runCatching {
            val criteria = android.location.Criteria().apply { this.accuracy = accuracy }
            lm.getBestProvider(criteria, enabledOnly)
        }.getOrNull()
    }
}
