package com.example.droidsample.ui.surfaces

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Navigation tabs for the Surfaces & Widgets lab screen.
 */
private enum class SurfacesTab(val title: String) {
    GLANCE_WIDGET("Glance Widget"),
    QUICK_SETTINGS("Quick Settings"),
    APP_SHORTCUTS("App Shortcuts"),
    SHARE_AND_LINKS("ShareSheet & Links"),
}

/**
 * Interactive lab screen for Android app surfaces: Glance AppWidget, Quick Settings Tile,
 * App Shortcuts, and ShareSheet & App Links domain verification.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SurfacesWidgetScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val tabs = SurfacesTab.entries

    val showMessage: (String) -> Unit = remember(snackbarHostState, coroutineScope) {
        { message ->
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Surfaces & Widgets") },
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
                modifier = Modifier.fillMaxWidth(),
                edgePadding = 16.dp,
            ) {
                tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(tab.title) },
                    )
                }
            }

            when (tabs[selectedTabIndex]) {
                SurfacesTab.GLANCE_WIDGET -> GlanceWidgetTab(onShowMessage = showMessage)
                SurfacesTab.QUICK_SETTINGS -> QuickSettingsTileTab(onShowMessage = showMessage)
                SurfacesTab.APP_SHORTCUTS -> AppShortcutsTab(onShowMessage = showMessage)
                SurfacesTab.SHARE_AND_LINKS -> ShareSheetAndLinksTab(onShowMessage = showMessage)
            }
        }
    }
}
