package com.example.droidsample.ui.storagepro

import androidx.compose.material3.SnackbarHostState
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
import com.example.droidsample.storagepro.MtpStorageInspector
import com.example.droidsample.storagepro.SafDocumentTreeEngine
import com.example.droidsample.storagepro.StorageVolumeAnalyzer
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab
import kotlinx.coroutines.launch

/**
 * Navigation tabs for the Storage Pro lab screen.
 */
private enum class StorageProTab(val title: String) {
    /** MediaStore CRUD operations and consent recovery. */
    MEDIA_STORE("MediaStore CRUD"),

    /** Storage Access Framework document tree browser. */
    SAF_TREE("SAF Document Tree"),

    /** StorageVolume and StatFs telemetry analyzer. */
    VOLUMES_STATFS("Volumes & StatFs"),
}

/**
 * Interactive Phase 2 showcase for scoped storage, MediaStore CRUD,
 * Storage Access Framework (SAF) document trees, and StorageVolume / StatFs inspection.
 */
@Composable
fun StorageProScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val mediaEngine = remember(context) { MediaStoreCrudEngine(context) }
    val safEngine = remember(context) { SafDocumentTreeEngine(context) }
    val volumeAnalyzer = remember(context) { StorageVolumeAnalyzer(context) }
    val mtpInspector = remember(context) { MtpStorageInspector(context) }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = StorageProTab.entries
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val showMessage: (String) -> Unit = { message ->
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    DroidLabScaffold(
        title = "Storage Pro",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs.map { LabTab(it.title) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        snackbarHostState = snackbarHostState,
    ) {
        when (tabs[selectedTabIndex]) {
            StorageProTab.MEDIA_STORE -> MediaStoreCrudTab(engine = mediaEngine, onShowMessage = showMessage)
            StorageProTab.SAF_TREE -> SafDocumentTreeTab(engine = safEngine, onShowMessage = showMessage)
            StorageProTab.VOLUMES_STATFS -> StorageVolumesTab(
                analyzer = volumeAnalyzer,
                mtpInspector = mtpInspector,
                onShowMessage = showMessage,
            )
        }
    }
}
