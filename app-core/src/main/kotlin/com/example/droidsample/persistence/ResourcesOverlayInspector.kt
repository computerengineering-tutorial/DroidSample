package com.example.droidsample.persistence

import android.content.Context
import android.content.om.OverlayInfo
import android.content.om.OverlayManager
import android.content.res.loader.AssetsProvider
import android.content.res.loader.ResourcesLoader
import android.content.res.loader.ResourcesProvider
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Snapshot of a single runtime resource overlay entry returned by [OverlayManager].
 *
 * @property overlayName Name of the overlay package or identifier.
 * @property targetPackageName Target package receiving the overlay.
 * @property targetOverlayableName Overlayable resource group name, or `"<unspecified>"`.
 * @property identifierSummary String representation of `OverlayInfo.getOverlayIdentifier`.
 */
data class OverlayEntrySnapshot(
    val overlayName: String,
    val targetPackageName: String,
    val targetOverlayableName: String,
    val identifierSummary: String,
)

/**
 * Snapshot of `android.content.om.OverlayManager` and `android.content.res.loader.*` state.
 *
 * @property overlayManagerSupported Whether `OverlayManager` is supported on this device (API 34+).
 * @property resourcesLoaderSupported Whether `ResourcesLoader` is supported on this device (API 30+).
 * @property appOverlays Active [OverlayInfo] entries targeting this application package.
 * @property systemOverlays Active [OverlayInfo] entries targeting the `"android"` system package.
 * @property loaderAttached Whether the diagnostic [ResourcesLoader] is currently attached to `resources`.
 * @property providerCount Number of [ResourcesProvider] instances registered on the active loader.
 * @property assetsProviderStatus Status summary for the diagnostic [AssetsProvider] callback.
 * @property statusMessage Human-readable status summary of the last operation.
 */
data class ResourcesOverlaySnapshot(
    val overlayManagerSupported: Boolean,
    val resourcesLoaderSupported: Boolean,
    val appOverlays: List<OverlayEntrySnapshot>,
    val systemOverlays: List<OverlayEntrySnapshot>,
    val loaderAttached: Boolean,
    val providerCount: Int,
    val assetsProviderStatus: String,
    val statusMessage: String,
)

/**
 * Read-only [OverlayManager] (API 34+) and interactive [ResourcesLoader] / [ResourcesProvider] /
 * [AssetsProvider] (API 30+) diagnostic inspector.
 */
class ResourcesOverlayInspector(context: Context) {

    private val appContext = context.applicationContext
    private var activeLoader: Any? = null
    private var activeProvider: Any? = null
    private var lastAssetsStatus: String = "Idle (no loader attached)"

    /**
     * Queries [OverlayManager] for [targetPackage] and `"android"` overlays, plus current
     * [ResourcesLoader] attachment state.
     */
    fun inspect(
        targetPackage: String = appContext.packageName,
        statusMessage: String = "Inspected overlays & resource loaders",
    ): ResourcesOverlaySnapshot {
        val omSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        val loaderSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        val (appOverlays, systemOverlays) = if (omSupported) {
            queryOverlaysApi34(targetPackage)
        } else {
            emptyList<OverlayEntrySnapshot>() to emptyList()
        }

        val providerCount = if (loaderSupported) {
            readProviderCountApi30()
        } else {
            0
        }

        return ResourcesOverlaySnapshot(
            overlayManagerSupported = omSupported,
            resourcesLoaderSupported = loaderSupported,
            appOverlays = appOverlays,
            systemOverlays = systemOverlays,
            loaderAttached = activeLoader != null,
            providerCount = providerCount,
            assetsProviderStatus = if (loaderSupported) lastAssetsStatus else "Requires API 30+",
            statusMessage = statusMessage,
        )
    }

    /**
     * Attaches an empty diagnostic [ResourcesLoader] backed by [ResourcesProvider.empty] and a
     * custom [AssetsProvider] to `context.resources` (API 30+).
     */
    fun attachEmptyLoader(): ResourcesOverlaySnapshot {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return inspect(statusMessage = "ResourcesLoader requires Android 11 (API 30+)")
        }
        return attachEmptyLoaderApi30()
    }

    /**
     * Detaches the diagnostic [ResourcesLoader] from `context.resources` and closes its
     * [ResourcesProvider] (API 30+).
     */
    fun detachLoader(): ResourcesOverlaySnapshot {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return inspect(statusMessage = "ResourcesLoader requires Android 11 (API 30+)")
        }
        return detachLoaderApi30()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun queryOverlaysApi34(
        targetPackage: String,
    ): Pair<List<OverlayEntrySnapshot>, List<OverlayEntrySnapshot>> {
        val manager = appContext.getSystemService(OverlayManager::class.java)
            ?: return emptyList<OverlayEntrySnapshot>() to emptyList()
        val appList = runCatching {
            manager.getOverlayInfosForTarget(targetPackage).map(::mapOverlayInfoApi34)
        }.getOrDefault(emptyList())
        val systemList = runCatching {
            manager.getOverlayInfosForTarget("android").take(10).map(::mapOverlayInfoApi34)
        }.getOrDefault(emptyList())
        return appList to systemList
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun mapOverlayInfoApi34(info: OverlayInfo): OverlayEntrySnapshot = OverlayEntrySnapshot(
        overlayName = info.overlayName ?: "<unnamed>",
        targetPackageName = info.targetPackageName,
        targetOverlayableName = info.targetOverlayableName ?: "<unspecified>",
        identifierSummary = info.overlayIdentifier.toString(),
    )

    @RequiresApi(Build.VERSION_CODES.R)
    private fun readProviderCountApi30(): Int {
        val loader = activeLoader as? ResourcesLoader ?: return 0
        return loader.providers.size
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun attachEmptyLoaderApi30(): ResourcesOverlaySnapshot {
        if (activeLoader != null) {
            return inspect(statusMessage = "ResourcesLoader already attached")
        }
        val assetsProvider = object : AssetsProvider {
            override fun loadAssetFd(fileName: String, accessMode: Int): android.content.res.AssetFileDescriptor? = null
        }
        val provider = ResourcesProvider.empty(assetsProvider)
        val loader = ResourcesLoader().apply {
            addProvider(provider)
        }
        appContext.resources.addLoaders(loader)
        activeLoader = loader
        activeProvider = provider
        lastAssetsStatus = "Attached ResourcesProvider.empty(AssetsProvider)"
        return inspect(statusMessage = "Attached diagnostic ResourcesLoader to Resources")
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun detachLoaderApi30(): ResourcesOverlaySnapshot {
        val loader = activeLoader as? ResourcesLoader
        val provider = activeProvider as? ResourcesProvider
        if (loader != null) {
            appContext.resources.removeLoaders(loader)
            if (provider != null) {
                loader.removeProvider(provider)
            }
            loader.clearProviders()
        }
        provider?.close()
        activeLoader = null
        activeProvider = null
        lastAssetsStatus = "Detached & closed ResourcesProvider"
        return inspect(statusMessage = "Detached diagnostic ResourcesLoader from Resources")
    }
}
