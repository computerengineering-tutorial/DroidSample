package com.example.droidsample.nfc

import android.content.Context
import android.os.Build
import android.se.omapi.Channel
import android.se.omapi.Reader
import android.se.omapi.SEService
import android.se.omapi.Session
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.util.concurrent.Executors

/**
 * Safe lifecycle wrapper around [android.se.omapi.SEService] (API 28+) for inspecting
 * Secure Element readers (`eSE`, `SIM`, `SD`), reading Answer-To-Reset (ATR) bytes,
 * and transmitting test APDUs over logical or basic [Channel]s.
 */
class OmapiInspector(context: Context) {

    private val appContext: Context = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private var seService: SEService? = null

    private val _state = MutableStateFlow(
        OmapiState(
            supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P,
            statusMessage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                "OMAPI ready. Tap Connect to bind SEService."
            } else {
                "OMAPI requires Android 9 (API 28+)."
            },
        ),
    )

    /** Observable OMAPI connection, reader, and APDU probe state. */
    val state: StateFlow<OmapiState> = _state.asStateFlow()

    /**
     * Connects to [SEService] (API 28+) and enumerates available Secure Element [Reader]s.
     */
    fun connect() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            _state.update {
                it.copy(
                    supported = false,
                    connected = false,
                    statusMessage = "OMAPI requires API 28+ (current=${Build.VERSION.SDK_INT}).",
                )
            }
            return
        }
        connectInternal()
    }

    /**
     * Re-enumerates OMAPI [Reader]s and refreshes ATR snapshots if already connected,
     * or initiates [connect] otherwise.
     */
    fun refreshReaders() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        val service = seService
        if (service == null || !service.isConnected) {
            connectInternal()
        } else {
            inspectServiceReaders(service)
        }
    }

    /**
     * Opens a [Session] and [Channel] (logical or basic) on [readerName] for [aidHex],
     * transmits [commandApduHex], and records the [OmapiApduProbeResult].
     */
    fun probeApdu(
        readerName: String,
        aidHex: String,
        commandApduHex: String,
        useLogicalChannel: Boolean = true,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            _state.update {
                it.copy(
                    lastProbe = OmapiApduProbeResult(
                        readerName = readerName,
                        channelType = if (useLogicalChannel) "Logical" else "Basic",
                        success = false,
                        message = "OMAPI requires API 28+.",
                    ),
                )
            }
            return
        }
        probeApduInternal(readerName, aidHex, commandApduHex, useLogicalChannel)
    }

    /**
     * Shuts down the active [SEService] connection and closes any open sessions.
     */
    fun shutdown() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            shutdownInternal()
        }
        _state.update {
            it.copy(
                connected = false,
                statusMessage = "OMAPI service shut down.",
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun connectInternal() {
        runCatching {
            seService?.shutdown()
            _state.update { it.copy(statusMessage = "Connecting to SEService...") }
            val service = SEService(appContext, executor) {
                val active = seService
                if (active != null && active.isConnected) {
                    inspectServiceReaders(active)
                } else {
                    _state.update {
                        it.copy(
                            connected = false,
                            statusMessage = "SEService callback fired, but service is not connected.",
                        )
                    }
                }
            }
            seService = service
            if (service.isConnected) {
                inspectServiceReaders(service)
            }
        }.onFailure { error ->
            _state.update {
                it.copy(
                    connected = false,
                    statusMessage = "Failed to bind SEService: ${error.message ?: error.javaClass.simpleName}",
                )
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun inspectServiceReaders(service: SEService) {
        val version = runCatching { service.version }.getOrNull()
        val readers = runCatching { service.readers }.getOrDefault(emptyArray())
        val uicc1 = runCatching { service.getUiccReader(1) }.getOrNull()
        val allReaders = if (uicc1 != null && readers.none { it.name == uicc1.name }) {
            readers.toList() + uicc1
        } else {
            readers.toList()
        }

        val snapshots = allReaders.map { reader -> inspectSingleReader(reader) }
        _state.update {
            it.copy(
                supported = true,
                connected = service.isConnected,
                serviceVersion = version,
                readers = snapshots,
                statusMessage = "Connected (v${version ?: "?"}) • ${snapshots.size} reader(s) discovered",
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun inspectSingleReader(reader: Reader): OmapiReaderSnapshot {
        val name = runCatching { reader.name }.getOrDefault("Unknown")
        val present = runCatching { reader.isSecureElementPresent }.getOrDefault(false)
        if (!present) {
            return OmapiReaderSnapshot(name = name, secureElementPresent = false)
        }

        var session: Session? = null
        return try {
            session = reader.openSession()
            val atr = if (!session.isClosed) session.atr?.toHexString(" ") else null
            OmapiReaderSnapshot(
                name = name,
                secureElementPresent = true,
                atrHex = atr ?: "(empty ATR)",
            )
        } catch (e: IOException) {
            OmapiReaderSnapshot(name = name, secureElementPresent = true, error = "IO: ${e.message}")
        } catch (e: SecurityException) {
            OmapiReaderSnapshot(name = name, secureElementPresent = true, error = "Security: ${e.message}")
        } catch (e: UnsupportedOperationException) {
            OmapiReaderSnapshot(name = name, secureElementPresent = true, error = "Unsupported: ${e.message}")
        } finally {
            runCatching { session?.closeChannels() }
            runCatching { session?.close() }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun probeApduInternal(
        readerName: String,
        aidHex: String,
        commandApduHex: String,
        useLogicalChannel: Boolean,
    ) {
        val channelLabel = if (useLogicalChannel) "Logical" else "Basic"
        val service = seService
        if (service == null || !service.isConnected) {
            _state.update {
                it.copy(
                    lastProbe = OmapiApduProbeResult(
                        readerName = readerName,
                        channelType = channelLabel,
                        success = false,
                        message = "SEService is not connected.",
                    ),
                )
            }
            return
        }

        val reader = service.readers.firstOrNull { it.name == readerName }
        if (reader == null) {
            _state.update {
                it.copy(
                    lastProbe = OmapiApduProbeResult(
                        readerName = readerName,
                        channelType = channelLabel,
                        success = false,
                        message = "Reader '$readerName' not found.",
                    ),
                )
            }
            return
        }

        val aidBytes = parseHexBytes(aidHex)
        val cmdBytes = parseHexBytes(commandApduHex)
        if (cmdBytes.isEmpty()) {
            _state.update {
                it.copy(
                    lastProbe = OmapiApduProbeResult(
                        readerName = readerName,
                        channelType = channelLabel,
                        success = false,
                        message = "Invalid hex command APDU.",
                    ),
                )
            }
            return
        }

        var session: Session? = null
        var channel: Channel? = null
        try {
            session = reader.openSession()
            channel = if (useLogicalChannel) {
                session.openLogicalChannel(aidBytes.takeIf { it.isNotEmpty() })
            } else {
                session.openBasicChannel(aidBytes.takeIf { it.isNotEmpty() })
            }
            if (channel == null || !channel.isOpen) {
                _state.update {
                    it.copy(
                        lastProbe = OmapiApduProbeResult(
                            readerName = readerName,
                            channelType = channelLabel,
                            success = false,
                            message = "Secure Element refused to open $channelLabel channel (null or closed).",
                        ),
                    )
                }
                return
            }

            val actualChannelType = if (channel.isBasicChannel) "Basic" else "Logical"
            val selectResp = channel.selectResponse?.toHexString(" ")
            val respBytes = channel.transmit(cmdBytes)
            val respHex = respBytes.toHexString(" ")
            _state.update {
                it.copy(
                    lastProbe = OmapiApduProbeResult(
                        readerName = readerName,
                        channelType = actualChannelType,
                        selectResponseHex = selectResp,
                        responseHex = respHex,
                        success = true,
                        message = "Transmitted ${cmdBytes.size}B -> received ${respBytes.size}B",
                    ),
                )
            }
        } catch (e: SecurityException) {
            _state.update {
                it.copy(
                    lastProbe = OmapiApduProbeResult(
                        readerName = readerName,
                        channelType = channelLabel,
                        success = false,
                        message = "Access denied (ARA-M / carrier privilege required): ${e.message}",
                    ),
                )
            }
        } catch (e: IOException) {
            _state.update {
                it.copy(
                    lastProbe = OmapiApduProbeResult(
                        readerName = readerName,
                        channelType = channelLabel,
                        success = false,
                        message = "I/O error: ${e.message}",
                    ),
                )
            }
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    lastProbe = OmapiApduProbeResult(
                        readerName = readerName,
                        channelType = channelLabel,
                        success = false,
                        message = "${e.javaClass.simpleName}: ${e.message}",
                    ),
                )
            }
        } finally {
            runCatching { channel?.close() }
            runCatching { session?.closeChannels() }
            runCatching { session?.close() }
            runCatching { reader.closeSessions() }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun shutdownInternal() {
        runCatching { seService?.shutdown() }
        seService = null
    }

    private fun parseHexBytes(hex: String): ByteArray {
        val cleaned = hex.replace("\\s+".toRegex(), "").replace(":", "")
        if (cleaned.isEmpty() || cleaned.length % 2 != 0) return ByteArray(0)
        return runCatching {
            ByteArray(cleaned.length / 2) { index ->
                cleaned.substring(index * 2, index * 2 + 2).toInt(16).toByte()
            }
        }.getOrDefault(ByteArray(0))
    }
}
