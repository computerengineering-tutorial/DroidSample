package com.example.droidsample.ui.persistence

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.persistence.AppPreferencesDataStore
import com.example.droidsample.persistence.DroidSampleDatabase
import com.example.droidsample.persistence.ResourcesOverlayInspector
import com.example.droidsample.persistence.SqliteEngineLab
import com.example.droidsample.persistence.TelemetryPagingRepository
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab
import kotlinx.coroutines.launch

/**
 * Navigation tabs for the Persistence & Room lab screen.
 */
private enum class PersistenceTab(val title: String, val icon: ImageVector) {
    /** Room telemetry storage and FTS4 full-text search. */
    ROOM_FTS("Room & FTS4", Icons.Filled.Storage),

    /** Preferences DataStore state inspector and editor. */
    DATASTORE("DataStore", Icons.Filled.Tune),

    /** Paging 3 Room & synthetic log viewer. */
    PAGING_LOGS("Paging 3 Logs", Icons.AutoMirrored.Filled.ViewList),

    /** Raw SQLite engine, WAL/PRAGMA, ResourcesLoader, and OverlayManager lab. */
    SQLITE_ENGINE("SQLite & Loader", Icons.Filled.Build),
}

/**
 * Interactive Phase 2 screen for exploring DroidSample's persistence stack:
 * Room + FTS4 full-text search, Preferences DataStore, and Paging 3 log sources.
 */
@Composable
fun PersistenceRoomScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val database = remember(context) { DroidSampleDatabase.getInstance(context) }
    val dao = remember(database) { database.deviceEventDao() }
    val repository = remember(dao) { TelemetryPagingRepository(dao) }
    val preferencesDataStore = remember(context) { AppPreferencesDataStore(context) }
    val sqliteLab = remember(context) { SqliteEngineLab(context) }
    val overlayInspector = remember(context) { ResourcesOverlayInspector(context) }

    DisposableEffect(sqliteLab) {
        onDispose { sqliteLab.close() }
    }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = PersistenceTab.entries
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val showMessage: (String) -> Unit = remember(snackbarHostState, scope) {
        { message ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    DroidLabScaffold(
        title = "Persistence & Room",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs.map { LabTab(it.title, it.icon) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        snackbarHostState = snackbarHostState,
    ) {
        when (tabs[selectedTabIndex]) {
            PersistenceTab.ROOM_FTS -> RoomFtsTab(repository = repository, onShowMessage = showMessage)
            PersistenceTab.DATASTORE -> PreferencesDataStoreTab(preferencesDataStore = preferencesDataStore, onShowMessage = showMessage)
            PersistenceTab.PAGING_LOGS -> PagingLogsTab(dao = dao)
            PersistenceTab.SQLITE_ENGINE -> SqliteEngineTab(
                sqliteLab = sqliteLab,
                overlayInspector = overlayInspector,
                onShowMessage = showMessage,
            )
        }
    }
}
