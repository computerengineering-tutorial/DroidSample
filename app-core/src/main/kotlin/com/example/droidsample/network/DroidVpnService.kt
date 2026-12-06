package com.example.droidsample.network

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.IpPrefix
import android.net.ProxyInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.OsConstants
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Snapshot of [DroidVpnService] TUN lifecycle and `VpnService` state.
 */
data class VpnTunnelStatus(
    val isRunning: Boolean = false,
    val sessionName: String = "DroidSampleVPN",
    val tunFd: Int? = null,
    val localAddress: String = "10.8.0.2/24",
    val dnsServer: String = "1.1.1.1",
    val mtu: Int = 1400,
    val protectedSocketOk: Boolean = false,
    val isAlwaysOn: Boolean = false,
    val isLockdownEnabled: Boolean = false,
    val bypassAllowed: Boolean = false,
    val appFilterMode: String = "None",
    val httpProxySummary: String = "None",
    val lastEvent: String = "Idle"
)

/**
 * Local diagnostic [VpnService] implementation demonstrating `VpnService.Builder`,
 * `VpnService.prepare(context)`, `VpnService.protect(socket)`, and [ParcelFileDescriptor]
 * TUN interface lifecycle management.
 *
 * Requires `<service>` registration with `BIND_VPN_SERVICE` permission in `AndroidManifest.xml`.
 */
class DroidVpnService : VpnService() {

    private var tunInterface: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return when (intent?.action) {
            ACTION_STOP -> {
                stopVpnTunnel("Stopped by user")
                stopSelf()
                START_NOT_STICKY
            }
            else -> {
                val session = intent?.getStringExtra(EXTRA_SESSION_NAME)?.ifBlank { null }
                    ?: "DroidSampleVPN"
                val mtu = intent?.getIntExtra(EXTRA_MTU, 1400)?.coerceIn(1280, 1500) ?: 1400
                val allowBypass = intent?.getBooleanExtra(EXTRA_ALLOW_BYPASS, false) ?: false
                val allowedPkg = intent?.getStringExtra(EXTRA_ALLOWED_PACKAGE)?.ifBlank { null }
                val disallowedPkg = intent?.getStringExtra(EXTRA_DISALLOWED_PACKAGE)?.ifBlank { null }
                val proxyHost = intent?.getStringExtra(EXTRA_HTTP_PROXY_HOST)?.ifBlank { null }
                val proxyPort = intent?.getIntExtra(EXTRA_HTTP_PROXY_PORT, 8080) ?: 8080
                val bindUnderlying = intent?.getBooleanExtra(EXTRA_BIND_UNDERLYING, true) ?: true
                startVpnTunnel(
                    sessionName = session,
                    mtu = mtu,
                    allowBypass = allowBypass,
                    allowedPackage = allowedPkg,
                    disallowedPackage = disallowedPkg,
                    proxyHost = proxyHost,
                    proxyPort = proxyPort,
                    bindUnderlying = bindUnderlying
                )
                START_STICKY
            }
        }
    }

    private fun startVpnTunnel(
        sessionName: String,
        mtu: Int,
        allowBypass: Boolean,
        allowedPackage: String?,
        disallowedPackage: String?,
        proxyHost: String?,
        proxyPort: Int,
        bindUnderlying: Boolean
    ) {
        stopVpnTunnel("Restarting tunnel")
        try {
            val builder = Builder()
                .setSession(sessionName)
                .addAddress("10.8.0.2", 24)
                .addRoute("0.0.0.0", 0)
                .addDnsServer("1.1.1.1")
                .addSearchDomain("droidsample.local")
                .setMtu(mtu)
                .setBlocking(false)
                .allowFamily(OsConstants.AF_INET)

            if (allowBypass) {
                builder.allowBypass()
            }

            // addAllowedApplication and addDisallowedApplication are mutually exclusive
            var appFilterSummary = "None"
            if (allowedPackage != null) {
                runCatching {
                    builder.addAllowedApplication(allowedPackage)
                    appFilterSummary = "Allowed: $allowedPackage"
                }.onFailure {
                    appFilterSummary = "Allowed failed: ${it.message}"
                }
            } else if (disallowedPackage != null) {
                runCatching {
                    builder.addDisallowedApplication(disallowedPackage)
                    appFilterSummary = "Disallowed: $disallowedPackage"
                }.onFailure {
                    appFilterSummary = "Disallowed failed: ${it.message}"
                }
            }

            val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                val configurePendingIntent = PendingIntent.getActivity(
                    this,
                    0,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.setConfigureIntent(configurePendingIntent)
            }

            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val underlying = if (bindUnderlying) cm?.activeNetwork?.let { arrayOf(it) } else null
            if (underlying != null) {
                builder.setUnderlyingNetworks(underlying)
            }

            var proxySummary = "None"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
                if (proxyHost != null) {
                    val proxy = ProxyInfo.buildDirectProxy(proxyHost, proxyPort.coerceIn(1, 65535))
                    builder.setHttpProxy(proxy)
                    proxySummary = "$proxyHost:${proxyPort.coerceIn(1, 65535)}"
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching {
                    builder.excludeRoute(IpPrefix(InetAddress.getByName("192.168.0.0"), 16))
                }
            }

            val established = builder.establish()
            tunInterface = established

            if (established != null && underlying != null) {
                runCatching { setUnderlyingNetworks(underlying) }
            }

            val protectedOk = runCatching {
                DatagramSocket().use { socket -> protect(socket) }
            }.getOrDefault(false)

            val alwaysOn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) isAlwaysOn else false
            val lockdown = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) isLockdownEnabled else false

            _statusFlow.value = VpnTunnelStatus(
                isRunning = established != null,
                sessionName = sessionName,
                tunFd = established?.fd,
                localAddress = "10.8.0.2/24",
                dnsServer = "1.1.1.1",
                mtu = mtu,
                protectedSocketOk = protectedOk,
                isAlwaysOn = alwaysOn,
                isLockdownEnabled = lockdown,
                bypassAllowed = allowBypass,
                appFilterMode = appFilterSummary,
                httpProxySummary = proxySummary,
                lastEvent = if (established != null) {
                    "TUN established (fd=${established.fd}, protect=$protectedOk)"
                } else {
                    "VpnService.Builder.establish() returned null (VPN consent required)"
                }
            )
        } catch (t: Throwable) {
            _statusFlow.value = _statusFlow.value.copy(
                isRunning = false,
                tunFd = null,
                lastEvent = "Start failed: ${t::class.simpleName}: ${t.message}"
            )
        }
    }

    private fun stopVpnTunnel(reason: String) {
        runCatching { tunInterface?.close() }
        tunInterface = null
        _statusFlow.value = _statusFlow.value.copy(
            isRunning = false,
            tunFd = null,
            lastEvent = reason
        )
    }

    override fun onRevoke() {
        stopVpnTunnel("VPN revoked by system or another VPN app")
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpnTunnel("Service destroyed")
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.droidsample.network.VPN_START"
        const val ACTION_STOP = "com.example.droidsample.network.VPN_STOP"
        const val EXTRA_SESSION_NAME = "extra_session_name"
        const val EXTRA_MTU = "extra_mtu"
        const val EXTRA_ALLOW_BYPASS = "extra_allow_bypass"
        const val EXTRA_ALLOWED_PACKAGE = "extra_allowed_package"
        const val EXTRA_DISALLOWED_PACKAGE = "extra_disallowed_package"
        const val EXTRA_HTTP_PROXY_HOST = "extra_http_proxy_host"
        const val EXTRA_HTTP_PROXY_PORT = "extra_http_proxy_port"
        const val EXTRA_BIND_UNDERLYING = "extra_bind_underlying"

        private val _statusFlow = MutableStateFlow(VpnTunnelStatus())

        /**
         * Observable [StateFlow] of the current [DroidVpnService] TUN tunnel status.
         */
        val statusFlow: StateFlow<VpnTunnelStatus> = _statusFlow.asStateFlow()

        /**
         * Checks whether VPN consent is needed via [VpnService.prepare].
         *
         * @return An [Intent] to launch with `ActivityResultLauncher` if user consent is required,
         * or `null` if the app is already authorized to establish a VPN.
         */
        fun prepareVpn(context: Context): Intent? = prepare(context)

        /**
         * Starts [DroidVpnService] with the specified session name, MTU, and [VpnService.Builder] options.
         */
        fun startTunnel(
            context: Context,
            sessionName: String = "DroidSampleVPN",
            mtu: Int = 1400,
            allowBypass: Boolean = false,
            allowedPackage: String? = null,
            disallowedPackage: String? = null,
            httpProxyHost: String? = null,
            httpProxyPort: Int = 8080,
            bindUnderlyingNetworks: Boolean = true
        ) {
            val intent = Intent(context, DroidVpnService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SESSION_NAME, sessionName)
                putExtra(EXTRA_MTU, mtu)
                putExtra(EXTRA_ALLOW_BYPASS, allowBypass)
                putExtra(EXTRA_ALLOWED_PACKAGE, allowedPackage)
                putExtra(EXTRA_DISALLOWED_PACKAGE, disallowedPackage)
                putExtra(EXTRA_HTTP_PROXY_HOST, httpProxyHost)
                putExtra(EXTRA_HTTP_PROXY_PORT, httpProxyPort)
                putExtra(EXTRA_BIND_UNDERLYING, bindUnderlyingNetworks)
            }
            context.startService(intent)
        }

        /**
         * Stops [DroidVpnService] and closes any active TUN [ParcelFileDescriptor].
         */
        fun stopTunnel(context: Context) {
            val intent = Intent(context, DroidVpnService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
