package com.example.droidsample.ui.display

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.droidsample.display.DisplayCapabilitiesEngine
import com.example.droidsample.display.FoldablePostureTracker
import com.example.droidsample.display.PipAndMultiWindowController

/**
 * Tabs available in [DisplayFoldablesScreen].
 */
private enum class DisplayTab(val title: String) {
    FOLDABLE_POSTURE("Foldable & Metrics"),
    DISPLAY_CAPABILITIES("Display Capabilities"),
    PIP_MULTI_WINDOW("PiP & Multi-Window")
}

/**
 * Interactive showcase screen for Foldable Posture & WindowMetrics,
 * Display Capabilities, and Picture-in-Picture & Multi-Window controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisplayFoldablesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    val postureTracker = remember { FoldablePostureTracker() }
    val capabilitiesEngine = remember(context) { DisplayCapabilitiesEngine(context) }
    val pipController = remember(context) { PipAndMultiWindowController(context) }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = DisplayTab.entries

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Display & Foldables",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                modifier = Modifier.fillMaxWidth(),
                edgePadding = 16.dp
            ) {
                tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = {
                            Text(
                                text = tab.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when (tabs[selectedTabIndex]) {
                    DisplayTab.FOLDABLE_POSTURE -> FoldablePostureTab(
                        tracker = postureTracker,
                        activity = activity
                    )
                    DisplayTab.DISPLAY_CAPABILITIES -> DisplayCapabilitiesTab(
                        engine = capabilitiesEngine
                    )
                    DisplayTab.PIP_MULTI_WINDOW -> PipMultiWindowTab(
                        controller = pipController,
                        activity = activity
                    )
                }
            }
        }
    }
}

/**
 * Unwraps this [Context] chain to find the hosting [Activity], or returns `null`.
 */
internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
