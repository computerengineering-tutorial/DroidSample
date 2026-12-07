package com.example.droidsample.ui.graphics

import android.graphics.Color as AndroidColor
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.droidsample.graphics.AnimationAndTransitionLab
import com.example.droidsample.graphics.LabInterpolatorKind
import com.example.droidsample.graphics.LabTransitionPreset
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.theme.droidColors
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabTabPage

/**
 * Interactive tab for `android.animation.*`, `android.view.animation.*`,
 * and `android.transition.*`.
 */
@Composable
internal fun AnimationTransitionTab(
    modifier: Modifier = Modifier,
) {
    var interpolatorKind by remember { mutableStateOf(LabInterpolatorKind.PATH_CUBIC) }
    var durationMs by remember { mutableLongStateOf(600L) }
    val snapshot = remember(interpolatorKind, durationMs) {
        AnimationAndTransitionLab.sampleAnimationDiagnostics(interpolatorKind, durationMs)
    }

    var liveProgress by remember { mutableFloatStateOf(0f) }
    var liveElapsedMs by remember { mutableLongStateOf(0L) }
    var liveColor by remember { mutableIntStateOf(0xFF38BDF8.toInt()) }
    var isBurstActive by remember { mutableStateOf(false) }
    var cancelBurst by remember { mutableStateOf<(() -> Unit)?>(null) }
    DisposableEffect(Unit) { onDispose { cancelBurst?.invoke() } }

    var transitionPreset by remember { mutableStateOf(LabTransitionPreset.CHANGE_BOUNDS_ARC) }
    var transitionExpanded by remember { mutableStateOf(false) }
    var useSceneApi by remember { mutableStateOf(false) }
    var sceneRootRef by remember { mutableStateOf<FrameLayout?>(null) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.droidColors.info
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Interpolator & Keyframe Curve Visualizer",
                subtitle = "PathInterpolator, Keyframe, PropertyValuesHolder, AnimatorSet & View.animation.Transformation",
            ) {
                LabChipSelector(
                    options = LabInterpolatorKind.entries,
                    selected = interpolatorKind,
                    onSelect = { interpolatorKind = it },
                    labelProvider = { it.name },
                )
                LabLabeledSlider(
                    label = "Duration",
                    value = durationMs.toFloat(),
                    onValueChange = { durationMs = it.toLong() },
                    valueText = "${durationMs} ms",
                    valueRange = 200f..1500f,
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(DroidSpacing.tileCorner))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .padding(DroidSpacing.sm),
                ) {
                    val w = size.width
                    val h = size.height
                    drawLine(outlineColor, Offset(0f, h * 0.8f), Offset(w, h * 0.8f), strokeWidth = 1f)
                    drawLine(outlineColor, Offset(0f, h * 0.2f), Offset(w, h * 0.2f), strokeWidth = 1f)

                    fun buildCurvePath(samples: List<Float>): Path {
                        val p = Path()
                        if (samples.isEmpty()) return p
                        samples.forEachIndexed { idx, v ->
                            val x = (idx / (samples.size - 1).coerceAtLeast(1).toFloat()) * w
                            val y = h * 0.8f - v * (h * 0.6f)
                            if (idx == 0) p.moveTo(x, y) else p.lineTo(x, y)
                        }
                        return p
                    }

                    drawPath(buildCurvePath(snapshot.curveSamples), color = primaryColor, style = Stroke(width = 5f))
                    drawPath(buildCurvePath(snapshot.keyframeSamples), color = secondaryColor, style = Stroke(width = 3f))
                }
                LabBooleanList(
                    "ValueAnimator.areAnimatorsEnabled()" to snapshot.animatorsEnabled,
                    trueLabel = "Enabled",
                    falseLabel = "Disabled",
                )
                LabKeyValueList(
                    "Duration Scale (API 33+)" to "%.2f".format(snapshot.durationScale),
                    "AnimatorSet Total Duration" to "${snapshot.animatorSetTotalDurationMs} ms (${snapshot.animatorSetChildCount} children)",
                    "Curve Samples (0..1)" to snapshot.curveSamples.take(5).joinToString(", ") { "%.2f".format(it) },
                    "Keyframe Samples" to snapshot.keyframeSamples.take(5).joinToString(", ") { "%.2f".format(it) },
                    "View Animation Transformation" to snapshot.viewTransformSample,
                    monospace = true,
                )
            }
        }

        item {
            LabSectionCard(
                title = "Live ValueAnimator & TimeAnimator Burst",
                subtitle = "Runs ValueAnimator.ofArgb + TimeAnimator with AnimatorListenerAdapter",
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .clip(RoundedCornerShape(DroidSpacing.badgeCorner))
                        .background(Color(liveColor).copy(alpha = 0.25f + 0.75f * liveProgress)),
                )
                LabQuickActions(
                    (if (isBurstActive) "Running..." else "Start Live Burst") to {
                        cancelBurst?.invoke()
                        isBurstActive = true
                        cancelBurst = AnimationAndTransitionLab.startLiveAnimatorBurst(
                            interpolatorKind = interpolatorKind,
                            durationMs = durationMs,
                            onProgress = { prog, elapsed, col ->
                                liveProgress = prog
                                liveElapsedMs = elapsed
                                liveColor = col
                            },
                            onFinished = { isBurstActive = false },
                        )
                    },
                    "Cancel" to {
                        cancelBurst?.invoke()
                        isBurstActive = false
                    },
                    style = LabActionStyle.TONAL,
                )
                LabKeyValueList(
                    "Animated Fraction" to "%.2f".format(liveProgress),
                    "Play Time" to "$liveElapsedMs ms",
                    "ARGB Color" to "0x${Integer.toHexString(liveColor).uppercase()}",
                    monospace = true,
                )
            }
        }

        item {
            val badgeColor = MaterialTheme.colorScheme.primary.toArgb()
            LabSectionCard(
                title = "TransitionManager & Scene Playground",
                subtitle = "Live AndroidView container exercising AutoTransition, ChangeBounds+ArcMotion, Slide, Explode & Transform",
            ) {
                LabChipSelector(
                    options = LabTransitionPreset.entries,
                    selected = transitionPreset,
                    onSelect = { transitionPreset = it },
                    labelProvider = { it.name },
                )
                LabQuickActions(
                    "Toggle Delayed Transition" to {
                        val root = sceneRootRef ?: return@to
                        useSceneApi = false
                        transitionExpanded = !transitionExpanded
                        AnimationAndTransitionLab.beginDelayedTransition(root, transitionPreset, durationMs)
                        val box = root.findViewWithTag<View>("anim_box")
                        val extra = root.findViewWithTag<View>("anim_extra")
                        if (box != null) {
                            val lp = box.layoutParams as FrameLayout.LayoutParams
                            lp.width = if (transitionExpanded) 280 else 120
                            lp.height = if (transitionExpanded) 120 else 72
                            lp.gravity = if (transitionExpanded) Gravity.END or Gravity.BOTTOM else Gravity.START or Gravity.TOP
                            box.layoutParams = lp
                            box.rotation = if (transitionExpanded) 12f else 0f
                        }
                        if (extra != null) {
                            extra.visibility = if (transitionExpanded) View.VISIBLE else View.GONE
                        }
                    },
                    "TransitionManager.go(Scene)" to {
                        val root = sceneRootRef ?: return@to
                        useSceneApi = !useSceneApi
                        val sceneView = LinearLayout(root.context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER
                            setPadding(24, 24, 24, 24)
                            addView(TextView(context).apply {
                                text = if (useSceneApi) "Scene B (TransitionManager.go)" else "Scene A (Restored)"
                                setTextColor(AndroidColor.WHITE)
                            })
                            background = GradientDrawable().apply {
                                cornerRadius = 24f
                                setColor(if (useSceneApi) 0xFF7C3AED.toInt() else badgeColor)
                            }
                        }
                        AnimationAndTransitionLab.goToScene(root, sceneView, transitionPreset, durationMs)
                    },
                    style = LabActionStyle.FILLED,
                )

                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            setPadding(16, 16, 16, 16)
                            background = GradientDrawable().apply {
                                cornerRadius = 24f
                                setColor(0x1A64748B)
                            }
                            val box = ImageView(ctx).apply {
                                tag = "anim_box"
                                background = GradientDrawable().apply {
                                    cornerRadius = 20f
                                    setColor(badgeColor)
                                }
                                layoutParams = FrameLayout.LayoutParams(120, 72, Gravity.START or Gravity.TOP)
                            }
                            val extra = TextView(ctx).apply {
                                tag = "anim_extra"
                                text = "Explode / Slide Target"
                                setTextColor(AndroidColor.WHITE)
                                setPadding(16, 8, 16, 8)
                                background = GradientDrawable().apply {
                                    cornerRadius = 16f
                                    setColor(0xFF0EA5E9.toInt())
                                }
                                visibility = View.GONE
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    Gravity.START or Gravity.BOTTOM,
                                )
                            }
                            addView(box)
                            addView(extra)
                            sceneRootRef = this
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                )
            }
        }
    }
}
