package com.example.droidsample.ui.storagepro

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.storagepro.MediaStoreCrudEngine
import com.example.droidsample.storagepro.SafDocumentTreeEngine
import com.example.droidsample.storagepro.StorageVolumeAnalyzer
import kotlinx.coroutines.launch

/**
 * Navigation tabs for the Storage Pro lab screen.
 */
private enum class StorageProTab(val title: String) {
    MEDIA_STORE("MediaStore CRUD"),
    SAF_TREE("SAF Document Tree"),
    VOLUMES_STATFS("Volumes & StatFs"),
}

/**
 * Interactive Phase 2 showcase for scoped storage, MediaStore CRUD,
 * Storage Access Framework (SAF) document trees, and StorageVolume / StatFs inspection.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageProScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val mediaEngine = remember(context) { MediaStoreCrudEngine(context) }
    val safEngine = remember(context) { SafDocumentTreeEngine(context) }
    val volumeAnalyzer = remember(context) { StorageVolumeAnalyzer(context) }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = StorageProTab.entries
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val showMessage: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Storage Pro") },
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
            PrimaryScrollableTabRow(selectedTabIndex = selectedTabIndex) {
                tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(tab.title) },
                    )
                }
            }

            when (tabs[selectedTabIndex]) {
                StorageProTab.MEDIA_STORE -> MediaStoreCrudTab(
                    engine = mediaEngine,
                    onShowMessage = showMessage,
                )
                StorageProTab.SAF_TREE -> SafDocumentTreeTab(
                    engine = safEngine,
                    onShowMessage = showMessage,
                )
                StorageProTab.VOLUMES_STATFS -> StorageVolumesTab(
                    analyzer = volumeAnalyzer,
                    onShowMessage = showMessage,
                )
            }
        }
    }
}
