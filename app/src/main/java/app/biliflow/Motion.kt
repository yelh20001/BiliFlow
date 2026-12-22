package app.biliflow

import android.os.Build
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

object AppMotion {
    fun pageEnter(motion: MotionConfig = MotionConfig()): EnterTransition =
        slideInHorizontally(motion.smoothSpring(320f)) { it / 4 } +
            scaleIn(motion.smoothSpring(340f), initialScale = 0.96f) +
            fadeIn(motion.smoothSpring(380f))

    fun pageExit(motion: MotionConfig = MotionConfig()): ExitTransition =
        slideOutHorizontally(motion.smoothSpring(360f)) { it / 5 } +
            scaleOut(motion.smoothSpring(380f), targetScale = 0.97f) +
            fadeOut(motion.smoothSpring(440f))

    fun modalEnter(motion: MotionConfig = MotionConfig()): EnterTransition =
        slideInVertically(motion.jellySpring(310f)) { it / 6 } +
            scaleIn(motion.jellySpring(320f), initialScale = 0.94f) +
            fadeIn(motion.smoothSpring(380f))

    fun modalExit(motion: MotionConfig = MotionConfig()): ExitTransition =
        slideOutVertically(motion.smoothSpring(380f)) { it / 8 } +
            scaleOut(motion.smoothSpring(400f), targetScale = 0.96f) +
            fadeOut(motion.smoothSpring(440f))

    fun fastActionEnter(motion: MotionConfig = MotionConfig()): EnterTransition =
        fadeIn(motion.smoothSpring(420f)) +
            scaleIn(motion.jellySpring(460f), initialScale = 0.80f)

    fun fastActionExit(motion: MotionConfig = MotionConfig()): ExitTransition =
        fadeOut(motion.smoothSpring(460f)) +
            scaleOut(motion.smoothSpring(480f), targetScale = 0.84f)

    val PageEnter: EnterTransition get() = pageEnter()
    val PageExit: ExitTransition get() = pageExit()
    val ModalEnter: EnterTransition get() = modalEnter()
    val ModalExit: ExitTransition get() = modalExit()
    val FastActionEnter: EnterTransition get() = fastActionEnter()
    val FastActionExit: ExitTransition get() = fastActionExit()
}

/** Shrinks on upward content scroll and restores on a deliberate downward scroll. */
@Stable
internal class ScrollChromeState(
    private val thresholdPx: Float,
    private val enabled: () -> Boolean,
    private val dragOnly: Boolean
) : NestedScrollConnection {
    var compact by mutableStateOf(false)
        private set
    private var distance = 0f

    fun expand() {
        compact = false
        distance = 0f
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val delta = consumed.y
        if (!enabled() || delta == 0f || (dragOnly && source != NestedScrollSource.UserInput)) return Offset.Zero
        if (distance * delta < 0f) distance = 0f
        distance += delta
        if (abs(distance) >= thresholdPx) {
            compact = distance < 0f
            distance = 0f
        }
        return Offset.Zero
    }
}

@Composable
internal fun rememberScrollChromeState(enabled: Boolean, dragOnly: Boolean = false): ScrollChromeState {
    val scrollingEnabled = rememberUpdatedState(enabled)
    val threshold = with(LocalDensity.current) { 18.dp.toPx() }
    return remember(threshold, dragOnly) { ScrollChromeState(threshold, { scrollingEnabled.value }, dragOnly) }
}

/**
 * Zero-recomposition RenderThread blur modifier (API 31+).
 * Evaluates [radiusPx] strictly inside `graphicsLayer` (draw/layer phase) so animated blurs
 * NEVER trigger Compose recomposition or layout passes, and caches quantized [BlurEffect] instances.
 */
fun Modifier.gpuBlur(
    edgeMode: TileMode = TileMode.Clamp,
    radiusPx: () -> Float
): Modifier {
    if (Build.VERSION.SDK_INT < 31) return this
    return composed {
        val cache = remember(edgeMode) { object {
            var lastQuantized = -1
            var effect: RenderEffect? = null
        } }
        this.graphicsLayer {
            val raw = radiusPx()
            if (raw <= 0.7f) {
                cache.lastQuantized = 0
                cache.effect = null
                renderEffect = null
            } else {
                val q = (raw * 2f).roundToInt()
                if (q != cache.lastQuantized) {
                    cache.lastQuantized = q
                    val r = q * 0.5f
                    cache.effect = BlurEffect(r, r, edgeMode)
                }
                renderEffect = cache.effect
            }
        }
    }
}

/**
 * Animates a nullable overlay route into and out of the composition while retaining
 * the last non-null route key during its exit animation. Exiting routes clear semantics
 * immediately so automated checks and accessibility focus stay on the active screen.
 */
@Composable
fun <T> AnimatedOverlayRoute(
    target: T?,
    modifier: Modifier = Modifier,
    enter: EnterTransition? = null,
    exit: ExitTransition? = null,
    content: @Composable (T) -> Unit
) {
    val motion = LocalMotionConfig.current
    var retained by remember { mutableStateOf(target) }
    if (target != null) retained = target
    AnimatedVisibility(
        visible = target != null,
        modifier = modifier,
        enter = enter ?: AppMotion.pageEnter(motion),
        exit = exit ?: AppMotion.pageExit(motion)
    ) {
        retained?.let { value ->
            val blurMod = blurTransitionModifier(maxBlur = 7.dp, enterDurationMs = 220, exitDurationMs = 150)
            Box(
                Modifier
                    .fillMaxSize()
                    .then(blurMod)
                    .then(if (target != null) Modifier else Modifier.clearAndSetSemantics { })
            ) {
                content(value)
            }
        }
    }
}

/**
 * Applies a subtle blur-dissolve during enter/exit transitions of any [AnimatedVisibility] or
 * [AnimatedContent] purely on the GPU RenderThread (zero recompositions during transition,
 * zero RenderEffect at rest).
 */
@Composable
fun AnimatedVisibilityScope.blurTransitionModifier(
    maxBlur: Dp = 8.dp,
    enterDurationMs: Int = 220,
    exitDurationMs: Int = 160,
    @Suppress("UNUSED_PARAMETER") edgeTreatment: BlurredEdgeTreatment = BlurredEdgeTreatment.Unbounded
): Modifier {
    val density = LocalDensity.current
    val motion = LocalMotionConfig.current
    val maxPx = with(density) { maxBlur.toPx() }
    val radiusState = transition.animateFloat(
        transitionSpec = {
            when {
                EnterExitState.PreEnter isTransitioningTo EnterExitState.Visible ->
                    motion.smoothSpring(360f)
                else ->
                    motion.smoothSpring(440f)
            }
        },
        label = "transition blur px"
    ) { state ->
        if (state == EnterExitState.Visible) 0f else maxPx
    }
    return Modifier.gpuBlur { radiusState.value }
}

/**
 * Briefly pulses a soft GPU blur (`maxBlur -> 0.dp`) whenever [triggerKey] changes after initial
 * composition, with zero recompositions and zero resting GPU overhead.
 */
fun Modifier.blurPulse(
    triggerKey: Any?,
    maxBlur: Dp = 6.dp,
    durationMs: Int = 220,
    @Suppress("UNUSED_PARAMETER") edgeTreatment: BlurredEdgeTreatment = BlurredEdgeTreatment.Unbounded
): Modifier = composed {
    val density = LocalDensity.current
    val motion = LocalMotionConfig.current
    val maxPx = with(density) { maxBlur.toPx() }
    var mounted by remember { mutableStateOf(false) }
    val radius = remember { Animatable(0f) }
    LaunchedEffect(triggerKey) {
        if (!mounted) {
            mounted = true
        } else {
            radius.snapTo(maxPx)
            radius.animateTo(0f, motion.smoothSpring(360f))
        }
    }
    Modifier.gpuBlur { radius.value }
}

/** Smoothly spins while [loading] is true, then eases to the next full revolution. */
@Composable
fun SpinningRefreshIcon(
    loading: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified
) {
    val rotation = remember { Animatable(0f) }
    val motion = LocalMotionConfig.current
    LaunchedEffect(loading) {
        if (loading) {
            while (true) {
                rotation.animateTo(
                    targetValue = rotation.value + 360f,
                    animationSpec = tween(durationMillis = 820, easing = LinearEasing)
                )
            }
        } else {
            val remainder = rotation.value % 360f
            if (remainder > 1f) {
                val remaining = 360f - remainder
                rotation.animateTo(
                    targetValue = rotation.value + remaining,
                    animationSpec = motion.snappySpring(380f)
                )
            }
            rotation.snapTo(0f)
        }
    }
    val iconModifier = modifier.graphicsLayer { rotationZ = rotation.value }
    if (tint == Color.Unspecified) {
        InterfaceIcon(Icons.Rounded.Refresh, contentDescription, iconModifier)
    } else {
        InterfaceIcon(Icons.Rounded.Refresh, contentDescription, iconModifier, tint = tint)
    }
}

/** Subtle spring scale-down on press for cards and interactive rows. */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.975f
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val motion = LocalMotionConfig.current
    val targetScale = motion.deformScale(pressedScale)
    val scaleState = animateFloatAsState(
        targetValue = if (pressed) targetScale else 1f,
        animationSpec = motion.jellySpring(520f),
        label = "press scale"
    )
    graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}
