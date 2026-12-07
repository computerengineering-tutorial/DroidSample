package com.example.droidsample.audiopro

import android.content.Context
import android.icu.util.ULocale
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPresentation
import android.media.AudioProfile
import android.media.metrics.MediaMetricsManager
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Mastering indication options for [AudioPresentation.Builder.setMasteringIndication].
 */
enum class PresentationMastering(val label: String, val platformCode: Int) {
    NOT_INDICATED("Not Indicated", 0),
    STEREO("Stereo", 1),
    SURROUND("Surround", 2),
    THREE_D("3D Audio", 3),
    HEADPHONE("Headphone", 4),
}

/**
 * Snapshot of an inspected [AudioPresentation] built via [AudioPresentation.Builder].
 */
data class AudioPresentationSnapshot(
    val presentationId: Int,
    val programId: Int,
    val localeTag: String,
    val labelsSummary: String,
    val masteringLabel: String,
    val hasAudioDescription: Boolean,
    val hasSpokenSubtitles: Boolean,
    val hasDialogueEnhancement: Boolean,
    val contentClassifierSummary: String,
)

/**
 * Snapshot of an inspected [AudioAttributes] built with spatialization, haptic, and capture policy flags.
 */
data class AudioAttributesSnapshot(
    val flagsSummary: String,
    val volumeControlStream: Int,
    val hapticChannelsMuted: Boolean,
    val isContentSpatialized: Boolean,
    val spatializationBehaviorLabel: String,
    val allowedCapturePolicyLabel: String,
)

/**
 * Extended [AudioDeviceInfo] capability snapshot covering profiles, descriptors, encapsulation, and speaker layout.
 */
data class AudioDeviceExtendedInfo(
    val id: Int,
    val productName: String,
    val typeLabel: String,
    val address: String,
    val channelMasksSummary: String,
    val channelIndexMasksSummary: String,
    val encapsulationModesSummary: String,
    val encapsulationMetadataSummary: String,
    val profilesSummary: String,
    val descriptorsCount: Int,
    val speakerLayoutMask: String,
)

/**
 * Snapshot of created [MediaMetricsManager] session IDs (API 31+ / API 35+).
 */
data class MediaMetricsSessionSnapshot(
    val bundleSessionId: String,
    val playbackSessionId: String,
    val recordingSessionId: String,
    val transcodingSessionId: String,
    val editingSessionId: String,
    val releasedStatus: String,
)

/**
 * Combined state exposed by [AudioPresentationLab].
 */
data class AudioPresentationLabState(
    val presentation: AudioPresentationSnapshot? = null,
    val attributes: AudioAttributesSnapshot? = null,
    val outputDevices: List<AudioDeviceExtendedInfo> = emptyList(),
    val metricsSessions: MediaMetricsSessionSnapshot? = null,
    val lastMessage: String = "Ready",
)

/**
 * Lab wrapping [AudioPresentation] & [AudioPresentation.Builder] (API 28+),
 * [AudioAttributes] & [AudioAttributes.Builder], extended [AudioDeviceInfo] inspection,
 * and [MediaMetricsManager] session creation/release (API 31+ / 35+).
 */
class AudioPresentationLab(
    private val context: Context,
) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _state = MutableStateFlow(AudioPresentationLabState())

    /** Observable state of the presentation, attributes, device capabilities, and metrics sessions. */
    val state: StateFlow<AudioPresentationLabState> = _state.asStateFlow()

    /**
     * Builds and inspects an [AudioPresentation] using [AudioPresentation.Builder] (API 28+).
     */
    fun buildPresentation(
        presentationId: Int = 1,
        programId: Int = 100,
        localeTag: String = "en-US",
        labelText: String = "Main English Mix",
        mastering: PresentationMastering = PresentationMastering.THREE_D,
        hasAudioDescription: Boolean = false,
        hasSpokenSubtitles: Boolean = false,
        hasDialogueEnhancement: Boolean = true,
    ): Result<AudioPresentationSnapshot> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            val msg = "AudioPresentation requires API 28+"
            _state.value = _state.value.copy(lastMessage = msg)
            return Result.failure(UnsupportedOperationException(msg))
        }
        return runCatching {
            buildPresentationApi28(
                presentationId = presentationId,
                programId = programId,
                localeTag = localeTag,
                labelText = labelText,
                mastering = mastering,
                hasAudioDescription = hasAudioDescription,
                hasSpokenSubtitles = hasSpokenSubtitles,
                hasDialogueEnhancement = hasDialogueEnhancement,
            )
        }.onSuccess { snap ->
            _state.value = _state.value.copy(
                presentation = snap,
                lastMessage = "Built AudioPresentation id=${snap.presentationId}, program=${snap.programId}",
            )
        }.onFailure { err ->
            _state.value = _state.value.copy(lastMessage = err.message ?: "AudioPresentation build failed")
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun buildPresentationApi28(
        presentationId: Int,
        programId: Int,
        localeTag: String,
        labelText: String,
        mastering: PresentationMastering,
        hasAudioDescription: Boolean,
        hasSpokenSubtitles: Boolean,
        hasDialogueEnhancement: Boolean,
    ): AudioPresentationSnapshot {
        val uLocale = ULocale.forLanguageTag(localeTag)
        val masteringCode = when (mastering) {
            PresentationMastering.NOT_INDICATED -> AudioPresentation.MASTERING_NOT_INDICATED
            PresentationMastering.STEREO -> AudioPresentation.MASTERED_FOR_STEREO
            PresentationMastering.SURROUND -> AudioPresentation.MASTERED_FOR_SURROUND
            PresentationMastering.THREE_D -> AudioPresentation.MASTERED_FOR_3D
            PresentationMastering.HEADPHONE -> AudioPresentation.MASTERED_FOR_HEADPHONE
        }
        val labelsMap = mapOf<ULocale, CharSequence>(uLocale to labelText)
        val presentation = AudioPresentation.Builder(presentationId)
            .setProgramId(programId)
            .setLocale(uLocale)
            .setLabels(labelsMap)
            .setMasteringIndication(masteringCode)
            .setHasAudioDescription(hasAudioDescription)
            .setHasSpokenSubtitles(hasSpokenSubtitles)
            .setHasDialogueEnhancement(hasDialogueEnhancement)
            .build()

        val readLabels = presentation.labels.entries.joinToString { (loc, txt) -> "${loc.toLanguageTag()}=$txt" }
        val masteringName = when (presentation.masteringIndication) {
            AudioPresentation.MASTERED_FOR_STEREO -> "MASTERED_FOR_STEREO"
            AudioPresentation.MASTERED_FOR_SURROUND -> "MASTERED_FOR_SURROUND"
            AudioPresentation.MASTERED_FOR_3D -> "MASTERED_FOR_3D"
            AudioPresentation.MASTERED_FOR_HEADPHONE -> "MASTERED_FOR_HEADPHONE"
            AudioPresentation.MASTERING_NOT_INDICATED -> "MASTERING_NOT_INDICATED"
            else -> "UNKNOWN(${presentation.masteringIndication})"
        }
        val contentConstants = listOf(
            "MAIN=${AudioPresentation.CONTENT_MAIN}",
            "M&E=${AudioPresentation.CONTENT_MUSIC_AND_EFFECTS}",
            "VI=${AudioPresentation.CONTENT_VISUALLY_IMPAIRED}",
            "HI=${AudioPresentation.CONTENT_HEARING_IMPAIRED}",
            "DIALOG=${AudioPresentation.CONTENT_DIALOG}",
            "COMM=${AudioPresentation.CONTENT_COMMENTARY}",
            "EMERG=${AudioPresentation.CONTENT_EMERGENCY}",
            "VO=${AudioPresentation.CONTENT_VOICEOVER}",
            "UNK=${AudioPresentation.CONTENT_UNKNOWN}",
            "PID_UNK=${AudioPresentation.PRESENTATION_ID_UNKNOWN}",
            "PGM_UNK=${AudioPresentation.PROGRAM_ID_UNKNOWN}",
        ).joinToString(", ")

        return AudioPresentationSnapshot(
            presentationId = presentation.presentationId,
            programId = presentation.programId,
            localeTag = presentation.locale?.toLanguageTag() ?: "unspecified",
            labelsSummary = readLabels.ifBlank { "none" },
            masteringLabel = masteringName,
            hasAudioDescription = presentation.hasAudioDescription(),
            hasSpokenSubtitles = presentation.hasSpokenSubtitles(),
            hasDialogueEnhancement = presentation.hasDialogueEnhancement(),
            contentClassifierSummary = contentConstants,
        )
    }

    /**
     * Builds and inspects [AudioAttributes] with spatialization, haptic mute, flags, and capture policy.
     */
    fun buildAndInspectAttributes(
        useSonification: Boolean = false,
        lowLatency: Boolean = true,
        hwAvSync: Boolean = false,
        audibilityEnforced: Boolean = false,
        muteHaptics: Boolean = false,
        spatializeContent: Boolean = true,
        autoSpatialization: Boolean = true,
        allowSystemCapture: Boolean = true,
    ): AudioAttributesSnapshot {
        val builder = AudioAttributes.Builder()
            .setUsage(if (useSonification) AudioAttributes.USAGE_ASSISTANCE_SONIFICATION else AudioAttributes.USAGE_MEDIA)
            .setContentType(if (useSonification) AudioAttributes.CONTENT_TYPE_SONIFICATION else AudioAttributes.CONTENT_TYPE_MOVIE)
            .setLegacyStreamType(AudioManager.STREAM_MUSIC)

        var flags = 0
        if (audibilityEnforced) flags = flags or AudioAttributes.FLAG_AUDIBILITY_ENFORCED
        if (hwAvSync) flags = flags or AudioAttributes.FLAG_HW_AV_SYNC
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && lowLatency) {
            @Suppress("DEPRECATION")
            flags = flags or AudioAttributes.FLAG_LOW_LATENCY
        }
        builder.setFlags(flags)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setHapticChannelsMuted(muteHaptics)
            builder.setAllowedCapturePolicy(
                if (allowSystemCapture) AudioAttributes.ALLOW_CAPTURE_BY_ALL else AudioAttributes.ALLOW_CAPTURE_BY_NONE,
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
            builder.setIsContentSpatialized(spatializeContent)
            builder.setSpatializationBehavior(
                if (autoSpatialization) AudioAttributes.SPATIALIZATION_BEHAVIOR_AUTO
                else AudioAttributes.SPATIALIZATION_BEHAVIOR_NEVER,
            )
        }

        val attrs = builder.build()
        val volStream = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) attrs.volumeControlStream else AudioManager.STREAM_MUSIC
        val hapticsMuted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) attrs.areHapticChannelsMuted() else false
        val capturePolicy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (attrs.allowedCapturePolicy) {
                AudioAttributes.ALLOW_CAPTURE_BY_ALL -> "ALLOW_CAPTURE_BY_ALL"
                AudioAttributes.ALLOW_CAPTURE_BY_SYSTEM -> "ALLOW_CAPTURE_BY_SYSTEM"
                AudioAttributes.ALLOW_CAPTURE_BY_NONE -> "ALLOW_CAPTURE_BY_NONE"
                else -> "POLICY(${attrs.allowedCapturePolicy})"
            }
        } else {
            "API 29+"
        }
        val contentSpatialized = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) attrs.isContentSpatialized else false
        val spatBehavior = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
            when (attrs.spatializationBehavior) {
                AudioAttributes.SPATIALIZATION_BEHAVIOR_AUTO -> "SPATIALIZATION_BEHAVIOR_AUTO"
                AudioAttributes.SPATIALIZATION_BEHAVIOR_NEVER -> "SPATIALIZATION_BEHAVIOR_NEVER"
                else -> "BEHAVIOR(${attrs.spatializationBehavior})"
            }
        } else {
            "API 32+"
        }

        val snap = AudioAttributesSnapshot(
            flagsSummary = "0x${attrs.flags.toString(16)}",
            volumeControlStream = volStream,
            hapticChannelsMuted = hapticsMuted,
            isContentSpatialized = contentSpatialized,
            spatializationBehaviorLabel = spatBehavior,
            allowedCapturePolicyLabel = capturePolicy,
        )
        _state.value = _state.value.copy(
            attributes = snap,
            lastMessage = "Built AudioAttributes (flags=${snap.flagsSummary}, spat=${snap.spatializationBehaviorLabel})",
        )
        return snap
    }

    /**
     * Inspects output [AudioDeviceInfo] instances including profiles, descriptors, encapsulation, and speaker layout.
     */
    fun inspectOutputDevices(): List<AudioDeviceExtendedInfo> {
        val manager = audioManager ?: return emptyList()
        val devices = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val mapped = devices.map { dev ->
            val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) dev.address.ifBlank { "none" } else "API 28+"
            val encModes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                dev.encapsulationModes.joinToString { it.toString() }.ifBlank { "none" }
            } else {
                "API 30+"
            }
            val encMeta = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                dev.encapsulationMetadataTypes.joinToString { it.toString() }.ifBlank { "none" }
            } else {
                "API 30+"
            }
            val profilesSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dev.audioProfiles.take(4).joinToString("; ") { profile ->
                    val encLabel = when (profile.encapsulationType) {
                        AudioProfile.AUDIO_ENCAPSULATION_TYPE_PCM -> "PCM"
                        AudioProfile.AUDIO_ENCAPSULATION_TYPE_IEC61937 -> "IEC61937"
                        AudioProfile.AUDIO_ENCAPSULATION_TYPE_NONE -> "NONE"
                        else -> "${profile.encapsulationType}"
                    }
                    "fmt=${profile.format}/$encLabel/chMasks=${profile.channelMasks.size}/idxMasks=${profile.channelIndexMasks.size}"
                }.ifBlank { "none" }
            } else {
                "API 31+"
            }
            val descriptorsCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) dev.audioDescriptors.size else 0
            val speakerLayout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                "0x${dev.speakerLayoutChannelMask.toString(16)}"
            } else {
                "API 34+"
            }

            AudioDeviceExtendedInfo(
                id = dev.id,
                productName = dev.productName?.toString().orEmpty().ifBlank { "Unnamed" },
                typeLabel = mapDeviceType(dev.type),
                address = address,
                channelMasksSummary = dev.channelMasks.joinToString { "0x${it.toString(16)}" }.ifBlank { "default" },
                channelIndexMasksSummary = dev.channelIndexMasks.joinToString { "0x${it.toString(16)}" }.ifBlank { "none" },
                encapsulationModesSummary = encModes,
                encapsulationMetadataSummary = encMeta,
                profilesSummary = profilesSummary,
                descriptorsCount = descriptorsCount,
                speakerLayoutMask = speakerLayout,
            )
        }
        _state.value = _state.value.copy(
            outputDevices = mapped,
            lastMessage = "Inspected ${mapped.size} output AudioDeviceInfo entries",
        )
        return mapped
    }

    /**
     * Creates and releases [MediaMetricsManager] sessions (API 31+ / API 35+ for [MediaMetricsManager.createEditingSession]).
     */
    fun probeMediaMetricsSessions(): Result<MediaMetricsSessionSnapshot> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            val msg = "MediaMetricsManager requires API 31+"
            _state.value = _state.value.copy(lastMessage = msg)
            return Result.failure(UnsupportedOperationException(msg))
        }
        return runCatching {
            probeMediaMetricsApi31()
        }.onSuccess { snap ->
            _state.value = _state.value.copy(
                metricsSessions = snap,
                lastMessage = "Probed MediaMetricsManager sessions (${snap.releasedStatus})",
            )
        }.onFailure { err ->
            _state.value = _state.value.copy(lastMessage = err.message ?: "MediaMetrics probe failed")
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun probeMediaMetricsApi31(): MediaMetricsSessionSnapshot {
        val mgr = context.applicationContext.getSystemService(MediaMetricsManager::class.java)
            ?: throw IllegalStateException("MediaMetricsManager unavailable")
        val bundle = mgr.createBundleSession()
        val playback = mgr.createPlaybackSession()
        val recording = mgr.createRecordingSession()
        val transcoding = mgr.createTranscodingSession()
        val editingId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val editing = mgr.createEditingSession()
            val id = editing.sessionId.stringId
            mgr.releaseSessionId(id)
            editing.close()
            id
        } else {
            "API 35+"
        }

        val bundleId = bundle.sessionId.stringId
        val playbackId = playback.sessionId.stringId
        val recordingId = recording.sessionId.stringId
        val transcodingId = transcoding.sessionId.stringId

        mgr.releaseSessionId(bundleId)
        mgr.releaseSessionId(playbackId)
        mgr.releaseSessionId(recordingId)
        mgr.releaseSessionId(transcodingId)

        bundle.close()
        playback.close()
        recording.close()
        transcoding.close()

        return MediaMetricsSessionSnapshot(
            bundleSessionId = bundleId,
            playbackSessionId = playbackId,
            recordingSessionId = recordingId,
            transcodingSessionId = transcodingId,
            editingSessionId = editingId,
            releasedStatus = "All session IDs released",
        )
    }

    private fun mapDeviceType(type: Int): String = when {
        type == AudioDeviceInfo.TYPE_UNKNOWN -> "UNKNOWN"
        type == AudioDeviceInfo.TYPE_AUX_LINE -> "AUX_LINE"
        type == AudioDeviceInfo.TYPE_REMOTE_SUBMIX -> "REMOTE_SUBMIX"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_HDMI_EARC -> "HDMI_EARC"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && type == AudioDeviceInfo.TYPE_BLE_BROADCAST -> "BLE_BROADCAST"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && type == AudioDeviceInfo.TYPE_MULTICHANNEL_GROUP -> "MULTICHANNEL_GROUP"
        else -> "TYPE($type)"
    }
}
