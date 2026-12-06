package com.example.droidsample.localnet

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.nsd.AdvertisingRequest
import android.net.nsd.DiscoveryRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import kotlin.coroutines.resume

/**
 * Manages Network Service Discovery (NSD / mDNS) service registration, discovery, and resolution,
 * supporting both API 34+ [NsdManager.ServiceInfoCallback] and legacy [NsdManager.ResolveListener].
 */
class NsdDiscoveryManager(
    context: Context
) : AutoCloseable {

    private val appContext: Context = context.applicationContext
    private val nsdManager: NsdManager? =
        appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val executor: Executor = ContextCompat.getMainExecutor(appContext)

    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    @Suppress("DEPRECATION")
    private var activeResolveListener: NsdManager.ResolveListener? = null
    private val activeServiceInfoCallbacks = CopyOnWriteArrayList<NsdManager.ServiceInfoCallback>()
    private var stateReceiverRegistered = false

    private val _nsdEnabled = MutableStateFlow(true)

    /** Whether the platform NSD daemon is enabled according to [NsdManager.ACTION_NSD_STATE_CHANGED]. */
    val nsdEnabled: StateFlow<Boolean> = _nsdEnabled.asStateFlow()

    private val _discoveryState = MutableStateFlow<NsdDiscoveryState>(NsdDiscoveryState.Idle)
    val discoveryState: StateFlow<NsdDiscoveryState> = _discoveryState.asStateFlow()

    private val _discoveredServices = MutableStateFlow<List<NsdServiceRecord>>(emptyList())
    val discoveredServices: StateFlow<List<NsdServiceRecord>> = _discoveredServices.asStateFlow()

    private val nsdStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action == NsdManager.ACTION_NSD_STATE_CHANGED) {
                val state = intent.getIntExtra(
                    NsdManager.EXTRA_NSD_STATE,
                    NsdManager.NSD_STATE_ENABLED
                )
                _nsdEnabled.value = when (state) {
                    NsdManager.NSD_STATE_ENABLED -> true
                    NsdManager.NSD_STATE_DISABLED -> false
                    else -> _nsdEnabled.value
                }
            }
        }
    }

    init {
        if (nsdManager != null) {
            ContextCompat.registerReceiver(
                appContext,
                nsdStateReceiver,
                IntentFilter(NsdManager.ACTION_NSD_STATE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            stateReceiverRegistered = true
        }
    }

    /**
     * Builds an [AdvertisingRequest] for mDNS service advertisement on API 35+.
     */
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    fun buildAdvertisingRequest(
        serviceName: String,
        serviceType: String,
        port: Int,
        txtAttributes: Map<String, String> = emptyMap(),
        skipProbing: Boolean = false,
        subtypes: Set<String> = emptySet()
    ): AdvertisingRequest {
        val serviceInfo = NsdServiceInfo().apply {
            this.serviceName = serviceName
            this.serviceType = serviceType
            this.port = port
            if (subtypes.isNotEmpty()) {
                this.subtypes = subtypes
            }
            txtAttributes.forEach { (key, value) ->
                setAttribute(key, value)
            }
        }
        return AdvertisingRequest.Builder(serviceInfo).apply {
            setProtocolType(NsdManager.PROTOCOL_DNS_SD)
            if (skipProbing) {
                setFlags(AdvertisingRequest.FLAG_SKIP_PROBING)
            }
        }.build()
    }

    /**
     * Registers a local network service via mDNS/NSD, using [AdvertisingRequest] on API 35+.
     */
    suspend fun registerService(
        serviceName: String,
        serviceType: String,
        port: Int,
        txtAttributes: Map<String, String> = emptyMap(),
        skipProbing: Boolean = false,
        subtypes: Set<String> = emptySet()
    ): Result<NsdServiceRecord> {
        val manager = nsdManager
            ?: return Result.failure(UnsupportedOperationException("NsdManager unavailable"))

        unregisterService()

        val (serviceInfo, protocolType) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val advRequest = buildAdvertisingRequest(
                serviceName = serviceName,
                serviceType = serviceType,
                port = port,
                txtAttributes = txtAttributes,
                skipProbing = skipProbing,
                subtypes = subtypes
            )
            val advFlags = advRequest.getFlags()
            if (advFlags != 0L) {
                _registrationState.value = NsdRegistrationState.Registering(advRequest.serviceInfo.serviceName ?: serviceName)
            }
            advRequest.serviceInfo to advRequest.protocolType
        } else {
            val info = NsdServiceInfo().apply {
                this.serviceName = serviceName
                this.serviceType = serviceType
                this.port = port
                txtAttributes.forEach { (key, value) ->
                    setAttribute(key, value)
                }
            }
            info to NsdManager.PROTOCOL_DNS_SD
        }

        return suspendCancellableCoroutine { cont ->
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(registeredInfo: NsdServiceInfo) {
                    val actualName = registeredInfo.serviceName ?: serviceName
                    _discoveryState.value = NsdDiscoveryState.Registered(
                        serviceName = actualName,
                        serviceType = serviceType,
                        port = port
                    )
                    if (cont.isActive) {
                        cont.resume(
                            Result.success(
                                NsdServiceRecord(
                                    name = actualName,
                                    type = serviceType,
                                    port = port,
                                    txtAttributes = txtAttributes,
                                    isResolved = true
                                )
                            )
                        )
                    }
                }

                override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                    _discoveryState.value = NsdDiscoveryState.Error(
                        message = "Service registration failed ($errorCode)",
                        errorCode = errorCode
                    )
                    if (cont.isActive) {
                        cont.resume(
                            Result.failure(IllegalStateException("NSD registration failed ($errorCode)"))
                        )
                    }
                }

                override fun onServiceUnregistered(info: NsdServiceInfo) {
                    if (_discoveryState.value is NsdDiscoveryState.Registered) {
                        _discoveryState.value = NsdDiscoveryState.Idle
                    }
                }

                override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                    _discoveryState.value = NsdDiscoveryState.Error(
                        message = "Service unregistration failed ($errorCode)",
                        errorCode = errorCode
                    )
                }
            }
            registrationListener = listener
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                manager.registerService(serviceInfo, protocolType, executor, listener)
            } else {
                manager.registerService(serviceInfo, protocolType, listener)
            }
        }
    }

    /**
     * Unregisters the currently registered NSD service, if any.
     */
    fun unregisterService() {
        val listener = registrationListener ?: return
        registrationListener = null
        runCatching { nsdManager?.unregisterService(listener) }
        if (_discoveryState.value is NsdDiscoveryState.Registered) {
            _discoveryState.value = NsdDiscoveryState.Idle
        }
    }

    /**
     * Starts discovering NSD services of [serviceType] (e.g., `"_http._tcp."`),
     * optionally filtering by [subtype] via [DiscoveryRequest] on API 35+.
     */
    fun discoverServices(serviceType: String, subtype: String? = null): Result<Unit> {
        val manager = nsdManager
            ?: return Result.failure(UnsupportedOperationException("NsdManager unavailable"))

        stopDiscovery()
        _discoveredServices.value = emptyList()

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                _discoveryState.value = NsdDiscoveryState.Discovering(regType)
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                val record = NsdServiceRecord(
                    name = serviceInfo.serviceName.orEmpty(),
                    type = serviceInfo.serviceType.orEmpty(),
                    isResolved = false
                )
                upsertServiceRecord(record)
                resolveServiceInternal(serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val name = serviceInfo.serviceName.orEmpty()
                _discoveredServices.value = _discoveredServices.value.filterNot { it.name == name }
            }

            override fun onDiscoveryStopped(serviceTypeStopped: String) {
                if (_discoveryState.value is NsdDiscoveryState.Discovering) {
                    _discoveryState.value = NsdDiscoveryState.Idle
                }
            }

            override fun onStartDiscoveryFailed(serviceTypeFailed: String, errorCode: Int) {
                _discoveryState.value = NsdDiscoveryState.Error(
                    message = "Start discovery failed ($errorCode)",
                    errorCode = errorCode
                )
                runCatching { manager.stopServiceDiscovery(this) }
            }

            override fun onStopDiscoveryFailed(serviceTypeFailed: String, errorCode: Int) {
                _discoveryState.value = NsdDiscoveryState.Error(
                    message = "Stop discovery failed ($errorCode)",
                    errorCode = errorCode
                )
                runCatching { manager.stopServiceDiscovery(this) }
            }
        }

        discoveryListener = listener
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                val request = DiscoveryRequest.Builder(serviceType).apply {
                    if (!subtype.isNullOrBlank()) {
                        setSubtype(subtype.trim())
                    }
                }.build()
                val activeSubtype = request.getSubtype()
                if (!activeSubtype.isNullOrEmpty()) {
                    _discoveryState.value = NsdDiscoveryState.Discovering("$serviceType ($activeSubtype)")
                }
                manager.discoverServices(request, executor, listener)
            } else {
                manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
            }
        }.onFailure { error ->
            discoveryListener = null
            _discoveryState.value = NsdDiscoveryState.Error(
                message = error.message ?: "Failed to start discovery"
            )
        }
    }

    /**
     * Stops active NSD service discovery and clears any API 34+ service info callbacks.
     */
    fun stopDiscovery() {
        val listener = discoveryListener
        discoveryListener = null
        if (listener != null) {
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        clearServiceInfoCallbacks()
        if (_discoveryState.value is NsdDiscoveryState.Discovering) {
            _discoveryState.value = NsdDiscoveryState.Idle
        }
    }

    /**
     * Resolves a discovered [NsdServiceInfo] to host, port, and TXT attributes.
     */
    suspend fun resolveService(serviceInfo: NsdServiceInfo): Result<NsdServiceRecord> {
        val manager = nsdManager
            ?: return Result.failure(UnsupportedOperationException("NsdManager unavailable"))

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            resolveWithServiceInfoCallback(manager, serviceInfo)
        } else {
            resolveWithLegacyListener(manager, serviceInfo)
        }
    }

    override fun close() {
        stopActiveResolution()
        stopDiscovery()
        unregisterService()
        if (stateReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(nsdStateReceiver) }
            stateReceiverRegistered = false
        }
    }

    /**
     * Stops any in-flight legacy NSD service resolution via [NsdManager.stopServiceResolution] (API 29+).
     */
    fun stopActiveResolution(): Result<Unit> {
        val manager = nsdManager
            ?: return Result.failure(UnsupportedOperationException("NsdManager unavailable"))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return Result.failure(UnsupportedOperationException("stopServiceResolution requires API 29+"))
        }
        val listener = activeResolveListener
            ?: return Result.success(Unit)
        activeResolveListener = null
        return runCatching {
            manager.stopServiceResolution(listener)
        }
    }

    /**
     * Removes a TXT attribute key from [info] via [NsdServiceInfo.removeAttribute] and returns
     * the updated [NsdServiceRecord].
     */
    fun removeServiceAttribute(info: NsdServiceInfo, key: String): NsdServiceRecord {
        info.removeAttribute(key)
        return info.toRecord()
    }

    /**
     * Returns a human-readable label for an [NsdManager] failure code.
     */
    fun describeNsdFailure(errorCode: Int): String = when (errorCode) {
        NsdManager.FAILURE_INTERNAL_ERROR -> "INTERNAL_ERROR"
        NsdManager.FAILURE_ALREADY_ACTIVE -> "ALREADY_ACTIVE"
        NsdManager.FAILURE_MAX_LIMIT -> "MAX_LIMIT"
        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            when (errorCode) {
                NsdManager.FAILURE_OPERATION_NOT_RUNNING -> "OPERATION_NOT_RUNNING"
                NsdManager.FAILURE_BAD_PARAMETERS -> "BAD_PARAMETERS"
                else -> "ERR_$errorCode"
            }
        } else {
            "ERR_$errorCode"
        }
    }

    private fun resolveServiceInternal(serviceInfo: NsdServiceInfo) {
        val manager = nsdManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            registerServiceInfoCallbackInternal(manager, serviceInfo, onResolved = null)
        } else {
            resolveWithLegacyListenerAsync(manager, serviceInfo, onResolved = null)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun resolveWithServiceInfoCallback(
        manager: NsdManager,
        serviceInfo: NsdServiceInfo
    ): Result<NsdServiceRecord> = suspendCancellableCoroutine { cont ->
        registerServiceInfoCallbackInternal(manager, serviceInfo) { result ->
            if (cont.isActive) cont.resume(result)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun registerServiceInfoCallbackInternal(
        manager: NsdManager,
        serviceInfo: NsdServiceInfo,
        onResolved: ((Result<NsdServiceRecord>) -> Unit)?
    ) {
        var callbackRef: NsdManager.ServiceInfoCallback? = null
        val callback = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                callbackRef?.let { activeServiceInfoCallbacks.remove(it) }
                onResolved?.invoke(
                    Result.failure(IllegalStateException("ServiceInfoCallback failed ($errorCode)"))
                )
            }

            override fun onServiceUpdated(updatedInfo: NsdServiceInfo) {
                val record = updatedInfo.toRecord()
                upsertServiceRecord(record)
                onResolved?.invoke(Result.success(record))
                // Unregister after first resolution if invoked for one-shot resolveService()
                if (onResolved != null) {
                    callbackRef?.let { cb ->
                        activeServiceInfoCallbacks.remove(cb)
                        runCatching { manager.unregisterServiceInfoCallback(cb) }
                    }
                }
            }

            override fun onServiceLost() {
                val name = serviceInfo.serviceName.orEmpty()
                _discoveredServices.value = _discoveredServices.value.filterNot { it.name == name }
            }

            override fun onServiceInfoCallbackUnregistered() {
                callbackRef?.let { activeServiceInfoCallbacks.remove(it) }
            }
        }
        callbackRef = callback
        activeServiceInfoCallbacks.add(callback)
        manager.registerServiceInfoCallback(serviceInfo, executor, callback)
    }

    private suspend fun resolveWithLegacyListener(
        manager: NsdManager,
        serviceInfo: NsdServiceInfo
    ): Result<NsdServiceRecord> = suspendCancellableCoroutine { cont ->
        resolveWithLegacyListenerAsync(manager, serviceInfo) { result ->
            if (cont.isActive) cont.resume(result)
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveWithLegacyListenerAsync(
        manager: NsdManager,
        serviceInfo: NsdServiceInfo,
        onResolved: ((Result<NsdServiceRecord>) -> Unit)?
    ) {
        val listener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                if (activeResolveListener === this) {
                    activeResolveListener = null
                }
                val label = describeNsdFailure(errorCode)
                onResolved?.invoke(
                    Result.failure(IllegalStateException("NSD resolve failed: $label ($errorCode)"))
                )
            }

            override fun onServiceResolved(resolvedInfo: NsdServiceInfo) {
                if (activeResolveListener === this) {
                    activeResolveListener = null
                }
                val record = resolvedInfo.toRecord()
                upsertServiceRecord(record)
                onResolved?.invoke(Result.success(record))
            }
        }
        activeResolveListener = listener
        manager.resolveService(serviceInfo, listener)
    }

    private fun clearServiceInfoCallbacks() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val manager = nsdManager ?: return
            activeServiceInfoCallbacks.forEach { cb ->
                runCatching { manager.unregisterServiceInfoCallback(cb) }
            }
        }
        activeServiceInfoCallbacks.clear()
    }

    private fun upsertServiceRecord(record: NsdServiceRecord) {
        val current = _discoveredServices.value.toMutableList()
        val index = current.indexOfFirst { it.name == record.name && it.type == record.type }
        if (index >= 0) {
            current[index] = record
        } else {
            current.add(record)
        }
        _discoveredServices.value = current
    }

    private fun NsdServiceInfo.toRecord(): NsdServiceRecord {
        val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            hostAddresses.mapNotNull { it.hostAddress }
        } else {
            @Suppress("DEPRECATION")
            listOfNotNull(host?.hostAddress)
        }
        val resolvedHost = addresses.firstOrNull()
        val resolvedHostname = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            hostname?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val resolvedNetwork = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            network?.toString()
        } else {
            null
        }
        val resolvedSubtypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            subtypes.toSet()
        } else {
            emptySet()
        }
        val attrs = attributes.mapValues { (_, bytes) ->
            bytes?.decodeToString().orEmpty()
        }
        return NsdServiceRecord(
            name = serviceName.orEmpty(),
            type = serviceType.orEmpty(),
            host = resolvedHost,
            port = port,
            txtAttributes = attrs,
            isResolved = resolvedHost != null,
            hostname = resolvedHostname,
            hostAddresses = addresses,
            networkName = resolvedNetwork,
            subtypes = resolvedSubtypes
        )
    }
}
