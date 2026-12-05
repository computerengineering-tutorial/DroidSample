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
 * Observable snapshot of [QuickSettingsLabTileService] state.
 */
data class QuickSettingsTileSnapshot(
    val isActive: Boolean = false,
    val isTileAdded: Boolean = false,
    val label: String = "DroidSample Lab",
    val subtitle: String = "Standby",
    val lastUpdatedEpochMs: Long = 0L,
)
