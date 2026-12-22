@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package app.biliflow

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.*
import kotlin.math.abs
import kotlin.math.roundToInt

private val FullscreenEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

class PlayerMotion(private val scope: CoroutineScope) {
    var offset by mutableFloatStateOf(0f); private set
    var dragging by mutableStateOf(false); private set
    private var settle: Job? = null
    fun begin() { settle?.cancel(); dragging = true }
    fun drag(distance: Float, height: Float) { offset = (distance * .55f).coerceIn(-height * .55f, height * .55f) }
    fun release(engine: PlaybackController, target: Boolean? = null) {
        dragging = false
        val from = offset
        settle?.cancel()
        if (target != null) engine.updateFullScreen(target)
        settle = scope.launch {
            animate(from, 0f, animationSpec = tween(240, easing = FullscreenEase)) { value, _ -> offset = value }
        }
    }
    fun releaseToMini() {
        dragging = false
        val from = offset
        settle?.cancel()
        settle = scope.launch {
            animate(from, 0f, animationSpec = tween(320, easing = FastOutSlowInEasing)) { value, _ -> offset = value }
        }
    }
}

val LocalPlayerGestureBlur = staticCompositionLocalOf<() -> Float> { { 0f } }
val LocalPlayerGestureActive = staticCompositionLocalOf { false }
val LocalDetailTopInset = compositionLocalOf { 0.dp }

@Immutable
data class PlayerAmbientGeometry(
    val playerTop: androidx.compose.ui.unit.Dp = 0.dp,
    val playerBottom: androidx.compose.ui.unit.Dp = 0.dp,
    val sideBySide: Boolean = false
)
val LocalPlayerAmbientGeometry = compositionLocalOf { PlayerAmbientGeometry() }

/** The PlayerView stays at one composition location across drag, rotation and PiP. */
@Composable fun PlaybackFrame(
    engine: PlaybackController,
    onBack: () -> Unit,
    active: Boolean = true,
    poster: Video? = null,
    overlayDetails: Boolean = false,
    toolbarBelowPlayer: Boolean = false,
    backdropHaze: HazeState? = null,
    topBackdrop: (@Composable () -> Unit)? = null,
    toolbar: @Composable () -> Unit,
    details: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val motion = remember { PlayerMotion(scope) }
    // Keep the source rectangle stable while the system animates into PiP. The
    // system crops this layout using sourceRectHint until the mode change completes.
    val immersive = active && (engine.fullScreen || engine.inPip)
    val pip = active && engine.inPip
    val compact = active && engine.minimized && !pip
    val hideChrome = active && (engine.pipPresentation || engine.minimized)
    val coverTransition = LocalCoverTransition.current
    val frameMotion = LocalMotionConfig.current
    // Fullscreen enter/exit uses a fixed zero-bounce Apple ease-out curve (never affected by jelly bounce).
    val fullscreenDpSpec: FiniteAnimationSpec<androidx.compose.ui.unit.Dp> = tween(260, easing = FullscreenEase)
    // Smooth zero-bounce reveal for comments/details when exiting fullscreen so they glide in instead of popping
    val detailsRevealState = animateFloatAsState(
        targetValue = if (immersive || compact || pip) 0f else 1f,
        animationSpec = tween(260, easing = FullscreenEase),
        label = "details fullscreen exit reveal"
    )
    val gestureBlurAlpha: () -> Float = remember(motion, engine) {
        {
            val mf = (abs(motion.offset) / 300f).coerceIn(0f, 1f)
            maxOf(mf, engine.miniDragProgress).coerceIn(0f, 1f)
        }
    }
    val gestureActive by remember(motion, engine) {
        derivedStateOf { motion.dragging || abs(motion.offset) > 0.5f || engine.miniDragProgress > 0.001f }
    }
    val bgColor = androidx.compose.material3.MaterialTheme.colorScheme.background
    CompositionLocalProvider(LocalPlayerGestureBlur provides gestureBlurAlpha, LocalPlayerGestureActive provides gestureActive) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val color = when {
                        compact -> Color.Transparent
                        immersive -> Color.Black
                        else -> bgColor.copy(alpha = (1f - engine.miniDragProgress * 1.15f).coerceIn(0f, 1f))
                    }
                    if (color.alpha > 0f) drawRect(color)
                }
        ) {
            val isPortrait = maxHeight > maxWidth
            val rawStatusBarTop = maxOf(
                WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding(),
                WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
            )
            val rawNavBarBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
            var cachedPortraitStatusBarTop by remember { mutableStateOf(0.dp) }
            var cachedPortraitNavBarBottom by remember { mutableStateOf(0.dp) }
            if (!immersive && !compact && isPortrait) {
                if (detailsRevealState.value >= 0.999f) {
                    if (rawStatusBarTop > 0.dp) cachedPortraitStatusBarTop = rawStatusBarTop
                    if (rawNavBarBottom > 0.dp) cachedPortraitNavBarBottom = rawNavBarBottom
                } else {
                    if (rawStatusBarTop > cachedPortraitStatusBarTop) cachedPortraitStatusBarTop = rawStatusBarTop
                    if (rawNavBarBottom > cachedPortraitNavBarBottom) cachedPortraitNavBarBottom = rawNavBarBottom
                }
            }
            val statusBarTop = if (!immersive && !compact && isPortrait && cachedPortraitStatusBarTop > 0.dp) {
                maxOf(rawStatusBarTop, cachedPortraitStatusBarTop)
            } else rawStatusBarTop
            val navBarBottom = if (!immersive && !compact && isPortrait && cachedPortraitNavBarBottom > 0.dp) {
                maxOf(rawNavBarBottom, cachedPortraitNavBarBottom)
            } else rawNavBarBottom
            val topInsetState = animateDpAsState(if (immersive || compact) 0.dp else statusBarTop, fullscreenDpSpec, label = "player status inset")
            val bottomInsetState = animateDpAsState(if (immersive || compact) 0.dp else navBarBottom, fullscreenDpSpec, label = "player navigation inset")
            val trackedDetailStatusTop = if (immersive && cachedPortraitStatusBarTop > 0.dp) cachedPortraitStatusBarTop else statusBarTop
            val smoothDetailStatusTop = animateDpAsState(trackedDetailStatusTop, fullscreenDpSpec, label = "detail status inset sync")
            val animatedToolbarState = animateDpAsState(if (immersive || compact) 0.dp else 64.dp, fullscreenDpSpec, label = "player toolbar")
            val wide = !immersive && !compact && useSideBySidePlayer(maxWidth.value.toInt(), maxHeight.value.toInt())
            val swapped = toolbarBelowPlayer && !wide
            val darkStatusBar = active && swapped && !immersive && !compact && !hideChrome
            val frameView = androidx.compose.ui.platform.LocalView.current
            val restoreLightIcons = !isDarkSurface()
            DisposableEffect(darkStatusBar, restoreLightIcons) {
                val window = (frameView.context as? android.app.Activity)?.window
                if (window != null && darkStatusBar) {
                    androidx.core.view.WindowInsetsControllerCompat(window, frameView).isAppearanceLightStatusBars = false
                }
                onDispose {
                    if (window != null && darkStatusBar) {
                        androidx.core.view.WindowInsetsControllerCompat(window, frameView).isAppearanceLightStatusBars = restoreLightIcons
                    }
                }
            }
            val passThrough = overlayDetails && !wide
            val widePassThrough = overlayDetails && wide
            val playerWidth = if (wide) maxWidth * .62f else maxWidth
            val targetAvailHeight = if (immersive || compact) maxHeight else (maxHeight - statusBarTop - navBarBottom).coerceAtLeast(0.dp)
            val targetToolbarHeight = if (immersive || compact) 0.dp else 64.dp
            val target = when {
                immersive || compact -> maxHeight
                wide -> (targetAvailHeight - targetToolbarHeight).coerceAtLeast(0.dp)
                else -> (playerWidth * 9f / 16f).coerceAtMost((targetAvailHeight - targetToolbarHeight).coerceAtLeast(0.dp))
            }
            val restAvailHeight = (maxHeight - statusBarTop - navBarBottom).coerceAtLeast(0.dp)
            val restPlayerHeight = if (wide) (restAvailHeight - 64.dp).coerceAtLeast(0.dp)
                else (playerWidth * 9f / 16f).coerceAtMost((restAvailHeight - 64.dp).coerceAtLeast(0.dp))
            val detailTopInset = when {
                passThrough -> statusBarTop + 64.dp + restPlayerHeight
                widePassThrough -> statusBarTop + 64.dp
                else -> 0.dp
            }
            val ambientGeometry = when {
                wide -> PlayerAmbientGeometry(
                    playerTop = statusBarTop + 64.dp,
                    playerBottom = statusBarTop + 64.dp + restPlayerHeight,
                    sideBySide = true
                )
                swapped -> PlayerAmbientGeometry(
                    playerTop = statusBarTop,
                    playerBottom = statusBarTop + restPlayerHeight,
                    sideBySide = false
                )
                passThrough -> PlayerAmbientGeometry(
                    playerTop = statusBarTop + 64.dp,
                    playerBottom = statusBarTop + 64.dp + restPlayerHeight,
                    sideBySide = false
                )
                else -> PlayerAmbientGeometry()
            }
            val heightState = animateDpAsState(target, if (compact) frameMotion.smoothSpring(340f) else fullscreenDpSpec, label = "player viewport")
            // Keep details at a stable rest height during fullscreen animations so
            // LazyColumn and hazeSource never re-measure or reallocate textures per frame.
            val lastDetailsSize = remember { arrayOf(IntSize(1, 1)) }
            val playerModifier = Modifier.fillMaxSize().zIndex(1f)
                .onGloballyPositioned { if (active && !immersive) coverTransition?.reportPlayer(poster?.id, it.boundsInRoot()) }
            CompositionLocalProvider(
                LocalDetailTopInset provides detailTopInset,
                LocalPlayerAmbientGeometry provides ambientGeometry
            ) {
            Layout(
                content = {
                    Box(
                        Modifier
                            .graphicsLayer {
                                val fade = (abs(motion.offset) / 480f).coerceIn(0f, .55f)
                                val miniFade = (1f - engine.miniDragProgress * 1.35f).coerceIn(0f, 1f)
                                alpha = if (hideChrome) 0f else (1f - fade) * miniFade
                            }
                    ) { toolbar() }
                    Box {
                        if (active) PlayerSurface(engine, playerModifier, onBack, motion)
                        else poster?.let { Cover(it.cover, it.title, playerModifier, crossfade = false) }
                    }
                    Box(
                        Modifier
                            .graphicsLayer {
                                val fade = (abs(motion.offset) / 480f).coerceIn(0f, .55f)
                                val miniFade = (1f - engine.miniDragProgress * 1.35f).coerceIn(0f, 1f)
                                val reveal = detailsRevealState.value.coerceIn(0f, 1f)
                                alpha = (1f - fade) * miniFade * reveal
                                val revealShift = if (reveal < 0.999f) (1f - reveal) * 20.dp.toPx() else 0f
                                val insetShift = if (passThrough && !immersive && !compact) {
                                    (smoothDetailStatusTop.value - statusBarTop).toPx()
                                } else 0f
                                translationY = revealShift + insetShift
                            }
                            .clipToBounds()
                    ) { details() }
                    Box(
                        Modifier
                            .graphicsLayer {
                                val fade = (abs(motion.offset) / 480f).coerceIn(0f, .55f)
                                val miniFade = (1f - engine.miniDragProgress * 1.35f).coerceIn(0f, 1f)
                                alpha = if (hideChrome) 0f else (1f - fade) * miniFade
                            }
                    ) { topBackdrop?.invoke() }
                    Box(
                        Modifier
                            .graphicsLayer {
                                val fade = (abs(motion.offset) / 480f).coerceIn(0f, .55f)
                                val miniFade = (1f - engine.miniDragProgress * 1.35f).coerceIn(0f, 1f)
                                alpha = if (hideChrome) 0f else (1f - fade) * miniFade
                            }
                            .background(Color.Black)
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .then(if (backdropHaze != null && wide) Modifier.hazeSource(backdropHaze, zIndex = 0f) else Modifier)
                            .background(bgColor)
                    )
                },
                modifier = Modifier.fillMaxSize().clipToBounds()
            ) { children, constraints ->
                val w = constraints.maxWidth
                val h = constraints.maxHeight
                val topPad = if (pip || compact) 0 else topInsetState.value.roundToPx().coerceIn(0, h)
                val bottomPad = if (pip || compact) 0 else bottomInsetState.value.roundToPx().coerceIn(0, (h - topPad).coerceAtLeast(0))
                val availH = (h - topPad - bottomPad).coerceAtLeast(1)
                val toolbarPx = if (pip || compact) 0 else animatedToolbarState.value.roundToPx().coerceIn(0, availH)
                val contentH = (availH - toolbarPx).coerceAtLeast(1)
                val pw = if (wide) (w * .62f).toInt() else w
                val ph = if (compact || pip) contentH else heightState.value.roundToPx().coerceIn(0, contentH)
                val restTopPad = statusBarTop.roundToPx().coerceIn(0, h)
                val restBottomPad = navBarBottom.roundToPx().coerceIn(0, (h - restTopPad).coerceAtLeast(0))
                val restToolbarPx = 64.dp.roundToPx()
                val restContentH = (h - restTopPad - restBottomPad - restToolbarPx).coerceAtLeast(1)
                val restPh = if (wide) restContentH else (pw * 9f / 16f).roundToInt().coerceAtMost(restContentH)
                val miniFullyFaded = engine.miniDragProgress >= 0.75f
                val hidden = hideChrome || engine.miniRestoring || miniFullyFaded || (wide && immersive) || (!wide && ph >= contentH)
                val detailSize = when {
                    hidden || immersive -> lastDetailsSize[0]
                    widePassThrough -> IntSize((w - pw).coerceAtLeast(1), (h - restBottomPad).coerceAtLeast(1))
                    wide -> IntSize((w - pw).coerceAtLeast(1), contentH)
                    passThrough -> IntSize(w.coerceAtLeast(1), (h - restBottomPad).coerceAtLeast(1))
                    else -> IntSize(w.coerceAtLeast(1), (restContentH - restPh).coerceAtLeast(1))
                }
                if (!hidden && !immersive && detailSize.width > 1 && detailSize.height > 1) lastDetailsSize[0] = detailSize
                val detailPlaceable = children[2].measure(Constraints.fixed(detailSize.width.coerceAtLeast(1), detailSize.height.coerceAtLeast(1)))
                val playerPlaceable = children[1].measure(Constraints.fixed(pw, ph))
                val toolbarPlaceable = children[0].measure(Constraints.fixed(w, toolbarPx))
                val backdropVisibleH = if (toolbarPx > 0 && !swapped) (topPad + toolbarPx).coerceIn(0, h) else 0
                // Extra 28dp capture cushion below toolbar so the Gaussian blur kernel never clamps/flickers at the bottom boundary
                val backdropCaptureH = if (backdropVisibleH > 0) (backdropVisibleH + 28.dp.roundToPx()).coerceIn(0, h) else 0
                val backdropPlaceable = children[3].measure(Constraints.fixed(w, backdropCaptureH))
                val statusBgH = if (swapped && !immersive && !compact && !hideChrome) topPad else 0
                val statusBgPlaceable = children[4].measure(Constraints.fixed(w, statusBgH))
                val wideBgActive = wide && backdropHaze != null && !hidden && !immersive
                val wideBgPlaceable = children[5].measure(Constraints.fixed(if (wideBgActive) w else 0, if (wideBgActive) h else 0))
                layout(w, h) {
                    if (wideBgActive) wideBgPlaceable.placeRelative(0, 0, zIndex = -1f)
                    if (!hidden) {
                        val detailY = when {
                            widePassThrough || passThrough -> 0
                            wide -> topPad + toolbarPx
                            else -> topPad + toolbarPx + ph
                        }
                        detailPlaceable.placeRelative(if (wide) pw else 0, detailY, zIndex = 0f)
                    }
                    if (backdropCaptureH > 0) backdropPlaceable.placeRelative(0, 0, zIndex = 1f)
                    playerPlaceable.placeRelative(0, if (swapped) topPad else topPad + toolbarPx, zIndex = 2f)
                    if (statusBgH > 0) statusBgPlaceable.placeRelative(0, 0, zIndex = 3f)
                    if (toolbarPx > 0) toolbarPlaceable.placeRelative(0, if (swapped) topPad + ph else topPad, zIndex = 3f)
                }
            }
            }
        }
    }
}
