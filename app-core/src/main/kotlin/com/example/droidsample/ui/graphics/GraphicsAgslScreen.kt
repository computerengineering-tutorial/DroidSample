package com.example.droidsample.ui.graphics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Tabs displayed in [GraphicsAgslScreen]. */
private enum class GraphicsTab(val title: String) {
    AGSL_PLAYGROUND("AGSL Shaders"),
    RENDER_EFFECT_LAB("RenderEffect Lab"),
    FRAME_PACING_ADPF("Frame Pacing & ADPF"),
    HARDWARE_BUFFER_MATRIX("HardwareBuffer Matrix"),
}

/**
 * Interactive lab for Android Graphics, AGSL RuntimeShaders, RenderEffect chains,
 * Choreographer/ADPF frame pacing, and HardwareBuffer capability probing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GraphicsAgslScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = GraphicsTab.entries

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Graphics & AGSL",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Shaders, RenderEffect, ADPF & HardwareBuffer",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 16.dp,
            ) {
                tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = {
                            Text(
                                text = tab.title,
                                maxLines = 1,
                            )
                        },
                    )
                }
            }

            when (tabs[selectedTabIndex]) {
                GraphicsTab.AGSL_PLAYGROUND -> AgslPlaygroundTab(
                    modifier = Modifier.fillMaxSize(),
                )
                GraphicsTab.RENDER_EFFECT_LAB -> RenderEffectLabTab(
                    modifier = Modifier.fillMaxSize(),
                )
                GraphicsTab.FRAME_PACING_ADPF -> FramePacingAdpfTab(
                    modifier = Modifier.fillMaxSize(),
                )
                GraphicsTab.HARDWARE_BUFFER_MATRIX -> HardwareBufferMatrixTab(
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
