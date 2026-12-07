package com.example.droidsample.systempro

import android.app.sdksandbox.SdkSandboxManager
import android.content.Context
import android.os.Build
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
