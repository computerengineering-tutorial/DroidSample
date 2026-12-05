package com.example.droidsample.ui.media3lab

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
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.media3lab.Media3PlaybackEngine
import com.example.droidsample.media3lab.Media3TransformerEngine
import com.example.droidsample.media3lab.MediaDrmInspector

/** Navigation tabs within [Media3LabScreen]. */
private enum class Media3LabTab(val title: String) {
    EXO_PLAYER("ExoPlayer"),
    TRANSFORMER("Transformer"),
    DRM_METRICS("DRM & Metrics")
}

/**
 * Top-level Material 3 screen for the Media3 Lab feature, hosting interactive tabs for
 * ExoPlayer playback, Transformer transcoding, and MediaDrm / MediaMetrics inspection.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Media3LabScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }

    val playbackEngine = remember(appContext) { Media3PlaybackEngine(appContext) }
    val transformerEngine = remember(appContext) { Media3TransformerEngine(appContext) }
    val drmInspector = remember(appContext) { MediaDrmInspector(appContext) }

    DisposableEffect(playbackEngine, drmInspector) {
        onDispose {
            playbackEngine.release()
            drmInspector.release()
        }
    }

    val playbackState by playbackEngine.playbackState.collectAsStateWithLifecycle()
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = Media3LabTab.entries

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Media3 Lab") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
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
                        text = { Text(tab.title) }
                    )
                }
            }

            when (tabs[selectedTabIndex]) {
                Media3LabTab.EXO_PLAYER -> {
                    ExoPlayerTab(
                        engine = playbackEngine,
                        snapshot = playbackState,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Media3LabTab.TRANSFORMER -> {
                    TransformerTab(
                        engine = transformerEngine,
                        defaultCacheDir = appContext.cacheDir.absolutePath,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Media3LabTab.DRM_METRICS -> {
                    DrmMetricsTab(
                        inspector = drmInspector,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
