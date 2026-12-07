package com.example.droidsample.audiopro

import android.media.audiofx.DynamicsProcessing
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wraps [DynamicsProcessing] (API 28+) with PreEQ, Multi-Band Compressor (MBC), PostEQ,
 * and Limiter stages, plus live parameter updates and built-in presets.
 */
@RequiresApi(Build.VERSION_CODES.P)
class DynamicsProcessingEngine(
    private val channelCount: Int = 1,
    private val variant: Int = DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
    private val preferredFrameDurationMs: Float = 10f,
) {
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var attachedSessionId: Int = 0
    private var isEffectEnabled: Boolean = true
    private var activeVariant: Int = variant

    private val _config = MutableStateFlow(DynamicsStageConfig())
    val config: StateFlow<DynamicsStageConfig> = _config.asStateFlow()

    private val _state = MutableStateFlow<DynamicsEngineState>(DynamicsEngineState.Idle)
    val state: StateFlow<DynamicsEngineState> = _state.asStateFlow()

    /**
     * Builds and attaches [DynamicsProcessing] to [audioSessionId].
     */
    fun attachToSession(
        audioSessionId: Int,
        initialConfig: DynamicsStageConfig = _config.value,
        priority: Int = 0,
    ): Result<Unit> {
        if (audioSessionId <= 0) {
            val error = IllegalArgumentException("Invalid audioSessionId: $audioSessionId")
            _state.value = DynamicsEngineState.Error(error.message ?: "Invalid audioSessionId")
            return Result.failure(error)
        }

        releaseEffectOnly()

        return runCatching {
            val dpConfig = buildPlatformConfig(initialConfig)
            val effect = DynamicsProcessing(priority, audioSessionId, dpConfig).apply {
                enabled = isEffectEnabled
            }
            dynamicsProcessing = effect
            attachedSessionId = audioSessionId
            _config.value = initialConfig
            _state.value = DynamicsEngineState.Active(
                audioSessionId = audioSessionId,
                enabled = isEffectEnabled,
                config = initialConfig,
                activePreset = null,
            )
        }.onFailure { throwable ->
            val reason = throwable.message ?: "Failed to initialize DynamicsProcessing"
            _state.value = if (throwable is UnsupportedOperationException) {
                DynamicsEngineState.Unsupported(reason)
            } else {
                DynamicsEngineState.Error(reason)
            }
        }
    }

    /**
     * Enables or disables the attached [DynamicsProcessing] effect.
     */
    fun setEnabled(enabled: Boolean): Result<Unit> = withActiveEffect { effect ->
        effect.enabled = enabled
        isEffectEnabled = enabled
        updateActiveState(_config.value, currentPreset())
    }

    /**
     * Updates the global input gain in dB across all channels.
     */
    fun setInputGainDb(gainDb: Float): Result<Unit> = withActiveEffect { effect ->
        effect.setInputGainAllChannelsTo(gainDb)
        val updated = _config.value.copy(inGainDb = gainDb)
        _config.value = updated
        updateActiveState(updated, null)
    }

    /**
     * Updates a single PreEQ band's gain and optional enabled flag.
     */
    fun setPreEqBand(
        bandIndex: Int,
        gainDb: Float,
        enabled: Boolean? = null,
    ): Result<Unit> = updateEqBand(
        isPreEq = true,
        bandIndex = bandIndex,
        gainDb = gainDb,
        enabled = enabled,
    )

    /**
     * Updates a single PostEQ band's gain and optional enabled flag.
     */
    fun setPostEqBand(
        bandIndex: Int,
        gainDb: Float,
        enabled: Boolean? = null,
    ): Result<Unit> = updateEqBand(
        isPreEq = false,
        bandIndex = bandIndex,
        gainDb = gainDb,
        enabled = enabled,
    )

    /**
     * Updates a single Multi-Band Compressor (MBC) band's ratio, threshold, gains, or enabled state.
     */
    fun setMbcBand(
        bandIndex: Int,
        ratio: Float? = null,
        thresholdDb: Float? = null,
        preGainDb: Float? = null,
        postGainDb: Float? = null,
        enabled: Boolean? = null,
        attackTimeMs: Float? = null,
        releaseTimeMs: Float? = null,
        kneeWidthDb: Float? = null,
        noiseGateThresholdDb: Float? = null,
        expanderRatio: Float? = null,
    ): Result<Unit> = withActiveEffect { effect ->
        val bands = _config.value.mbcBands
        require(bandIndex in bands.indices) { "MBC band index out of range: $bandIndex" }

        val current = bands[bandIndex]
        val updatedBand = current.copy(
            enabled = enabled ?: current.enabled,
            attackTimeMs = attackTimeMs ?: current.attackTimeMs,
            releaseTimeMs = releaseTimeMs ?: current.releaseTimeMs,
            ratio = ratio ?: current.ratio,
            thresholdDb = thresholdDb ?: current.thresholdDb,
            kneeWidthDb = kneeWidthDb ?: current.kneeWidthDb,
            noiseGateThresholdDb = noiseGateThresholdDb ?: current.noiseGateThresholdDb,
            expanderRatio = expanderRatio ?: current.expanderRatio,
            preGainDb = preGainDb ?: current.preGainDb,
            postGainDb = postGainDb ?: current.postGainDb,
        )
        effect.setMbcBandAllChannelsTo(bandIndex, updatedBand.toPlatformBand())

        val updatedBands = bands.toMutableList().apply { set(bandIndex, updatedBand) }
        val updatedConfig = _config.value.copy(mbcBands = updatedBands)
        _config.value = updatedConfig
        updateActiveState(updatedConfig, null)
    }

    /**
     * Updates the output Limiter stage parameters.
     */
    fun setLimiter(
        thresholdDb: Float? = null,
        ratio: Float? = null,
        postGainDb: Float? = null,
        enabled: Boolean? = null,
        linkGroup: Int? = null,
        attackTimeMs: Float? = null,
        releaseTimeMs: Float? = null,
    ): Result<Unit> = withActiveEffect { effect ->
        val current = _config.value.limiterConfig
        val updatedLimiter = current.copy(
            enabled = enabled ?: current.enabled,
            linkGroup = linkGroup ?: current.linkGroup,
            attackTimeMs = attackTimeMs ?: current.attackTimeMs,
            releaseTimeMs = releaseTimeMs ?: current.releaseTimeMs,
            thresholdDb = thresholdDb ?: current.thresholdDb,
            ratio = ratio ?: current.ratio,
            postGainDb = postGainDb ?: current.postGainDb,
        )
        effect.setLimiterAllChannelsTo(updatedLimiter.toPlatformLimiter())

        val updatedConfig = _config.value.copy(limiterConfig = updatedLimiter)
        _config.value = updatedConfig
        updateActiveState(updatedConfig, null)
    }

    /**
     * Switches between [DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION] and
     * [DynamicsProcessing.VARIANT_FAVOR_TIME_RESOLUTION], re-attaching if already active.
     */
    fun setVariant(favorTimeResolution: Boolean): Result<Unit> {
        activeVariant = if (favorTimeResolution) {
            DynamicsProcessing.VARIANT_FAVOR_TIME_RESOLUTION
        } else {
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION
        }
        return if (attachedSessionId > 0) {
            attachToSession(attachedSessionId, _config.value)
        } else {
            Result.success(Unit)
        }
    }

    /**
     * Returns whether the current configuration favors time resolution over frequency resolution.
     */
    fun isTimeResolutionVariant(): Boolean =
        activeVariant == DynamicsProcessing.VARIANT_FAVOR_TIME_RESOLUTION

    /**
     * Inspects live [DynamicsProcessing.Config] and per-channel stage state via [DynamicsProcessing.getConfig]
     * and channel-indexed getters.
     */
    fun inspectChannelConfig(channelIndex: Int = 0): Result<DynamicsConfigSnapshot> {
        val effect = dynamicsProcessing
            ?: return Result.failure(IllegalStateException("DynamicsProcessing is not attached to a session"))
        return runCatching {
            val cfg = effect.config
            val channel = effect.getChannelByChannelIndex(channelIndex)
            val inputGain = effect.getInputGainByChannelIndex(channelIndex)
            val preEq = effect.getPreEqByChannelIndex(channelIndex)
            val mbc = effect.getMbcByChannelIndex(channelIndex)
            val postEq = effect.getPostEqByChannelIndex(channelIndex)
            val limiter = effect.getLimiterByChannelIndex(channelIndex)
            DynamicsConfigSnapshot(
                variant = cfg.variant,
                preferredFrameDurationMs = cfg.preferredFrameDuration,
                channelInputGainDb = inputGain.takeIf { it.isFinite() } ?: channel.inputGain,
                isPreEqInUse = cfg.isPreEqInUse,
                preEqBandCount = cfg.preEqBandCount,
                isMbcInUse = cfg.isMbcInUse,
                mbcBandCount = cfg.mbcBandCount,
                isPostEqInUse = cfg.isPostEqInUse,
                postEqBandCount = cfg.postEqBandCount,
                isLimiterInUse = cfg.isLimiterInUse,
                channelPreEqEnabled = preEq.isEnabled,
                channelMbcEnabled = mbc.isEnabled,
                channelPostEqEnabled = postEq.isEnabled,
                channelLimiterEnabled = limiter.isEnabled,
            )
        }
    }

    /**
     * Synchronizes channel 0 stages using channel-indexed [DynamicsProcessing] setters and getters
     * and broadcasts the channel configuration via [DynamicsProcessing.setAllChannelsTo].
     */
    fun syncChannelZeroExplicitly(): Result<String> {
        val effect = dynamicsProcessing
            ?: return Result.failure(IllegalStateException("DynamicsProcessing is not attached to a session"))
        return runCatching {
            val stageCfg = _config.value
            effect.setInputGainbyChannel(0, stageCfg.inGainDb)

            val preEq = effect.getPreEqByChannelIndex(0)
            effect.setPreEqByChannelIndex(0, preEq)
            if (stageCfg.preEqBands.isNotEmpty()) {
                effect.setPreEqBandByChannelIndex(0, 0, stageCfg.preEqBands[0].toPlatformBand())
            }
            val firstPreBand = effect.getPreEqBandByChannelIndex(0, 0)

            val mbc = effect.getMbcByChannelIndex(0)
            effect.setMbcByChannelIndex(0, mbc)
            if (stageCfg.mbcBands.isNotEmpty()) {
                effect.setMbcBandByChannelIndex(0, 0, stageCfg.mbcBands[0].toPlatformBand())
            }
            val firstMbcBand = effect.getMbcBandByChannelIndex(0, 0)

            val postEq = effect.getPostEqByChannelIndex(0)
            effect.setPostEqByChannelIndex(0, postEq)
            if (stageCfg.postEqBands.isNotEmpty()) {
                effect.setPostEqBandByChannelIndex(0, 0, stageCfg.postEqBands[0].toPlatformBand())
            }
            val firstPostBand = effect.getPostEqBandByChannelIndex(0, 0)

            val limiter = stageCfg.limiterConfig.toPlatformLimiter()
            effect.setLimiterByChannelIndex(0, limiter)

            val channel0 = effect.getChannelByChannelIndex(0)
            effect.setChannelTo(0, channel0)
            effect.setAllChannelsTo(channel0)

            "Synced ch0 (pre0=${firstPreBand.gain}dB, mbc0=${firstMbcBand.ratio}:1, post0=${firstPostBand.gain}dB)"
        }
    }

    /**
     * Applies a built-in preset ([DynamicsPreset.FLAT], [DynamicsPreset.BASS_BOOST], or [DynamicsPreset.PODCAST_VOICE]).
     */
    fun applyPreset(preset: DynamicsPreset): Result<Unit> {
        val presetConfig = buildPresetConfig(preset)
        val effect = dynamicsProcessing
        if (effect == null) {
            _config.value = presetConfig
            return Result.success(Unit)
        }

        return runCatching {
            effect.setInputGainAllChannelsTo(presetConfig.inGainDb)
            presetConfig.preEqBands.forEachIndexed { index, band ->
                effect.setPreEqBandAllChannelsTo(index, band.toPlatformBand())
            }
            presetConfig.mbcBands.forEachIndexed { index, band ->
                effect.setMbcBandAllChannelsTo(index, band.toPlatformBand())
            }
            presetConfig.postEqBands.forEachIndexed { index, band ->
                effect.setPostEqBandAllChannelsTo(index, band.toPlatformBand())
            }
            effect.setLimiterAllChannelsTo(presetConfig.limiterConfig.toPlatformLimiter())

            _config.value = presetConfig
            updateActiveState(presetConfig, preset)
        }.onFailure { throwable ->
            _state.value = DynamicsEngineState.Error(
                throwable.message ?: "Failed to apply preset ${preset.label}",
            )
        }
    }

    /**
     * Releases the underlying [DynamicsProcessing] native resources.
     */
    fun release() {
        releaseEffectOnly()
        attachedSessionId = 0
        _state.value = DynamicsEngineState.Idle
    }

    private fun releaseEffectOnly() {
        runCatching { dynamicsProcessing?.release() }
        dynamicsProcessing = null
    }

    private fun updateEqBand(
        isPreEq: Boolean,
        bandIndex: Int,
        gainDb: Float,
        enabled: Boolean?,
    ): Result<Unit> = withActiveEffect { effect ->
        val currentConfig = _config.value
        val bands = if (isPreEq) currentConfig.preEqBands else currentConfig.postEqBands
        require(bandIndex in bands.indices) { "EQ band index out of range: $bandIndex" }

        val updatedBand = bands[bandIndex].copy(
            enabled = enabled ?: bands[bandIndex].enabled,
            gainDb = gainDb,
        )
        if (isPreEq) {
            effect.setPreEqBandAllChannelsTo(bandIndex, updatedBand.toPlatformBand())
        } else {
            effect.setPostEqBandAllChannelsTo(bandIndex, updatedBand.toPlatformBand())
        }

        val updatedBands = bands.toMutableList().apply { set(bandIndex, updatedBand) }
        val updatedConfig = if (isPreEq) {
            currentConfig.copy(preEqBands = updatedBands)
        } else {
            currentConfig.copy(postEqBands = updatedBands)
        }
        _config.value = updatedConfig
        updateActiveState(updatedConfig, null)
    }

    private inline fun withActiveEffect(block: (DynamicsProcessing) -> Unit): Result<Unit> {
        val effect = dynamicsProcessing
            ?: return Result.failure(IllegalStateException("DynamicsProcessing is not attached to a session"))
        return runCatching { block(effect) }.onFailure { throwable ->
            _state.value = DynamicsEngineState.Error(
                throwable.message ?: "DynamicsProcessing operation failed",
            )
        }
    }

    private fun updateActiveState(config: DynamicsStageConfig, preset: DynamicsPreset?) {
        if (attachedSessionId > 0) {
            _state.value = DynamicsEngineState.Active(
                audioSessionId = attachedSessionId,
                enabled = isEffectEnabled,
                config = config,
                activePreset = preset,
            )
        }
    }

    private fun currentPreset(): DynamicsPreset? =
        (_state.value as? DynamicsEngineState.Active)?.activePreset

    private fun buildPlatformConfig(stageConfig: DynamicsStageConfig): DynamicsProcessing.Config {
        val preEq = DynamicsProcessing.Eq(true, true, stageConfig.preEqBands.size).apply {
            stageConfig.preEqBands.forEachIndexed { index, band ->
                setBand(index, band.toPlatformBand())
            }
        }
        val mbc = DynamicsProcessing.Mbc(true, true, stageConfig.mbcBands.size).apply {
            stageConfig.mbcBands.forEachIndexed { index, band ->
                setBand(index, band.toPlatformBand())
            }
        }
        val postEq = DynamicsProcessing.Eq(true, true, stageConfig.postEqBands.size).apply {
            stageConfig.postEqBands.forEachIndexed { index, band ->
                setBand(index, band.toPlatformBand())
            }
        }
        val limiter = stageConfig.limiterConfig.toPlatformLimiter()

        return DynamicsProcessing.Config.Builder(
            activeVariant,
            channelCount.coerceAtLeast(1),
            true,
            stageConfig.preEqBands.size,
            true,
            stageConfig.mbcBands.size,
            true,
            stageConfig.postEqBands.size,
            true,
        )
            .setPreferredFrameDuration(preferredFrameDurationMs)
            .setInputGainAllChannelsTo(stageConfig.inGainDb)
            .setPreEqAllChannelsTo(preEq)
            .setMbcAllChannelsTo(mbc)
            .setPostEqAllChannelsTo(postEq)
            .setLimiterAllChannelsTo(limiter)
            .build()
    }

    private fun EqBandConfig.toPlatformBand(): DynamicsProcessing.EqBand =
        DynamicsProcessing.EqBand(enabled, cutoffFrequencyHz, gainDb)

    private fun MbcBandConfig.toPlatformBand(): DynamicsProcessing.MbcBand =
        DynamicsProcessing.MbcBand(
            enabled,
            cutoffFrequencyHz,
            attackTimeMs,
            releaseTimeMs,
            ratio,
            thresholdDb,
            kneeWidthDb,
            noiseGateThresholdDb,
            expanderRatio,
            preGainDb,
            postGainDb,
        )

    private fun LimiterConfig.toPlatformLimiter(): DynamicsProcessing.Limiter =
        DynamicsProcessing.Limiter(
            true,
            enabled,
            linkGroup,
            attackTimeMs,
            releaseTimeMs,
            ratio,
            thresholdDb,
            postGainDb,
        )

    private fun buildPresetConfig(preset: DynamicsPreset): DynamicsStageConfig {
        val cutoffsEq = DynamicsStageConfig.DEFAULT_EQ_CUTOFFS_HZ
        val cutoffsMbc = DynamicsStageConfig.DEFAULT_MBC_CUTOFFS_HZ
        return when (preset) {
            DynamicsPreset.FLAT -> DynamicsStageConfig()
            DynamicsPreset.BASS_BOOST -> DynamicsStageConfig(
                inGainDb = -1.5f,
                preEqBands = listOf(6.5f, 3.5f, 0f, 0.5f, 1.5f).mapIndexed { i, gain ->
                    EqBandConfig(index = i, cutoffFrequencyHz = cutoffsEq[i], gainDb = gain)
                },
                mbcBands = listOf(
                    MbcBandConfig(index = 0, cutoffFrequencyHz = cutoffsMbc[0], ratio = 3.0f, thresholdDb = -18f, postGainDb = 2.0f),
                    MbcBandConfig(index = 1, cutoffFrequencyHz = cutoffsMbc[1], ratio = 1.8f, thresholdDb = -20f, postGainDb = 0f),
                    MbcBandConfig(index = 2, cutoffFrequencyHz = cutoffsMbc[2], ratio = 1.5f, thresholdDb = -22f, postGainDb = 0.5f),
                ),
                postEqBands = listOf(3.0f, 1.0f, 0f, 0.5f, 1.0f).mapIndexed { i, gain ->
                    EqBandConfig(index = i, cutoffFrequencyHz = cutoffsEq[i], gainDb = gain)
                },
                limiterConfig = LimiterConfig(enabled = true, thresholdDb = -1.5f, ratio = 12f),
            )
            DynamicsPreset.PODCAST_VOICE -> DynamicsStageConfig(
                inGainDb = 1.0f,
                preEqBands = listOf(-4.0f, 1.5f, 3.0f, 4.0f, -1.5f).mapIndexed { i, gain ->
                    EqBandConfig(index = i, cutoffFrequencyHz = cutoffsEq[i], gainDb = gain)
                },
                mbcBands = listOf(
                    MbcBandConfig(index = 0, cutoffFrequencyHz = cutoffsMbc[0], ratio = 2.5f, thresholdDb = -26f, noiseGateThresholdDb = -60f, expanderRatio = 2.0f),
                    MbcBandConfig(index = 1, cutoffFrequencyHz = cutoffsMbc[1], ratio = 3.5f, thresholdDb = -22f, postGainDb = 2.5f),
                    MbcBandConfig(index = 2, cutoffFrequencyHz = cutoffsMbc[2], ratio = 2.2f, thresholdDb = -24f, postGainDb = 1.0f),
                ),
                postEqBands = listOf(-2.0f, 0.5f, 2.0f, 2.5f, 0f).mapIndexed { i, gain ->
                    EqBandConfig(index = i, cutoffFrequencyHz = cutoffsEq[i], gainDb = gain)
                },
                limiterConfig = LimiterConfig(enabled = true, thresholdDb = -1.0f, ratio = 10f, postGainDb = 1.0f),
            )
        }
    }

    companion object {
        fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
    }
}
