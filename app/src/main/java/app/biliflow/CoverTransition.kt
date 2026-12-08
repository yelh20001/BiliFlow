package app.biliflow

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag as semanticsTestTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.UUID
import kotlin.math.roundToInt

private val CoverFlightEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

data class CoverFlight(
    val key: String,
    val video: Video,
    val from: Rect,
    val topCornerDp: Float = 16f,
    val bottomCornerDp: Float = 16f,
    val predictedTo: Rect? = null
)

class CoverAnchor { var bounds: Rect? = null }

@Stable class CoverTransitionState {
    private var pending: Triple<String, Rect, Pair<Float, Float>>? = null
    var flight by mutableStateOf<CoverFlight?>(null); private set
    var destination by mutableStateOf<Rect?>(null); private set
    var progress by mutableFloatStateOf(0f); private set

    fun capture(video: Video, rect: Rect?, topCornerDp: Float = 16f, bottomCornerDp: Float = 16f) {
        pending = rect?.takeIf { it.width > 1 && it.height > 1 }?.let { Triple(video.id, it, topCornerDp to bottomCornerDp) }
    }

    fun start(video: Video, predictedTo: Rect? = null) {
        val source = pending?.takeIf { it.first == video.id }
        pending = null; destination = null; progress = 0f
        flight = source?.let {
            CoverFlight(UUID.randomUUID().toString(), video, it.second, it.third.first, it.third.second, predictedTo)
        }
    }

    fun reportPlayer(id: String?, bounds: Rect) {
        if (id == flight?.video?.id && destination == null && bounds.width > 1 && bounds.height > 1) destination = bounds
    }

    fun updateProgress(key: String, value: Float) {
        if (flight?.key == key) progress = value.coerceIn(0f, 1f)
    }

    fun finish(key: String) {
        if (flight?.key == key) { flight = null; destination = null; progress = 0f }
    }

    fun cancel() {
        flight = null; destination = null; pending = null; progress = 0f
    }
}

val LocalCoverTransition = staticCompositionLocalOf<CoverTransitionState?> { null }

private class FlightCoverShape(
    private val topRadiusPx: Float,
    private val bottomRadiusPx: Float
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        if (topRadiusPx <= 0.5f && bottomRadiusPx <= 0.5f) {
            return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        }
        val top = CornerRadius(topRadiusPx, topRadiusPx)
        val bottom = CornerRadius(bottomRadiusPx, bottomRadiusPx)
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, top, top, bottom, bottom))
    }
}

/**
 * Zero-recomposition, zero-relayout GPU cover flight:
 * Starts immediately on Frame 0 using [CoverFlight.predictedTo] (seamlessly refining if
 * [CoverTransitionState.destination] reports exact bounds), and performs all translation,
 * scaling, and corner-radius morphing inside `graphicsLayer` on the RenderThread.
 */
@Composable fun CoverFlightOverlay(state: CoverTransitionState) {
    val flight = state.flight ?: return
    key(flight.key) {
        val progress = remember { Animatable(0f) }
        val opacity = remember { Animatable(1f) }
        val target = state.destination ?: flight.predictedTo
        LaunchedEffect(flight.key, target != null) {
            if (target == null) return@LaunchedEffect
            progress.animateTo(1f, tween(310, easing = CoverFlightEasing)) {
                state.updateProgress(flight.key, value)
            }
            withFrameNanos { }
            opacity.animateTo(0f, tween(90, easing = LinearOutSlowInEasing))
            state.finish(flight.key)
        }
        val to = target ?: flight.from
        val density = LocalDensity.current
        val baseWidthDp = with(density) { to.width.coerceAtLeast(1f).toDp() }
        val baseHeightDp = with(density) { to.height.coerceAtLeast(1f).toDp() }
        val topCornerPx = with(density) { flight.topCornerDp.dp.toPx() }
        val bottomCornerPx = with(density) { flight.bottomCornerDp.dp.toPx() }

        // Smoothly bring in the black player backdrop as the flying cover arrives.
        target?.let { bounds ->
            Box(
                Modifier
                    .offset { IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()) }
                    .size(with(density) { bounds.width.toDp() }, with(density) { bounds.height.toDp() })
                    .graphicsLayer { alpha = (progress.value * 1.5f).coerceIn(0f, 1f) * opacity.value }
                    .background(Color.Black)
                    .testTag("cover_target_black")
            )
        }

        Cover(
            url = flight.video.cover,
            title = "视频封面过渡",
            modifier = Modifier
                .size(baseWidthDp, baseHeightDp)
                .graphicsLayer {
                    val p = progress.value
                    val dest = state.destination ?: flight.predictedTo ?: flight.from
                    val curLeft = flight.from.left + (dest.left - flight.from.left) * p
                    val curTop = flight.from.top + (dest.top - flight.from.top) * p
                    val curW = flight.from.width + (dest.width - flight.from.width) * p
                    val curH = flight.from.height + (dest.height - flight.from.height) * p
                    val sx = (curW / size.width.coerceAtLeast(1f)).coerceAtLeast(0.01f)
                    val sy = (curH / size.height.coerceAtLeast(1f)).coerceAtLeast(0.01f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = curLeft
                    translationY = curTop
                    scaleX = sx
                    scaleY = sy
                    alpha = opacity.value
                    val invScale = 2f / (sx + sy)
                    val rTop = topCornerPx * (1f - p) * invScale
                    val rBottom = bottomCornerPx * (1f - p) * invScale
                    shape = FlightCoverShape(rTop, rBottom)
                    clip = rTop > 0.5f || rBottom > 0.5f
                }
                .semantics { semanticsTestTag = "cover_flight_${(progress.value * 100).roundToInt()}" }
                .pointerInput(flight.key) {
                    awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
                },
            crossfade = false
        )
    }
}
