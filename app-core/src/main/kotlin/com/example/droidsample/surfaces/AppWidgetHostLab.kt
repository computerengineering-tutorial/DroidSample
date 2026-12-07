package com.example.droidsample.surfaces

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.util.SizeF
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Interactive lab for [AppWidgetManager] provider discovery, widget pinning (API 26+),
 * and in-app [AppWidgetHost] / [AppWidgetHostView] ID allocation & lifecycle management.
 */
class AppWidgetHostLab(context: Context) {

    private val appContext = context.applicationContext
    private val widgetManager: AppWidgetManager? = runCatching {
        AppWidgetManager.getInstance(appContext)
    }.getOrNull()
    private val widgetHost: AppWidgetHost = AppWidgetHost(appContext, HOST_ID)

    private var cachedProviders: List<AppWidgetProviderInfo> = emptyList()
    private var isListening: Boolean = false

    private val _state = MutableStateFlow(AppWidgetHostState())

    /**
     * Observable state of installed AppWidget providers, allocated host IDs, and listening status.
     */
    val state: StateFlow<AppWidgetHostState> = _state.asStateFlow()

    init {
        refreshProviders()
    }

    /**
     * Queries installed [AppWidgetProviderInfo] entries, pinning support, and allocated host IDs.
     */
    fun refreshProviders(): AppWidgetHostState {
        val manager = widgetManager
        val providers = manager?.getInstalledProviders().orEmpty()
        cachedProviders = providers

        val ownPackageProviders = if (manager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                manager.getInstalledProvidersForPackage(appContext.packageName, Process.myUserHandle())
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val isPinSupported = if (manager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { manager.isRequestPinAppWidgetSupported }.getOrDefault(false)
        } else {
            false
        }

        val allocatedIds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { widgetHost.appWidgetIds.toList() }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val pm = appContext.packageManager
        val summaries = providers.map { info ->
            val label = runCatching { info.loadLabel(pm) }.getOrNull().orEmpty()
                .ifBlank { info.provider?.shortClassName ?: "Widget" }
            val description = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { info.loadDescription(appContext)?.toString() }.getOrNull().orEmpty()
            } else {
                ""
            }
            val targetCols = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) info.targetCellWidth else 0
            val targetRows = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) info.targetCellHeight else 0

            AppWidgetProviderSummary(
                providerComponent = info.provider?.flattenToShortString().orEmpty(),
                packageName = info.provider?.packageName.orEmpty(),
                label = label,
                description = description.ifBlank { "No description" },
                minWidthDp = info.minWidth,
                minHeightDp = info.minHeight,
                targetCellWidth = targetCols,
                targetCellHeight = targetRows,
                resizeModeLabel = formatResizeMode(info.resizeMode),
                categoryLabel = formatCategory(info.widgetCategory),
                isConfigurable = info.configure != null,
            )
        }

        val status = "Found ${summaries.size} provider(s) (${ownPackageProviders.size} from this app)"
        val updated = AppWidgetHostState(
            isPinSupported = isPinSupported,
            hostListening = isListening,
            allocatedWidgetIds = allocatedIds,
            installedProviders = summaries,
            previewStatus = status,
        )
        _state.value = updated
        return updated
    }

    /**
     * Allocates a new appWidgetId from [AppWidgetHost] and updates [state].
     */
    fun allocateWidgetId(): Result<Int> = runCatching {
        val id = widgetHost.allocateAppWidgetId()
        refreshProviders()
        _state.value = _state.value.copy(previewStatus = "Allocated widget ID #$id")
        id
    }

    /**
     * Deletes a previously allocated [appWidgetId] from [AppWidgetHost].
     */
    fun deleteWidgetId(appWidgetId: Int) {
        runCatching { widgetHost.deleteAppWidgetId(appWidgetId) }
        refreshProviders()
        _state.value = _state.value.copy(previewStatus = "Deleted widget ID #$appWidgetId")
    }

    /**
     * Starts or stops [AppWidgetHost] listening for RemoteViews updates.
     */
    fun setHostListening(listening: Boolean) {
        runCatching {
            if (listening) widgetHost.startListening() else widgetHost.stopListening()
            isListening = listening
        }
        _state.value = _state.value.copy(
            hostListening = isListening,
            previewStatus = if (isListening) "AppWidgetHost listening started" else "AppWidgetHost listening stopped",
        )
    }

    /**
     * Looks up a cached [AppWidgetProviderInfo] by its flattened [componentString].
     */
    fun findProviderInfo(componentString: String): AppWidgetProviderInfo? {
        return cachedProviders.firstOrNull {
            it.provider?.flattenToShortString() == componentString
        }
    }

    /**
     * Creates an [AppWidgetHostView] for [appWidgetId] and [providerInfo] and configures
     * responsive sizes on API 31+.
     */
    fun createHostView(
        context: Context,
        appWidgetId: Int,
        providerInfo: AppWidgetProviderInfo,
    ): AppWidgetHostView? = runCatching {
        val hostView = widgetHost.createView(context, appWidgetId, providerInfo)
        val options = widgetManager?.getAppWidgetOptions(appWidgetId) ?: Bundle()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hostView.updateAppWidgetSize(
                options,
                listOf(SizeF(providerInfo.minWidth.toFloat().coerceAtLeast(180f), providerInfo.minHeight.toFloat().coerceAtLeast(110f))),
            )
        }
        hostView
    }.getOrNull()

    /**
     * Requests the launcher to pin the widget identified by [componentName] (API 26+).
     */
    fun requestPinProvider(componentName: ComponentName): Result<Boolean> = runCatching {
        val manager = widgetManager ?: return@runCatching false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !manager.isRequestPinAppWidgetSupported) {
            return@runCatching false
        }
        manager.requestPinAppWidget(componentName, null, null)
    }

    /**
     * Checks whether [AppWidgetManager.getWidgetPreview] (API 35+) has a generated preview
     * for [componentName].
     */
    fun hasGeneratedPreview(componentName: ComponentName): Boolean {
        val manager = widgetManager ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return false
        return runCatching {
            manager.getWidgetPreview(
                componentName,
                Process.myUserHandle(),
                AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
            ) != null
        }.getOrDefault(false)
    }

    /**
     * Stops host listening if active.
     */
    fun release() {
        if (isListening) {
            runCatching { widgetHost.stopListening() }
            isListening = false
        }
    }

    private fun formatResizeMode(mode: Int): String = when (mode) {
        AppWidgetProviderInfo.RESIZE_BOTH -> "Both"
        AppWidgetProviderInfo.RESIZE_HORIZONTAL -> "Horizontal"
        AppWidgetProviderInfo.RESIZE_VERTICAL -> "Vertical"
        else -> "None"
    }

    private fun formatCategory(category: Int): String = when {
        category and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 -> "Home Screen"
        category and AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD != 0 -> "Keyguard"
        category and AppWidgetProviderInfo.WIDGET_CATEGORY_SEARCHBOX != 0 -> "Searchbox"
        else -> "Other ($category)"
    }

    private companion object {
        const val HOST_ID = 4096
    }
}
