package com.example.droidsample.media

import android.content.Context
import android.graphics.PixelFormat
import android.media.effect.Effect
import android.media.effect.EffectContext
import android.media.effect.EffectFactory
import android.media.effect.EffectUpdateListener
import android.media.quality.ActiveProcessingPicture
import android.media.quality.AmbientBacklightEvent
import android.media.quality.AmbientBacklightSettings
import android.media.quality.MediaQualityContract
import android.media.quality.MediaQualityManager
import android.media.quality.ParameterCapability
import android.media.quality.PictureProfile
import android.media.quality.SoundProfile
import android.opengl.EGL14
import android.opengl.GLES20
import android.os.Build
import android.os.PersistableBundle
import androidx.annotation.RequiresApi
import java.util.concurrent.Executors
import java.util.function.Consumer

/**
 * Probes platform [android.media.effect.EffectFactory] GL effects and inspects
 * Android 16 (API 36) [android.media.quality.MediaQualityManager] picture/sound/backlight capabilities.
 */
class MediaEffectAndQualityLab(context: Context) {

    private val appContext = context.applicationContext

    /**
     * Support status for a single [EffectFactory] effect constant.
     */
    data class EffectProbeEntry(
        val effectId: String,
        val displayName: String,
        val isSupported: Boolean,
    )

    /**
     * Outcome of running an offscreen EGL14 [EffectContext] + [Effect] test.
     */
    data class EffectContextTestResult(
        val success: Boolean,
        val summary: String,
        val testedEffectName: String?,
        val appliedOutputUpdated: Boolean,
    )

    /**
     * Snapshot of API 36 [MediaQualityManager] state, profiles, parameter capabilities, and backlight settings.
     */
    data class MediaQualitySnapshot(
        val isApiSupported: Boolean,
        val serviceAvailable: Boolean,
        val ambientBacklightEnabled: Boolean,
        val autoPictureQualityEnabled: Boolean,
        val autoSoundQualityEnabled: Boolean,
        val superResolutionEnabled: Boolean,
        val pictureProfileCount: Int,
        val soundProfileCount: Int,
        val parameterCapabilitiesSummary: String,
        val backlightSettingsSummary: String,
        val note: String,
    )

    /**
     * Outcome of exercising API 36 [MediaQualityManager] picture/sound profile CRUD,
     * [MediaQualityManager.PictureProfileCallback], [MediaQualityManager.SoundProfileCallback],
     * [MediaQualityManager.AmbientBacklightCallback], and active-processing picture listeners.
     */
    data class QualityProfileCrudResult(
        val isApiSupported: Boolean,
        val serviceAvailable: Boolean,
        val pictureProfileSummary: String,
        val soundProfileSummary: String,
        val callbackEventsSummary: String,
        val activeProcessingCount: Int,
        val logs: List<String>,
    )

    /**
     * Probes all standard [EffectFactory] effect constants via [EffectFactory.isEffectSupported].
     */
    fun probeAllEffects(): List<EffectProbeEntry> {
        val effects = listOf(
            EffectFactory.EFFECT_AUTOFIX to "AutoFix",
            EffectFactory.EFFECT_BRIGHTNESS to "Brightness",
            EffectFactory.EFFECT_CONTRAST to "Contrast",
            EffectFactory.EFFECT_CROSSPROCESS to "CrossProcess",
            EffectFactory.EFFECT_DOCUMENTARY to "Documentary",
            EffectFactory.EFFECT_DUOTONE to "Duotone",
            EffectFactory.EFFECT_FILLLIGHT to "FillLight",
            EffectFactory.EFFECT_FISHEYE to "Fisheye",
            EffectFactory.EFFECT_GRAIN to "Grain",
            EffectFactory.EFFECT_GRAYSCALE to "Grayscale",
            EffectFactory.EFFECT_LOMOISH to "Lomoish",
            EffectFactory.EFFECT_NEGATIVE to "Negative",
            EffectFactory.EFFECT_POSTERIZE to "Posterize",
            EffectFactory.EFFECT_SATURATE to "Saturate",
            EffectFactory.EFFECT_SEPIA to "Sepia",
            EffectFactory.EFFECT_SHARPEN to "Sharpen",
            EffectFactory.EFFECT_TEMPERATURE to "Temperature",
            EffectFactory.EFFECT_TINT to "Tint",
            EffectFactory.EFFECT_VIGNETTE to "Vignette",
        )
        return effects.map { (id, label) ->
            val supported = runCatching { EffectFactory.isEffectSupported(id) }.getOrDefault(false)
            EffectProbeEntry(effectId = id, displayName = label, isSupported = supported)
        }
    }

    /**
     * Creates a minimal offscreen EGL14 context, instantiates [effectId] via [EffectContext.createWithCurrentGlContext],
     * applies it to a 64x64 GL texture, and releases all GL/effect resources.
     */
    fun runGlEffectTest(effectId: String = EffectFactory.EFFECT_BRIGHTNESS): EffectContextTestResult {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) {
            return EffectContextTestResult(false, "EGL_NO_DISPLAY", null, false)
        }
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            return EffectContextTestResult(false, "eglInitialize failed", null, false)
        }

        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<android.opengl.EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] == 0) {
            EGL14.eglTerminate(display)
            return EffectContextTestResult(false, "eglChooseConfig failed", null, false)
        }
        val config = configs[0]!!
        val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        val eglContext = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
        val pbufferAttribs = intArrayOf(EGL14.EGL_WIDTH, 64, EGL14.EGL_HEIGHT, 64, EGL14.EGL_NONE)
        val surface = EGL14.eglCreatePbufferSurface(display, config, pbufferAttribs, 0)

        if (!EGL14.eglMakeCurrent(display, surface, surface, eglContext)) {
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, eglContext)
            EGL14.eglTerminate(display)
            return EffectContextTestResult(false, "eglMakeCurrent failed", null, false)
        }

        var effectContext: EffectContext? = null
        var effect: Effect? = null
        val textures = IntArray(2)
        return try {
            GLES20.glGenTextures(2, textures, 0)
            for (tex in textures) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
                GLES20.glTexImage2D(
                    GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 64, 64, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null,
                )
            }
            effectContext = EffectContext.createWithCurrentGlContext()
            val factory = effectContext.factory
            effect = factory.createEffect(effectId)
            var callbackTriggered = false
            effect.setUpdateListener(EffectUpdateListener { _, _ -> callbackTriggered = true })
            if (effectId == EffectFactory.EFFECT_BRIGHTNESS) {
                effect.setParameter("brightness", 1.2f)
            } else if (effectId == EffectFactory.EFFECT_CONTRAST) {
                effect.setParameter("contrast", 1.1f)
            }
            effect.apply(textures[0], 64, 64, textures[1])
            val name = effect.name
            EffectContextTestResult(
                success = true,
                summary = "Applied $name on 64x64 offscreen GL texture",
                testedEffectName = name,
                appliedOutputUpdated = callbackTriggered,
            )
        } catch (t: Throwable) {
            EffectContextTestResult(
                success = false,
                summary = "${t.javaClass.simpleName}: ${t.localizedMessage ?: "Effect failed"}",
                testedEffectName = effectId,
                appliedOutputUpdated = false,
            )
        } finally {
            runCatching { effect?.release() }
            runCatching { effectContext?.release() }
            GLES20.glDeleteTextures(2, textures, 0)
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, eglContext)
            EGL14.eglTerminate(display)
        }
    }

    /**
     * Inspects Android 16 (API 36) [MediaQualityManager] capabilities, profiles, and backlight settings.
     */
    fun inspectMediaQuality(): MediaQualitySnapshot {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return MediaQualitySnapshot(
                isApiSupported = false,
                serviceAvailable = false,
                ambientBacklightEnabled = false,
                autoPictureQualityEnabled = false,
                autoSoundQualityEnabled = false,
                superResolutionEnabled = false,
                pictureProfileCount = 0,
                soundProfileCount = 0,
                parameterCapabilitiesSummary = "Requires Android 16 (API 36)",
                backlightSettingsSummary = "Requires Android 16 (API 36)",
                note = "MediaQualityManager requires API 36+ (current: ${Build.VERSION.SDK_INT})",
            )
        }
        return inspectMediaQualityApi36()
    }

    /**
     * Exercises [PictureProfile.Builder], [SoundProfile.Builder], and [AmbientBacklightSettings]
     * configuration on API 36+, returning a diagnostic summary.
     */
    fun testQualityProfilesAndBacklight(enableBacklight: Boolean): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return "Requires API 36+ (current: ${Build.VERSION.SDK_INT})"
        }
        return testQualityProfilesAndBacklightApi36(enableBacklight)
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun inspectMediaQualityApi36(): MediaQualitySnapshot {
        val manager = appContext.getSystemService(MediaQualityManager::class.java)
            ?: return MediaQualitySnapshot(
                isApiSupported = true,
                serviceAvailable = false,
                ambientBacklightEnabled = false,
                autoPictureQualityEnabled = false,
                autoSoundQualityEnabled = false,
                superResolutionEnabled = false,
                pictureProfileCount = 0,
                soundProfileCount = 0,
                parameterCapabilitiesSummary = "Service unavailable on this device",
                backlightSettingsSummary = "Service unavailable on this device",
                note = "MediaQualityManager system service is null (typical on non-TV devices)",
            )

        val queryParams = MediaQualityManager.ProfileQueryParams.Builder()
            .setParametersIncluded(true)
            .build()
        val picProfiles = runCatching { manager.getAvailablePictureProfiles(queryParams) }.getOrDefault(emptyList())
        val sndProfiles = runCatching { manager.getAvailableSoundProfiles(queryParams) }.getOrDefault(emptyList())
        val paramCaps = runCatching {
            manager.getParameterCapabilities(listOf("brightness", "contrast", "sharpness"))
        }.getOrDefault(emptyList())

        val capsSummary = if (paramCaps.isEmpty()) {
            "0 parameter capabilities reported"
        } else {
            paramCaps.joinToString { cap ->
                "${cap.parameterName}(type=${cap.parameterType}, supported=${cap.isSupported}, keys=${cap.capabilities.size()})"
            }
        }

        val sampleSettings = AmbientBacklightSettings(
            AmbientBacklightSettings.SOURCE_VIDEO,
            30,
            PixelFormat.RGBA_8888,
            8,
            4,
            true,
            10,
        )
        val backlightSummary = "src=${sampleSettings.source}, maxFps=${sampleSettings.maxFps}, " +
            "zones=${sampleSettings.horizontalZonesCount}x${sampleSettings.verticalZonesCount}, " +
            "omitLetterbox=${sampleSettings.isLetterboxOmitted}, levels=[${MediaQualityContract.LEVEL_OFF}," +
            "${MediaQualityContract.LEVEL_LOW},${MediaQualityContract.LEVEL_MEDIUM},${MediaQualityContract.LEVEL_HIGH}]"

        return MediaQualitySnapshot(
            isApiSupported = true,
            serviceAvailable = true,
            ambientBacklightEnabled = runCatching { manager.isAmbientBacklightEnabled }.getOrDefault(false),
            autoPictureQualityEnabled = runCatching { manager.isAutoPictureQualityEnabled }.getOrDefault(false),
            autoSoundQualityEnabled = runCatching { manager.isAutoSoundQualityEnabled }.getOrDefault(false),
            superResolutionEnabled = runCatching { manager.isSuperResolutionEnabled }.getOrDefault(false),
            pictureProfileCount = picProfiles.size,
            soundProfileCount = sndProfiles.size,
            parameterCapabilitiesSummary = capsSummary,
            backlightSettingsSummary = backlightSummary,
            note = "Queried MediaQualityManager on API ${Build.VERSION.SDK_INT}",
        )
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun testQualityProfilesAndBacklightApi36(enableBacklight: Boolean): String {
        val manager = appContext.getSystemService(MediaQualityManager::class.java)
            ?: return "MediaQualityManager unavailable on this device"

        val params = PersistableBundle().apply {
            putString("quality_level", MediaQualityContract.LEVEL_MEDIUM)
        }
        val picProfile = PictureProfile.Builder("DroidSamplePicture")
            .setParameters(params)
            .build()
        val sndProfile = SoundProfile.Builder("DroidSampleSound")
            .setParameters(params)
            .build()
        val settings = AmbientBacklightSettings(
            AmbientBacklightSettings.SOURCE_AUDIO_VIDEO,
            60,
            PixelFormat.RGBA_8888,
            12,
            6,
            true,
            8,
        )

        val logs = mutableListOf<String>()
        logs.add("Built PictureProfile(${picProfile.name}) & SoundProfile(${sndProfile.name})")

        val executor = Executors.newSingleThreadExecutor()
        val callback = MediaQualityManager.AmbientBacklightCallback { event: AmbientBacklightEvent ->
            val meta = event.metadata
            logs.add(
                "BacklightEvent(type=${event.eventType}, zones=${meta?.horizontalZonesCount}x${meta?.verticalZonesCount}, " +
                    "colors=${meta?.zoneColors?.size ?: 0}, algo=${meta?.compressionAlgorithm})",
            )
        }

        runCatching {
            manager.registerAmbientBacklightCallback(executor, callback)
            manager.setAmbientBacklightSettings(settings)
            manager.setAmbientBacklightEnabled(enableBacklight)
            manager.unregisterAmbientBacklightCallback(callback)
            logs.add("AmbientBacklight configured (enabled=$enableBacklight)")
        }.onFailure {
            logs.add("Backlight control: ${it.javaClass.simpleName}: ${it.localizedMessage}")
        }

        runCatching {
            manager.createPictureProfile(picProfile)
            manager.createSoundProfile(sndProfile)
            logs.add("Created PictureProfile & SoundProfile")
        }.onFailure {
            logs.add("Profile creation: ${it.javaClass.simpleName}: ${it.localizedMessage}")
        }

        executor.shutdown()
        return logs.joinToString(" | ")
    }

    /**
     * Exercises full API 36 [MediaQualityManager] picture & sound profile CRUD
     * (`create*`, `get*`, `update*`, `remove*`) along with [MediaQualityManager.PictureProfileCallback],
     * [MediaQualityManager.SoundProfileCallback], [MediaQualityManager.AmbientBacklightCallback],
     * and [MediaQualityManager.addActiveProcessingPictureListener].
     */
    fun exerciseQualityProfileCrudAndCallbacks(profileName: String = "DroidSampleLab"): QualityProfileCrudResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return QualityProfileCrudResult(
                isApiSupported = false,
                serviceAvailable = false,
                pictureProfileSummary = "Requires Android 16 (API 36)",
                soundProfileSummary = "Requires Android 16 (API 36)",
                callbackEventsSummary = "Callbacks require API 36+",
                activeProcessingCount = 0,
                logs = listOf("MediaQualityManager requires API 36+ (current: ${Build.VERSION.SDK_INT})"),
            )
        }
        return exerciseQualityProfileCrudAndCallbacksApi36(profileName.ifBlank { "DroidSampleLab" })
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun exerciseQualityProfileCrudAndCallbacksApi36(profileName: String): QualityProfileCrudResult {
        val manager = appContext.getSystemService(MediaQualityManager::class.java)
            ?: return QualityProfileCrudResult(
                isApiSupported = true,
                serviceAvailable = false,
                pictureProfileSummary = "Service unavailable on this device",
                soundProfileSummary = "Service unavailable on this device",
                callbackEventsSummary = "No callbacks registered (service null)",
                activeProcessingCount = 0,
                logs = listOf("MediaQualityManager system service is null (typical on non-TV devices)"),
            )

        val logs = mutableListOf<String>()
        val callbackEvents = mutableListOf<String>()
        var activeCount = 0
        val executor = Executors.newSingleThreadExecutor()

        val picCallback = object : MediaQualityManager.PictureProfileCallback() {
            override fun onPictureProfileAdded(id: String, profile: PictureProfile) {
                callbackEvents.add("PicAdded($id:${profile.name})")
            }

            override fun onPictureProfileUpdated(id: String, profile: PictureProfile) {
                callbackEvents.add("PicUpdated($id:${profile.name})")
            }

            override fun onPictureProfileRemoved(id: String, profile: PictureProfile) {
                callbackEvents.add("PicRemoved($id:${profile.name})")
            }

            override fun onParameterCapabilitiesChanged(id: String?, caps: List<ParameterCapability>) {
                callbackEvents.add("PicCaps($id:${caps.size})")
            }

            override fun onError(id: String?, errorCode: Int) {
                callbackEvents.add("PicError($id:$errorCode)")
            }
        }

        val sndCallback = object : MediaQualityManager.SoundProfileCallback() {
            override fun onSoundProfileAdded(id: String, profile: SoundProfile) {
                callbackEvents.add("SndAdded($id:${profile.name})")
            }

            override fun onSoundProfileUpdated(id: String, profile: SoundProfile) {
                callbackEvents.add("SndUpdated($id:${profile.name})")
            }

            override fun onSoundProfileRemoved(id: String, profile: SoundProfile) {
                callbackEvents.add("SndRemoved($id:${profile.name})")
            }

            override fun onParameterCapabilitiesChanged(id: String?, caps: List<ParameterCapability>) {
                callbackEvents.add("SndCaps($id:${caps.size})")
            }

            override fun onError(id: String?, errorCode: Int) {
                callbackEvents.add("SndError($id:$errorCode)")
            }
        }

        val backlightCallback = MediaQualityManager.AmbientBacklightCallback { event: AmbientBacklightEvent ->
            callbackEvents.add("Backlight(${event.eventType})")
        }

        val activeListener = Consumer<List<ActiveProcessingPicture>> { pictures ->
            activeCount = pictures.size
            callbackEvents.add("ActivePictures(${pictures.size})")
        }

        var picSummary = "Not executed"
        var sndSummary = "Not executed"
        try {
            runCatching {
                manager.registerPictureProfileCallback(executor, picCallback)
                manager.registerSoundProfileCallback(executor, sndCallback)
                manager.registerAmbientBacklightCallback(executor, backlightCallback)
                manager.addActiveProcessingPictureListener(executor, activeListener)
                logs.add("Registered Picture/Sound/AmbientBacklight callbacks & ActiveProcessing listener")
            }.onFailure {
                logs.add("Callback registration: ${it.javaClass.simpleName}: ${it.localizedMessage}")
            }

            val queryParams = MediaQualityManager.ProfileQueryParams.Builder()
                .setParametersIncluded(true)
                .build()
            val initialParams = PersistableBundle().apply {
                putString("quality_level", MediaQualityContract.LEVEL_MEDIUM)
            }
            val updatedParams = PersistableBundle().apply {
                putString("quality_level", MediaQualityContract.LEVEL_HIGH)
            }

            // PictureProfile CRUD
            picSummary = runCatching {
                val created = PictureProfile.Builder(profileName).setParameters(initialParams).build()
                manager.createPictureProfile(created)
                val fetched = manager.getPictureProfile(PictureProfile.TYPE_APPLICATION, profileName, queryParams)
                    ?: manager.getAvailablePictureProfiles(queryParams).firstOrNull { it.name == profileName }
                val profileId = fetched?.profileId
                if (profileId != null) {
                    val updated = PictureProfile.Builder(fetched).setParameters(updatedParams).build()
                    manager.updatePictureProfile(profileId, updated)
                    manager.removePictureProfile(profileId)
                    logs.add("PictureProfile CRUD complete for id=$profileId")
                    "Created, fetched, updated & removed ($profileId)"
                } else {
                    logs.add("PictureProfile created; getPictureProfile returned null")
                    "Created ($profileName), profileId=null"
                }
            }.getOrElse { err ->
                logs.add("PictureProfile CRUD: ${err.javaClass.simpleName}: ${err.localizedMessage}")
                "Error: ${err.javaClass.simpleName}"
            }

            // SoundProfile CRUD
            sndSummary = runCatching {
                val created = SoundProfile.Builder(profileName).setParameters(initialParams).build()
                manager.createSoundProfile(created)
                val fetched = manager.getSoundProfile(SoundProfile.TYPE_APPLICATION, profileName, queryParams)
                    ?: manager.getAvailableSoundProfiles(queryParams).firstOrNull { it.name == profileName }
                val profileId = fetched?.profileId
                if (profileId != null) {
                    val updated = SoundProfile.Builder(fetched).setParameters(updatedParams).build()
                    manager.updateSoundProfile(profileId, updated)
                    manager.removeSoundProfile(profileId)
                    logs.add("SoundProfile CRUD complete for id=$profileId")
                    "Created, fetched, updated & removed ($profileId)"
                } else {
                    logs.add("SoundProfile created; getSoundProfile returned null")
                    "Created ($profileName), profileId=null"
                }
            }.getOrElse { err ->
                logs.add("SoundProfile CRUD: ${err.javaClass.simpleName}: ${err.localizedMessage}")
                "Error: ${err.javaClass.simpleName}"
            }
        } finally {
            runCatching { manager.removeActiveProcessingPictureListener(activeListener) }
            runCatching { manager.unregisterAmbientBacklightCallback(backlightCallback) }
            runCatching { manager.unregisterSoundProfileCallback(sndCallback) }
            runCatching { manager.unregisterPictureProfileCallback(picCallback) }
            executor.shutdown()
        }

        val eventsSummary = if (callbackEvents.isEmpty()) {
            "Registered & unregistered cleanly (0 async events)"
        } else {
            callbackEvents.joinToString(", ")
        }
        return QualityProfileCrudResult(
            isApiSupported = true,
            serviceAvailable = true,
            pictureProfileSummary = picSummary,
            soundProfileSummary = sndSummary,
            callbackEventsSummary = eventsSummary,
            activeProcessingCount = activeCount,
            logs = logs,
        )
    }
}
