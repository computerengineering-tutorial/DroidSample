package com.example.droidsample.surfaces

/**
 * Snapshot of live device telemetry rendered by [DeviceStatusGlanceWidget].
 */
data class WidgetTelemetrySnapshot(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val networkType: String,
    val activeSimCount: Int,
    val updatedAtFormatted: String,
)

/**
 * Specification for creating or pinning an app shortcut targeting an in-app route.
 */
data class PinnedShortcutSpec(
    val id: String,
    val shortLabel: String,
    val longLabel: String,
    val targetRoute: String,
)

/**
 * Immutable summary of a registered dynamic or pinned shortcut.
 */
data class ShortcutInfoSummary(
    val id: String,
    val shortLabel: String,
    val longLabel: String,
    val isDynamic: Boolean,
    val isPinned: Boolean,
    val isEnabled: Boolean,
    val targetRoute: String? = null,
)

/**
 * Observable inventory of app shortcuts and pinning capabilities.
 */
data class ShortcutInventoryState(
    val maxShortcutsPerActivity: Int = 0,
    val isRequestPinSupported: Boolean = false,
    val dynamicShortcuts: List<ShortcutInfoSummary> = emptyList(),
    val pinnedShortcuts: List<ShortcutInfoSummary> = emptyList(),
)

/**
 * Verification state of an App Links domain from [android.content.pm.verify.domain.DomainVerificationUserState].
 */
enum class DomainLinkState {
    VERIFIED,
    SELECTED,
    NONE,
}

/**
 * Per-domain App Links verification entry.
 */
data class DomainVerificationEntry(
    val domain: String,
    val state: DomainLinkState,
)

/**
 * Report of App Links domain verification status for the host application.
 */
data class DomainVerificationReport(
    val isSupported: Boolean,
    val packageName: String,
    val isLinkHandlingAllowed: Boolean,
    val domains: List<DomainVerificationEntry>,
    val errorMessage: String? = null,
)

/**
 * Observable snapshot of [QuickSettingsLabTileService] state and tile capabilities.
 */
data class QuickSettingsTileSnapshot(
    val isActive: Boolean = false,
    val isTileAdded: Boolean = false,
    val label: String = "DroidSample Lab",
    val subtitle: String = "Standby",
    val stateDescription: String = "Standby",
    val contentDescription: String = "DroidSample Quick Settings Tile (Standby)",
    val isLocked: Boolean = false,
    val isSecure: Boolean = false,
    val hasActivityLaunchForClick: Boolean = false,
    val canLaunchCaptureNote: Boolean = false,
    val lastUpdatedEpochMs: Long = 0L,
)

/**
 * Summary of an installed [android.appwidget.AppWidgetProviderInfo] discovered via [android.appwidget.AppWidgetManager].
 */
data class AppWidgetProviderSummary(
    val providerComponent: String,
    val packageName: String,
    val label: String,
    val description: String,
    val minWidthDp: Int,
    val minHeightDp: Int,
    val targetCellWidth: Int,
    val targetCellHeight: Int,
    val resizeModeLabel: String,
    val categoryLabel: String,
    val isConfigurable: Boolean,
)

/**
 * Observable state for [AppWidgetHostLab] including allocated IDs and installed providers.
 *
 * @property isPinSupported Whether launcher widget pinning is supported.
 * @property hostListening Whether [android.appwidget.AppWidgetHost] is currently listening.
 * @property allocatedWidgetIds Currently allocated host widget IDs.
 * @property installedProviders Summary list of installed [android.appwidget.AppWidgetProviderInfo] entries.
 * @property profileProviderCount Count of providers returned by `getInstalledProvidersForProfile` (API 26+).
 * @property previewStatus Human-readable status of host binding and discovery.
 * @property widgetPreviewSummary Status of API 35+ `setWidgetPreview` / `getWidgetPreview` / `removeWidgetPreview`.
 * @property partialUpdateStatus Status of the last `partiallyUpdateAppWidget` call.
 */
data class AppWidgetHostState(
    val isPinSupported: Boolean = false,
    val hostListening: Boolean = false,
    val allocatedWidgetIds: List<Int> = emptyList(),
    val installedProviders: List<AppWidgetProviderSummary> = emptyList(),
    val profileProviderCount: Int = 0,
    val previewStatus: String = "No widget bound",
    val widgetPreviewSummary: String = "No preview checked",
    val partialUpdateStatus: String = "Not triggered",
)

/**
 * Supported [android.service.controls.templates.ControlTemplate] categories in the Device Controls lab.
 */
enum class DeviceControlTemplateType(val label: String) {
    STATELESS("Stateless"),
    TOGGLE("Toggle"),
    RANGE("Range"),
    TOGGLE_RANGE("Toggle + Range"),
    TEMPERATURE("Temperature"),
}

/**
 * Immutable representation of a smart-home control published by [AppControlsProviderService].
 */
data class DeviceControlItem(
    val controlId: String,
    val title: String,
    val subtitle: String,
    val structure: String,
    val zone: String,
    val deviceTypeLabel: String,
    val templateType: DeviceControlTemplateType,
    val statusText: String,
    val isChecked: Boolean = false,
    val currentValue: Float = 0f,
    val minValue: Float = 0f,
    val maxValue: Float = 100f,
    val stepValue: Float = 1f,
    val currentMode: Int = 0,
    val authRequired: Boolean = false,
)

/**
 * Observable state of the Android 11+ Device Controls (`ControlsProviderService`) lab.
 */
data class DeviceControlsLabState(
    val isSupported: Boolean = false,
    val controls: List<DeviceControlItem> = emptyList(),
    val lastActionResult: String = "No action dispatched",
    val actionLogs: List<String> = emptyList(),
)
