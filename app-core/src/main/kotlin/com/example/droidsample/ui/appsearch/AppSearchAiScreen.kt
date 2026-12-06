package com.example.droidsample.ui.appsearch

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.appsearch.AppSearchAiManager
import kotlinx.coroutines.launch

/** Top-level tabs for the AppSearch & AI screen. */
private enum class AppSearchAiTab(val title: String) {
    APP_SEARCH("AppSearch Lab"),
    APP_FUNCTIONS_AND_CAPTURE("AppFunctions & Capture")
}

/**
 * Interactive Material 3 screen showcasing Android's on-device `AppSearchManager` (API 31+),
 * `AppFunctionManager` (API 36), and `ContentCaptureManager` (API 29+).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSearchAiScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("AppSearch, AppFunctions & Capture") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTabIndex) {
                AppSearchAiTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(tab.title) }
                    )
                }
            }

            when (AppSearchAiTab.entries[selectedTabIndex]) {
                AppSearchAiTab.APP_SEARCH -> AppSearchTab(
                    manager = manager,
                    onShowMessage = showMessage
                )
                AppSearchAiTab.APP_FUNCTIONS_AND_CAPTURE -> AppFunctionsAndCaptureTab(
                    manager = manager,
                    onShowMessage = showMessage
                )
            }
        }
    }
}
