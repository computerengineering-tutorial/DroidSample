package com.example.droidsample.ui.appsearch

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Search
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
import com.example.droidsample.appsearch.AppSearchAiManager
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab
import kotlinx.coroutines.launch

/** Top-level tabs for [AppSearchAiScreen]. */
private enum class AppSearchAiTab(val title: String, val icon: ImageVector) {
    /** On-device AppSearch indexing, querying, and ranking lab. */
    APP_SEARCH("AppSearch Lab", Icons.Filled.Search),

    /** AppFunctionManager (API 36) and ContentCaptureManager diagnostics tab. */
    APP_FUNCTIONS_AND_CAPTURE("AppFunctions & Capture", Icons.Filled.Functions),
}

/**
 * Interactive Material 3 screen showcasing Android's on-device `AppSearchManager` (API 31+),
 * `AppFunctionManager` (API 36), and `ContentCaptureManager` (API 29+).
 */
@Composable
fun AppSearchAiScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val manager = remember(context) { AppSearchAiManager(context) }

    DisposableEffect(manager) {
        onDispose { manager.closeSession() }
    }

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

    val tabs = AppSearchAiTab.entries
    DroidLabScaffold(
        title = "AppSearch, AppFunctions & Capture",
        subtitle = "On-device indexing, AI functions & content capture",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs.map { LabTab(it.title, it.icon) },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        snackbarHostState = snackbarHostState,
    ) {
        when (tabs[selectedTabIndex]) {
            AppSearchAiTab.APP_SEARCH -> AppSearchTab(manager = manager, onShowMessage = showMessage)
            AppSearchAiTab.APP_FUNCTIONS_AND_CAPTURE -> AppFunctionsAndCaptureTab(manager = manager, onShowMessage = showMessage)
        }
    }
}
