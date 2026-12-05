package com.example.droidsample.surfaces

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wraps [ShortcutManagerCompat] to manage dynamic and pinned app shortcuts,
 * report shortcut limits, and expose an observable [ShortcutInventoryState].
 */
class AppShortcutsManager(context: Context) {

    private val appContext = context.applicationContext

    private val _inventory = MutableStateFlow(readInventory())

    /**
     * Observable inventory of dynamic and pinned shortcuts plus platform capabilities.
     */
    val inventory: StateFlow<ShortcutInventoryState> = _inventory.asStateFlow()

    /**
     * Maximum number of static + dynamic shortcuts allowed per launcher activity.
     */
    fun maxShortcutCountPerActivity(): Int =
        ShortcutManagerCompat.getMaxShortcutCountPerActivity(appContext)

    /**
     * Returns whether the current default launcher supports pinning shortcuts.
     */
    fun isRequestPinSupported(): Boolean =
        ShortcutManagerCompat.isRequestPinShortcutSupported(appContext)

    /**
     * Pushes a dynamic shortcut to the launcher and updates [inventory].
     */
    fun pushDynamicShortcut(
        spec: PinnedShortcutSpec,
        @DrawableRes iconResId: Int = android.R.drawable.ic_menu_compass,
    ): Result<Boolean> = runCatching {
        val shortcut = buildShortcutInfo(spec, iconResId)
        val pushed = ShortcutManagerCompat.pushDynamicShortcut(appContext, shortcut)
        refresh()
        pushed
    }

    /**
     * Requests the launcher to pin a shortcut on the home screen and updates [inventory].
     */
    fun requestPinShortcut(
        spec: PinnedShortcutSpec,
        @DrawableRes iconResId: Int = android.R.drawable.ic_menu_compass,
        callback: IntentSender? = null,
    ): Result<Boolean> = runCatching {
        if (!isRequestPinSupported()) {
            return@runCatching false
        }
        val shortcut = buildShortcutInfo(spec, iconResId)
        val requested = ShortcutManagerCompat.requestPinShortcut(appContext, shortcut, callback)
        refresh()
        requested
    }

    /**
     * Lists active dynamic shortcuts as immutable [ShortcutInfoSummary] models.
     */
    fun getDynamicShortcuts(): List<ShortcutInfoSummary> =
        ShortcutManagerCompat.getShortcuts(appContext, ShortcutManagerCompat.FLAG_MATCH_DYNAMIC)
            .map { it.toSummary() }

    /**
     * Lists pinned shortcuts as immutable [ShortcutInfoSummary] models.
     */
    fun getPinnedShortcuts(): List<ShortcutInfoSummary> =
        ShortcutManagerCompat.getShortcuts(appContext, ShortcutManagerCompat.FLAG_MATCH_PINNED)
            .map { it.toSummary() }

    /**
     * Removes specific dynamic shortcuts by ID and refreshes [inventory].
     */
    fun removeDynamicShortcuts(shortcutIds: List<String>) {
        ShortcutManagerCompat.removeDynamicShortcuts(appContext, shortcutIds)
        refresh()
    }

    /**
     * Removes all dynamic shortcuts and refreshes [inventory].
     */
    fun removeAllDynamicShortcuts() {
        ShortcutManagerCompat.removeAllDynamicShortcuts(appContext)
        refresh()
    }

    /**
     * Reloads the shortcut inventory from [ShortcutManagerCompat].
     */
    fun refresh(): ShortcutInventoryState {
        val updated = readInventory()
        _inventory.value = updated
        return updated
    }

    private fun readInventory(): ShortcutInventoryState {
        return ShortcutInventoryState(
            maxShortcutsPerActivity = maxShortcutCountPerActivity(),
            isRequestPinSupported = isRequestPinSupported(),
            dynamicShortcuts = getDynamicShortcuts(),
            pinnedShortcuts = getPinnedShortcuts(),
        )
    }

    private fun buildShortcutInfo(
        spec: PinnedShortcutSpec,
        @DrawableRes iconResId: Int,
    ): ShortcutInfoCompat {
        val launchIntent = buildDeepLinkIntent(appContext, spec.targetRoute)
        return ShortcutInfoCompat.Builder(appContext, spec.id)
            .setShortLabel(spec.shortLabel)
            .setLongLabel(spec.longLabel)
            .setIcon(IconCompat.createWithResource(appContext, iconResId))
            .setIntent(launchIntent)
            .build()
    }

    private fun ShortcutInfoCompat.toSummary(): ShortcutInfoSummary {
        val route = intent.getStringExtra(EXTRA_TARGET_ROUTE)
            ?: intent.data?.path?.trimStart('/')
        return ShortcutInfoSummary(
            id = id,
            shortLabel = shortLabel.toString(),
            longLabel = longLabel?.toString().orEmpty(),
            isDynamic = isDynamic,
            isPinned = isPinned,
            isEnabled = isEnabled,
            targetRoute = route,
        )
    }

    companion object {
        const val EXTRA_TARGET_ROUTE = "com.example.droidsample.EXTRA_TARGET_ROUTE"

        /**
         * Builds an in-app deep-link [Intent] targeting [targetRoute].
         */
        fun buildDeepLinkIntent(context: Context, targetRoute: String): Intent {
            val normalizedRoute = targetRoute.trimStart('/')
            val uri = Uri.Builder()
                .scheme("droidsample")
                .authority("route")
                .appendEncodedPath(normalizedRoute)
                .build()
            return Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(context.packageName)
                putExtra(EXTRA_TARGET_ROUTE, targetRoute)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
        }
    }
}
