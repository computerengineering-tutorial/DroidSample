package com.example.droidsample.surfaces

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor

/**
 * Quick Settings [TileService] (API 24+) demonstrating persistent toggle state,
 * label/subtitle updates (API 29+), and observable [StateFlow] synchronization.
 */
class QuickSettingsLabTileService : TileService() {

    override fun onTileAdded() {
        super.onTileAdded()
        val isActive = readIsActive(this)
        writeState(this, isActive = isActive, isTileAdded = true)
        syncTileUi(isActive = isActive)
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        val isActive = readIsActive(this)
        writeState(this, isActive = isActive, isTileAdded = false)
    }

    override fun onStartListening() {
        super.onStartListening()
        val isActive = readIsActive(this)
        syncTileUi(isActive = isActive)
    }

    override fun onClick() {
        super.onClick()
        val nextActive = !readIsActive(this)
        writeState(this, isActive = nextActive, isTileAdded = true)
        syncTileUi(isActive = nextActive)
    }

    private fun syncTileUi(isActive: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = DEFAULT_LABEL
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = subtitleFor(isActive)
        }
        tile.updateTile()
    }

    companion object {
        private const val PREFS_NAME = "droidsample_qs_lab_prefs"
        private const val KEY_IS_ACTIVE = "qs_lab_is_active"
        private const val KEY_IS_TILE_ADDED = "qs_lab_is_tile_added"
        private const val KEY_LAST_UPDATED_MS = "qs_lab_last_updated_ms"
        private const val DEFAULT_LABEL = "DroidSample Lab"

        private val _tileState = MutableStateFlow(QuickSettingsTileSnapshot())

        /**
         * Observable snapshot of the Quick Settings tile state for in-app UI binding.
         */
        val tileState: StateFlow<QuickSettingsTileSnapshot> = _tileState.asStateFlow()

        /**
         * Hydrates [tileState] from persisted preferences.
         */
        fun refreshSnapshot(context: Context): QuickSettingsTileSnapshot {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val isActive = prefs.getBoolean(KEY_IS_ACTIVE, false)
            val isTileAdded = prefs.getBoolean(KEY_IS_TILE_ADDED, false)
            val updatedAt = prefs.getLong(KEY_LAST_UPDATED_MS, 0L)
            val snapshot = QuickSettingsTileSnapshot(
                isActive = isActive,
                isTileAdded = isTileAdded,
                label = DEFAULT_LABEL,
                subtitle = subtitleFor(isActive),
                lastUpdatedEpochMs = updatedAt,
            )
            _tileState.value = snapshot
            return snapshot
        }

        /**
         * Updates the lab tile active state from inside the app and requests the system
         * to refresh the Quick Settings tile.
         */
        fun setLabActive(context: Context, active: Boolean) {
            val isTileAdded = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_IS_TILE_ADDED, false)
            writeState(context, isActive = active, isTileAdded = isTileAdded)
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

        private fun readIsActive(context: Context): Boolean {
            return context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_IS_ACTIVE, false)
        }

        private fun writeState(context: Context, isActive: Boolean, isTileAdded: Boolean) {
            val now = System.currentTimeMillis()
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_IS_ACTIVE, isActive)
                .putBoolean(KEY_IS_TILE_ADDED, isTileAdded)
                .putLong(KEY_LAST_UPDATED_MS, now)
                .apply()

            _tileState.value = QuickSettingsTileSnapshot(
                isActive = isActive,
                isTileAdded = isTileAdded,
                label = DEFAULT_LABEL,
                subtitle = subtitleFor(isActive),
                lastUpdatedEpochMs = now,
            )
        }

        private fun subtitleFor(isActive: Boolean): String =
            if (isActive) "Active" else "Standby"

        private fun Context.mainExecutorCompat(): Executor =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                mainExecutor
            } else {
                Executor { runnable -> android.os.Handler(mainLooper).post(runnable) }
            }
    }
}
