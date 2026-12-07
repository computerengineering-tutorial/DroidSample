package com.example.droidsample.ui.graphics

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab

/**
 * Top-level tabs displayed in [GraphicsAgslScreen].
 *
 * @property title Short tab label shown in the tab strip.
 */
private enum class GraphicsTab(val title: String) {
    /** Interactive AGSL `RuntimeShader` editor and live preview. */
    AGSL_PLAYGROUND("AGSL Shaders"),

    /** `RenderEffect` blur, color-filter, offset, and chained effect lab. */
    RENDER_EFFECT_LAB("RenderEffect Lab"),

    /** Live Choreographer frame-pacing telemetry and ADPF hint controls. */
    FRAME_PACING_ADPF("Frame Pacing & ADPF"),

    /** HardwareBuffer format and usage capability probing matrix. */
    HARDWARE_BUFFER_MATRIX("HardwareBuffer Matrix"),

    /** Variable fonts, LineBreaker, TextRunShaper, and Drawable Shapes lab. */
    VARIABLE_FONTS_TEXT("Variable Fonts & Text"),

    /** Property/View animations and TransitionManager playground. */
    ANIMATION_TRANSITIONS("Animations & Transitions"),
}

/**
 * Interactive lab for Android Graphics, AGSL RuntimeShaders, RenderEffect chains,
 * Choreographer/ADPF frame pacing, and HardwareBuffer capability probing.
 */
@Composable
fun GraphicsAgslScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = remember { GraphicsTab.entries.map { LabTab(title = it.title) } }

    DroidLabScaffold(
        title = "Graphics & AGSL",
        subtitle = "Shaders, RenderEffect, ADPF & HardwareBuffer",
        onBack = onBack,
        modifier = modifier,
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
    ) {
        when (GraphicsTab.entries[selectedTabIndex.coerceIn(0, GraphicsTab.entries.lastIndex)]) {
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
            GraphicsTab.VARIABLE_FONTS_TEXT -> VariableFontsAndTextTab(
                modifier = Modifier.fillMaxSize(),
            )
            GraphicsTab.ANIMATION_TRANSITIONS -> AnimationTransitionTab(
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
