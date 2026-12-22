package app.biliflow

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** The previous destination remains composed underneath, including on a cancelled gesture. */
@Composable fun PredictiveBackSurface(
    enabled: Boolean = true,
    onBack: () -> Unit,
    resetKey: Any? = Unit,
    retainedDestination: Boolean = false,
    color: Color = MaterialTheme.colorScheme.background,
    onRevealUnderneath: ((Boolean) -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val motion = LocalMotionConfig.current
    val progress = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    var committed by remember { mutableStateOf(false) }
    val revealCallback by rememberUpdatedState(onRevealUnderneath)
    DisposableEffect(Unit) {
        onDispose { revealCallback?.invoke(false) }
    }
    LaunchedEffect(resetKey) {
        if (committed && retainedDestination) {
            progress.animateTo(0f, motion.smoothSpring(460f))
            exit.snapTo(0f)
            committed = false
            revealCallback?.invoke(false)
        }
    }
    var edge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    val callback by rememberUpdatedState(onBack)
    val displayCorners = rememberDisplayCorners()
    PredictiveBackHandler(enabled) { events ->
        var started = false
        try {
            events.collect { event ->
                if (!started) {
                    started = true
                    revealCallback?.invoke(true)
                }
                edge = event.swipeEdge
                progress.snapTo(event.progress)
            }
            if (started && !retainedDestination) {
                committed = true
                // Keep the same playing TextureView until the last exit frame is presented.
                // Do not snap gesture progress to 1, clear the player, or reset its layer on release.
                withContext(NonCancellable) {
                    exit.animateTo(1f, motion.smoothSpring(400f))
                    withFrameNanos { }; withFrameNanos { }
                    callback()
                }
            } else {
                if (started) committed = true
                callback()
            }
        } catch (cancelled: CancellationException) {
            if (!committed) withContext(NonCancellable) {
                progress.animateTo(0f, motion.interactiveSpring(540f))
                revealCallback?.invoke(false)
            }
            throw cancelled
        }
    }
    Surface(Modifier.fillMaxSize().graphicsLayer {
        val p = progress.value
        val settle = exit.value
        alpha = 1f - settle
        // Keep scaleX/scaleY = 1f so nested Haze (hazeSource <-> hazeEffect) never drifts
        // from scaled-screen-coordinate offset errors during or after predictive back gestures.
        val slide = .22f * p + (1.02f - .22f * p) * settle
        translationX = size.width * slide * if (edge == BackEventCompat.EDGE_LEFT) 1 else -1
        val radii = displayCorners.compensated(1f)
        shape = AbsoluteRoundedCornerShape(CornerSize(radii.topLeft), CornerSize(radii.topRight), CornerSize(radii.bottomRight), CornerSize(radii.bottomLeft))
        clip = p > 0f || settle > 0f
        shadowElevation = 16.dp.toPx() * p * (1f - settle)
    }, color = color, contentColor = MaterialTheme.colorScheme.onBackground) { content() }
}

@Composable fun glassStyle() = HazeStyle(backgroundColor = MaterialTheme.colorScheme.surface,
    tint = HazeTint(MaterialTheme.colorScheme.surface.copy(alpha = .82f)), blurRadius = 24.dp, noiseFactor = 0f,
    fallbackTint = HazeTint(MaterialTheme.colorScheme.surface.copy(alpha = .94f)))

@Composable fun FloatingBottomBar(selected: Int, onSelect: (Int) -> Unit, haze: HazeState, modifier: Modifier = Modifier, accountAvatar: String? = null, compactProgress: () -> Float = { 0f }) {
    LiquidFloatingBottomBar(selected, onSelect, haze, modifier, accountAvatar = accountAvatar, compactProgress = compactProgress)
}
