package com.example.droidsample.audiopro

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.Spatializer
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor

/**
 * Queries [Spatializer] (API 32+) capabilities, tests [AudioFormat] spatialization support,
 * and observes state and head-tracker availability changes.
 */
@RequiresApi(Build.VERSION_CODES.S_V2)
class SpatialAudioController(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainExecutor: Executor = ContextCompat.getMainExecutor(appContext)

    private val _state = MutableStateFlow<SpatializerState>(
        SpatializerState.Unsupported("Not initialized"),
    )
    val state: StateFlow<SpatializerState> = _state.asStateFlow()

    private var stateChangedListener: Spatializer.OnSpatializerStateChangedListener? = null
    private var headTrackerListener: Any? = null

    init {
        refreshStatus()
    }

    /**
     * Queries the current [Spatializer] status and format compatibility list.
     */
    fun refreshStatus(): SpatializerStatus? {
        val manager = audioManager
        if (manager == null) {
            _state.value = SpatializerState.Unsupported("AudioManager service unavailable")
            return null
        }

        return runCatching {
            val spatializer = manager.spatializer
            val status = readStatus(spatializer)
            _state.value = SpatializerState.Ready(status)
            status
        }.onFailure { throwable ->
            _state.value = SpatializerState.Error(
                throwable.message ?: "Failed to query Spatializer",
            )
        }.getOrNull()
    }

    /**
     * Checks whether a given [AudioAttributes] and [AudioFormat] pair can be spatialized.
     */
    fun canBeSpatialized(
        attributes: AudioAttributes = defaultMediaAttributes(),
        format: AudioFormat,
    ): Boolean {
        val spatializer = audioManager?.spatializer ?: return false
        return runCatching { spatializer.canBeSpatialized(attributes, format) }
            .getOrDefault(false)
    }

    /**
     * Registers [Spatializer.OnSpatializerStateChangedListener] and (on API 33+)
     * [Spatializer.OnHeadTrackerAvailableListener].
     */
    fun startListening() {
        val manager = audioManager ?: run {
            _state.value = SpatializerState.Unsupported("AudioManager service unavailable")
            return
        }

        runCatching {
            val spatializer = manager.spatializer
            if (stateChangedListener == null) {
                val listener = object : Spatializer.OnSpatializerStateChangedListener {
                    override fun onSpatializerEnabledChanged(spat: Spatializer, enabled: Boolean) {
                        _state.value = SpatializerState.Ready(readStatus(spat))
                    }

                    override fun onSpatializerAvailableChanged(spat: Spatializer, available: Boolean) {
                        _state.value = SpatializerState.Ready(readStatus(spat))
                    }
                }
                spatializer.addOnSpatializerStateChangedListener(mainExecutor, listener)
                stateChangedListener = listener
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && headTrackerListener == null) {
                registerHeadTrackerListener(spatializer)
            }

            _state.value = SpatializerState.Ready(readStatus(spatializer))
        }.onFailure { throwable ->
            _state.value = SpatializerState.Error(
                throwable.message ?: "Failed to register Spatializer listeners",
            )
        }
    }

    /**
     * Unregisters active [Spatializer] listeners.
     */
    fun stopListening() {
        val spatializer = audioManager?.spatializer ?: return

        stateChangedListener?.let { listener ->
            runCatching { spatializer.removeOnSpatializerStateChangedListener(listener) }
            stateChangedListener = null
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            unregisterHeadTrackerListener(spatializer)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun registerHeadTrackerListener(spatializer: Spatializer) {
        val listener = Spatializer.OnHeadTrackerAvailableListener { spat, _ ->
            _state.value = SpatializerState.Ready(readStatus(spat))
        }
        spatializer.addOnHeadTrackerAvailableListener(mainExecutor, listener)
        headTrackerListener = listener
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun unregisterHeadTrackerListener(spatializer: Spatializer) {
        val listener = headTrackerListener as? Spatializer.OnHeadTrackerAvailableListener ?: return
        runCatching { spatializer.removeOnHeadTrackerAvailableListener(listener) }
        headTrackerListener = null
    }

    private fun readStatus(spatializer: Spatializer): SpatializerStatus {
        val headTrackerAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            spatializer.isHeadTrackerAvailable
        } else {
            false
        }
        val spatializedMasks = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { spatializer.spatializedChannelMasks }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        return SpatializerStatus(
            available = spatializer.isAvailable,
            enabled = spatializer.isEnabled,
            headTrackerAvailable = headTrackerAvailable,
            immersiveLevel = mapImmersiveLevel(spatializer.immersiveAudioLevel),
            spatializedChannelMasks = spatializedMasks,
            compatibleFormats = probeCommonFormats(spatializer),
        )
    }

    private fun mapImmersiveLevel(level: Int): ImmersiveLevel = when (level) {
        Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE -> ImmersiveLevel.NONE
        Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_MULTICHANNEL -> ImmersiveLevel.MULTICHANNEL
        Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_OTHER -> ImmersiveLevel.OTHER
        else -> ImmersiveLevel.OTHER
    }

    private fun probeCommonFormats(spatializer: Spatializer): List<SpatialFormatCapability> {
        val attrs = defaultMediaAttributes()
        val candidates = listOf(
            Triple("Stereo PCM 16-bit (48 kHz)", AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT),
            Triple("5.1 Surround PCM (48 kHz)", AudioFormat.CHANNEL_OUT_5POINT1, AudioFormat.ENCODING_PCM_16BIT),
            Triple("7.1 Surround PCM (48 kHz)", AudioFormat.CHANNEL_OUT_7POINT1_SURROUND, AudioFormat.ENCODING_PCM_16BIT),
            Triple("5.1.2 Immersive PCM (48 kHz)", AudioFormat.CHANNEL_OUT_5POINT1POINT2, AudioFormat.ENCODING_PCM_16BIT),
            Triple("5.1 E-AC3-JOC / Atmos (48 kHz)", AudioFormat.CHANNEL_OUT_5POINT1, AudioFormat.ENCODING_E_AC3_JOC),
        )
        return candidates.map { (label, channelMask, encoding) ->
            val format = AudioFormat.Builder()
                .setSampleRate(48_000)
                .setChannelMask(channelMask)
                .setEncoding(encoding)
                .build()
            val supported = runCatching { spatializer.canBeSpatialized(attrs, format) }
                .getOrDefault(false)
            SpatialFormatCapability(
                label = label,
                sampleRateHz = 48_000,
                channelMask = channelMask,
                encoding = encoding,
                canBeSpatialized = supported,
            )
        }
    }

    private fun defaultMediaAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()

    companion object {
        fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2
    }
}
