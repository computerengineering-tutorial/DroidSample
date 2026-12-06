package com.example.droidsample.ui.media3lab

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.media3lab.Media3PlaybackEngine
import com.example.droidsample.media3lab.Media3TransformerEngine
import com.example.droidsample.media3lab.MediaDrmInspector
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab

/** Navigation tabs within [Media3LabScreen], each with a display [title] and [icon]. */
private enum class Media3LabTab(val title: String, val icon: ImageVector) {
    EXO_PLAYER("ExoPlayer", Icons.Default.PlayCircle),
    TRANSFORMER("Transformer", Icons.Default.Movie),
    DRM_METRICS("DRM & Metrics", Icons.Default.Security),
}

/**
 * Top-level Material 3 screen for the Media3 Lab feature, hosting interactive tabs for
 * ExoPlayer playback, Transformer transcoding, and MediaDrm / MediaMetrics inspection.
 */
@Composable
fun Media3LabScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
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
    val labTabs = tabs.map { tab ->
        val badge = if (tab == Media3LabTab.EXO_PLAYER && playbackState.isPlaying) "PLAY" else null
        LabTab(title = tab.title, icon = tab.icon, badge = badge)
    }

    DroidLabScaffold(
        title = "Media3 Lab",
        subtitle = "ExoPlayer, Transformer & MediaDrm",
        onBack = onBack,
        modifier = modifier,
        tabs = labTabs,
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
    ) {
        when (tabs[selectedTabIndex]) {
            Media3LabTab.EXO_PLAYER -> ExoPlayerTab(
                engine = playbackEngine,
                snapshot = playbackState,
                modifier = Modifier.fillMaxSize(),
            )

            Media3LabTab.TRANSFORMER -> TransformerTab(
                engine = transformerEngine,
                defaultCacheDir = appContext.cacheDir.absolutePath,
                modifier = Modifier.fillMaxSize(),
            )

            Media3LabTab.DRM_METRICS -> DrmMetricsTab(
                inspector = drmInspector,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
