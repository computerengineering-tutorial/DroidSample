package com.example.droidsample.systempro

import android.app.Activity
import android.app.sdksandbox.AppOwnedSdkSandboxInterface
import android.app.sdksandbox.LoadSdkException
import android.app.sdksandbox.SandboxedSdk
import android.app.sdksandbox.SdkSandboxManager
import android.app.sdksandbox.sdkprovider.SdkSandboxActivityHandler
import android.app.sdksandbox.sdkprovider.SdkSandboxClientImportanceListener
import android.app.sdksandbox.sdkprovider.SdkSandboxController
import android.content.Context
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.OutcomeReceiver
import android.service.settings.preferences.GetValueRequest
import android.service.settings.preferences.GetValueResult
import android.service.settings.preferences.MetadataRequest
import android.service.settings.preferences.MetadataResult
import android.service.settings.preferences.SetValueRequest
import android.service.settings.preferences.SetValueResult
import android.service.settings.preferences.SettingsPreferenceServiceClient
import android.service.settings.preferences.SettingsPreferenceValue
import androidx.annotation.RequiresApi
import java.util.concurrent.Executor

/**
 * Diagnostics lab for `android.app.sdksandbox.SdkSandboxManager` (API 34+) and
 * `android.service.settings.preferences.SettingsPreferenceServiceClient` (API 36+).
 */
class SandboxAndPreferencesLab(private val context: Context) {

    private val mainExecutor: Executor = Executor { runnable ->
        android.os.Handler(context.mainLooper).post(runnable)
    }

    private var deathCallback: Any? = null

    /**
     * Reads the current [SdkSandboxSnapshot] from `SdkSandboxManager` (API 34+).
     */
    fun readSdkSandboxSnapshot(): SdkSandboxSnapshot {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return SdkSandboxSnapshot(
                supported = false,
                sandboxStateLabel = "API 34+ Required",
                loadedSdksCount = 0,
                appOwnedInterfacesCount = 0,
                syncedPrefsKeys = emptySet(),
                deathCallbackRegistered = false,
                error = "SdkSandboxManager requires Android 14 (API 34+)"
            )
        }
        return readSdkSandboxSnapshotApi34()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun readSdkSandboxSnapshotApi34(): SdkSandboxSnapshot {
        val stateLabel = when (val state = SdkSandboxManager.getSdkSandboxState()) {
            SdkSandboxManager.SDK_SANDBOX_STATE_DISABLED -> "DISABLED"
            SdkSandboxManager.SDK_SANDBOX_STATE_ENABLED_PROCESS_ISOLATION -> "ENABLED_PROCESS_ISOLATION"
            else -> "STATE_$state"
        }
        val manager = context.getSystemService(SdkSandboxManager::class.java)
            ?: return SdkSandboxSnapshot(
                supported = true,
                sandboxStateLabel = stateLabel,
                loadedSdksCount = 0,
                appOwnedInterfacesCount = 0,
                syncedPrefsKeys = emptySet(),
                deathCallbackRegistered = deathCallback != null,
                error = "SdkSandboxManager service unavailable"
            )

        return runCatching {
            val sdks = manager.sandboxedSdks
            val interfaces = manager.appOwnedSdkSandboxInterfaces
            val keys = manager.syncedSharedPreferencesKeys
            SdkSandboxSnapshot(
                supported = true,
                sandboxStateLabel = stateLabel,
                loadedSdksCount = sdks.size,
                appOwnedInterfacesCount = interfaces.size,
                syncedPrefsKeys = keys,
                deathCallbackRegistered = deathCallback != null,
            )
        }.getOrElse { err ->
            SdkSandboxSnapshot(
                supported = true,
                sandboxStateLabel = stateLabel,
                loadedSdksCount = 0,
                appOwnedInterfacesCount = 0,
                syncedPrefsKeys = emptySet(),
                deathCallbackRegistered = deathCallback != null,
                error = err.message ?: err::class.java.simpleName
            )
        }
    }

    /**
     * Adds [key] to `SdkSandboxManager.addSyncedSharedPreferencesKeys` (API 34+).
     */
    fun addSyncedPrefKey(key: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("Requires API 34+"))
        }
        val trimmed = key.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Key cannot be blank"))
        return addSyncedPrefKeyApi34(trimmed)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun addSyncedPrefKeyApi34(key: String): Result<Unit> = runCatching {
        val manager = context.getSystemService(SdkSandboxManager::class.java)
            ?: error("SdkSandboxManager unavailable")
        manager.addSyncedSharedPreferencesKeys(setOf(key))
    }

    /**
     * Removes [key] from `SdkSandboxManager.removeSyncedSharedPreferencesKeys` (API 34+).
     */
    fun removeSyncedPrefKey(key: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("Requires API 34+"))
        }
        val trimmed = key.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Key cannot be blank"))
        return removeSyncedPrefKeyApi34(trimmed)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun removeSyncedPrefKeyApi34(key: String): Result<Unit> = runCatching {
        val manager = context.getSystemService(SdkSandboxManager::class.java)
            ?: error("SdkSandboxManager unavailable")
        manager.removeSyncedSharedPreferencesKeys(setOf(key))
    }

    /**
     * Toggles `SdkSandboxManager.addSdkSandboxProcessDeathCallback` / `removeSdkSandboxProcessDeathCallback` (API 34+).
     */
    fun toggleDeathCallback(onDeathEvent: (String) -> Unit): Result<Boolean> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("Requires API 34+"))
        }
        return toggleDeathCallbackApi34(onDeathEvent)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun toggleDeathCallbackApi34(onDeathEvent: (String) -> Unit): Result<Boolean> = runCatching {
        val manager = context.getSystemService(SdkSandboxManager::class.java)
            ?: error("SdkSandboxManager unavailable")
        val existing = deathCallback as? SdkSandboxManager.SdkSandboxProcessDeathCallback
        if (existing != null) {
            manager.removeSdkSandboxProcessDeathCallback(existing)
            deathCallback = null
            false
        } else {
            val cb = SdkSandboxManager.SdkSandboxProcessDeathCallback {
                onDeathEvent("SDK Sandbox process died")
            }
            manager.addSdkSandboxProcessDeathCallback(mainExecutor, cb)
            deathCallback = cb
            true
        }
    }

    /**
     * Calls `SdkSandboxManager.loadSdk` (API 34+) for [sdkName] with optional empty params.
     */
    fun loadSdk(sdkName: String, onComplete: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onComplete("loadSdk requires API 34+")
            return
        }
        val trimmed = sdkName.trim()
        if (trimmed.isEmpty()) {
            onComplete("SDK name cannot be blank")
            return
        }
        loadSdkApi34(trimmed, onComplete)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun loadSdkApi34(sdkName: String, onComplete: (String) -> Unit) {
        val manager = context.getSystemService(SdkSandboxManager::class.java)
        if (manager == null) {
            onComplete("SdkSandboxManager unavailable")
            return
        }
        runCatching {
            manager.loadSdk(
                sdkName,
                Bundle.EMPTY,
                mainExecutor,
                object : OutcomeReceiver<SandboxedSdk, LoadSdkException> {
                    override fun onResult(result: SandboxedSdk) {
                        val libName = result.sharedLibraryInfo.name ?: sdkName
                        onComplete("Loaded SDK: $libName")
                    }

                    override fun onError(error: LoadSdkException) {
                        onComplete("LoadSdkException(${error.loadSdkErrorCode}): ${error.message}")
                    }
                },
            )
        }.onFailure { err ->
            onComplete("${err::class.java.simpleName}: ${err.message}")
        }
    }

    /**
     * Calls `SdkSandboxManager.unloadSdk` (API 34+) for [sdkName].
     */
    fun unloadSdk(sdkName: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("Requires API 34+"))
        }
        val trimmed = sdkName.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("SDK name cannot be blank"))
        return unloadSdkApi34(trimmed)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun unloadSdkApi34(sdkName: String): Result<Unit> = runCatching {
        val manager = context.getSystemService(SdkSandboxManager::class.java)
            ?: error("SdkSandboxManager unavailable")
        manager.unloadSdk(sdkName)
    }

    /**
     * Calls `SdkSandboxManager.requestSurfacePackage` (API 34+) for [sdkName].
     */
    fun requestSurfacePackage(
        sdkName: String,
        hostToken: IBinder?,
        displayId: Int,
        widthPx: Int,
        heightPx: Int,
        onComplete: (String) -> Unit,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            onComplete("requestSurfacePackage requires API 34+")
            return
        }
        val trimmed = sdkName.trim()
        if (trimmed.isEmpty()) {
            onComplete("SDK name cannot be blank")
            return
        }
        requestSurfacePackageApi34(trimmed, hostToken, displayId, widthPx, heightPx, onComplete)
    }

    @Suppress("DEPRECATION")
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun requestSurfacePackageApi34(
        sdkName: String,
        hostToken: IBinder?,
        displayId: Int,
        widthPx: Int,
        heightPx: Int,
        onComplete: (String) -> Unit,
    ) {
        val manager = context.getSystemService(SdkSandboxManager::class.java)
        if (manager == null) {
            onComplete("SdkSandboxManager unavailable")
            return
        }
        val params = Bundle().apply {
            putInt(SdkSandboxManager.EXTRA_WIDTH_IN_PIXELS, widthPx)
            putInt(SdkSandboxManager.EXTRA_HEIGHT_IN_PIXELS, heightPx)
            putInt(SdkSandboxManager.EXTRA_DISPLAY_ID, displayId)
            putBinder(SdkSandboxManager.EXTRA_HOST_TOKEN, hostToken ?: Binder())
        }
        runCatching {
            manager.requestSurfacePackage(
                sdkName,
                params,
                mainExecutor,
                object : OutcomeReceiver<Bundle, android.app.sdksandbox.RequestSurfacePackageException> {
                    override fun onResult(result: Bundle) {
                        val hasPkg = result.containsKey(SdkSandboxManager.EXTRA_SURFACE_PACKAGE)
                        onComplete("SurfacePackage bundle received (hasPackage=$hasPkg)")
                    }

                    override fun onError(error: android.app.sdksandbox.RequestSurfacePackageException) {
                        onComplete("RequestSurfacePackageException(${error.requestSurfacePackageErrorCode}): ${error.message}")
                    }
                },
            )
        }.onFailure { err ->
            onComplete("${err::class.java.simpleName}: ${err.message}")
        }
    }

    /**
     * Calls `SdkSandboxManager.startSdkSandboxActivity` (API 34+) using [activity] and [sdkActivityToken].
     */
    fun startSdkSandboxActivity(activity: Activity, sdkActivityToken: IBinder?): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("Requires API 34+"))
        }
        return startSdkSandboxActivityApi34(activity, sdkActivityToken ?: Binder())
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun startSdkSandboxActivityApi34(activity: Activity, token: IBinder): Result<Unit> = runCatching {
        val manager = context.getSystemService(SdkSandboxManager::class.java)
            ?: error("SdkSandboxManager unavailable")
        manager.startSdkSandboxActivity(activity, token)
    }

    /**
     * Registers a sample `AppOwnedSdkSandboxInterface` via `SdkSandboxManager.registerAppOwnedSdkSandboxInterface` (API 34+).
     */
    fun registerSampleAppOwnedInterface(name: String, version: Long = 1L): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("Requires API 34+"))
        }
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Interface name cannot be blank"))
        return registerSampleAppOwnedInterfaceApi34(trimmed, version)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun registerSampleAppOwnedInterfaceApi34(name: String, version: Long): Result<Unit> = runCatching {
        val manager = context.getSystemService(SdkSandboxManager::class.java)
            ?: error("SdkSandboxManager unavailable")
        val appOwned = AppOwnedSdkSandboxInterface(name, version, Binder())
        manager.registerAppOwnedSdkSandboxInterface(appOwned)
    }

    /**
     * Unregisters an `AppOwnedSdkSandboxInterface` by [name] (API 34+).
     */
    fun unregisterAppOwnedInterface(name: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return Result.failure(UnsupportedOperationException("Requires API 34+"))
        }
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Interface name cannot be blank"))
        return unregisterAppOwnedInterfaceApi34(trimmed)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun unregisterAppOwnedInterfaceApi34(name: String): Result<Unit> = runCatching {
        val manager = context.getSystemService(SdkSandboxManager::class.java)
            ?: error("SdkSandboxManager unavailable")
        manager.unregisterAppOwnedSdkSandboxInterface(name)
    }

    /**
     * Probes `android.app.sdksandbox.sdkprovider.SdkSandboxController` (API 34+), which is
     * only active when running inside an SDK Sandbox process.
     */
    fun probeSdkSandboxController(): SdkSandboxControllerProbeResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return SdkSandboxControllerProbeResult(
                supported = false,
                controllerAvailable = false,
                clientPackageName = "N/A",
                sandboxedSdksCount = 0,
                appOwnedInterfacesCount = 0,
                activityHandlerRegistered = false,
                importanceListenerRegistered = false,
                statusLabel = "Requires API 34+",
            )
        }
        return probeSdkSandboxControllerApi34()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun probeSdkSandboxControllerApi34(): SdkSandboxControllerProbeResult {
        val controller = runCatching {
            context.getSystemService(SdkSandboxController::class.java)
        }.getOrNull()
        if (controller == null) {
            return SdkSandboxControllerProbeResult(
                supported = true,
                controllerAvailable = false,
                clientPackageName = context.packageName,
                sandboxedSdksCount = 0,
                appOwnedInterfacesCount = 0,
                activityHandlerRegistered = false,
                importanceListenerRegistered = false,
                statusLabel = "Host process (SdkSandboxController is sandbox-only)",
            )
        }
        val handler = SdkSandboxActivityHandler { _ -> }
        val importanceListener = SdkSandboxClientImportanceListener { _ -> }
        var handlerReg = false
        var listenerReg = false
        runCatching {
            controller.registerSdkSandboxActivityHandler(handler)
            handlerReg = true
            controller.unregisterSdkSandboxActivityHandler(handler)
        }
        runCatching {
            controller.registerSdkSandboxClientImportanceListener(mainExecutor, importanceListener)
            listenerReg = true
            controller.unregisterSdkSandboxClientImportanceListener(importanceListener)
        }
        return SdkSandboxControllerProbeResult(
            supported = true,
            controllerAvailable = true,
            clientPackageName = runCatching { controller.clientPackageName }.getOrDefault(context.packageName),
            sandboxedSdksCount = runCatching { controller.sandboxedSdks.size }.getOrDefault(0),
            appOwnedInterfacesCount = runCatching { controller.appOwnedSdkSandboxInterfaces.size }.getOrDefault(0),
            activityHandlerRegistered = handlerReg,
            importanceListenerRegistered = listenerReg,
            statusLabel = "Controller Active",
        )
    }

    /**
     * Probes `SettingsPreferenceServiceClient` (API 36+) for preference metadata and a sample value.
     */
    fun probeSettingsPreferences(
        targetPackage: String,
        screenKey: String,
        prefKey: String,
        onComplete: (SettingsPreferenceSnapshot) -> Unit,
    ) {
        val pkg = targetPackage.trim().ifEmpty { "com.android.settings" }
        if (Build.VERSION.SDK_INT < 36) {
            onComplete(
                SettingsPreferenceSnapshot(
                    supported = false,
                    targetPackage = pkg,
                    metadataResultLabel = "API 36+",
                    metadataCount = 0,
                    samplePrefTitle = null,
                    valueResultLabel = "API 36+",
                    valueSummary = null,
                    error = "SettingsPreferenceServiceClient requires Android 16 (API 36+)"
                )
            )
            return
        }
        probeSettingsPreferencesApi36(pkg, screenKey.trim(), prefKey.trim(), onComplete)
    }

    @RequiresApi(36)
    private fun probeSettingsPreferencesApi36(
        targetPackage: String,
        screenKey: String,
        prefKey: String,
        onComplete: (SettingsPreferenceSnapshot) -> Unit,
    ) {
        runCatching {
            SettingsPreferenceServiceClient(
                context,
                targetPackage,
                mainExecutor,
                object : OutcomeReceiver<SettingsPreferenceServiceClient, Exception> {
                    override fun onResult(client: SettingsPreferenceServiceClient) {
                        val metadataReq = MetadataRequest.Builder().build()
                        client.getAllPreferenceMetadata(
                            metadataReq,
                            mainExecutor,
                            object : OutcomeReceiver<MetadataResult, Exception> {
                                override fun onResult(metaRes: MetadataResult) {
                                    val metaList = metaRes.metadataList
                                    val firstMeta = metaList.firstOrNull()
                                    val effectiveScreen = screenKey.ifEmpty { firstMeta?.screenKey.orEmpty() }
                                    val effectiveKey = prefKey.ifEmpty { firstMeta?.key.orEmpty() }
                                    val metaLabel = mapMetadataResultCode(metaRes.resultCode)

                                    if (effectiveScreen.isEmpty() || effectiveKey.isEmpty()) {
                                        client.close()
                                        onComplete(
                                            SettingsPreferenceSnapshot(
                                                supported = true,
                                                targetPackage = targetPackage,
                                                metadataResultLabel = metaLabel,
                                                metadataCount = metaList.size,
                                                samplePrefTitle = firstMeta?.title,
                                                valueResultLabel = "SKIPPED",
                                                valueSummary = null,
                                            )
                                        )
                                        return
                                    }

                                    val valReq = GetValueRequest.Builder(effectiveScreen, effectiveKey).build()
                                    client.getPreferenceValue(
                                        valReq,
                                        mainExecutor,
                                        object : OutcomeReceiver<GetValueResult, Exception> {
                                            override fun onResult(valRes: GetValueResult) {
                                                val valueText = formatPreferenceValue(valRes.value)
                                                val title = valRes.metadata?.title ?: firstMeta?.title
                                                client.close()
                                                onComplete(
                                                    SettingsPreferenceSnapshot(
                                                        supported = true,
                                                        targetPackage = targetPackage,
                                                        metadataResultLabel = metaLabel,
                                                        metadataCount = metaList.size,
                                                        samplePrefTitle = title,
                                                        valueResultLabel = mapGetValueResultCode(valRes.resultCode),
                                                        valueSummary = valueText,
                                                    )
                                                )
                                            }

                                            override fun onError(error: Exception) {
                                                client.close()
                                                onComplete(
                                                    SettingsPreferenceSnapshot(
                                                        supported = true,
                                                        targetPackage = targetPackage,
                                                        metadataResultLabel = metaLabel,
                                                        metadataCount = metaList.size,
                                                        samplePrefTitle = firstMeta?.title,
                                                        valueResultLabel = "ERROR",
                                                        valueSummary = null,
                                                        error = error.message ?: error::class.java.simpleName,
                                                    )
                                                )
                                            }
                                        }
                                    )
                                }

                                override fun onError(error: Exception) {
                                    client.close()
                                    onComplete(
                                        SettingsPreferenceSnapshot(
                                            supported = true,
                                            targetPackage = targetPackage,
                                            metadataResultLabel = "ERROR",
                                            metadataCount = 0,
                                            samplePrefTitle = null,
                                            valueResultLabel = "NOT_RUN",
                                            valueSummary = null,
                                            error = error.message ?: error::class.java.simpleName,
                                        )
                                    )
                                }
                            }
                        )
                    }

                    override fun onError(error: Exception) {
                        onComplete(
                            SettingsPreferenceSnapshot(
                                supported = true,
                                targetPackage = targetPackage,
                                metadataResultLabel = "CONNECT_ERROR",
                                metadataCount = 0,
                                samplePrefTitle = null,
                                valueResultLabel = "NOT_RUN",
                                valueSummary = null,
                                error = error.message ?: error::class.java.simpleName,
                            )
                        )
                    }
                }
            )
        }.onFailure { err ->
            onComplete(
                SettingsPreferenceSnapshot(
                    supported = true,
                    targetPackage = targetPackage,
                    metadataResultLabel = "FAILED",
                    metadataCount = 0,
                    samplePrefTitle = null,
                    valueResultLabel = "NOT_RUN",
                    valueSummary = null,
                    error = err.message ?: err::class.java.simpleName,
                )
            )
        }
    }

    /**
     * Attempts a `SettingsPreferenceServiceClient.setPreferenceValue` boolean write (API 36+).
     */
    fun setBooleanPreference(
        targetPackage: String,
        screenKey: String,
        prefKey: String,
        value: Boolean,
        onComplete: (String) -> Unit,
    ) {
        if (Build.VERSION.SDK_INT < 36) {
            onComplete("Requires API 36+")
            return
        }
        val pkg = targetPackage.trim().ifEmpty { "com.android.settings" }
        val scr = screenKey.trim()
        val key = prefKey.trim()
        if (scr.isEmpty() || key.isEmpty()) {
            onComplete("ScreenKey and PrefKey are required")
            return
        }
        setBooleanPreferenceApi36(pkg, scr, key, value, onComplete)
    }

    @RequiresApi(36)
    private fun setBooleanPreferenceApi36(
        targetPackage: String,
        screenKey: String,
        prefKey: String,
        value: Boolean,
        onComplete: (String) -> Unit,
    ) {
        runCatching {
            SettingsPreferenceServiceClient(
                context,
                targetPackage,
                mainExecutor,
                object : OutcomeReceiver<SettingsPreferenceServiceClient, Exception> {
                    override fun onResult(client: SettingsPreferenceServiceClient) {
                        val prefVal = SettingsPreferenceValue.Builder(SettingsPreferenceValue.TYPE_BOOLEAN)
                            .setBooleanValue(value)
                            .build()
                        val req = SetValueRequest.Builder(screenKey, prefKey, prefVal).build()
                        client.setPreferenceValue(
                            req,
                            mainExecutor,
                            object : OutcomeReceiver<SetValueResult, Exception> {
                                override fun onResult(res: SetValueResult) {
                                    client.close()
                                    onComplete("setPreferenceValue resultCode=${res.resultCode}")
                                }

                                override fun onError(error: Exception) {
                                    client.close()
                                    onComplete("setPreferenceValue error: ${error.message}")
                                }
                            }
                        )
                    }

                    override fun onError(error: Exception) {
                        onComplete("Client connect error: ${error.message}")
                    }
                }
            )
        }.onFailure { err ->
            onComplete("setPreferenceValue failed: ${err.message}")
        }
    }

    @RequiresApi(36)
    private fun mapMetadataResultCode(code: Int): String = when (code) {
        MetadataResult.RESULT_OK -> "RESULT_OK"
        MetadataResult.RESULT_UNSUPPORTED -> "RESULT_UNSUPPORTED"
        MetadataResult.RESULT_INTERNAL_ERROR -> "RESULT_INTERNAL_ERROR"
        else -> "CODE_$code"
    }

    @RequiresApi(36)
    private fun mapGetValueResultCode(code: Int): String = when (code) {
        GetValueResult.RESULT_OK -> "RESULT_OK"
        GetValueResult.RESULT_UNSUPPORTED -> "RESULT_UNSUPPORTED"
        GetValueResult.RESULT_DISALLOW -> "RESULT_DISALLOW"
        GetValueResult.RESULT_UNAVAILABLE -> "RESULT_UNAVAILABLE"
        GetValueResult.RESULT_INVALID_REQUEST -> "RESULT_INVALID_REQUEST"
        GetValueResult.RESULT_REQUIRE_APP_PERMISSION -> "RESULT_REQUIRE_APP_PERMISSION"
        GetValueResult.RESULT_INTERNAL_ERROR -> "RESULT_INTERNAL_ERROR"
        else -> "CODE_$code"
    }

    @RequiresApi(36)
    private fun formatPreferenceValue(value: SettingsPreferenceValue?): String? {
        if (value == null) return null
        return when (value.type) {
            SettingsPreferenceValue.TYPE_BOOLEAN -> "boolean=${value.booleanValue}"
            SettingsPreferenceValue.TYPE_INT -> "int=${value.intValue}"
            SettingsPreferenceValue.TYPE_LONG -> "long=${value.longValue}"
            SettingsPreferenceValue.TYPE_DOUBLE -> "double=${value.doubleValue}"
            SettingsPreferenceValue.TYPE_STRING -> "string=${value.stringValue}"
            else -> "type=${value.type}"
        }
    }
}
