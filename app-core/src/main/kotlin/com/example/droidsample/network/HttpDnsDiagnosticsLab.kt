package com.example.droidsample.network

import android.content.Context
import android.net.CaptivePortal
import android.net.ConnectivityManager
import android.net.DnsResolver
import android.net.Network
import android.net.NetworkCapabilities
import android.net.ProxyInfo
import android.net.Uri
import android.net.http.ConnectionMigrationOptions
import android.net.http.DnsOptions
import android.net.http.HeaderBlock
import android.net.http.HttpEngine
import android.net.http.HttpException
import android.net.http.QuicOptions
import android.net.http.UrlRequest
import android.net.http.UrlResponseInfo
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.ext.SdkExtensions
import androidx.annotation.RequiresApi
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.time.Duration
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * DNS record types supported by [HttpDnsDiagnosticsLab.queryDnsAsync].
 */
enum class DnsRecordType(val label: String, val qtype: Int) {
    A("A (IPv4)", 1),
    AAAA("AAAA (IPv6)", 28),
    TXT("TXT (Raw Query)", 16)
}

/**
 * Diagnostic summary of building an [HttpEngine] with [ConnectionMigrationOptions],
 * [DnsOptions], and [QuicOptions] (API 34+ / Extension S+7).
 */
data class HttpEngineConfigSummary(
    val isSupportedApi: Boolean,
    val sdkExtensionVersion: Int = 0,
    val engineVersion: String = "",
    val defaultUserAgent: String = "",
    val quicEnabled: Boolean = false,
    val http2Enabled: Boolean = false,
    val brotliEnabled: Boolean = false,
    val migrationPolicySummary: String = "",
    val dnsOptionsSummary: String = "",
    val quicOptionsSummary: String = "",
    val error: String? = null
)

/**
 * Result of executing an HTTP probe via [HttpEngine.newUrlRequestBuilder] and reading [HeaderBlock].
 */
data class HttpEngineProbeResult(
    val url: String,
    val statusCode: Int = 0,
    val statusText: String = "",
    val negotiatedProtocol: String = "",
    val wasCached: Boolean = false,
    val receivedByteCount: Long = 0L,
    val responseHeaders: Map<String, List<String>> = emptyMap(),
    val error: String? = null
)

/**
 * Result of an asynchronous [DnsResolver] query (A, AAAA, or TXT).
 */
data class DnsResolverResult(
    val domain: String,
    val recordType: DnsRecordType,
    val answers: List<String> = emptyList(),
    val rcode: Int = 0,
    val latencyMs: Long = 0L,
    val error: String? = null
)

/**
 * Diagnostic snapshot for [ProxyInfo], [CaptivePortal], and [Network.bindSocket].
 */
data class ProxyAndSocketDiagnostics(
    val directProxySummary: String = "",
    val pacProxySummary: String = "",
    val systemDefaultProxySummary: String = "",
    val hasCaptivePortalCapability: Boolean = false,
    val captivePortalApiNote: String = "",
    val bindSocketTarget: String = "",
    val bindSocketSucceeded: Boolean = false,
    val bindSocketDetail: String = ""
)

/**
 * Lab for Android's modern HTTP stack (`android.net.http.HttpEngine`, API 34+),
 * asynchronous `android.net.DnsResolver` (API 29+), `ProxyInfo` builders,
 * `CaptivePortal` capability checks, and `Network.bindSocket` diagnostics.
 */
class HttpDnsDiagnosticsLab(context: Context) {

    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = Executor { runnable -> mainHandler.post(runnable) }
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private var activeHttpEngine: HttpEngine? = null

    /**
     * Checks whether `android.net.http.HttpEngine` is available on the current device
     * (Android 14 / API 34+, or Android S+ with R/S extension >= 7).
     */
    fun isHttpEngineSupported(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 7
        } else {
            false
        }
    }

    /**
     * Builds and inspects an [HttpEngine] configured with [ConnectionMigrationOptions],
     * [DnsOptions], and [QuicOptions] (API 34+).
     *
     * @param enableQuic Whether to enable QUIC / HTTP/3.
     * @param enableHttp2 Whether to enable HTTP/2.
     * @param enableBrotli Whether to enable Brotli compression.
     * @param allowedQuicHost Optional host to hint/allow for QUIC.
     */
    fun buildAndInspectHttpEngine(
        enableQuic: Boolean = true,
        enableHttp2: Boolean = true,
        enableBrotli: Boolean = true,
        allowedQuicHost: String = "www.google.com"
    ): HttpEngineConfigSummary {
        val extVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S)
        } else {
            0
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return HttpEngineConfigSummary(
                isSupportedApi = false,
                sdkExtensionVersion = extVersion,
                error = "android.net.http.HttpEngine requires Android 14 (API 34+)"
            )
        }
        return buildAndInspectHttpEngineApi34(
            extVersion = extVersion,
            enableQuic = enableQuic,
            enableHttp2 = enableHttp2,
            enableBrotli = enableBrotli,
            allowedQuicHost = allowedQuicHost
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun buildAndInspectHttpEngineApi34(
        extVersion: Int,
        enableQuic: Boolean,
        enableHttp2: Boolean,
        enableBrotli: Boolean,
        allowedQuicHost: String
    ): HttpEngineConfigSummary {
        return try {
            val migrationOptions = ConnectionMigrationOptions.Builder()
                .setDefaultNetworkMigration(ConnectionMigrationOptions.MIGRATION_OPTION_ENABLED)
                .setPathDegradationMigration(ConnectionMigrationOptions.MIGRATION_OPTION_ENABLED)
                .setAllowNonDefaultNetworkUsage(ConnectionMigrationOptions.MIGRATION_OPTION_ENABLED)
                .build()

            val dnsOptions = DnsOptions.Builder()
                .setUseHttpStackDnsResolver(DnsOptions.DNS_OPTION_ENABLED)
                .setStaleDns(DnsOptions.DNS_OPTION_ENABLED)
                .setPersistHostCache(DnsOptions.DNS_OPTION_DISABLED)
                .setPersistHostCachePeriod(Duration.ofSeconds(60))
                .build()

            val quicOptionsBuilder = QuicOptions.Builder()
                .setIdleConnectionTimeout(Duration.ofSeconds(30))
                .setInMemoryServerConfigsCacheSize(16)
            if (allowedQuicHost.isNotBlank()) {
                quicOptionsBuilder.addAllowedQuicHost(allowedQuicHost.trim())
            }
            val quicOptions = quicOptionsBuilder.build()

            val builder = HttpEngine.Builder(appContext)
                .setEnableQuic(enableQuic)
                .setEnableHttp2(enableHttp2)
                .setEnableBrotli(enableBrotli)
                .setEnableHttpCache(HttpEngine.Builder.HTTP_CACHE_IN_MEMORY, 512L * 1024L)
                .setConnectionMigrationOptions(migrationOptions)
                .setDnsOptions(dnsOptions)
                .setQuicOptions(quicOptions)

            if (allowedQuicHost.isNotBlank()) {
                builder.addQuicHint(allowedQuicHost.trim(), 443, 443)
            }

            val defaultUa = builder.defaultUserAgent
            activeHttpEngine?.let { runCatching { it.shutdown() } }
            activeHttpEngine = builder.build()

            HttpEngineConfigSummary(
                isSupportedApi = true,
                sdkExtensionVersion = extVersion,
                engineVersion = HttpEngine.getVersionString(),
                defaultUserAgent = defaultUa,
                quicEnabled = enableQuic,
                http2Enabled = enableHttp2,
                brotliEnabled = enableBrotli,
                migrationPolicySummary = "defaultNet=${migrationOptions.defaultNetworkMigration}, pathDeg=${migrationOptions.pathDegradationMigration}, nonDefault=${migrationOptions.allowNonDefaultNetworkUsage}",
                dnsOptionsSummary = "httpStackDns=${dnsOptions.useHttpStackDnsResolver}, staleDns=${dnsOptions.staleDns}",
                quicOptionsSummary = "idleTimeout=${quicOptions.idleConnectionTimeout?.seconds}s, cacheSize=${quicOptions.inMemoryServerConfigsCacheSize}"
            )
        } catch (t: Throwable) {
            HttpEngineConfigSummary(
                isSupportedApi = true,
                sdkExtensionVersion = extVersion,
                error = "${t::class.simpleName}: ${t.message}"
            )
        }
    }

    /**
     * Executes an HTTP GET probe using [HttpEngine.newUrlRequestBuilder] and captures
     * status, negotiated protocol, and response [HeaderBlock] entries (API 34+).
     *
     * @param url Target HTTPS URL to probe.
     * @param onComplete Callback invoked on the main thread with [HttpEngineProbeResult].
     */
    fun runHttpEngineProbe(
        url: String = "https://www.google.com/generate_204",
        onComplete: (HttpEngineProbeResult) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onComplete(
                HttpEngineProbeResult(
                    url = url,
                    error = "HttpEngine UrlRequest requires Android 14 (API 34+)"
                )
            )
            return
        }
        runHttpEngineProbeApi34(url, onComplete)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun runHttpEngineProbeApi34(
        url: String,
        onComplete: (HttpEngineProbeResult) -> Unit
    ) {
        try {
            val engine = activeHttpEngine ?: HttpEngine.Builder(appContext)
                .setEnableQuic(true)
                .setEnableHttp2(true)
                .build()
                .also { activeHttpEngine = it }

            val activeNet = connectivityManager?.activeNetwork
            val reqBuilder = engine.newUrlRequestBuilder(
                url,
                ioExecutor,
                object : UrlRequest.Callback {
                    override fun onRedirectReceived(
                        request: UrlRequest,
                        info: UrlResponseInfo,
                        newLocationUrl: String
                    ) {
                        request.followRedirect()
                    }

                    override fun onResponseStarted(request: UrlRequest, info: UrlResponseInfo) {
                        request.read(ByteBuffer.allocateDirect(8192))
                    }

                    override fun onReadCompleted(
                        request: UrlRequest,
                        info: UrlResponseInfo,
                        byteBuffer: ByteBuffer
                    ) {
                        byteBuffer.clear()
                        request.read(byteBuffer)
                    }

                    override fun onSucceeded(request: UrlRequest, info: UrlResponseInfo) {
                        val headerBlock: HeaderBlock = info.headers
                        val result = HttpEngineProbeResult(
                            url = info.url,
                            statusCode = info.httpStatusCode,
                            statusText = info.httpStatusText,
                            negotiatedProtocol = info.negotiatedProtocol,
                            wasCached = info.wasCached(),
                            receivedByteCount = info.receivedByteCount,
                            responseHeaders = headerBlock.asMap
                        )
                        mainHandler.post { onComplete(result) }
                    }

                    override fun onFailed(
                        request: UrlRequest,
                        info: UrlResponseInfo?,
                        error: HttpException
                    ) {
                        mainHandler.post {
                            onComplete(
                                HttpEngineProbeResult(
                                    url = url,
                                    statusCode = info?.httpStatusCode ?: 0,
                                    error = error.message ?: "HttpException"
                                )
                            )
                        }
                    }

                    override fun onCanceled(request: UrlRequest, info: UrlResponseInfo?) {
                        mainHandler.post {
                            onComplete(HttpEngineProbeResult(url = url, error = "Request canceled"))
                        }
                    }
                }
            ).setHttpMethod("GET")
                .setCacheDisabled(true)
                .addHeader("X-DroidSample-Probe", "HttpEngine")

            if (activeNet != null) {
                reqBuilder.bindToNetwork(activeNet)
            }
            reqBuilder.build().start()
        } catch (t: Throwable) {
            onComplete(HttpEngineProbeResult(url = url, error = "${t::class.simpleName}: ${t.message}"))
        }
    }

    /**
     * Performs an asynchronous DNS query via [DnsResolver] (API 29+) for A, AAAA, or TXT records.
     *
     * @param domain Hostname to resolve.
     * @param recordType Record type ([DnsRecordType.A], [DnsRecordType.AAAA], or [DnsRecordType.TXT]).
     * @param onResult Callback invoked on the main thread with [DnsResolverResult].
     */
    fun queryDnsAsync(
        domain: String,
        recordType: DnsRecordType,
        onResult: (DnsResolverResult) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            onResult(
                DnsResolverResult(
                    domain = domain,
                    recordType = recordType,
                    error = "android.net.DnsResolver requires Android 10 (API 29+)"
                )
            )
            return
        }
        queryDnsAsyncApi29(domain.trim(), recordType, onResult)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun queryDnsAsyncApi29(
        domain: String,
        recordType: DnsRecordType,
        onResult: (DnsResolverResult) -> Unit
    ) {
        if (domain.isBlank()) {
            onResult(DnsResolverResult(domain, recordType, error = "Domain cannot be blank"))
            return
        }
        val resolver = DnsResolver.getInstance()
        val network = connectivityManager?.activeNetwork
        val signal = CancellationSignal()
        val startNs = System.nanoTime()

        try {
            when (recordType) {
                DnsRecordType.A, DnsRecordType.AAAA -> {
                    val qtype = if (recordType == DnsRecordType.A) DnsResolver.TYPE_A else DnsResolver.TYPE_AAAA
                    resolver.query(
                        network,
                        domain,
                        qtype,
                        DnsResolver.FLAG_EMPTY,
                        mainExecutor,
                        signal,
                        object : DnsResolver.Callback<List<InetAddress>> {
                            override fun onAnswer(answer: List<InetAddress>, rcode: Int) {
                                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                                onResult(
                                    DnsResolverResult(
                                        domain = domain,
                                        recordType = recordType,
                                        answers = answer.mapNotNull { it.hostAddress },
                                        rcode = rcode,
                                        latencyMs = elapsedMs
                                    )
                                )
                            }

                            override fun onError(error: DnsResolver.DnsException) {
                                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                                onResult(
                                    DnsResolverResult(
                                        domain = domain,
                                        recordType = recordType,
                                        latencyMs = elapsedMs,
                                        error = "DnsException(code=${error.code}): ${error.cause?.message ?: error.message}"
                                    )
                                )
                            }
                        }
                    )
                }
                DnsRecordType.TXT -> {
                    resolver.rawQuery(
                        network,
                        domain,
                        DnsResolver.CLASS_IN,
                        DnsRecordType.TXT.qtype,
                        DnsResolver.FLAG_EMPTY,
                        mainExecutor,
                        signal,
                        object : DnsResolver.Callback<ByteArray> {
                            override fun onAnswer(answer: ByteArray, rcode: Int) {
                                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                                val txtStrings = extractPrintableTxtRecords(answer)
                                val summary = if (txtStrings.isNotEmpty()) {
                                    txtStrings
                                } else {
                                    listOf("Raw DNS wire response (${answer.size} bytes, rcode=$rcode)")
                                }
                                onResult(
                                    DnsResolverResult(
                                        domain = domain,
                                        recordType = recordType,
                                        answers = summary,
                                        rcode = rcode,
                                        latencyMs = elapsedMs
                                    )
                                )
                            }

                            override fun onError(error: DnsResolver.DnsException) {
                                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                                onResult(
                                    DnsResolverResult(
                                        domain = domain,
                                        recordType = recordType,
                                        latencyMs = elapsedMs,
                                        error = "DnsException(code=${error.code}): ${error.cause?.message ?: error.message}"
                                    )
                                )
                            }
                        }
                    )
                }
            }
        } catch (t: Throwable) {
            onResult(
                DnsResolverResult(
                    domain = domain,
                    recordType = recordType,
                    error = "${t::class.simpleName}: ${t.message}"
                )
            )
        }
    }

    /**
     * Inspects [ProxyInfo.buildDirectProxy], [ProxyInfo.buildPacProxy], [CaptivePortal] capability
     * status on the active network, and tests [Network.bindSocket] against a local/remote socket.
     *
     * @param proxyHost Hostname for sample direct proxy construction.
     * @param proxyPort Port for sample direct proxy construction.
     * @param pacUrl PAC script URL for sample PAC proxy construction.
     * @param bindTargetHost Hostname for testing [Network.bindSocket].
     */
    fun runProxyCaptiveAndBindDiagnostics(
        proxyHost: String = "proxy.droidsample.local",
        proxyPort: Int = 8080,
        pacUrl: String = "https://pac.droidsample.local/proxy.pac",
        bindTargetHost: String = "1.1.1.1"
    ): ProxyAndSocketDiagnostics {
        val directProxy = ProxyInfo.buildDirectProxy(
            proxyHost.ifBlank { "proxy.droidsample.local" },
            proxyPort.coerceIn(1, 65535),
            listOf("localhost", "127.0.0.1", "*.local")
        )
        val pacProxy = ProxyInfo.buildPacProxy(Uri.parse(pacUrl.ifBlank { "https://pac.droidsample.local/proxy.pac" }))
        val sysProxy = connectivityManager?.defaultProxy

        val activeNetwork: Network? = connectivityManager?.activeNetwork
        val caps = activeNetwork?.let { connectivityManager?.getNetworkCapabilities(it) }
        val hasCaptivePortal = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true

        var bindSuccess = false
        var bindDetail = "No active Network available"
        if (activeNetwork != null) {
            val socket = Socket()
            try {
                activeNetwork.bindSocket(socket)
                socket.connect(InetSocketAddress(bindTargetHost.ifBlank { "1.1.1.1" }, 443), 2000)
                bindSuccess = true
                bindDetail = "Bound socket to $activeNetwork and connected to $bindTargetHost:443"
            } catch (t: Throwable) {
                bindSuccess = false
                bindDetail = "bindSocket/connect: ${t::class.simpleName}: ${t.message}"
            } finally {
                runCatching { socket.close() }
            }
        }

        return ProxyAndSocketDiagnostics(
            directProxySummary = "${directProxy.host}:${directProxy.port} (valid=${directProxy.isValid}, excl=${directProxy.exclusionList.joinToString()})",
            pacProxySummary = "PAC=${pacProxy.pacFileUrl} (valid=${pacProxy.isValid})",
            systemDefaultProxySummary = sysProxy?.let { "${it.host ?: "PAC"}:${it.port} (${it.pacFileUrl ?: "direct"})" } ?: "None",
            hasCaptivePortalCapability = hasCaptivePortal,
            captivePortalApiNote = "CaptivePortal.reportCaptivePortalDismissed() / ignoreNetwork() are invoked on system-delivered CaptivePortal instances.",
            bindSocketTarget = "$bindTargetHost:443",
            bindSocketSucceeded = bindSuccess,
            bindSocketDetail = bindDetail
        )
    }

    /**
     * Releases any active [HttpEngine] instance and shuts down background executor resources.
     */
    fun release() {
        activeHttpEngine?.let { runCatching { it.shutdown() } }
        activeHttpEngine = null
    }

    private fun extractPrintableTxtRecords(wireBytes: ByteArray): List<String> {
        if (wireBytes.size < 12) return emptyList()
        val sb = StringBuilder()
        val results = mutableListOf<String>()
        for (b in wireBytes) {
            val c = b.toInt() and 0xFF
            if (c in 32..126) {
                sb.append(c.toChar())
            } else if (sb.isNotEmpty()) {
                if (sb.length >= 6) results.add(sb.toString())
                sb.clear()
            }
        }
        if (sb.length >= 6) results.add(sb.toString())
        return results.distinct().take(10)
    }
}
