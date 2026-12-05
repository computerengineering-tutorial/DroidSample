package com.example.droidsample.localnet

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.uwb.RangingCapabilities
import androidx.core.uwb.RangingParameters
import androidx.core.uwb.RangingResult
import androidx.core.uwb.UwbClientSessionScope
import androidx.core.uwb.UwbControleeSessionScope
import androidx.core.uwb.UwbControllerSessionScope
import androidx.core.uwb.UwbManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart

/**
 * Manages Ultra-Wideband (UWB) session scope creation and ranging measurements
 * (distance, azimuth, elevation) via Jetpack's [UwbManager].
 */
class UwbRangingManager(
    context: Context
) {

    private val appContext: Context = context.applicationContext

    private val _isSupported = MutableStateFlow(checkHardwareSupport())
    val isSupported: StateFlow<Boolean> = _isSupported.asStateFlow()

    private val _capabilities = MutableStateFlow(
        UwbCapabilities(isSupported = _isSupported.value)
    )
    val capabilities: StateFlow<UwbCapabilities> = _capabilities.asStateFlow()

    private val _rangingResult = MutableStateFlow<UwbRangingResult>(
        if (_isSupported.value) UwbRangingResult.Idle else UwbRangingResult.Unsupported
    )
    val rangingResult: StateFlow<UwbRangingResult> = _rangingResult.asStateFlow()

    private val uwbManager: UwbManager? by lazy {
        if (_isSupported.value) {
            runCatching { UwbManager.createInstance(appContext) }.getOrNull()
        } else {
            null
        }
    }

    /**
     * Checks whether the device declares the `android.hardware.uwb` system feature.
     */
    fun checkHardwareSupport(): Boolean {
        return appContext.packageManager.hasSystemFeature(FEATURE_UWB)
    }

    /**
     * Returns true if the `UWB_RANGING` runtime permission is granted (required on API 31+).
     */
    fun hasRequiredPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.UWB_RANGING
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Creates a [UwbControleeSessionScope] for the responder/controlee role
     * and updates [capabilities].
     */
    suspend fun createControleeSessionScope(): Result<UwbControleeSessionScope> {
        val manager = validatePreconditions()
            .getOrElse { return Result.failure(it) }

        return runCatching {
            manager.controleeSessionScope().also { scope ->
                updateCapabilities(scope.rangingCapabilities)
            }
        }.onFailure { error ->
            _rangingResult.value = UwbRangingResult.Error(
                error.message ?: "Failed to create UWB controlee session scope"
            )
        }
    }

    /**
     * Creates a [UwbControllerSessionScope] for the initiator/controller role
     * and updates [capabilities].
     */
    suspend fun createControllerSessionScope(): Result<UwbControllerSessionScope> {
        val manager = validatePreconditions()
            .getOrElse { return Result.failure(it) }

        return runCatching {
            manager.controllerSessionScope().also { scope ->
                updateCapabilities(scope.rangingCapabilities)
            }
        }.onFailure { error ->
            _rangingResult.value = UwbRangingResult.Error(
                error.message ?: "Failed to create UWB controller session scope"
            )
        }
    }

    /**
     * Starts a UWB ranging session using [sessionScope] and [parameters], returning a [Flow]
     * of [UwbRangingResult] updates (distance, azimuth, elevation, or peer disconnection).
     */
    fun observeRanging(
        sessionScope: UwbClientSessionScope,
        parameters: RangingParameters
    ): Flow<UwbRangingResult> {
        if (!_isSupported.value) {
            return flow { emit(UwbRangingResult.Unsupported) }
        }
        if (!hasRequiredPermission()) {
            return flow {
                emit(UwbRangingResult.Error("Missing UWB_RANGING permission"))
            }
        }

        updateCapabilities(sessionScope.rangingCapabilities)

        return sessionScope.prepareSession(parameters)
            .map { result -> result.toModel() }
            .onStart {
                _rangingResult.value = UwbRangingResult.Initializing
                emit(UwbRangingResult.Initializing)
            }
            .onEach { mapped ->
                _rangingResult.value = mapped
            }
            .catch { error ->
                val errState = UwbRangingResult.Error(
                    error.message ?: "UWB ranging session error"
                )
                _rangingResult.value = errState
                emit(errState)
            }
    }

    private fun validatePreconditions(): Result<UwbManager> {
        if (!_isSupported.value) {
            _rangingResult.value = UwbRangingResult.Unsupported
            return Result.failure(UnsupportedOperationException("UWB hardware is not supported"))
        }
        if (!hasRequiredPermission()) {
            val err = SecurityException("Missing UWB_RANGING permission")
            _rangingResult.value = UwbRangingResult.Error(err.message ?: "Missing permission")
            return Result.failure(err)
        }
        val manager = uwbManager ?: run {
            _rangingResult.value = UwbRangingResult.Unsupported
            return Result.failure(UnsupportedOperationException("UwbManager unavailable"))
        }
        return Result.success(manager)
    }

    private fun updateCapabilities(caps: RangingCapabilities) {
        _capabilities.value = UwbCapabilities(
            isSupported = true,
            supportsDistance = caps.isDistanceSupported,
            supportsAzimuth = caps.isAzimuthalAngleSupported,
            supportsElevation = caps.isElevationAngleSupported,
            minRangingIntervalMs = caps.minRangingInterval
        )
    }

    private fun RangingResult.toModel(): UwbRangingResult {
        val peerHex = device.address.address.joinToString(":") { byte ->
            "%02X".format(byte)
        }
        return when (this) {
            is RangingResult.RangingResultPosition -> {
                UwbRangingResult.Active(
                    UwbRangingMeasurement(
                        peerAddress = peerHex,
                        distanceMeters = position.distance?.value,
                        azimuthDegrees = position.azimuth?.value,
                        elevationDegrees = position.elevation?.value,
                        elapsedRealtimeNanos = position.elapsedRealtimeNanos
                    )
                )
            }

            is RangingResult.RangingResultPeerDisconnected -> {
                UwbRangingResult.PeerDisconnected(
                    peerAddress = peerHex,
                    reason = 0
                )
            }

            else -> UwbRangingResult.Error("Unknown UWB ranging result: $this")
        }
    }

    companion object {
        const val FEATURE_UWB = "android.hardware.uwb"
    }
}
