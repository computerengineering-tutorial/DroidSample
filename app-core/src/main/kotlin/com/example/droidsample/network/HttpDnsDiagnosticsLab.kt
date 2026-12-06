package com.example.droidsample.network

import android.content.Context
import android.net.CaptivePortal
import android.net.ConnectivityManager
import android.net.DnsResolver
import android.net.InetAddresses
import android.net.IpConfiguration
import android.net.LocalServerSocket
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.net.Network
import android.net.NetworkCapabilities
import android.net.ProxyInfo
import android.net.StaticIpConfiguration
import android.net.Uri
import android.net.http.BidirectionalStream
import android.net.http.ConnectionMigrationOptions
import android.net.http.DnsOptions
import android.net.http.HeaderBlock
import android.net.http.HttpEngine
import android.net.http.HttpException
import android.net.http.HttpResponseCache
import android.net.http.QuicOptions
import android.net.http.UploadDataProvider
import android.net.http.UploadDataSink
import android.net.http.UrlRequest
import android.net.http.UrlResponseInfo
import android.net.http.X509TrustManagerExtensions
import android.net.wifi.BlockingOption
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.ext.SdkExtensions
import androidx.annotation.RequiresApi
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.nio.ByteBuffer
import java.security.KeyStore
import java.time.Duration
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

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
    val requestStatusCode: Int = -1,
    val requestDone: Boolean = false,
    val uploadBytesSent: Long = 0L,
    val httpMethod: String = "",
    val priority: Int = -1,
    val trafficStatsTag: Int? = null,
    val trafficStatsUid: Int? = null,
    val cacheDisabled: Boolean = false,
    val directExecutorAllowed: Boolean = false,
    val responseHeaders: Map<String, List<String>> = emptyMap(),
    val error: String? = null
)

/**
 * Result of a [BidirectionalStream] probe via [HttpEngine.newBidirectionalStreamBuilder] (API 34+).
 */
data class BidirectionalStreamProbeResult(
    val url: String,
    val statusCode: Int = 0,
    val negotiatedProtocol: String = "",
    val receivedByteCount: Long = 0L,
    val trailersCount: Int = 0,
    val streamDone: Boolean = false,
    val httpMethod: String = "",
    val priority: Int = -1,
    val trafficStatsTag: Int? = null,
    val trafficStatsUid: Int? = null,
    val delayRequestHeadersUntilFirstFlush: Boolean = false,
    val writeInvoked: Boolean = false,
    val error: String? = null
)

/**
 * Diagnostic snapshot of [X509TrustManagerExtensions] checks.
 */
data class TrustManagerDiagResult(
    val trustManagerFound: Boolean = false,
    val acceptedIssuersCount: Int = 0,
    val sameTrustConfigForSubdomain: Boolean = false,
    val userAddedIssuersCount: Int = 0,
    val checkServerTrustedSummary: String = "",
    val detail: String = ""
)

/**
 * Diagnostic result of parsing an IP string via [InetAddresses] (API 29+).
 */
data class InetAddressDiagResult(
    val input: String,
    val isSupportedApi: Boolean,
    val isNumericAddress: Boolean = false,
    val canonicalHostAddress: String = "",
    val bitWidth: Int = 0,
    val isLoopback: Boolean = false,
    val isSiteLocal: Boolean = false,
    val isLinkLocal: Boolean = false,
    val error: String? = null
)

/**
 * Diagnostic result of building [IpConfiguration] (API 33+) and [BlockingOption] (API 35+).
 */
data class IpAndBlockingDiagResult(
    val ipConfigSupported: Boolean = false,
    val ipConfigSummary: String = "",
    val blockingOptionSupported: Boolean = false,
    val blockingOptionSummary: String = "",
    val error: String? = null
)

/**
 * Result of binding/resolving via [Network.getAllByName], [Network.getSocketFactory], and [Network.openConnection].
 */
data class NetworkBoundProbeResult(
    val host: String,
    val resolvedAddresses: List<String> = emptyList(),
    val socketFactoryName: String = "",
    val httpResponseCode: Int = 0,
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
    val linkPropertiesSummary: String = "",
    val bindSocketTarget: String = "",
    val bindSocketSucceeded: Boolean = false,
    val bindSocketDetail: String = ""
)

/**
 * Result of a UNIX-domain loopback probe using [LocalServerSocket], [LocalSocket],
 * and [LocalSocketAddress] in `LocalSocketAddress.Namespace.ABSTRACT`.
 */
data class LocalSocketProbeResult(
    val socketName: String,
    val namespace: String = "",
    val serverAddress: String = "",
    val clientLocalAddress: String = "",
    val clientRemoteAddress: String = "",
    val isBound: Boolean = false,
    val isConnected: Boolean = false,
    val isClosedAfterCleanup: Boolean = false,
    val sendBufferSize: Int = 0,
    val receiveBufferSize: Int = 0,
    val soTimeoutMs: Int = 0,
    val peerCredentialsSummary: String = "",
    val sentMessage: String = "",
    val receivedEcho: String = "",
    val roundTripMatched: Boolean = false,
    val latencyMs: Long = 0L,
    val error: String? = null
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
    private var activeUrlRequest: UrlRequest? = null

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
     * Executes an HTTP GET or POST (with [UploadDataProvider]/[UploadDataSink]) probe using
     * [HttpEngine.newUrlRequestBuilder] and captures status, [UrlRequest.getStatus],
     * negotiated protocol, and response [HeaderBlock] entries (API 34+).
     *
     * @param url Target HTTPS URL to probe.
     * @param uploadPayload Optional body string; when non-blank, sends a POST via [UploadDataProvider].
     * @param onComplete Callback invoked on the main thread with [HttpEngineProbeResult].
     */
    fun runHttpEngineProbe(
        url: String = "https://www.google.com/generate_204",
        uploadPayload: String? = null,
        priorityIndex: Int = 3,
        trafficStatsTag: Int? = 0x4854,
        directExecutorAllowed: Boolean = false,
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
        runHttpEngineProbeApi34(url, uploadPayload, priorityIndex, trafficStatsTag, directExecutorAllowed, onComplete)
    }

    /**
     * Cancels any in-flight [UrlRequest] if it is not yet done (API 34+).
     *
     * @return `true` if an active request was canceled, `false` otherwise.
     */
    fun cancelActiveUrlRequest(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        val req = activeUrlRequest ?: return false
        return if (!req.isDone) {
            req.cancel()
            true
        } else {
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun resolveUrlRequestPriority(index: Int): Int = when (index) {
        0 -> UrlRequest.REQUEST_PRIORITY_IDLE
        1 -> UrlRequest.REQUEST_PRIORITY_LOWEST
        2 -> UrlRequest.REQUEST_PRIORITY_LOW
        4 -> UrlRequest.REQUEST_PRIORITY_HIGHEST
        else -> UrlRequest.REQUEST_PRIORITY_MEDIUM
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun resolveStreamPriority(index: Int): Int = when (index) {
        0 -> BidirectionalStream.STREAM_PRIORITY_IDLE
        1 -> BidirectionalStream.STREAM_PRIORITY_LOWEST
        2 -> BidirectionalStream.STREAM_PRIORITY_LOW
        4 -> BidirectionalStream.STREAM_PRIORITY_HIGHEST
        else -> BidirectionalStream.STREAM_PRIORITY_MEDIUM
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun runHttpEngineProbeApi34(
        url: String,
        uploadPayload: String?,
        priorityIndex: Int,
        trafficStatsTag: Int?,
        directExecutorAllowed: Boolean,
        onComplete: (HttpEngineProbeResult) -> Unit
    ) {
        try {
            val engine = activeHttpEngine ?: HttpEngine.Builder(appContext)
                .setEnableQuic(true)
                .setEnableHttp2(true)
                .build()
                .also { activeHttpEngine = it }

            val uploadBytes = uploadPayload?.takeIf { it.isNotBlank() }?.toByteArray(Charsets.UTF_8)
            var lastStatusCode = -1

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
                            requestStatusCode = lastStatusCode,
                            requestDone = request.isDone,
                            uploadBytesSent = uploadBytes?.size?.toLong() ?: 0L,
                            httpMethod = request.httpMethod.orEmpty(),
                            priority = request.priority,
                            trafficStatsTag = if (request.hasTrafficStatsTag()) request.trafficStatsTag else null,
                            trafficStatsUid = if (request.hasTrafficStatsUid()) request.trafficStatsUid else null,
                            cacheDisabled = request.isCacheDisabled,
                            directExecutorAllowed = request.isDirectExecutorAllowed,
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
                                    requestStatusCode = lastStatusCode,
                                    requestDone = request.isDone,
                                    error = error.message ?: "HttpException"
                                )
                            )
                        }
                    }

                    override fun onCanceled(request: UrlRequest, info: UrlResponseInfo?) {
                        mainHandler.post {
                            onComplete(
                                HttpEngineProbeResult(
                                    url = url,
                                    requestStatusCode = lastStatusCode,
                                    requestDone = request.isDone,
                                    error = "Request canceled"
                                )
                            )
                        }
                    }
                }
            ).setCacheDisabled(true)
                .setPriority(resolveUrlRequestPriority(priorityIndex))
                .setDirectExecutorAllowed(directExecutorAllowed)
                .setTrafficStatsUid(Process.myUid())
                .apply {
                    if (trafficStatsTag != null) {
                        setTrafficStatsTag(trafficStatsTag)
                    }
                }
                .addHeader("X-DroidSample-Probe", "HttpEngine")

            if (uploadBytes != null) {
                reqBuilder.setHttpMethod("POST")
                    .addHeader("Content-Type", "text/plain; charset=utf-8")
                    .setUploadDataProvider(ByteArrayUploadDataProvider(uploadBytes), ioExecutor)
            } else {
                reqBuilder.setHttpMethod("GET")
            }

            if (activeNet != null) {
                reqBuilder.bindToNetwork(activeNet)
            }
            val request = reqBuilder.build().also { activeUrlRequest = it }
            request.getStatus { status -> lastStatusCode = status }
            request.start()
        } catch (t: Throwable) {
            onComplete(HttpEngineProbeResult(url = url, error = "${t::class.simpleName}: ${t.message}"))
        }
    }

    /**
     * Executes an HTTP/2 or HTTP/3 [BidirectionalStream] probe using [HttpEngine.newBidirectionalStreamBuilder]
     * (API 34+).
     *
     * @param url Target HTTPS URL to stream.
     * @param onComplete Callback invoked on the main thread with [BidirectionalStreamProbeResult].
     */
    fun runBidirectionalStreamProbe(
        url: String = "https://www.google.com/generate_204",
        priorityIndex: Int = 3,
        writePayload: String? = null,
        trafficStatsTag: Int? = 0x4244,
        onComplete: (BidirectionalStreamProbeResult) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onComplete(
                BidirectionalStreamProbeResult(
                    url = url,
                    error = "BidirectionalStream requires Android 14 (API 34+)"
                )
            )
            return
        }
        runBidirectionalStreamProbeApi34(url, priorityIndex, writePayload, trafficStatsTag, onComplete)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun runBidirectionalStreamProbeApi34(
        url: String,
        priorityIndex: Int,
        writePayload: String?,
        trafficStatsTag: Int?,
        onComplete: (BidirectionalStreamProbeResult) -> Unit
    ) {
        try {
            val engine = activeHttpEngine ?: HttpEngine.Builder(appContext)
                .setEnableQuic(true)
                .setEnableHttp2(true)
                .build()
                .also { activeHttpEngine = it }

            var trailersCount = 0
            var writeInvoked = false
            val payloadBytes = writePayload?.takeIf { it.isNotBlank() }?.toByteArray(Charsets.UTF_8)
            val stream = engine.newBidirectionalStreamBuilder(
                url,
                ioExecutor,
                object : BidirectionalStream.Callback {
                    override fun onStreamReady(stream: BidirectionalStream) {
                        if (payloadBytes != null) {
                            stream.write(ByteBuffer.wrap(payloadBytes), true)
                            writeInvoked = true
                        }
                        stream.flush()
                    }

                    override fun onResponseHeadersReceived(
                        stream: BidirectionalStream,
                        info: UrlResponseInfo
                    ) {
                        stream.read(ByteBuffer.allocateDirect(4096))
                    }

                    override fun onReadCompleted(
                        stream: BidirectionalStream,
                        info: UrlResponseInfo,
                        buffer: ByteBuffer,
                        endOfStream: Boolean
                    ) {
                        if (!endOfStream) {
                            buffer.clear()
                            stream.read(buffer)
                        }
                    }

                    override fun onWriteCompleted(
                        stream: BidirectionalStream,
                        info: UrlResponseInfo,
                        buffer: ByteBuffer,
                        endOfStream: Boolean
                    ) {
                        // No-op for GET stream
                    }

                    override fun onResponseTrailersReceived(
                        stream: BidirectionalStream,
                        info: UrlResponseInfo,
                        trailers: HeaderBlock
                    ) {
                        trailersCount = trailers.asMap.size
                    }

                    override fun onSucceeded(stream: BidirectionalStream, info: UrlResponseInfo) {
                        mainHandler.post {
                            onComplete(
                                BidirectionalStreamProbeResult(
                                    url = info.url,
                                    statusCode = info.httpStatusCode,
                                    negotiatedProtocol = info.negotiatedProtocol,
                                    receivedByteCount = info.receivedByteCount,
                                    trailersCount = trailersCount,
                                    streamDone = stream.isDone,
                                    httpMethod = stream.httpMethod,
                                    priority = stream.priority,
                                    trafficStatsTag = if (stream.hasTrafficStatsTag()) stream.trafficStatsTag else null,
                                    trafficStatsUid = if (stream.hasTrafficStatsUid()) stream.trafficStatsUid else null,
                                    delayRequestHeadersUntilFirstFlush = stream.isDelayRequestHeadersUntilFirstFlushEnabled,
                                    writeInvoked = writeInvoked
                                )
                            )
                        }
                    }

                    override fun onFailed(
                        stream: BidirectionalStream,
                        info: UrlResponseInfo?,
                        error: HttpException
                    ) {
                        mainHandler.post {
                            onComplete(
                                BidirectionalStreamProbeResult(
                                    url = url,
                                    statusCode = info?.httpStatusCode ?: 0,
                                    streamDone = stream.isDone,
                                    error = error.message ?: "BidirectionalStream failed"
                                )
                            )
                        }
                    }

                    override fun onCanceled(stream: BidirectionalStream, info: UrlResponseInfo?) {
                        mainHandler.post {
                            onComplete(
                                BidirectionalStreamProbeResult(
                                    url = url,
                                    streamDone = stream.isDone,
                                    error = "BidirectionalStream canceled"
                                )
                            )
                        }
                    }
                }
            )
                .setHttpMethod(if (payloadBytes != null) "POST" else "GET")
                .setPriority(resolveStreamPriority(priorityIndex))
                .setDelayRequestHeadersUntilFirstFlushEnabled(false)
                .setTrafficStatsUid(Process.myUid())
                .apply {
                    if (trafficStatsTag != null) {
                        setTrafficStatsTag(trafficStatsTag)
                    }
                }
                .addHeader("X-DroidSample-Stream", "Bidirectional")
                .build()

            stream.start()
        } catch (t: Throwable) {
            onComplete(
                BidirectionalStreamProbeResult(
                    url = url,
                    error = "${t::class.simpleName}: ${t.message}"
                )
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private class ByteArrayUploadDataProvider(
        private val data: ByteArray
    ) : UploadDataProvider() {
        private var offset = 0

        override fun getLength(): Long = data.size.toLong()

        override fun read(uploadDataSink: UploadDataSink, byteBuffer: ByteBuffer) {
            val remaining = data.size - offset
            val toWrite = minOf(remaining, byteBuffer.remaining())
            if (toWrite > 0) {
                byteBuffer.put(data, offset, toWrite)
                offset += toWrite
            }
            uploadDataSink.onReadSucceeded(false)
        }

        override fun rewind(uploadDataSink: UploadDataSink) {
            offset = 0
            uploadDataSink.onRewindSucceeded()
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
        val linkProps = activeNetwork?.let { connectivityManager?.getLinkProperties(it) }
        val linkPropsSummary = if (linkProps != null) {
            val privDns = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ", privDns=${linkProps.isPrivateDnsActive}(${linkProps.privateDnsServerName ?: "auto"})"
            } else {
                ""
            }
            val mtu = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ", mtu=${linkProps.mtu}" else ""
            val rProps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ", dhcp=${linkProps.dhcpServerAddress?.hostAddress ?: "none"}, nat64=${linkProps.nat64Prefix ?: "none"}, wol=${linkProps.isWakeOnLanSupported}"
            } else {
                ""
            }
            "iface=${linkProps.interfaceName ?: "?"}, domains=${linkProps.domains ?: "none"}, " +
                "addrs=${linkProps.linkAddresses.size}, routes=${linkProps.routes.size}, " +
                "dns=${linkProps.dnsServers.size}$mtu$privDns$rProps"
        } else {
            "No LinkProperties available"
        }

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
            linkPropertiesSummary = linkPropsSummary,
            bindSocketTarget = "$bindTargetHost:443",
            bindSocketSucceeded = bindSuccess,
            bindSocketDetail = bindDetail
        )
    }

    /**
     * Inspects the platform [X509TrustManager] via [X509TrustManagerExtensions] for trust
     * configuration consistency and user-added root CA detection.
     */
    fun inspectTrustManagerExtensions(): TrustManagerDiagResult {
        return try {
            val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            tmf.init(null as KeyStore?)
            val tm = tmf.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
                ?: return TrustManagerDiagResult(detail = "No X509TrustManager found")

            val ext = X509TrustManagerExtensions(tm)
            val issuers = tm.acceptedIssuers
            val userAddedCount = issuers.count { cert -> ext.isUserAddedCertificate(cert) }
            val sameTrust = ext.isSameTrustConfiguration("www.google.com", "google.com")
            val chainCheck = if (issuers.isNotEmpty()) {
                runCatching {
                    val verified = ext.checkServerTrusted(arrayOf(issuers.first()), "RSA", "www.google.com")
                    "Verified chain (${verified.size} certs)"
                }.getOrElse { "${it::class.simpleName}: ${it.message}" }
            } else {
                "No issuers to probe"
            }

            TrustManagerDiagResult(
                trustManagerFound = true,
                acceptedIssuersCount = issuers.size,
                sameTrustConfigForSubdomain = sameTrust,
                userAddedIssuersCount = userAddedCount,
                checkServerTrustedSummary = chainCheck,
                detail = "X509TrustManagerExtensions ready (${issuers.size} issuers, $userAddedCount user-added)"
            )
        } catch (t: Throwable) {
            TrustManagerDiagResult(detail = "${t::class.simpleName}: ${t.message}")
        }
    }

    /**
     * Validates and parses a numeric IPv4/IPv6 address using [InetAddresses] (API 29+)
     * without triggering DNS resolution.
     *
     * @param input Raw IP literal string (e.g. `"2001:4860:4860::8888"` or `"1.1.1.1"`).
     */
    fun inspectInetAddress(input: String): InetAddressDiagResult {
        val trimmed = input.trim()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return InetAddressDiagResult(
                input = trimmed,
                isSupportedApi = false,
                error = "android.net.InetAddresses requires Android 10 (API 29+)"
            )
        }
        return try {
            val isNumeric = InetAddresses.isNumericAddress(trimmed)
            if (!isNumeric) {
                InetAddressDiagResult(
                    input = trimmed,
                    isSupportedApi = true,
                    isNumericAddress = false,
                    error = "Not a numeric IPv4/IPv6 literal"
                )
            } else {
                val parsed = InetAddresses.parseNumericAddress(trimmed)
                InetAddressDiagResult(
                    input = trimmed,
                    isSupportedApi = true,
                    isNumericAddress = true,
                    canonicalHostAddress = parsed.hostAddress ?: "",
                    bitWidth = parsed.address.size * 8,
                    isLoopback = parsed.isLoopbackAddress,
                    isSiteLocal = parsed.isSiteLocalAddress,
                    isLinkLocal = parsed.isLinkLocalAddress
                )
            }
        } catch (t: Throwable) {
            InetAddressDiagResult(
                input = trimmed,
                isSupportedApi = true,
                error = "${t::class.simpleName}: ${t.message}"
            )
        }
    }

    /**
     * Builds and inspects [IpConfiguration] / [StaticIpConfiguration] (API 33+)
     * and [BlockingOption] (API 35+).
     *
     * @param gatewayHost IPv4/IPv6 gateway literal.
     * @param dnsHost IPv4/IPv6 DNS server literal.
     * @param blockingSeconds Wi-Fi network blocking duration in seconds.
     */
    fun inspectIpConfigurationAndBlockingOption(
        gatewayHost: String = "192.168.1.1",
        dnsHost: String = "1.1.1.1",
        blockingSeconds: Int = 300
    ): IpAndBlockingDiagResult {
        val ipSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val blockingSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
        return try {
            val ipSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val activeLinkAddr = connectivityManager?.activeNetwork
                    ?.let { connectivityManager.getLinkProperties(it) }
                    ?.linkAddresses
                    ?.firstOrNull()
                val gwAddr = InetAddresses.parseNumericAddress(gatewayHost.ifBlank { "192.168.1.1" })
                val dnsAddr = InetAddresses.parseNumericAddress(dnsHost.ifBlank { "1.1.1.1" })

                val staticIpBuilder = StaticIpConfiguration.Builder()
                    .setGateway(gwAddr)
                    .setDnsServers(listOf(dnsAddr))
                    .setDomains("droidsample.local")
                if (activeLinkAddr != null) {
                    staticIpBuilder.setIpAddress(activeLinkAddr)
                }
                val staticIp = staticIpBuilder.build()

                val ipConfig = IpConfiguration.Builder()
                    .setStaticIpConfiguration(staticIp)
                    .setHttpProxy(ProxyInfo.buildDirectProxy("proxy.droidsample.local", 8080))
                    .build()

                "gw=${ipConfig.staticIpConfiguration?.gateway?.hostAddress}, " +
                    "dns=${ipConfig.staticIpConfiguration?.dnsServers?.firstOrNull()?.hostAddress}, " +
                    "proxy=${ipConfig.httpProxy?.host}:${ipConfig.httpProxy?.port}"
            } else {
                "IpConfiguration.Builder requires API 33+"
            }

            val blockingSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                val option = BlockingOption.Builder(blockingSeconds.coerceIn(1, 86400))
                    .setBlockingBssidOnly(true)
                    .build()
                "time=${option.blockingTimeSeconds}s, bssidOnly=${option.isBlockingBssidOnly}"
            } else {
                "BlockingOption.Builder requires API 35+"
            }

            IpAndBlockingDiagResult(
                ipConfigSupported = ipSupported,
                ipConfigSummary = ipSummary,
                blockingOptionSupported = blockingSupported,
                blockingOptionSummary = blockingSummary
            )
        } catch (t: Throwable) {
            IpAndBlockingDiagResult(
                ipConfigSupported = ipSupported,
                blockingOptionSupported = blockingSupported,
                error = "${t::class.simpleName}: ${t.message}"
            )
        }
    }

    /**
     * Runs an asynchronous probe on the active [Network] using [Network.getAllByName],
     * [Network.getSocketFactory], and [Network.openConnection].
     */
    fun runNetworkBoundProbe(
        host: String = "example.com",
        onComplete: (NetworkBoundProbeResult) -> Unit
    ) {
        val cleanHost = host.trim().ifBlank { "example.com" }
        ioExecutor.execute {
            val net = connectivityManager?.activeNetwork
            if (net == null) {
                mainHandler.post {
                    onComplete(NetworkBoundProbeResult(host = cleanHost, error = "No active Network"))
                }
                return@execute
            }
            try {
                val addrs = net.getAllByName(cleanHost).mapNotNull { it.hostAddress }
                val sfName = net.socketFactory::class.simpleName ?: "SocketFactory"
                val conn = net.openConnection(URL("https://$cleanHost")) as HttpURLConnection
                val code = try {
                    conn.connectTimeout = 2500
                    conn.readTimeout = 2500
                    conn.requestMethod = "HEAD"
                    conn.connect()
                    conn.responseCode
                } finally {
                    runCatching { conn.disconnect() }
                }
                mainHandler.post {
                    onComplete(
                        NetworkBoundProbeResult(
                            host = cleanHost,
                            resolvedAddresses = addrs,
                            socketFactoryName = sfName,
                            httpResponseCode = code
                        )
                    )
                }
            } catch (t: Throwable) {
                mainHandler.post {
                    onComplete(
                        NetworkBoundProbeResult(
                            host = cleanHost,
                            error = "${t::class.simpleName}: ${t.message}"
                        )
                    )
                }
            }
        }
    }

    /**
     * Inspects [HttpEngine.createUrlStreamHandlerFactory] on the active (or newly built) [HttpEngine]
     * and verifies creation of an HTTPS `URLStreamHandler` (API 34+).
     */
    fun inspectHttpEngineUrlStreamHandlerFactory(): String {
        if (!isHttpEngineSupported()) {
            return "HttpEngine.createUrlStreamHandlerFactory requires API 34+ (or Extension S+7)"
        }
        return inspectHttpEngineUrlStreamHandlerFactoryApi34()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun inspectHttpEngineUrlStreamHandlerFactoryApi34(): String {
        return runCatching {
            val engine = activeHttpEngine ?: HttpEngine.Builder(appContext).build().also {
                activeHttpEngine = it
            }
            val factory = engine.createUrlStreamHandlerFactory()
            val httpsHandler = factory.createURLStreamHandler("https")
            "createUrlStreamHandlerFactory() -> httpsHandler=${httpsHandler != null}"
        }.getOrElse { "createUrlStreamHandlerFactory failed: ${it::class.simpleName}: ${it.message}" }
    }

    /**
     * Installs (if not already installed) and inspects [HttpResponseCache] statistics
     * (`size`, `maxSize`, `hitCount`, `networkCount`, `requestCount`) and flushes pending entries.
     *
     * @param maxSizeBytes Maximum cache size in bytes when installing a new cache.
     */
    fun installOrInspectHttpResponseCache(maxSizeBytes: Long = 512L * 1024L): String {
        return runCatching {
            val cache = HttpResponseCache.getInstalled() ?: HttpResponseCache.install(
                File(appContext.cacheDir, "http_diag_cache"),
                maxSizeBytes.coerceAtLeast(64L * 1024L)
            )
            cache.flush()
            "HttpResponseCache: size=${cache.size()}/${cache.maxSize()}B, " +
                "requests=${cache.requestCount}, hits=${cache.hitCount}, net=${cache.networkCount}"
        }.getOrElse { "HttpResponseCache failed: ${it::class.simpleName}: ${it.message}" }
    }

    /**
     * Runs a loopback echo probe over an abstract UNIX-domain socket using [LocalServerSocket],
     * [LocalSocket], and [LocalSocketAddress], inspecting socket state, buffer sizes,
     * [LocalSocket.getPeerCredentials], and round-trip latency.
     *
     * @param socketName Base abstract socket name (a monotonic suffix is appended to avoid collisions).
     * @param payload UTF-8 message sent from the client [LocalSocket] to [LocalServerSocket].
     * @param onComplete Callback invoked on the main thread with [LocalSocketProbeResult].
     */
    fun runLocalSocketLoopbackProbe(
        socketName: String = "droidsample.unix.probe",
        payload: String = "PING-LOCAL-SOCKET",
        onComplete: (LocalSocketProbeResult) -> Unit
    ) {
        val baseName = socketName.trim().ifBlank { "droidsample.unix.probe" }
        val uniqueName = "$baseName.${System.nanoTime()}"
        val message = payload.ifBlank { "PING-LOCAL-SOCKET" }
        val expectedEcho = "ECHO:$message"

        ioExecutor.execute {
            val startNs = System.nanoTime()
            var serverSocket: LocalServerSocket? = null
            var clientSocket: LocalSocket? = null
            val serverExecutor = Executors.newSingleThreadExecutor()
            try {
                serverSocket = LocalServerSocket(uniqueName)
                val serverAddr = serverSocket.localSocketAddress
                val srvRef = serverSocket
                val serverFuture = serverExecutor.submit {
                    srvRef.accept().use { accepted ->
                        accepted.soTimeout = 1500
                        val incoming = accepted.inputStream.readBytes().toString(Charsets.UTF_8)
                        accepted.outputStream.write("ECHO:$incoming".toByteArray(Charsets.UTF_8))
                        accepted.outputStream.flush()
                    }
                }

                clientSocket = LocalSocket(LocalSocket.SOCKET_STREAM)
                val targetAddr = LocalSocketAddress(uniqueName, LocalSocketAddress.Namespace.ABSTRACT)
                clientSocket.connect(targetAddr)
                clientSocket.soTimeout = 1500
                clientSocket.sendBufferSize = 4096
                clientSocket.receiveBufferSize = 4096

                val bound = clientSocket.isBound
                val connected = clientSocket.isConnected
                val sendBuf = clientSocket.sendBufferSize
                val recvBuf = clientSocket.receiveBufferSize
                val timeoutMs = clientSocket.soTimeout
                val localAddrStr = clientSocket.localSocketAddress?.let { "${it.namespace}:${it.name}" } ?: "unbound"
                val remoteAddrStr = clientSocket.remoteSocketAddress?.let { "${it.namespace}:${it.name}" } ?: targetAddr.name
                val creds = runCatching {
                    val peer = clientSocket.peerCredentials
                    "pid=${peer.pid}, uid=${peer.uid}, gid=${peer.gid}, fd=${clientSocket.fileDescriptor != null}"
                }.getOrElse { "unavailable (${it::class.simpleName})" }

                clientSocket.outputStream.write(message.toByteArray(Charsets.UTF_8))
                clientSocket.outputStream.flush()
                clientSocket.shutdownOutput()

                val received = clientSocket.inputStream.readBytes().toString(Charsets.UTF_8)
                runCatching { clientSocket.shutdownInput() }
                serverFuture.get()

                clientSocket.close()
                serverSocket.close()
                val closedAfter = clientSocket.isClosed
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

                mainHandler.post {
                    onComplete(
                        LocalSocketProbeResult(
                            socketName = uniqueName,
                            namespace = targetAddr.namespace.name,
                            serverAddress = "${serverAddr.namespace}:${serverAddr.name}",
                            clientLocalAddress = localAddrStr,
                            clientRemoteAddress = remoteAddrStr,
                            isBound = bound,
                            isConnected = connected,
                            isClosedAfterCleanup = closedAfter,
                            sendBufferSize = sendBuf,
                            receiveBufferSize = recvBuf,
                            soTimeoutMs = timeoutMs,
                            peerCredentialsSummary = creds,
                            sentMessage = message,
                            receivedEcho = received,
                            roundTripMatched = received == expectedEcho,
                            latencyMs = elapsedMs
                        )
                    )
                }
            } catch (t: Throwable) {
                runCatching { clientSocket?.close() }
                runCatching { serverSocket?.close() }
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                mainHandler.post {
                    onComplete(
                        LocalSocketProbeResult(
                            socketName = uniqueName,
                            sentMessage = message,
                            latencyMs = elapsedMs,
                            error = "${t::class.simpleName}: ${t.message}"
                        )
                    )
                }
            } finally {
                serverExecutor.shutdown()
            }
        }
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
