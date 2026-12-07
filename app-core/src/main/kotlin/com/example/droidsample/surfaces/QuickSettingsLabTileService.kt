package com.example.droidsample.surfaces

import android.app.Activity
import android.app.Dialog
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor

/**
 * Quick Settings [TileService] (API 24+) demonstrating persistent toggle state,
 * label/subtitle updates (API 29+), state descriptions (API 30+), click-launch
 * [PendingIntent] binding (API 34+), and observable [StateFlow] synchronization.
 */
class QuickSettingsLabTileService : TileService() {

    override fun onTileAdded() {
        super.onTileAdded()
        val isActive = readIsActive(this)
        writeState(
            context = this,
            isActive = isActive,
            isTileAdded = true,
            isLocked = isLocked,
            isSecure = isSecure,
            hasLaunchIntent = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
        )
        syncTileUi(isActive = isActive)
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        val isActive = readIsActive(this)
        writeState(
            context = this,
            isActive = isActive,
            isTileAdded = false,
            isLocked = isLocked,
            isSecure = isSecure,
            hasLaunchIntent = false,
        )
    }

    override fun onStartListening() {
        super.onStartListening()
        val isActive = readIsActive(this)
        syncTileUi(isActive = isActive)
        val hasLaunchIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            qsTile?.activityLaunchForClick != null
        } else {
            false
        }
        writeState(
            context = this,
            isActive = isActive,
            isTileAdded = true,
            isLocked = isLocked,
            isSecure = isSecure,
            hasLaunchIntent = hasLaunchIntent,
        )
    }

    override fun onClick() {
        super.onClick()
        val toggleAction = Runnable {
            val nextActive = !readIsActive(this)
            val hasLaunchIntent = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            writeState(
                context = this,
                isActive = nextActive,
                isTileAdded = true,
                isLocked = isLocked,
                isSecure = isSecure,
                hasLaunchIntent = hasLaunchIntent,
            )
            syncTileUi(isActive = nextActive)
        }
        if (isLocked) {
            unlockAndRun(toggleAction)
        } else {
            toggleAction.run()
        }
    }

    /**
     * Launches the Surfaces lab deep link and collapses Quick Settings using
     * `startActivityAndCollapse(PendingIntent)` on API 34+ or [Intent] on API 24-33.
     */
    @Suppress("DEPRECATION")
    private fun launchSurfacesAndCollapse() {
        val pendingIntent = buildLaunchPendingIntent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(pendingIntent)
        } else {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("droidsample://route/surfaces"))
                .setPackage(packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivityAndCollapse(intent)
        }
    }

    /**
     * Displays a [Dialog] anchored to the Quick Settings shade via [TileService.showDialog].
     */
    private fun showTileDialog(dialog: Dialog) {
        showDialog(dialog)
    }

    private fun syncTileUi(isActive: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = DEFAULT_LABEL
        tile.icon = Icon.createWithResource(this, android.R.drawable.ic_menu_manage)
        tile.contentDescription = contentDescriptionFor(isActive)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = subtitleFor(isActive)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.stateDescription = stateDescriptionFor(isActive)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            tile.activityLaunchForClick = buildLaunchPendingIntent(this)
        }
        tile.updateTile()
    }

    companion object {
        private const val PREFS_NAME = "droidsample_qs_lab_prefs"
        private const val KEY_IS_ACTIVE = "qs_lab_is_active"
        private const val KEY_IS_TILE_ADDED = "qs_lab_is_tile_added"
        private const val KEY_IS_LOCKED = "qs_lab_is_locked"
        private const val KEY_IS_SECURE = "qs_lab_is_secure"
        private const val KEY_HAS_LAUNCH_INTENT = "qs_lab_has_launch_intent"
        private const val KEY_LAST_UPDATED_MS = "qs_lab_last_updated_ms"
        private const val DEFAULT_LABEL = "DroidSample Lab"

        private val _tileState = MutableStateFlow(QuickSettingsTileSnapshot())

        /**
         * Observable snapshot of the Quick Settings tile state for in-app UI binding.
         */
        val tileState: StateFlow<QuickSettingsTileSnapshot> = _tileState.asStateFlow()

        /**
         * Hydrates [tileState] from persisted preferences and optional [activity] StatusBar capabilities.
         */
        fun refreshSnapshot(
            context: Context,
            activity: Activity? = null,
        ): QuickSettingsTileSnapshot {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val isActive = prefs.getBoolean(KEY_IS_ACTIVE, false)
            val isTileAdded = prefs.getBoolean(KEY_IS_TILE_ADDED, false)
            val isLocked = prefs.getBoolean(KEY_IS_LOCKED, false)
            val isSecure = prefs.getBoolean(KEY_IS_SECURE, false)
            val hasLaunchIntent = prefs.getBoolean(KEY_HAS_LAUNCH_INTENT, false)
            val updatedAt = prefs.getLong(KEY_LAST_UPDATED_MS, 0L)
            val canCaptureNote = canLaunchCaptureContentForNote(context, activity)
            val snapshot = QuickSettingsTileSnapshot(
                isActive = isActive,
                isTileAdded = isTileAdded,
                label = DEFAULT_LABEL,
                subtitle = subtitleFor(isActive),
                stateDescription = stateDescriptionFor(isActive),
                contentDescription = contentDescriptionFor(isActive),
                isLocked = isLocked,
                isSecure = isSecure,
                hasActivityLaunchForClick = hasLaunchIntent,
                canLaunchCaptureNote = canCaptureNote,
                lastUpdatedEpochMs = updatedAt,
            )
            _tileState.value = snapshot
            return snapshot
        }

        /**
         * Checks [StatusBarManager.canLaunchCaptureContentActivityForNote] on Android 14+ (API 34+).
         */
        fun canLaunchCaptureContentForNote(context: Context, activity: Activity?): Boolean {
            if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                return false
            }
            val statusBarManager = context.getSystemService(StatusBarManager::class.java) ?: return false
            return runCatching {
                statusBarManager.canLaunchCaptureContentActivityForNote(activity)
            }.getOrDefault(false)
        }

        /**
         * Updates the lab tile active state from inside the app and requests the system
         * to refresh the Quick Settings tile.
         */
        fun setLabActive(context: Context, active: Boolean) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val isTileAdded = prefs.getBoolean(KEY_IS_TILE_ADDED, false)
            val isLocked = prefs.getBoolean(KEY_IS_LOCKED, false)
            val isSecure = prefs.getBoolean(KEY_IS_SECURE, false)
            val hasLaunchIntent = prefs.getBoolean(KEY_HAS_LAUNCH_INTENT, false)
            writeState(
                context = context,
                isActive = active,
                isTileAdded = isTileAdded,
                isLocked = isLocked,
                isSecure = isSecure,
                hasLaunchIntent = hasLaunchIntent,
            )
            requestListening(context)
        }

        /**
         * Requests the system to invoke [onStartListening] on [QuickSettingsLabTileService].
         */
        fun requestListening(context: Context) {
            requestListeningState(
                context,
                ComponentName(context, QuickSettingsLabTileService::class.java),
            )
        }

        /**
         * Prompts the user to add [QuickSettingsLabTileService] to Quick Settings on Android 13+ (API 33+).
         *
         * Returns `Result.success(false)` on API levels below 33 or if [StatusBarManager] is unavailable.
         */
        fun requestAddTile(
            context: Context,
            iconResId: Int = android.R.drawable.ic_menu_manage,
            executor: Executor = context.mainExecutorCompat(),
            onResult: (Int) -> Unit = {},
        ): Result<Boolean> = runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                return@runCatching false
            }
            val statusBarManager = context.getSystemService(StatusBarManager::class.java)
                ?: return@runCatching false
            statusBarManager.requestAddTileService(
                ComponentName(context, QuickSettingsLabTileService::class.java),
                DEFAULT_LABEL,
                Icon.createWithResource(context, iconResId),
                executor,
                onResult,
            )
            true
        }

        private fun buildLaunchPendingIntent(context: Context): PendingIntent {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("droidsample://route/surfaces"))
                .setPackage(context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(
                context,
                1004,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }

        private fun readIsActive(context: Context): Boolean {
            return context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_IS_ACTIVE, false)
        }

        private fun writeState(
            context: Context,
            isActive: Boolean,
            isTileAdded: Boolean,
            isLocked: Boolean,
            isSecure: Boolean,
            hasLaunchIntent: Boolean,
        ) {
            val now = System.currentTimeMillis()
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_IS_ACTIVE, isActive)
                .putBoolean(KEY_IS_TILE_ADDED, isTileAdded)
                .putBoolean(KEY_IS_LOCKED, isLocked)
                .putBoolean(KEY_IS_SECURE, isSecure)
                .putBoolean(KEY_HAS_LAUNCH_INTENT, hasLaunchIntent)
                .putLong(KEY_LAST_UPDATED_MS, now)
                .apply()

            _tileState.value = QuickSettingsTileSnapshot(
                isActive = isActive,
                isTileAdded = isTileAdded,
                label = DEFAULT_LABEL,
                subtitle = subtitleFor(isActive),
                stateDescription = stateDescriptionFor(isActive),
                contentDescription = contentDescriptionFor(isActive),
                isLocked = isLocked,
                isSecure = isSecure,
                hasActivityLaunchForClick = hasLaunchIntent,
                canLaunchCaptureNote = _tileState.value.canLaunchCaptureNote,
                lastUpdatedEpochMs = now,
            )
        }

        private fun subtitleFor(isActive: Boolean): String =
            if (isActive) "Active" else "Standby"

        private fun stateDescriptionFor(isActive: Boolean): String =
            if (isActive) "Enabled (Lab Active)" else "Disabled (Standby)"

        private fun contentDescriptionFor(isActive: Boolean): String =
            "DroidSample Quick Settings Tile (${if (isActive) "Active" else "Standby"})"

        private fun Context.mainExecutorCompat(): Executor =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                mainExecutor
            } else {
                Executor { runnable -> android.os.Handler(mainLooper).post(runnable) }
            }
    }
}
