package com.example.droidsample.graphics

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ArgbEvaluator
import android.animation.Keyframe
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.TimeAnimator
import android.animation.ValueAnimator
import android.graphics.Matrix
import android.graphics.Path
import android.os.Build
import android.transition.ArcMotion
import android.transition.AutoTransition
import android.transition.ChangeBounds
import android.transition.ChangeClipBounds
import android.transition.ChangeImageTransform
import android.transition.ChangeTransform
import android.transition.Explode
import android.transition.Fade
import android.transition.Scene
import android.transition.Slide
import android.transition.Transition
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.view.animation.AnimationSet
import android.view.animation.BounceInterpolator
import android.view.animation.CycleInterpolator
import android.view.animation.Interpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.view.animation.RotateAnimation
import android.view.animation.ScaleAnimation
import android.view.animation.Transformation
import android.view.animation.TranslateAnimation
import androidx.annotation.RequiresApi

/**
 * Interpolator presets available in [AnimationAndTransitionLab].
 */
enum class LabInterpolatorKind {
    ACCELERATE_DECELERATE,
    PATH_CUBIC,
    BOUNCE,
    OVERSHOOT,
    CYCLE,
}

/**
 * Transition presets available for the live [TransitionManager] playground.
 */
enum class LabTransitionPreset {
    AUTO,
    CHANGE_BOUNDS_ARC,
    SLIDE_FADE,
    EXPLODE,
    TRANSFORM_SUITE,
}

/**
 * Snapshot of global and sampled `android.animation.*` & `android.view.animation.*` telemetry.
 *
 * @property animatorsEnabled Value of `ValueAnimator.areAnimatorsEnabled()`.
 * @property durationScale Global animator duration scale (`ValueAnimator.getDurationScale()` on API 33+).
 * @property curveSamples Sampled `(t, interpolatedValue)` points for the selected interpolator.
 * @property keyframeSamples Sampled keyframe evaluation values across `0f..1f`.
 * @property viewTransformSample Sampled alpha & matrix summary from `AnimationSet.getTransformation(...)`.
 * @property animatorSetTotalDurationMs Total duration reported by `AnimatorSet.getTotalDuration()`.
 * @property animatorSetChildCount Number of child animators in `AnimatorSet.getChildAnimations()`.
 */
data class AnimationLabSnapshot(
    val animatorsEnabled: Boolean,
    val durationScale: Float,
    val curveSamples: List<Float>,
    val keyframeSamples: List<Float>,
    val viewTransformSample: String,
    val animatorSetTotalDurationMs: Long,
    val animatorSetChildCount: Int,
)

/**
 * Target object mutated by [ObjectAnimator] and [PropertyValuesHolder] demonstrations.
 */
private class AnimatedLabTarget {
    var progress: Float = 0f
    var x: Float = 0f
    var y: Float = 0f
    var tintColor: Int = 0xFF38BDF8.toInt()
}

/**
 * Lab engine exercising `android.animation.*`, `android.view.animation.*`, and `android.transition.*`.
 */
object AnimationAndTransitionLab {

    /**
     * Builds an [Interpolator] for [kind] using `android.view.animation.*` classes.
     */
    fun createInterpolator(kind: LabInterpolatorKind): Interpolator = when (kind) {
        LabInterpolatorKind.ACCELERATE_DECELERATE -> AccelerateDecelerateInterpolator()
        LabInterpolatorKind.PATH_CUBIC -> PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f)
        LabInterpolatorKind.BOUNCE -> BounceInterpolator()
        LabInterpolatorKind.OVERSHOOT -> OvershootInterpolator(1.8f)
        LabInterpolatorKind.CYCLE -> CycleInterpolator(2f)
    }

    /**
     * Evaluates interpolator curve samples, [Keyframe]/[PropertyValuesHolder] values,
     * [AnimatorSet] composition, and [AnimationSet.getTransformation] sampling.
     */
    fun sampleAnimationDiagnostics(
        interpolatorKind: LabInterpolatorKind,
        durationMs: Long = 600L,
    ): AnimationLabSnapshot {
        val interpolator = createInterpolator(interpolatorKind)
        val curveSamples = (0..16).map { idx ->
            val t = idx / 16f
            interpolator.getInterpolation(t)
        }

        val kf0 = Keyframe.ofFloat(0f, 0f)
        val kf1 = Keyframe.ofFloat(0.45f, 1.25f)
        val kf2 = Keyframe.ofFloat(1f, 1f)
        val pvh = PropertyValuesHolder.ofKeyframe("progress", kf0, kf1, kf2)
        val target = AnimatedLabTarget()
        val pvhAnimator = ValueAnimator.ofPropertyValuesHolder(pvh).apply {
            duration = durationMs
            this.interpolator = interpolator
        }
        val keyframeSamples = (0..8).map { idx ->
            pvhAnimator.currentPlayTime = (durationMs * idx) / 8L
            (pvhAnimator.animatedValue as? Float) ?: 0f
        }

        val path = Path().apply {
            moveTo(0f, 0f)
            quadTo(120f, -60f, 240f, 0f)
        }
        val objAlpha = ObjectAnimator.ofFloat(target, "progress", 0f, 1f).apply {
            setAutoCancel(true)
        }
        val objColor = ObjectAnimator.ofArgb(target, "tintColor", 0xFF38BDF8.toInt(), 0xFFA855F7.toInt())
        val objPath = ObjectAnimator.ofMultiFloat(target, "x", path)
        val intPulse = ValueAnimator.ofInt(0, 100)
        val argbBlend = ValueAnimator.ofObject(ArgbEvaluator(), 0xFF38BDF8.toInt(), 0xFF22C55E.toInt())

        val set = AnimatorSet().apply {
            play(objAlpha).with(objColor).before(objPath)
            play(intPulse).after(objColor)
            playTogether(argbBlend)
            duration = durationMs
        }

        val viewAnimSet = AnimationSet(true).apply {
            this.interpolator = interpolator
            addAnimation(AlphaAnimation(0.2f, 1.0f).apply { duration = durationMs })
            addAnimation(ScaleAnimation(0.8f, 1.15f, 0.8f, 1.15f).apply { duration = durationMs })
            addAnimation(RotateAnimation(0f, 45f).apply { duration = durationMs })
            addAnimation(TranslateAnimation(0f, 40f, 0f, -20f).apply { duration = durationMs })
            initialize(100, 100, 400, 400)
            startTime = 0L
        }
        val transformation = Transformation()
        viewAnimSet.getTransformation(durationMs / 2L, transformation)
        val matrixValues = FloatArray(9)
        transformation.matrix.getValues(matrixValues)
        val viewSample = "alpha=${"%.2f".format(transformation.alpha)}, tx=${"%.1f".format(matrixValues[Matrix.MTRANS_X])}, ty=${"%.1f".format(matrixValues[Matrix.MTRANS_Y])}"

        val durationScale = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getDurationScaleApi33()
        } else {
            1.0f
        }

        return AnimationLabSnapshot(
            animatorsEnabled = ValueAnimator.areAnimatorsEnabled(),
            durationScale = durationScale,
            curveSamples = curveSamples,
            keyframeSamples = keyframeSamples,
            viewTransformSample = viewSample,
            animatorSetTotalDurationMs = set.totalDuration,
            animatorSetChildCount = set.childAnimations.size,
        )
    }

    /**
     * Runs a live [ValueAnimator] + [TimeAnimator] burst and invokes [onProgress] on each frame,
     * returning a handle lambda to cancel both animators.
     */
    fun startLiveAnimatorBurst(
        interpolatorKind: LabInterpolatorKind,
        durationMs: Long,
        onProgress: (progress: Float, elapsedMs: Long, colorInt: Int) -> Unit,
        onFinished: () -> Unit,
    ): () -> Unit {
        val colorEval = ValueAnimator.ofArgb(0xFF38BDF8.toInt(), 0xFFF43F5E.toInt()).apply {
            duration = durationMs
            repeatCount = 1
            repeatMode = ValueAnimator.REVERSE
            interpolator = createInterpolator(interpolatorKind)
        }
        val timeAnim = TimeAnimator()
        var latestColor = 0xFF38BDF8.toInt()
        colorEval.addUpdateListener { anim ->
            latestColor = (anim.animatedValue as? Int) ?: latestColor
            onProgress(anim.animatedFraction, anim.currentPlayTime, latestColor)
        }
        colorEval.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                timeAnim.cancel()
                onFinished()
            }
        })
        timeAnim.setTimeListener { _, totalTime, _ ->
            if (!colorEval.isStarted) {
                onProgress(0f, totalTime, latestColor)
            }
        }
        colorEval.start()
        timeAnim.start()
        return {
            colorEval.cancel()
            timeAnim.cancel()
        }
    }

    /**
     * Builds an `android.transition.Transition` configured for [preset].
     */
    fun buildTransition(preset: LabTransitionPreset, durationMs: Long = 450L): Transition {
        val transition: Transition = when (preset) {
            LabTransitionPreset.AUTO -> AutoTransition()
            LabTransitionPreset.CHANGE_BOUNDS_ARC -> ChangeBounds().apply {
                resizeClip = true
                setPathMotion(
                    ArcMotion().apply {
                        maximumAngle = 75f
                        minimumHorizontalAngle = 15f
                        minimumVerticalAngle = 15f
                    }
                )
            }
            LabTransitionPreset.SLIDE_FADE -> TransitionSet().apply {
                ordering = TransitionSet.ORDERING_TOGETHER
                addTransition(Slide(Gravity.END))
                addTransition(Fade(Fade.IN or Fade.OUT))
            }
            LabTransitionPreset.EXPLODE -> Explode()
            LabTransitionPreset.TRANSFORM_SUITE -> TransitionSet().apply {
                ordering = TransitionSet.ORDERING_SEQUENTIAL
                addTransition(ChangeBounds())
                addTransition(ChangeClipBounds())
                addTransition(ChangeTransform())
                addTransition(ChangeImageTransform())
            }
        }
        return transition.setDuration(durationMs)
    }

    /**
     * Triggers a delayed transition on [container] using [TransitionManager.beginDelayedTransition].
     */
    fun beginDelayedTransition(
        container: ViewGroup,
        preset: LabTransitionPreset,
        durationMs: Long = 450L,
    ) {
        TransitionManager.endTransitions(container)
        TransitionManager.beginDelayedTransition(container, buildTransition(preset, durationMs))
    }

    /**
     * Transitions [sceneRoot] to [targetView] via [Scene] and [TransitionManager.go].
     */
    fun goToScene(
        sceneRoot: ViewGroup,
        targetView: View,
        preset: LabTransitionPreset,
        durationMs: Long = 450L,
    ) {
        val scene = Scene(sceneRoot, targetView)
        TransitionManager.go(scene, buildTransition(preset, durationMs))
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun getDurationScaleApi33(): Float = ValueAnimator.getDurationScale()
}
