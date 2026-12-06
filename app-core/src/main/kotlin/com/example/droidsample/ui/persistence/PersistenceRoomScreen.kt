package com.example.droidsample.ui.persistence

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.droidsample.persistence.AppPreferencesDataStore
import com.example.droidsample.persistence.DroidSampleDatabase
import com.example.droidsample.persistence.TelemetryPagingRepository
import kotlinx.coroutines.launch

/**
 * Navigation tabs for the Persistence & Room lab screen.
 */
private enum class PersistenceTab(
    val title: String,
    val icon: ImageVector,
) {
    ROOM_FTS("Room & FTS4", Icons.Filled.Storage),
    DATASTORE("DataStore", Icons.Filled.Tune),
    PAGING_LOGS("Paging 3 Logs", Icons.AutoMirrored.Filled.ViewList),
}

/**
 * Interactive Phase 2 screen for exploring DroidSample's persistence stack:
 * Room + FTS4 full-text search, Preferences DataStore, and Paging 3 log sources.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersistenceRoomScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val database = remember(context) { DroidSampleDatabase.getInstance(context) }
    val dao = remember(database) { database.deviceEventDao() }
    val repository = remember(dao) { TelemetryPagingRepository(dao) }
    val preferencesDataStore = remember(context) { AppPreferencesDataStore(context) }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Persistence & Room") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 12.dp,
            ) {
                PersistenceTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(tab.title) },
                        icon = { Icon(tab.icon, contentDescription = null) },
                    )
                }
            }

            when (PersistenceTab.entries[selectedTabIndex]) {
                PersistenceTab.ROOM_FTS -> RoomFtsTab(
                    repository = repository,
                    onShowMessage = showMessage,
                    modifier = Modifier.weight(1f),
                )
                PersistenceTab.DATASTORE -> PreferencesDataStoreTab(
                    preferencesDataStore = preferencesDataStore,
                    onShowMessage = showMessage,
                    modifier = Modifier.weight(1f),
                )
                PersistenceTab.PAGING_LOGS -> PagingLogsTab(
                    dao = dao,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
