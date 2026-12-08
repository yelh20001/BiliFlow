package app.biliflow

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

enum class UiStyle(val preference: String, val title: String) {
    Liquid("liquid", "液态玻璃 · Oolong"),
    Refined("ios27", "Apple 第一方 · 液态玻璃"),
    Classic("classic", "经典磨砂");

    val usesGlass: Boolean get() = this != Classic
}

@Immutable
data class GlassConfig(
    val transparency: Float = 0.56f,
    val blurDp: Float = 2f,
    val refraction: Float = 0.82f
)

val LocalUiStyle = staticCompositionLocalOf { UiStyle.Liquid }
val LocalGlassConfig = staticCompositionLocalOf { GlassConfig() }
val LocalTopEdgeBlur = staticCompositionLocalOf { true }

/** Tracks active modal sheets / dialogs to drive smooth page background blur & depth scale. */
@Stable
class BackdropBlurState {
    private var activeCount by mutableIntStateOf(0)
    val blurred: Boolean get() = activeCount > 0
    fun acquire() { activeCount++ }
    fun release() { if (activeCount > 0) activeCount-- }
}

val LocalBackdropBlur = staticCompositionLocalOf<BackdropBlurState?> { null }

@Composable
fun RegisterBackdropBlur(active: Boolean) {
    val controller = LocalBackdropBlur.current ?: return
    DisposableEffect(active, controller) {
        if (active) controller.acquire()
        onDispose { if (active) controller.release() }
    }
}

/** Smoothly blurs and scales back the underlying page whenever a sheet or dialog is open (zero recomposition). */
fun Modifier.backdropDepthBlur(blurred: Boolean): Modifier = composed {
    val density = LocalDensity.current
    val maxBlurPx = with(density) { 12.dp.toPx() }
    val maxCornerPx = with(density) { 22.dp.toPx() }
    val progressState = animateFloatAsState(
        targetValue = if (blurred) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
        label = "modal backdrop progress"
    )
    this
        .gpuBlur { progressState.value.coerceIn(0f, 1f) * maxBlurPx }
        .graphicsLayer {
            val p = progressState.value.coerceIn(0f, 1f)
            val s = 1f - 0.032f * p
            scaleX = s
            scaleY = s
            if (p > 0.02f) {
                val r = (maxCornerPx * p).toDp()
                shape = RoundedCornerShape(r)
                clip = true
            } else {
                clip = false
            }
        }
}

@Composable
fun isLiquidStyle(): Boolean = LocalUiStyle.current.usesGlass

fun parseUiStyle(value: String): UiStyle = UiStyle.entries.firstOrNull { it.preference == value } ?: UiStyle.Liquid

/** Fallback Oolong editorial palette for Android < 12 (Android 12+ uses dynamic wallpaper color schemes). */
fun liquidColorScheme(dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
        primary = Color(0xFF0A84FF),
        onPrimary = Color.White,
        primaryContainer = Color(0xFF132C4A),
        onPrimaryContainer = Color(0xFF8CC5FF),
        secondary = Color(0xFF64D2FF),
        onSecondary = Color.Black,
        secondaryContainer = Color(0xFF2C2C2E),
        onSecondaryContainer = Color.White,
        background = Color(0xFF000000),
        onBackground = Color(0xFFF5F5F7),
        surface = Color(0xFF000000),
        onSurface = Color(0xFFF5F5F7),
        surfaceVariant = Color(0xFF242426),
        onSurfaceVariant = Color(0xFF98989D),
        surfaceContainerLowest = Color(0xFF000000),
        surfaceContainerLow = Color(0xFF161618),
        surfaceContainer = Color(0xFF1C1C1E),
        surfaceContainerHigh = Color(0xFF262629),
        surfaceContainerHighest = Color(0xFF343438),
        outline = Color(0xFF48484A),
        outlineVariant = Color(0xFF2C2C2E)
    )
} else {
    lightColorScheme(
        primary = Color(0xFF007AFF),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE5F1FF),
        onPrimaryContainer = Color(0xFF004999),
        secondary = Color(0xFF5AC8FA),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFECEEF2),
        onSecondaryContainer = Color(0xFF1C1C1E),
        background = Color(0xFFFFFFFF),
        onBackground = Color(0xFF161618),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF161618),
        surfaceVariant = Color(0xFFF2F3F5),
        onSurfaceVariant = Color(0xFF6E6E73),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF5F6F8),
        surfaceContainer = Color(0xFFF2F3F5),
        surfaceContainerHigh = Color(0xFFEAECEF),
        surfaceContainerHighest = Color(0xFFDCDFE4),
        outline = Color(0xFFC6C6C8),
        outlineVariant = Color(0xFFE6E6EA)
    )
}

@Composable
fun isDarkSurface(): Boolean {
    val bg = MaterialTheme.colorScheme.background
    return (bg.red * 0.299f + bg.green * 0.587f + bg.blue * 0.114f) < 0.5f
}

/**
 * Oolong-matched AGSL optical liquid glass refraction shader:
 * - Empirical rapid exponential boundary-decay profile: exp(-t / 0.225) * (1 - t^2)^2
 * - Smooth optical fold inside the curved glass lip (refractionFold)
 * - RGB chromatic dispersion along the curved bezel + chroma vibrancy boost
 * - Touch-follow optical deformation
 * - ZERO thin bright rim highlight stroke (per user preference)
 */
private const val OOLONG_OPTICAL_GLASS_AGSL = """
uniform shader content;
uniform float2 size;
uniform float cornerRadius;
uniform float edgeRefractionWidth;
uniform float refractionAmount;
uniform float dispersion;
uniform float chromaMult;
uniform float2 touchPos;
uniform float touchAlpha;
uniform float rippleProgress;
uniform float4 dropletRect;
uniform float dropletAlpha;
uniform float2 lensScale;

float smootherstep(float x) {
    float t = clamp(x, 0.0, 1.0);
    return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
}

float sdRoundedRect(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - r;
}

float2 sdNormal(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + float2(r);
    float2 corner = max(q, float2(0.0));
    float len = length(corner);
    float2 axis = q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0);
    return sign(p) * (len > 0.001 ? corner / len : axis);
}

half4 main(float2 coord) {
    float2 boxCenter = size * 0.5;
    float2 effScale = clamp(lensScale, float2(0.2), float2(1.5));
    float minScale = min(effScale.x, effScale.y);
    float2 halfSize = boxCenter * effScale;
    float r = min(cornerRadius * minScale, min(halfSize.x, halfSize.y));
    float2 p = coord - boxCenter;
    float sd = sdRoundedRect(p, halfSize, r);
    if (sd > 1.0) return half4(0.0);
    half edgeMask = half(1.0 - smoothstep(-0.75, 0.75, sd));

    float edgeDist = max(-sd, 0.0);
    float w = max(min(edgeRefractionWidth * minScale, min(halfSize.x, halfSize.y) * 0.42), 1.0);
    float t = clamp(edgeDist / w, 0.0, 1.0);
    float u = 1.0 - t;
    // Crisp, tight convex squircle meniscus: strongly compresses & stretches edge light
    // strictly inside the narrow glass rim while keeping the interior crystal flat.
    float meniscus = u * u * (0.35 + 1.05 * u);
    float profile = meniscus * (1.0 - t * t);

    float2 n = sdNormal(p, halfSize, r);
    float bend = min(refractionAmount * minScale, min(halfSize.x, halfSize.y) * 1.15);
    float2 offset = -n * profile * bend;

    // 1. Touch-localized convex lens magnification and expanding optical ripple
    float localDisp = dispersion * (0.35 + 0.65 * u * u);
    if (touchAlpha > 0.001) {
        float2 toTouch = coord - touchPos;
        float touchD = length(toTouch);
        float touchR = max(min(size.x, size.y) * minScale * 1.15, 34.0);
        float tu = touchD / touchR;
        float2 touchDir = touchD > 0.001 ? (toTouch / touchD) : float2(0.0);
        // Convex liquid lens pulls background slightly toward touch center (magnifies under fingertip)
        float lensCurve = exp(-tu * tu * 2.0);
        offset += -touchDir * (tu * lensCurve * touchAlpha * bend * 0.72);
        localDisp += (0.110 * lensCurve + 0.180 * u * u) * touchAlpha;
    }
    if (rippleProgress > 0.001 && rippleProgress < 0.999) {
        float2 toTouch = coord - touchPos;
        float touchD = length(toTouch);
        float maxR = max(length(size) * minScale * 0.82, 48.0);
        float ringR = rippleProgress * maxR;
        float band = max(min(size.x, size.y) * minScale * 0.24, 12.0);
        float distFromRing = (touchD - ringR) / band;
        float ringEnv = exp(-distFromRing * distFromRing * 2.2) * (1.0 - rippleProgress);
        float2 ringDir = touchD > 0.001 ? (toTouch / touchD) : float2(0.0);
        // Subtle optical wave refraction as the ripple sweeps across the glass
        offset += ringDir * (-distFromRing * ringEnv * bend * 0.42);
        localDisp += ringEnv * 0.090;
    }

    // 2. Floating Droplet Lens for interactive tab bars & segmented capsules (real optical magnification)
    if (dropletAlpha > 0.001 && dropletRect.z > 1.0 && dropletRect.w > 1.0) {
        float2 dCenter = boxCenter + (dropletRect.xy - boxCenter) * effScale;
        float2 dHalf = dropletRect.zw * effScale;
        float2 dp = coord - dCenter;
        float dR = min(dHalf.x, dHalf.y);
        float dSd = sdRoundedRect(dp, dHalf, dR);
        if (dSd < 2.0) {
            float inside = smootherstep(clamp((-dSd + 1.0) / 3.0, 0.0, 1.0));
            float dEdge = max(-dSd, 0.0);
            float dT = clamp(dEdge / max(dR * 0.42, 1.0), 0.0, 1.0);
            float dU = 1.0 - dT;
            float2 dn = sdNormal(dp, dHalf, dR);
            // Tight meniscus edge bend + gentle center magnification
            float dMeniscus = dU * dU * (0.40 + 0.90 * dU);
            float2 lensOffset = -dp * (0.095 * (1.0 - dMeniscus * 0.45)) - dn * (dMeniscus * min(bend, dR * 0.95) * 0.72);
            offset += lensOffset * (inside * dropletAlpha);
            localDisp += dMeniscus * inside * dropletAlpha * 0.230;
        }
    }

    // Sample the unclipped backdrop at texel centers. AGSL inputs and outputs are premultiplied.
    float2 minC = float2(0.5);
    float2 maxC = size - minC;
    float offsetSq = dot(offset, offset);
    float lip = u * u * clamp((refractionAmount * minScale) / max(w * 0.9, 1.0), 0.0, 1.0);
    // Fast-path: flat crystal interior needs only 1 texture fetch instead of 5-7!
    if (offsetSq < 0.0025 && lip <= 0.002) {
        half4 direct = content.eval(clamp(coord, minC, maxC));
        if (direct.a <= 0.001) return half4(0.0);
        half3 drgb = direct.rgb / direct.a;
        half dluma = dot(drgb, half3(0.299, 0.587, 0.114));
        drgb = mix(half3(dluma), drgb, half(chromaMult));
        half outA = direct.a * edgeMask;
        return half4(clamp(drgb, half3(0.0), half3(1.0)) * outA, outA);
    }

    float2 center = clamp(coord + offset, minC, maxC);
    half4 green = content.eval(center);
    if (green.a <= 0.001) return half4(0.0);
    half3 rgb = green.rgb / green.a;
    // Only split R/B channels when chromatic separation exceeds ~0.28px (smooth transition, saves subpixel fetches)
    if (offsetSq * localDisp * localDisp > 0.08) {
        half4 red = content.eval(clamp(coord + offset * (1.0 + localDisp), minC, maxC));
        half4 blue = content.eval(clamp(coord + offset * (1.0 - localDisp), minC, maxC));
        if (red.a > 0.001) rgb.r = red.r / red.a;
        if (blue.a > 0.001) rgb.b = blue.b / blue.a;
    }

    // 2-tap anisotropic tangential light stretching tightly confined to the curved glass lip.
    if (lip > 0.035) {
        float2 tangent = float2(-n.y, n.x) * (w * (0.68 + 0.45 * u));
        half4 s1 = content.eval(clamp(center + tangent, minC, maxC));
        half4 s2 = content.eval(clamp(center - tangent, minC, maxC));
        half4 scatter = (s1 + s2) * half(0.5);
        if (scatter.a > 0.001) {
            half3 srgb = scatter.rgb / scatter.a;
            rgb = mix(rgb, srgb, half(0.50 * lip));
            half scatterLuma = dot(srgb, half3(0.299, 0.587, 0.114));
            rgb += half3(scatterLuma * half(0.09 * lip * u));
        }
    }

    half luma = dot(rgb, half3(0.299, 0.587, 0.114));
    rgb = mix(half3(luma), rgb, half(chromaMult));
    half outA = green.a * edgeMask;
    return half4(clamp(rgb, half3(0.0), half3(1.0)) * outA, outA);
}
"""

private const val DROPLET_CONTENT_REFRACTION_AGSL = """
uniform shader content;
uniform float2 size;
uniform float4 dropletRect;
uniform float dropletAlpha;
uniform float refractionStrength;

float smootherstep(float x) {
    float t = clamp(x, 0.0, 1.0);
    return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
}

float sdRoundedRect(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - r;
}

float2 sdNormal(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + float2(r);
    float2 corner = max(q, float2(0.0));
    float len = length(corner);
    float2 axis = q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0);
    return sign(p) * (len > 0.001 ? corner / len : axis);
}

half4 main(float2 coord) {
    if (dropletAlpha <= 0.001 || dropletRect.z <= 1.0 || dropletRect.w <= 1.0) {
        return content.eval(coord);
    }
    float2 dp = coord - dropletRect.xy;
    float2 dHalf = dropletRect.zw;
    float dR = min(dHalf.x, dHalf.y);
    float dSd = sdRoundedRect(dp, dHalf, dR);
    if (dSd >= 2.0) {
        return content.eval(coord);
    }
    float inside = smootherstep(clamp((-dSd + 1.5) / 3.5, 0.0, 1.0)) * dropletAlpha;
    float dEdge = max(-dSd, 0.0);
    float bezel = clamp(dR * 0.24, 3.0, 9.5);
    float t = clamp(dEdge / bezel, 0.0, 1.0);
    float u = 1.0 - t;
    float2 dn = sdNormal(dp, dHalf, dR);

    // Restrained convex liquid glass magnification + crisp rim bend that shimmers icons/text without tearing adjacent icons
    float meniscus = u * u * (0.42 + 0.78 * u);
    float mag = 0.062 * refractionStrength * (1.0 - 0.35 * meniscus);
    float rimBend = meniscus * min(dR * 0.11, 3.8) * refractionStrength;
    float2 offset = (-dp * mag - dn * rimBend) * inside;

    float2 minC = float2(0.5);
    float2 maxC = max(size - minC, minC);
    float disp = 0.44 * (0.25 + 0.75 * meniscus) * inside * refractionStrength;
    half4 g = content.eval(clamp(coord + offset, minC, maxC));
    if (disp <= 0.004) return g;
    half4 r = content.eval(clamp(coord + offset * (1.0 + disp), minC, maxC));
    half4 b = content.eval(clamp(coord + offset * (1.0 - disp), minC, maxC));
    half a = max(g.a, max(r.a, b.a));
    return half4(r.r, g.g, b.b, a);
}
"""

internal val LocalGlassScale = compositionLocalOf<() -> Float> { { 1f } }

@RequiresApi(33)
private fun buildOpticalRenderEffect(
    shader: RuntimeShader,
    size: IntSize,
    cornerRadiusPx: Float,
    edgeRefractionWidthPx: Float,
    refractionAmountPx: Float,
    dispersion: Float,
    chromaMult: Float,
    touchPos: Offset,
    touchAlpha: Float,
    rippleProgress: Float,
    dropletRect: Rect,
    dropletAlpha: Float,
    lensScaleX: Float = 1f,
    lensScaleY: Float = 1f,
    preBlurPx: Float = 0f
): androidx.compose.ui.graphics.RenderEffect {
    shader.setFloatUniform("size", size.width.toFloat(), size.height.toFloat())
    shader.setFloatUniform("cornerRadius", cornerRadiusPx)
    shader.setFloatUniform("edgeRefractionWidth", edgeRefractionWidthPx)
    shader.setFloatUniform("refractionAmount", refractionAmountPx)
    shader.setFloatUniform("dispersion", dispersion)
    shader.setFloatUniform("chromaMult", chromaMult)
    shader.setFloatUniform("touchPos", touchPos.x, touchPos.y)
    shader.setFloatUniform("touchAlpha", touchAlpha)
    shader.setFloatUniform("rippleProgress", rippleProgress)
    shader.setFloatUniform("dropletRect", dropletRect.center.x, dropletRect.center.y, dropletRect.width / 2f, dropletRect.height / 2f)
    shader.setFloatUniform("dropletAlpha", dropletAlpha)
    shader.setFloatUniform("lensScale", lensScaleX, lensScaleY)
    val shaderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")
    val combined = if (preBlurPx > 0.5f) {
        val blurEffect = RenderEffect.createBlurEffect(preBlurPx, preBlurPx, android.graphics.Shader.TileMode.CLAMP)
        RenderEffect.createChainEffect(shaderEffect, blurEffect)
    } else {
        shaderEffect
    }
    return combined.asComposeRenderEffect()
}

/**
 * Applies Oolong-matched GPU optical lens refraction (API 33+) on top of an UNCLIPPED Haze backdrop,
 * then clips the final output cleanly to [clipShape] so transparent-black corner pixels are never sampled.
 *
 * [lensScaleX] / [lensScaleY] shrink the optical capsule purely on the GPU inside a fixed-size Haze layer
 * so scroll-time compaction causes ZERO layout re-measurement, ZERO recomposition, and ZERO Haze FBO reallocation.
 */
fun Modifier.liquidOpticalRefraction(
    cornerRadius: Dp,
    config: GlassConfig,
    clipShape: Shape = CircleShape,
    touchPos: Offset = Offset.Zero,
    touchAlpha: Float = 0f,
    rippleProgress: Float = 0f,
    dropletRect: Rect = Rect.Zero,
    dropletAlpha: Float = 0f,
    bezelWidth: Dp = 22.dp,
    maxDisplacement: Dp = 30.dp,
    dispersionScale: Float = 1f,
    preBlurPx: Float = 0f,
    haze: HazeState? = null,
    lensScaleX: (() -> Float)? = null,
    lensScaleY: (() -> Float)? = null,
    effectEnabled: (() -> Boolean)? = null
): Modifier = composed {
    if (Build.VERSION.SDK_INT < 33 || config.refraction <= 0.01f) {
        return@composed if (clipShape === RectangleShape) this else this.clip(clipShape)
    }
    val density = LocalDensity.current
    val dark = isDarkSurface()
    val defaultScale = LocalGlassScale.current
    val shader = remember { RuntimeShader(OOLONG_OPTICAL_GLASS_AGSL) }

    val cornerPx = with(density) { cornerRadius.toPx() }
    val bezelPx = with(density) { bezelWidth.toPx() } * 0.48f
    val amountPx = with(density) { maxDisplacement.toPx() } * config.refraction.coerceIn(0f, 1f) * 1.75f
    val disp = 0.045f * config.refraction.coerceIn(0f, 1f) * dispersionScale.coerceIn(0f, 8f)
    val chroma = if (dark) 1.12f else 1.18f
    val cache = remember(shader) { object {
        var w = -1
        var h = -1
        var corner = -1f
        var bezel = -1f
        var amount = -1f
        var disp = -1f
        var preBlur = -1f
        var tx = 0f
        var ty = 0f
        var ta = -1f
        var rp = -1f
        var dl = 0f
        var dt = 0f
        var dr = 0f
        var db = -1f
        var da = -1f
        var lsx = -1f
        var lsy = -1f
        var areaCount = -1
        var isDark = false
        var effect: androidx.compose.ui.graphics.RenderEffect? = null
        // Pre-cached scale-step RenderEffects so repeated scroll shrink/expand NEVER rebuilds SkImageFilter!
        val scaleEffectPool = LinkedHashMap<Int, androidx.compose.ui.graphics.RenderEffect>(24)
        var poolKeyW = -1
        var poolKeyH = -1
        var poolKeyCorner = -1f
        var poolKeyAmount = -1f
        var poolKeyDisp = -1f
        var poolKeyPreBlur = -1f
        var poolKeyDark = false
    } }

    this
        .then(if (clipShape === RectangleShape) Modifier else Modifier.clip(clipShape))
        .graphicsLayer {
            val mw = size.width.roundToInt()
            val mh = size.height.roundToInt()
            val isOn = effectEnabled?.invoke() ?: true
            if (isOn && mw > 2 && mh > 2) {
                val activeTouch = if (touchAlpha > 0.002f || (rippleProgress > 0.002f && rippleProgress < 0.998f)) touchPos else Offset.Zero
                val quantizedAlpha = if (touchAlpha > 0.002f) touchAlpha else 0f
                val quantizedRipple = if (rippleProgress > 0.002f && rippleProgress < 0.998f) rippleProgress else 0f
                val quantizedDropletAlpha = if (dropletAlpha > 0.002f) dropletAlpha else 0f
                val activeDroplet = if (quantizedDropletAlpha > 0f) dropletRect else Rect.Zero
                val rawSx = (lensScaleX ?: defaultScale)().coerceIn(0.25f, 1.5f)
                val rawSy = (lensScaleY ?: defaultScale)().coerceIn(0.25f, 1.5f)
                // 0.01f quantization (14 smooth steps for 0.86..1.00) + O(1) RenderEffect pool
                // eliminates per-frame SkImageFilter DAG rebuilds during scroll-time scaling!
                val sxBucket = (rawSx * 100f).roundToInt()
                val syBucket = (rawSy * 100f).roundToInt()
                val qSx = sxBucket / 100f
                val qSy = syBucket / 100f
                val staticOverlay = quantizedAlpha == 0f && quantizedRipple == 0f && quantizedDropletAlpha == 0f
                val areaCount = haze?.areas?.size ?: -1
                val areaChanged = cache.areaCount != areaCount
                if (staticOverlay &&
                    (cache.poolKeyW != mw || cache.poolKeyH != mh ||
                        cache.poolKeyCorner != cornerPx || cache.poolKeyAmount != amountPx ||
                        cache.poolKeyDisp != disp || cache.poolKeyPreBlur != preBlurPx ||
                        cache.poolKeyDark != dark)
                ) {
                    cache.scaleEffectPool.clear()
                    cache.poolKeyW = mw
                    cache.poolKeyH = mh
                    cache.poolKeyCorner = cornerPx
                    cache.poolKeyAmount = amountPx
                    cache.poolKeyDisp = disp
                    cache.poolKeyPreBlur = preBlurPx
                    cache.poolKeyDark = dark
                }
                if (cache.effect == null ||
                    areaChanged ||
                    cache.w != mw ||
                    cache.h != mh ||
                    cache.corner != cornerPx ||
                    cache.bezel != bezelPx ||
                    cache.amount != amountPx ||
                    cache.disp != disp ||
                    cache.preBlur != preBlurPx ||
                    cache.ta != quantizedAlpha ||
                    cache.tx != activeTouch.x ||
                    cache.ty != activeTouch.y ||
                    cache.rp != quantizedRipple ||
                    cache.da != quantizedDropletAlpha ||
                    cache.dl != activeDroplet.left ||
                    cache.dt != activeDroplet.top ||
                    cache.dr != activeDroplet.right ||
                    cache.db != activeDroplet.bottom ||
                    cache.lsx != qSx ||
                    cache.lsy != qSy ||
                    cache.isDark != dark
                ) {
                    cache.w = mw
                    cache.h = mh
                    cache.corner = cornerPx
                    cache.bezel = bezelPx
                    cache.amount = amountPx
                    cache.disp = disp
                    cache.preBlur = preBlurPx
                    cache.ta = quantizedAlpha
                    cache.tx = activeTouch.x
                    cache.ty = activeTouch.y
                    cache.rp = quantizedRipple
                    cache.da = quantizedDropletAlpha
                    cache.dl = activeDroplet.left
                    cache.dt = activeDroplet.top
                    cache.dr = activeDroplet.right
                    cache.db = activeDroplet.bottom
                    cache.lsx = qSx
                    cache.lsy = qSy
                    cache.areaCount = areaCount
                    cache.isDark = dark
                    val poolKey = (sxBucket shl 10) xor syBucket
                    val pooled = if (staticOverlay && !areaChanged) cache.scaleEffectPool[poolKey] else null
                    cache.effect = pooled ?: buildOpticalRenderEffect(
                        shader = shader,
                        size = IntSize(mw, mh),
                        cornerRadiusPx = cornerPx,
                        edgeRefractionWidthPx = bezelPx,
                        refractionAmountPx = amountPx,
                        dispersion = disp,
                        chromaMult = chroma,
                        touchPos = activeTouch,
                        touchAlpha = quantizedAlpha,
                        rippleProgress = quantizedRipple,
                        dropletRect = activeDroplet,
                        dropletAlpha = quantizedDropletAlpha,
                        lensScaleX = qSx,
                        lensScaleY = qSy,
                        preBlurPx = preBlurPx
                    ).also { created ->
                        if (staticOverlay) {
                            if (cache.scaleEffectPool.size >= 36) cache.scaleEffectPool.clear()
                            cache.scaleEffectPool[poolKey] = created
                        }
                    }
                }
                renderEffect = cache.effect
            } else {
                renderEffect = null
            }
        }
}

/**
 * Applies real-time Liquid Glass droplet refraction (convex magnification, rim curvature bending,
 * and prismatic dispersion) directly to foreground text and icons under a sliding glass thumb (API 33+).
 */
fun Modifier.liquidDropletContentRefraction(
    dropletRect: Rect,
    dropletAlpha: Float,
    config: GlassConfig = GlassConfig()
): Modifier = composed {
    if (Build.VERSION.SDK_INT < 33 || config.refraction <= 0.01f) return@composed this
    val shader = remember { RuntimeShader(DROPLET_CONTENT_REFRACTION_AGSL) }
    val strength = (0.55f + 0.95f * config.refraction.coerceIn(0f, 1f))
    val cache = remember(shader) { object {
        var w = -1
        var h = -1
        var dl = 0f
        var dt = 0f
        var dr = 0f
        var db = 0f
        var da = -1f
        var st = -1f
        var effect: androidx.compose.ui.graphics.RenderEffect? = null
    } }
    this.graphicsLayer {
        val mw = size.width.roundToInt()
        val mh = size.height.roundToInt()
        val qa = if (dropletAlpha > 0.01f) dropletAlpha.coerceIn(0f, 1f) else 0f
        if (mw > 2 && mh > 2 && qa > 0f && dropletRect.width > 2f && dropletRect.height > 2f) {
            if (cache.effect == null ||
                cache.w != mw || cache.h != mh ||
                cache.dl != dropletRect.left || cache.dt != dropletRect.top ||
                cache.dr != dropletRect.right || cache.db != dropletRect.bottom ||
                cache.da != qa || cache.st != strength
            ) {
                cache.w = mw
                cache.h = mh
                cache.dl = dropletRect.left
                cache.dt = dropletRect.top
                cache.dr = dropletRect.right
                cache.db = dropletRect.bottom
                cache.da = qa
                cache.st = strength
                shader.setFloatUniform("size", mw.toFloat(), mh.toFloat())
                shader.setFloatUniform("dropletRect", dropletRect.center.x, dropletRect.center.y, dropletRect.width / 2f, dropletRect.height / 2f)
                shader.setFloatUniform("dropletAlpha", qa)
                shader.setFloatUniform("refractionStrength", strength)
                cache.effect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
            }
            renderEffect = cache.effect
        } else {
            renderEffect = null
        }
    }
}

/** Crystal Oolong Liquid Glass HazeStyle: light blur + high transparency + Android dynamic tint. */
@Composable
fun liquidGlassStyle(config: GlassConfig = LocalGlassConfig.current): HazeStyle {
    val base = MaterialTheme.colorScheme.surface
    val tintAlpha = (1f - config.transparency).coerceIn(0.04f, 0.80f)
    val fallbackAlpha = (tintAlpha + 0.56f).coerceAtMost(0.92f)
    return HazeStyle(
        backgroundColor = base,
        tint = HazeTint(base.copy(alpha = tintAlpha)),
        blurRadius = config.blurDp.coerceIn(2f, 32f).dp,
        noiseFactor = 0f,
        fallbackTint = HazeTint(base.copy(alpha = fallbackAlpha))
    )
}

/** Oolong top edge soft progressive blur (dissolves scrolled feed smoothly behind floating top pills). */
@Composable
fun oolongEdgeBlurStyle(): HazeStyle {
    val base = MaterialTheme.colorScheme.surface
    return HazeStyle(
        backgroundColor = base,
        tint = HazeTint(base.copy(alpha = 0.14f)),
        blurRadius = 18.dp,
        noiseFactor = 0f,
        fallbackTint = HazeTint(base.copy(alpha = 0.72f))
    )
}

/** Ultra-fast fixed-radius gesture backdrop blur veil style (used at 0.25x inputScale and faded via alpha). */
@Composable
fun gestureVeilHazeStyle(): HazeStyle {
    val base = MaterialTheme.colorScheme.background
    return HazeStyle(
        backgroundColor = base,
        tint = HazeTint(base.copy(alpha = 0.08f)),
        blurRadius = 16.dp,
        noiseFactor = 0f,
        fallbackTint = HazeTint(base.copy(alpha = 0.55f))
    )
}

/** Uniform, seamless translucent frosted container color for ModalBottomSheets (zero top-band seam). */
@Composable
fun liquidSheetContainerColor(): Color {
    val dark = isDarkSurface()
    val config = LocalGlassConfig.current
    val base = MaterialTheme.colorScheme.surfaceContainerLow
    val alpha = if (isLiquidStyle()) {
        val baseAlpha = if (dark) 0.90f else 0.94f
        (baseAlpha - config.transparency * 0.14f).coerceIn(0.76f, 0.92f)
    } else {
        0.97f
    }
    return base.copy(alpha = alpha)
}

/** Light, airy scrim behind translucent sheets so the blurred page remains softly visible. */
@Composable
fun liquidSheetScrimColor(): Color = Color.Black.copy(alpha = if (isDarkSurface()) 0.36f else 0.22f)

/** Unified Apple / Oolong sheet header: crisp title on left, optional actions + circular close button on right. */
@Composable
fun OolongSheetHeader(
    title: String,
    subtitle: String? = null,
    onClose: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 16.dp, top = 20.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                actions()
                LiquidGlassCircleButton(onClick = onClose, size = 34.dp) {
                    InterfaceIcon(Icons.Rounded.Close, "关闭", Modifier.size(18.dp))
                }
            }
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
        )
    }
}

/** Subtle neutral card border (no bright highlight glare). */
@Composable
fun liquidCardBorder(): BorderStroke {
    val dark = isDarkSurface()
    return BorderStroke(
        width = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (dark) 0.24f else 0.36f)
    )
}

/** Dynamic-color tinted crystal active pill inside Liquid Glass capsules (honors Android 12+ wallpaper colors). */
@Composable
internal fun crystalActivePillColor(): Color {
    val dark = isDarkSurface()
    return if (dark) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    }
}

/** Dynamic-color accent for selected labels/icons inside Liquid Glass capsules. */
@Composable
private fun crystalActiveContentColor(): Color {
    val dark = isDarkSurface()
    return if (dark) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
}

/** Tracks touch location, press state, and optical ripple for Apple Liquid Glass gel physics. */
@Stable
class LiquidTouchState {
    var position by mutableStateOf(Offset.Zero)
    var pressed by mutableStateOf(false)
    var size by mutableStateOf(IntSize.Zero)
    var rippleToken by mutableIntStateOf(0)
    var rippleProgress by mutableFloatStateOf(0f)
}

@Composable
fun rememberLiquidTouchState(): LiquidTouchState = remember { LiquidTouchState() }

/**
 * Apple iOS 26 Liquid Glass tactile gel physics:
 * - Replaces rigid 3D card tilt with organic droplet swell (~1.09x), subtle magnetic pull toward
 *   the fingertip, volume-preserving directional squish, and bouncy gelatinous spring rebound.
 * - Drives an expanding optical ripple wave across the AGSL glass shader on each press.
 */
fun Modifier.liquidTouchDeform(
    state: LiquidTouchState,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") maxTiltDeg: Float = 8.5f,
    maxShiftDp: Dp = 1.8.dp
): Modifier = composed {
    val density = LocalDensity.current
    val maxShiftPx = with(density) { maxShiftDp.toPx() }
    val progressState = animateFloatAsState(
        targetValue = if (enabled && state.pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 480f),
        label = "liquid touch swell"
    )
    LaunchedEffect(state.rippleToken) {
        if (state.rippleToken == 0) return@LaunchedEffect
        val anim = Animatable(0f)
        anim.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) {
            state.rippleProgress = value
        }
        state.rippleProgress = 0f
    }
    this
        .onSizeChanged { state.size = it }
        .pointerInput(state, enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                state.position = down.position
                state.pressed = true
                state.rippleToken++
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        state.position = change.position
                        if (!change.pressed) break
                    }
                } finally {
                    state.pressed = false
                }
            }
        }
        .graphicsLayer {
            val p = progressState.value
            if (abs(p) > 0.001f && size.width > 1f && size.height > 1f) {
                val nx = ((state.position.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                val ny = ((state.position.y / size.height) * 2f - 1f).coerceIn(-1f, 1f)
                // Gentle magnetic attraction toward the fingertip without rigid 3D card tilt
                translationX = nx * maxShiftPx * p
                translationY = ny * maxShiftPx * p
                // Organic liquid-droplet gel swell + slight directional stretch along pointer eccentricity
                val swell = 0.055f * p
                val stretchX = (abs(nx) - abs(ny)) * 0.016f * p
                scaleX = (1f + swell + stretchX).coerceAtLeast(0.85f)
                scaleY = (1f + swell - stretchX).coerceAtLeast(0.85f)
            }
        }
}

/**
 * Oolong-style progressive top-edge blur backdrop (`ScrollEdgeFade`).
 * Blurs the status bar + top region softly and feathers seamlessly to transparent into the feed.
 */
@Composable
fun LiquidTopBarGlass(
    haze: HazeState,
    captureHeight: Dp,
    visibleHeightPx: () -> Float,
    opacity: () -> Float,
    modifier: Modifier = Modifier
) {
    val brushCache = remember { object {
        var lastQ = -1
        var lastH = -1f
        var brush: Brush? = null
    } }
    Box(
        modifier
            .fillMaxWidth()
            .height(captureHeight)
            .graphicsLayer {
                alpha = opacity()
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                val h = size.height.coerceAtLeast(1f)
                // Keep fadeEnd well above the bottom capture boundary so the 18dp Gaussian kernel
                // never touches Haze's clamped bottom edge (eliminating phone boundary flicker!).
                val bottom = visibleHeightPx().coerceIn(0f, h)
                if (bottom > 0.5f) {
                    drawContent()
                    val rawEnd = (bottom / h).coerceIn(0.02f, 1f)
                    val q = (rawEnd * 400f).roundToInt()
                    val maskBrush = if (brushCache.brush != null && brushCache.lastQ == q && brushCache.lastH == h) {
                        brushCache.brush!!
                    } else {
                        val endFrac = (q / 400f).coerceIn(0.02f, 1f)
                        Brush.verticalGradient(
                            0f to Color.Black,
                            (endFrac * 0.36f) to Color.Black.copy(alpha = 0.92f),
                            (endFrac * 0.62f) to Color.Black.copy(alpha = 0.52f),
                            (endFrac * 0.84f) to Color.Black.copy(alpha = 0.14f),
                            endFrac to Color.Transparent,
                            1f to Color.Transparent
                        ).also {
                            brushCache.lastQ = q
                            brushCache.lastH = h
                            brushCache.brush = it
                        }
                    }
                    drawRect(brush = maskBrush, blendMode = BlendMode.DstIn)
                }
            }
            .hazeEffect(haze, oolongEdgeBlurStyle()) { inputScale = HazeInputScale.Fixed(0.32f) }
    )
}

/**
 * Permanent Oolong-style bottom-edge progressive blur behind the floating bottom bar.
 * Softly feathers upward into the feed and scales smoothly when scrolling.
 */
@Composable
fun LiquidBottomEdgeGlass(
    haze: HazeState,
    height: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.48f to Color.Black,
                        1f to Color.Black
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
            .hazeEffect(haze, oolongEdgeBlurStyle()) { inputScale = HazeInputScale.Fixed(0.25f) }
    )
}

/**
 * Reusable floating Oolong crystal Liquid Glass top bar for higher-level pages
 * (Library, WatchLater, AccountLibrary, AuthorScreen, DynamicDetail).
 * Renders progressive edge blur + refracting circular back pill + centered glass title pill.
 */
@Composable
fun OolongFloatingOverlayTopBar(
    title: String,
    haze: HazeState,
    onBack: () -> Unit,
    backDescription: String = "返回",
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val statusHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val density = LocalDensity.current
    // Slightly longer than the phone status bar, with a +28dp hidden capture cushion to prevent edge flicker
    val visibleBlurHeight = statusHeight + 18.dp
    val captureBlurHeight = visibleBlurHeight + 28.dp
    Box(modifier.fillMaxWidth()) {
        if (LocalTopEdgeBlur.current) {
            if (isLiquidStyle()) {
                LiquidTopBarGlass(
                    haze = haze,
                    captureHeight = captureBlurHeight,
                    visibleHeightPx = { with(density) { visibleBlurHeight.toPx() } },
                    opacity = { 1f },
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            } else {
                TopBarGlass(
                    haze = haze,
                    captureHeight = visibleBlurHeight,
                    visibleHeightPx = { with(density) { visibleBlurHeight.toPx() } },
                    opacity = { 1f },
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(64.dp)
                .padding(horizontal = 16.dp)
        ) {
            LiquidGlassCircleButton(
                onClick = onBack,
                haze = haze,
                size = 42.dp,
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                InterfaceIcon(Icons.AutoMirrored.Rounded.ArrowBack, backDescription, Modifier.size(20.dp))
            }
            OolongTopGlassTitlePill(
                title = title,
                haze = haze,
                modifier = Modifier.align(Alignment.Center)
            )
            if (trailing != null) {
                Box(Modifier.align(Alignment.CenterEnd)) { trailing() }
            }
        }
    }
}

/**
 * Measures [backdrop] at the real scaled layout size so `hazeEffect` and AGSL refraction sample
 * 1:1 screen coordinates without ancestor `graphicsLayer` scale drift, while scaling [content]
 * visually from its unscaled size with zero recomposition.
 *
 * Pass base size modifiers (e.g. `size`, `width`, `height`) via [contentModifier], NOT [modifier],
 * so the outer layout can shrink to `(baseWidth * scale, baseHeight * scale)`.
 */
@Composable
internal fun ScaledGlassLayout(
    scale: () -> Float,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
    backdrop: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val useShaderMask = Build.VERSION.SDK_INT >= 33 && isLiquidStyle() && LocalGlassConfig.current.refraction > 0.01f
    val clipPathCache = remember { Path() }
    Layout(
        modifier = modifier,
        content = {
            CompositionLocalProvider(LocalGlassScale provides scale) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (!useShaderMask) {
                                Modifier.drawWithContent {
                                    val s = scale().coerceIn(0.25f, 1.5f)
                                    if (s >= 0.998f) {
                                        drawContent()
                                    } else {
                                        val w = size.width * s
                                        val h = size.height * s
                                        val dx = (size.width - w) * 0.5f
                                        val dy = (size.height - h) * 0.5f
                                        val r = minOf(w, h) * 0.5f
                                        clipPathCache.reset()
                                        clipPathCache.addRoundRect(
                                            RoundRect(dx, dy, dx + w, dy + h, CornerRadius(r, r))
                                        )
                                        clipPath(clipPathCache) { this@drawWithContent.drawContent() }
                                    }
                                }
                            } else Modifier
                        )
                ) {
                    backdrop()
                }
            }
            Box(
                modifier = contentModifier.graphicsLayer {
                    val s = scale().coerceIn(0.25f, 1.5f)
                    scaleX = s
                    scaleY = s
                },
                contentAlignment = Alignment.Center
            ) {
                content()
            }
        }
    ) { measurables, constraints ->
        // Keep backdrop & container at FIXED unscaled (baseW, baseH) so scroll-time scaling causes
        // ZERO layout re-measurement, ZERO recomposition, ZERO Haze FBO reallocation, and 100% 1:1 alignment!
        val contentPlaceable = measurables[1].measure(constraints.copy(minWidth = 0, minHeight = 0))
        val baseW = contentPlaceable.width.coerceAtLeast(1)
        val baseH = contentPlaceable.height.coerceAtLeast(1)
        val bgPlaceable = measurables[0].measure(Constraints.fixed(baseW, baseH))
        layout(baseW, baseH) {
            bgPlaceable.place(0, 0)
            contentPlaceable.place(0, 0)
        }
    }
}

/**
 * Oolong-style floating top-center Liquid Glass Segmented Capsule (e.g. "推荐 | 热门").
 * Crystal optical refraction (ZERO thin rim stroke), soft inner translucent pill, finger drag & tap.
 */
/**
 * Independent unclipped Liquid Glass lens layer for sliding droplets on floating tab bars and
 * segmented capsules. Placed via a zero-size unconstrained [Layout] at fixed expanded bounds so:
 * - Overhanging left/right/top/bottom edges outside the parent bar still sample & refract real Haze backdrop.
 * - Always mounted (faded via GPU alpha) to prevent tablet Haze mount/unmount flicker.
 * - Fixed Haze buffer size + GPU [lensScaleX]/[lensScaleY] -> zero FBO reallocation while dragging.
 */
/**
 * Single unified sliding droplet for floating tab bars and segmented capsules:
 * - Renders BOTH the extra unclipped Liquid Glass lens (`hazeEffect` + `liquidOpticalRefraction`)
 *   AND the accent-color tint mask (`pillFill` + sheen) inside ONE shared `Layout` using the
 *   EXACT same quantized `(qSx, qSy)` rounded-capsule geometry (`r = min(hw, hh)`), eliminating
 *   any shape, rounding, or lean misalignment between the tint mask and the Liquid Glass!
 * - When idle (`glassAlpha <= 0.004f`), skips `hazeEffect` drawing AND sets `renderEffect = null`
 *   so feed scrolling pays ZERO extra Haze/shader cost while keeping `HazeEffectNode` attached
 *   (zero mount flicker on touch-down).
 */
@Composable
internal fun UnifiedSlidingDroplet(
    haze: HazeState?,
    config: GlassConfig,
    baseWidth: Dp,
    baseHeight: Dp,
    offsetXPx: () -> Float,
    scaleX: () -> Float,
    scaleY: () -> Float,
    glassAlpha: () -> Float,
    sheenAlpha: () -> Float = { 0f },
    pillFill: Color,
    darkSurface: Boolean,
    pressedFlash: Boolean = false,
    flashTouchPoint: Offset = Offset.Unspecified,
    flashCancel: Boolean = false,
    maxScaleX: Float = 1.24f,
    maxScaleY: Float = 1.32f,
    modifier: Modifier = Modifier
) {
    val liquid = isLiquidStyle()
    val dropletConfig = remember(config) {
        config.copy(
            transparency = (config.transparency + 0.14f).coerceAtMost(0.92f),
            blurDp = (config.blurDp * 0.75f).coerceAtLeast(2f),
            refraction = (config.refraction * 1.15f).coerceAtMost(1f)
        )
    }
    val boxW = baseWidth * maxScaleX
    val boxH = baseHeight * maxScaleY
    val gpuScaleX: () -> Float = { (scaleX() / maxScaleX).coerceIn(0.35f, 1f) }
    val gpuScaleY: () -> Float = { (scaleY() / maxScaleY).coerceIn(0.35f, 1f) }
    Layout(
        modifier = modifier,
        content = {
            Box(Modifier.fillMaxSize()) {
                if (liquid && haze != null) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                this.alpha = glassAlpha().coerceIn(0f, 1f)
                            }
                            .drawWithContent {
                                if (glassAlpha() > 0.004f) drawContent()
                            }
                            .liquidOpticalRefraction(
                                cornerRadius = maxOf(boxW, boxH),
                                config = dropletConfig,
                                clipShape = RectangleShape,
                                bezelWidth = 20.dp,
                                maxDisplacement = 34.dp,
                                dispersionScale = 5.2f,
                                lensScaleX = gpuScaleX,
                                lensScaleY = gpuScaleY,
                                effectEnabled = { glassAlpha() > 0.004f }
                            )
                            .hazeEffect(haze, liquidGlassStyle(dropletConfig)) {
                                inputScale = HazeInputScale.Fixed(0.38f)
                            }
                    )
                }
                Box(
                    Modifier
                        .matchParentSize()
                        .drawBehind {
                            val rawSx = gpuScaleX().coerceIn(0.25f, 1.5f)
                            val rawSy = gpuScaleY().coerceIn(0.25f, 1.5f)
                            val qSx = (rawSx * 100f).roundToInt() / 100f
                            val qSy = (rawSy * 100f).roundToInt() / 100f
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val hw = cx * qSx
                            val hh = cy * qSy
                            val r = minOf(hw, hh)
                            val topLeft = Offset(cx - hw, cy - hh)
                            val rectSize = Size(hw * 2f, hh * 2f)
                            val corner = CornerRadius(r, r)
                            val ga = if (liquid && haze != null) glassAlpha().coerceIn(0f, 1f) else 0f
                            val fillAlpha = pillFill.alpha * (1f - 0.42f * ga)
                            if (fillAlpha > 0.002f) {
                                drawRoundRect(
                                    color = pillFill.copy(alpha = fillAlpha),
                                    topLeft = topLeft,
                                    size = rectSize,
                                    cornerRadius = corner
                                )
                            }
                            val sa = if (liquid) sheenAlpha().coerceIn(0f, 1f) else 0f
                            if (sa > 0.01f) {
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        0.0f to Color.White.copy(alpha = (if (darkSurface) 0.22f else 0.46f) * sa),
                                        0.45f to Color.White.copy(alpha = (if (darkSurface) 0.05f else 0.12f) * sa),
                                        1.0f to Color.White.copy(alpha = (if (darkSurface) 0.12f else 0.26f) * sa),
                                        startY = topLeft.y,
                                        endY = topLeft.y + rectSize.height
                                    ),
                                    topLeft = topLeft,
                                    size = rectSize,
                                    cornerRadius = corner
                                )
                            }
                        }
                        .liquidGlassTouchFlash(
                            pressed = pressedFlash,
                            shape = CircleShape,
                            glowStrength = 1.05f,
                            touchPoint = flashTouchPoint,
                            cancel = flashCancel
                        )
                )
            }
        }
    ) { measurables, _ ->
        val wPx = boxW.roundToPx().coerceAtLeast(1)
        val hPx = boxH.roundToPx().coerceAtLeast(1)
        val placeable = measurables[0].measure(Constraints.fixed(wPx, hPx))
        layout(0, 0) {
            val baseWPx = baseWidth.toPx()
            val baseHPx = baseHeight.toPx()
            val x = ((baseWPx - wPx) * 0.5f + offsetXPx()).roundToInt()
            val y = ((baseHPx - hPx) * 0.5f).roundToInt()
            placeable.place(x, y)
        }
    }
}

/**
 * Refined Apple-style continuous superellipse capsule for enlarged dragging Liquid Glass droplets:
 * avoids both the pinched/pointy tips of a pure ellipse and the harsh flat cut of a clipped stadium,
 * keeping corners gently restrained and visually cohesive.
 */
private val LiquidDropletPillShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return@GenericShape
    val a = w * 0.5f
    val b = h * 0.5f
    val cx = a
    val cy = b
    // Lamé superellipse exponent: 3.1 gives soft restrained shoulders with broad, non-pointy ends
    val invExp = 2.0 / 3.1
    val steps = 64
    for (i in 0..steps) {
        val theta = (2.0 * Math.PI * i) / steps
        val cosT = kotlin.math.cos(theta)
        val sinT = kotlin.math.sin(theta)
        val x = cx + a * kotlin.math.sign(cosT).toFloat() * kotlin.math.abs(cosT).pow(invExp).toFloat()
        val y = cy + b * kotlin.math.sign(sinT).toFloat() * kotlin.math.abs(sinT).pow(invExp).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/**
 * Continuous finger-anchored specular highlight for a Liquid Glass droplet while being pressed/dragged:
 * centers its soft luminous pool on the real pointer position inside the droplet + subtle lens rim sheen.
 */
private fun Modifier.liquidDropletDragSheen(
    activeFraction: Float,
    shape: Shape,
    dark: Boolean,
    touchPoint: Offset = Offset.Unspecified
): Modifier = this.drawWithContent {
    drawContent()
    val p = activeFraction.coerceIn(0f, 1f)
    if (p > 0.01f) {
        val outline = shape.createOutline(size, layoutDirection, this)
        val glowCenter = if (touchPoint != Offset.Unspecified && touchPoint.x.isFinite() && touchPoint.y.isFinite()) {
            Offset(
                touchPoint.x.coerceIn(0f, size.width.coerceAtLeast(1f)),
                touchPoint.y.coerceIn(0f, size.height.coerceAtLeast(1f))
            )
        } else {
            Offset(size.width * 0.5f, size.height * 0.28f)
        }
        val radius = (size.maxDimension * 0.62f).coerceAtLeast(1f)
        drawOutline(
            outline = outline,
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = (if (dark) 0.30f else 0.50f) * p),
                    Color.White.copy(alpha = (if (dark) 0.11f else 0.20f) * p),
                    Color.Transparent
                ),
                center = glowCenter,
                radius = radius
            )
        )
        drawOutline(
            outline = outline,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = (if (dark) 0.22f else 0.44f) * p),
                    Color.Transparent,
                    Color.Transparent,
                    Color.White.copy(alpha = (if (dark) 0.14f else 0.26f) * p)
                )
            ),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.0.dp.toPx())
        )
    }
}

@Composable
fun OolongTopGlassSegmentedCapsule(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    haze: HazeState?,
    modifier: Modifier = Modifier,
    width: Dp = (options.size * 84).dp.coerceIn(148.dp, 260.dp),
    height: Dp = 46.dp,
    fontSize: androidx.compose.ui.unit.TextUnit = 15.sp,
    scale: () -> Float = { 1f }
) {
    if (options.isEmpty()) return
    val config = LocalGlassConfig.current
    val liquid = isLiquidStyle()
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val density = LocalDensity.current
    val capsuleShape = CircleShape
    val safeSelected = selectedIndex.coerceIn(0, options.lastIndex)
    val pillFill = crystalActivePillColor()

    var capsuleSize by remember { mutableStateOf(IntSize.Zero) }
    var scrubbing by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(safeSelected.toFloat()) }
    var scrubVelocity by remember { mutableFloatStateOf(0f) }
    var touchPos by remember { mutableStateOf(Offset.Zero) }
    var hovered by remember { mutableIntStateOf(safeSelected) }
    var pendingSelected by remember { mutableStateOf<Int?>(null) }
    var rippleToken by remember { mutableIntStateOf(0) }
    var rippleProgress by remember { mutableFloatStateOf(0f) }
    val currentSelected by rememberUpdatedState(safeSelected)
    val currentOnSelect by rememberUpdatedState(onSelect)

    LaunchedEffect(safeSelected) { pendingSelected = null }
    LaunchedEffect(pendingSelected) {
        if (pendingSelected != null) {
            kotlinx.coroutines.delay(450)
            pendingSelected = null
        }
    }
    val effectiveSelected = (pendingSelected ?: safeSelected).coerceIn(0, options.lastIndex)

    LaunchedEffect(rippleToken) {
        if (rippleToken == 0) return@LaunchedEffect
        val anim = Animatable(0f)
        anim.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) { rippleProgress = value }
        rippleProgress = 0f
    }

    val touchGlow by animateFloatAsState(if (scrubbing) 1f else 0f, spring(dampingRatio = 0.58f, stiffness = 420f), label = "top capsule glow")
    val opticalGlow by animateFloatAsState(if (scrubbing) 1f else 0f, spring(dampingRatio = 1f, stiffness = 440f), label = "top capsule optical glow")
    LaunchedEffect(scrubbing) {
        if (scrubbing) {
            AppleHaptics.tick(view)
            while (scrubbing) {
                withFrameNanos { }
                scrubVelocity *= 0.84f
                if (abs(scrubVelocity) < 0.015f) scrubVelocity = 0f
            }
        }
    }
    // Inertial liquid deformation: fast dragging elongates horizontally & squishes vertically,
    // leans with momentum, and rebounds with an organic elastic jello settle on stop/release.
    val inertiaStretch by animateFloatAsState(
        targetValue = if (scrubbing) (abs(scrubVelocity) * 0.14f).coerceIn(0f, 0.24f) else 0f,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = 320f),
        label = "top droplet inertia stretch"
    )
    val inertiaLean by animateFloatAsState(
        targetValue = if (scrubbing) (scrubVelocity * 4.4f).coerceIn(-9.5f, 9.5f) else 0f,
        animationSpec = spring(dampingRatio = 0.46f, stiffness = 300f),
        label = "top droplet inertia lean"
    )
    // Restrained, balanced droplet expansion that gently exceeds all four sides (top/bottom/left/right) of its host capsule
    val segScaleX = (1f + 0.13f * touchGlow + inertiaStretch).coerceAtLeast(0.84f)
    val segScaleY = (1f + 0.22f * touchGlow - inertiaStretch * 0.42f).coerceAtLeast(0.82f)
    val animatedIndex by animateFloatAsState(
        targetValue = if (scrubbing) scrubPosition else effectiveSelected.toFloat(),
        animationSpec = if (scrubbing) spring(dampingRatio = 0.88f, stiffness = 860f) else spring(dampingRatio = 0.82f, stiffness = 460f),
        label = "top capsule index"
    )
    val activeContentColor = crystalActiveContentColor()

    val dropletRect = remember(capsuleSize, height, animatedIndex, options.size, segScaleX, segScaleY) {
        if (capsuleSize.width <= 2 || capsuleSize.height <= 2 || options.isEmpty()) Rect.Zero
        else {
            val padPx = capsuleSize.height * (4.dp / height)
            val innerW = (capsuleSize.width - padPx * 2f).coerceAtLeast(1f)
            val segW = innerW / options.size
            val cx = padPx + (animatedIndex + 0.5f) * segW
            val cy = capsuleSize.height * 0.5f
            val hw = (segW * 0.5f * segScaleX).coerceAtLeast(1f)
            val hh = ((capsuleSize.height - padPx * 2f) * 0.5f * segScaleY).coerceAtLeast(1f)
            Rect(cx - hw, cy - hh, cx + hw, cy + hh)
        }
    }

    ScaledGlassLayout(
        scale = scale,
        modifier = modifier
            .graphicsLayer {
                val p = touchGlow
                if (abs(p) > 0.001f && size.width > 1f && size.height > 1f) {
                    val nx = ((touchPos.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                    // Subtle restrained inertial follow + gentle gel swell
                    translationX = nx * 1.2.dp.toPx() * p
                    scaleX = 1f + 0.014f * p
                    scaleY = 1f + 0.012f * p
                }
            }
            .onSizeChanged { capsuleSize = it }
            .pointerInput(options.size) {
                val count = options.size
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = capsuleSize.width.toFloat().coerceAtLeast(1f)
                    var target = ((down.position.x / w) * count).toInt().coerceIn(0, count - 1)
                    scrubbing = true
                    isDragging = false
                    rippleToken++
                    touchPos = down.position
                    var lastX = down.position.x
                    scrubVelocity = 0f
                    scrubPosition = ((down.position.x / w) * count - 0.5f).coerceIn(-0.05f, (count - 1).toFloat() + 0.05f)
                    hovered = target
                    var dragged = false
                    try {
                        var cancelled = false
                        var released = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                dragged = true
                                isDragging = true
                            }
                            if (!change.pressed) {
                                released = change.position.y in -capsuleSize.height * 1.4f..capsuleSize.height * 2.4f
                                change.consume()
                                break
                            }
                            val dxStep = change.position.x - lastX
                            lastX = change.position.x
                            scrubVelocity = scrubVelocity * 0.55f + (dxStep / (w / count).coerceAtLeast(1f)) * 4.2f
                            touchPos = change.position
                            scrubPosition = ((change.position.x / w) * count - 0.5f).coerceIn(-0.05f, (count - 1).toFloat() + 0.05f)
                            val next = ((change.position.x / w) * count).toInt().coerceIn(0, count - 1)
                            if (next != target) {
                                target = next
                                hovered = next
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            if (dragged) change.consume()
                            if (change.position.y < -capsuleSize.height * 1.4f || change.position.y > capsuleSize.height * 2.4f) cancelled = true
                        }
                        if (released && !cancelled && target != currentSelected) {
                            pendingSelected = target
                            if (!dragged) AppleHaptics.tick(view)
                            currentOnSelect(target)
                        }
                    } finally {
                        scrubVelocity = 0f
                        isDragging = false
                        scrubbing = false
                    }
                }
            },
        contentModifier = Modifier.height(height).width(width),
        backdrop = {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        when {
                            haze == null -> Modifier.clip(capsuleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.84f))
                            liquid -> Modifier
                                .liquidOpticalRefraction(
                                    cornerRadius = height / 2,
                                    config = config,
                                    clipShape = capsuleShape,
                                    touchPos = touchPos,
                                    touchAlpha = opticalGlow,
                                    rippleProgress = rippleProgress,
                                    dropletRect = dropletRect,
                                    dropletAlpha = 0.22f + 0.78f * opticalGlow,
                                    bezelWidth = 20.dp,
                                    maxDisplacement = 28.dp,
                                    haze = haze
                                )
                                .hazeEffect(haze, liquidGlassStyle(config)) { inputScale = HazeInputScale.Fixed(0.38f) }
                                .liquidGlassRimHighlight(capsuleShape, width = 0.85.dp, intensity = 1.0f)
                            else -> Modifier.clip(capsuleShape).hazeEffect(haze, glassStyle()) { inputScale = HazeInputScale.Fixed(0.38f) }
                        }
                    )
            )
        }
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(4.dp)) {
            val segWidth = maxWidth / options.size
            val dropletShape = if (touchGlow > 0.04f) LiquidDropletPillShape else CircleShape
            val darkSurface = isDarkSurface()
            val dropletTouchLocal = remember(touchPos, capsuleSize, animatedIndex, options.size) {
                if (capsuleSize.width <= 2 || capsuleSize.height <= 2 || touchPos == Offset.Zero) Offset.Unspecified
                else {
                    val padPx = with(density) { 4.dp.toPx() }
                    val innerW = (capsuleSize.width - padPx * 2f).coerceAtLeast(1f)
                    val segW = innerW / options.size
                    val innerH = (capsuleSize.height - padPx * 2f).coerceAtLeast(1f)
                    Offset(
                        (touchPos.x - padPx - animatedIndex * segW).coerceIn(0f, segW),
                        (touchPos.y - padPx).coerceIn(0f, innerH)
                    )
                }
            }
            val slidingMotion = abs(animatedIndex - effectiveSelected.toFloat()).coerceIn(0f, 1f)
            val segDropletGlassAlpha = maxOf(touchGlow, (slidingMotion * 2.2f).coerceIn(0f, 1f))
            UnifiedSlidingDroplet(
                haze = haze,
                config = config,
                baseWidth = segWidth,
                baseHeight = maxHeight,
                offsetXPx = { with(density) { animatedIndex * segWidth.toPx() - inertiaLean * 0.48.dp.toPx() } },
                scaleX = { segScaleX },
                scaleY = { segScaleY },
                glassAlpha = { segDropletGlassAlpha },
                sheenAlpha = { touchGlow },
                pillFill = pillFill,
                darkSurface = darkSurface,
                pressedFlash = scrubbing && !isDragging,
                flashTouchPoint = dropletTouchLocal,
                flashCancel = isDragging
            )
            val textRefractAlpha = if (liquid) segDropletGlassAlpha else 0f
            val localTextDroplet = with(density) {
                val segW = segWidth.toPx()
                val innerH = maxHeight.toPx()
                val cx = (animatedIndex + 0.5f) * segW - inertiaLean * 0.48.dp.toPx()
                val cy = innerH * 0.5f
                val hw = (segW * 0.5f * segScaleX).coerceAtLeast(1f)
                val hh = (innerH * 0.5f * segScaleY).coerceAtLeast(1f)
                Rect(cx - hw, cy - hh, cx + hw, cy + hh)
            }
            Row(
                Modifier
                    .fillMaxSize()
                    .liquidDropletContentRefraction(
                        dropletRect = localTextDroplet,
                        dropletAlpha = textRefractAlpha,
                        config = config
                    )
            ) {
                options.forEachIndexed { idx, label ->
                    val active = if (scrubbing) hovered == idx else effectiveSelected == idx
                    val labelScale by animateFloatAsState(
                        targetValue = if (active && scrubbing) 1.05f else if (active) 1.015f else 1f,
                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 480f),
                        label = "top seg scale"
                    )
                    val textColor by animateColorAsState(
                        if (active) activeContentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        tween(150),
                        label = "top seg color"
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .graphicsLayer { scaleX = labelScale; scaleY = labelScale }
                            .semantics {
                                selected = safeSelected == idx
                                contentDescription = label
                                if (liquid) {
                                    role = Role.Tab
                                    onClick {
                                        currentOnSelect(idx)
                                        true
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        InterfaceLabel(
                            label,
                            fontSize = fontSize,
                            color = textColor,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            hdr = active && LocalInterfaceHdr.current
                        )
                    }
                }
            }
        }
    }
}

/** Oolong-style single floating crystal glass title pill (for Dynamic / Live / Search results). */
@Composable
fun OolongTopGlassTitlePill(
    title: String,
    haze: HazeState,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    scale: () -> Float = { 1f }
) {
    val config = LocalGlassConfig.current
    val liquid = isLiquidStyle()
    val interactionSource = remember { MutableInteractionSource() }
    val touch = rememberLiquidTouchState()
    val pressure by animateFloatAsState(if (touch.pressed) 1f else 0f, label = "title pressure")
    ScaledGlassLayout(
        scale = scale,
        modifier = modifier
            .then(when {
                onClick == null -> Modifier
                liquid -> Modifier.liquidTouchDeform(touch)
                else -> Modifier.pressScale(interactionSource, 0.94f)
            })
            .then(
                if (onClick != null) Modifier.clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                else Modifier
            ),
        contentModifier = Modifier.height(46.dp).widthIn(min = 104.dp, max = 230.dp),
        backdrop = {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (liquid) {
                            Modifier
                                .liquidOpticalRefraction(
                                    cornerRadius = 23.dp,
                                    touchPos = touch.position,
                                    touchAlpha = pressure,
                                    rippleProgress = touch.rippleProgress,
                                    config = config,
                                    clipShape = CircleShape,
                                    bezelWidth = 20.dp,
                                    maxDisplacement = 28.dp,
                                    haze = haze
                                )
                                .hazeEffect(haze, liquidGlassStyle(config)) { inputScale = HazeInputScale.Fixed(0.38f) }
                        } else {
                            Modifier.clip(CircleShape).hazeEffect(haze, glassStyle()) { inputScale = HazeInputScale.Fixed(0.38f) }
                        }
                    )
            )
        }
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
    }
}

/**
 * Circular optical glass action button (Oolong style, ZERO thin rim highlight stroke).
 * Uses real optical refraction when over a Haze surface, or clean translucent tint on solid headers.
 */
@Composable
fun LiquidGlassCircleButton(
    onClick: () -> Unit,
    haze: HazeState? = null,
    enabled: Boolean = true,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
    scale: () -> Float = { 1f },
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val touchState = rememberLiquidTouchState()
    val touchAlpha by animateFloatAsState(
        targetValue = if (enabled && touchState.pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
        label = "circle glass touch"
    )
    val dark = isDarkSurface()
    val config = LocalGlassConfig.current
    val liquid = isLiquidStyle()
    val solidFill = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (dark) 0.55f else 0.72f)

    ScaledGlassLayout(
        scale = scale,
        modifier = modifier
            .liquidGlassPressPhysics(
                pressed = enabled && touchState.pressed,
                shape = CircleShape,
                expandScaleX = 1.14f,
                expandScaleY = 1.06f,
                glowStrength = 1.15f
            )
            .liquidTouchDeform(touchState, enabled = enabled, maxTiltDeg = 10f)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentModifier = Modifier.size(size),
        backdrop = {
            if (haze != null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (liquid) {
                                Modifier
                                    .liquidOpticalRefraction(
                                        cornerRadius = size / 2,
                                        config = config,
                                        clipShape = CircleShape,
                                        touchPos = touchState.position,
                                        touchAlpha = touchAlpha,
                                        rippleProgress = touchState.rippleProgress,
                                        bezelWidth = 18.dp,
                                        maxDisplacement = 26.dp,
                                        haze = haze
                                    )
                                    .hazeEffect(haze, liquidGlassStyle(config)) { inputScale = HazeInputScale.Fixed(0.38f) }
                                    .liquidGlassRimHighlight(CircleShape, width = 0.85.dp, intensity = 1.0f)
                            } else {
                                Modifier.clip(CircleShape).hazeEffect(haze, glassStyle()) { inputScale = HazeInputScale.Fixed(0.38f) }
                            }
                        )
                )
            } else {
                Box(Modifier.fillMaxSize().clip(CircleShape).background(solidFill).subtleWhiteEdge(CircleShape))
            }
        }
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f)) {
            content()
        }
    }
}

/**
 * Pixel-aligned top bar for video / live / author / dynamic / library screens.
 * Guarantees exact vertical center alignment and Android edge-back clearance.
 */
@Composable
fun LiquidScreenTopBar(
    title: String,
    onBack: () -> Unit,
    backDescription: String = "返回",
    includeStatusBarPadding: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val refined = LocalUiStyle.current == UiStyle.Refined
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (includeStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
            .height(64.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LiquidGlassCircleButton(onClick = onBack, size = if (refined) 44.dp else 38.dp) {
            InterfaceIcon(Icons.AutoMirrored.Rounded.ArrowBack, backDescription, Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            style = if (refined) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Row(
            modifier = if (refined) Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape) else Modifier,
            horizontalArrangement = Arrangement.spacedBy(if (refined) 0.dp else 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions
        )
    }
}

/**
 * Oolong-matched Interactive Crystal Liquid Glass Floating Bottom Bar:
 * - Compact centered capsule (~332dp max width) just like Oolong
 * - Real GPU AGSL exponential-decay optical refraction + vibrancy boost (ZERO thin rim stroke, ZERO shadow split)
 * - Continuous horizontal finger-scrubbing + elastic pill stretch + touch-follow refraction + haptics
 * - Displays user's real circular avatar on the "我的" tab when signed in
 */
@Composable
fun LiquidFloatingBottomBar(
    selected: Int,
    onSelect: (Int) -> Unit,
    haze: HazeState,
    modifier: Modifier = Modifier,
    accountAvatar: String? = null,
    compactProgress: () -> Float = { 0f }
) {
    val config = LocalGlassConfig.current
    val liquid = isLiquidStyle()
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val density = LocalDensity.current
    val capsuleShape = CircleShape
    val pillFill = crystalActivePillColor()

    var barSize by remember { mutableStateOf(IntSize.Zero) }
    var scrubbing by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(selected.toFloat()) }
    var scrubVelocity by remember { mutableFloatStateOf(0f) }
    var touchPos by remember { mutableStateOf(Offset.Zero) }
    var hoveredTab by remember { mutableIntStateOf(selected) }
    var pendingSelected by remember { mutableStateOf<Int?>(null) }
    var rippleToken by remember { mutableIntStateOf(0) }
    var rippleProgress by remember { mutableFloatStateOf(0f) }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)

    LaunchedEffect(selected) { pendingSelected = null }
    LaunchedEffect(pendingSelected) {
        if (pendingSelected != null) {
            kotlinx.coroutines.delay(450)
            pendingSelected = null
        }
    }
    val effectiveSelected = (pendingSelected ?: selected).coerceIn(0, Destination.entries.lastIndex)

    LaunchedEffect(rippleToken) {
        if (rippleToken == 0) return@LaunchedEffect
        val anim = Animatable(0f)
        anim.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) { rippleProgress = value }
        rippleProgress = 0f
    }

    val touchGlow by animateFloatAsState(if (scrubbing) 1f else 0f, spring(dampingRatio = 0.58f, stiffness = 420f), label = "glass touch glow")
    val opticalGlow by animateFloatAsState(if (scrubbing) 1f else 0f, spring(dampingRatio = 1f, stiffness = 440f), label = "glass optical glow")
    LaunchedEffect(scrubbing) {
        if (scrubbing) {
            AppleHaptics.tick(view)
            while (scrubbing) {
                withFrameNanos { }
                scrubVelocity *= 0.84f
                if (abs(scrubVelocity) < 0.015f) scrubVelocity = 0f
            }
        }
    }
    // Inertial liquid deformation: fast dragging elongates horizontally & compresses vertically
    // to conserve volume, leans with momentum, and rebounds smoothly when stopping.
    val inertiaStretch by animateFloatAsState(
        targetValue = if (scrubbing) (abs(scrubVelocity) * 0.14f).coerceIn(0f, 0.24f) else 0f,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = 320f),
        label = "nav droplet inertia stretch"
    )
    val inertiaLean by animateFloatAsState(
        targetValue = if (scrubbing) (scrubVelocity * 4.4f).coerceIn(-9.5f, 9.5f) else 0f,
        animationSpec = spring(dampingRatio = 0.46f, stiffness = 300f),
        label = "nav droplet inertia lean"
    )
    // Balanced droplet expansion that gently surpasses all four edges (top/bottom/left/right) of the 62dp bar
    val pillScaleX = (1f + 0.18f * touchGlow + inertiaStretch).coerceAtLeast(0.84f)
    val pillScaleY = (1f + 0.21f * touchGlow - inertiaStretch * 0.42f).coerceAtLeast(0.82f)
    val animatedIndex by animateFloatAsState(
        targetValue = if (scrubbing) scrubPosition else effectiveSelected.toFloat(),
        animationSpec = if (scrubbing) spring(dampingRatio = 0.88f, stiffness = 880f) else spring(dampingRatio = 0.82f, stiffness = 450f),
        label = "liquid nav index"
    )
    val activeContentColor = crystalActiveContentColor()

    val dropletRect = remember(barSize, animatedIndex, pillScaleX, pillScaleY) {
        if (barSize.width <= 2 || barSize.height <= 2) Rect.Zero
        else {
            val count = Destination.entries.size
            val padPx = barSize.height * (4f / 62f)
            val innerW = (barSize.width - padPx * 2f).coerceAtLeast(1f)
            val segW = innerW / count
            val cx = padPx + (animatedIndex + 0.5f) * segW
            val cy = barSize.height * 0.5f
            val hw = (segW * 0.5f * pillScaleX).coerceAtLeast(1f)
            val hh = ((barSize.height - padPx * 2f) * 0.5f * pillScaleY).coerceAtLeast(1f)
            Rect(cx - hw, cy - hh, cx + hw, cy + hh)
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 34.dp)
            .padding(bottom = 14.dp)
            .height(62.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        ScaledGlassLayout(
            scale = { 1f - 0.14f * compactProgress().coerceIn(0f, 1f) },
            modifier = Modifier
                .offset {
                    val cp = compactProgress().coerceIn(0f, 1f)
                    IntOffset(0, with(density) { (6f * cp).dp.toPx() }.roundToInt())
                }
                .graphicsLayer {
                    val p = touchGlow
                    if (abs(p) > 0.001f && size.width > 1f && size.height > 1f) {
                        val nx = ((touchPos.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                        // Subtle restrained liquid inertial pull & gel swell
                        translationX = nx * 1.4.dp.toPx() * p
                        scaleX = 1f + 0.014f * p
                        scaleY = 1f + 0.012f * p
                    }
                }
                .onSizeChanged { barSize = it }
                .pointerInput(Unit) {
                    val count = Destination.entries.size
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val width = barSize.width.toFloat().coerceAtLeast(1f)
                        val startPos = ((down.position.x / width) * count - 0.5f).coerceIn(-0.08f, (count - 1).toFloat() + 0.08f)
                        var targetIndex = ((down.position.x / width) * count).toInt().coerceIn(0, count - 1)
                        scrubbing = true
                        isDragging = false
                        rippleToken++
                        touchPos = down.position
                        var lastX = down.position.x
                        scrubVelocity = 0f
                        scrubPosition = startPos
                        hoveredTab = targetIndex
                        var dragged = false
                        try {
                            var cancelled = false
                            var released = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.isConsumed) break
                                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                    dragged = true
                                    isDragging = true
                                }
                                if (!change.pressed) {
                                    released = change.position.y in -barSize.height * 1.2f..barSize.height * 2.2f
                                    change.consume()
                                    break
                                }
                                val dxStep = change.position.x - lastX
                                lastX = change.position.x
                                scrubVelocity = scrubVelocity * 0.55f + (dxStep / (width / count).coerceAtLeast(1f)) * 4.5f
                                touchPos = change.position
                                scrubPosition = ((change.position.x / width) * count - 0.5f).coerceIn(-0.08f, (count - 1).toFloat() + 0.08f)
                                val nextIdx = ((change.position.x / width) * count).toInt().coerceIn(0, count - 1)
                                if (nextIdx != targetIndex) {
                                    targetIndex = nextIdx
                                    hoveredTab = nextIdx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                if (dragged) change.consume()
                                if (change.position.y < -barSize.height * 1.2f || change.position.y > barSize.height * 2.2f) cancelled = true
                            }
                            if (released && !cancelled && (!dragged || targetIndex != currentSelected)) {
                                if (targetIndex != currentSelected) {
                                    pendingSelected = targetIndex
                                    if (!dragged) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                currentOnSelect(targetIndex)
                            }
                        } finally {
                            scrubVelocity = 0f
                            isDragging = false
                            scrubbing = false
                        }
                    }
                },
            contentModifier = Modifier
                .widthIn(max = 336.dp)
                .fillMaxWidth()
                .height(62.dp),
            backdrop = {
                // Dedicated optical refraction + crystal blur backdrop (unclipped input, clipped output -> zero dark halo!)
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (liquid) {
                                Modifier
                                    .liquidOpticalRefraction(
                                        cornerRadius = 31.dp,
                                        config = config,
                                        clipShape = capsuleShape,
                                        touchPos = touchPos,
                                        touchAlpha = opticalGlow,
                                        rippleProgress = rippleProgress,
                                        dropletRect = dropletRect,
                                        dropletAlpha = 0.22f + 0.78f * opticalGlow,
                                        bezelWidth = 22.dp,
                                        maxDisplacement = 30.dp
                                    )
                                    .hazeEffect(haze, liquidGlassStyle(config)) { inputScale = HazeInputScale.Fixed(0.38f) }
                                    .liquidGlassRimHighlight(capsuleShape, width = 0.9.dp, intensity = 1.0f)
                            } else {
                                Modifier.clip(capsuleShape).hazeEffect(haze, glassStyle()) { inputScale = HazeInputScale.Fixed(0.38f) }
                            }
                        )
                )
            }
        ) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(4.dp)) {
                val itemWidth = maxWidth / 4
                val dropletShape = if (touchGlow > 0.04f) LiquidDropletPillShape else CircleShape
                val darkSurface = isDarkSurface()
                val dropletTouchLocal = remember(touchPos, barSize, animatedIndex) {
                    if (barSize.width <= 2 || barSize.height <= 2 || touchPos == Offset.Zero) Offset.Unspecified
                    else {
                        val padPx = with(density) { 4.dp.toPx() }
                        val innerW = (barSize.width - padPx * 2f).coerceAtLeast(1f)
                        val segW = innerW / 4f
                        val innerH = (barSize.height - padPx * 2f).coerceAtLeast(1f)
                        Offset(
                            (touchPos.x - padPx - animatedIndex * segW).coerceIn(0f, segW),
                            (touchPos.y - padPx).coerceIn(0f, innerH)
                        )
                    }
                }
                val navSlideMotion = abs(animatedIndex - effectiveSelected.toFloat()).coerceIn(0f, 1f)
                val barDropletGlassAlpha = maxOf(touchGlow, (navSlideMotion * 2.2f).coerceIn(0f, 1f))
                UnifiedSlidingDroplet(
                    haze = haze,
                    config = config,
                    baseWidth = itemWidth,
                    baseHeight = maxHeight,
                    offsetXPx = { with(density) { animatedIndex * itemWidth.toPx() - inertiaLean * 0.52.dp.toPx() } },
                    scaleX = { pillScaleX },
                    scaleY = { pillScaleY },
                    glassAlpha = { barDropletGlassAlpha },
                    sheenAlpha = { touchGlow },
                    pillFill = pillFill,
                    darkSurface = darkSurface,
                    pressedFlash = scrubbing && !isDragging,
                    flashTouchPoint = dropletTouchLocal,
                    flashCancel = isDragging
                )
                val navRefractAlpha = if (liquid) barDropletGlassAlpha else 0f
                val navLocalDroplet = with(density) {
                    val segW = itemWidth.toPx()
                    val innerH = maxHeight.toPx()
                    val cx = (animatedIndex + 0.5f) * segW - inertiaLean * 0.52.dp.toPx()
                    val cy = innerH * 0.5f
                    val hw = (segW * 0.5f * pillScaleX).coerceAtLeast(1f)
                    val hh = (innerH * 0.5f * pillScaleY).coerceAtLeast(1f)
                    Rect(cx - hw, cy - hh, cx + hw, cy + hh)
                }
                Row(
                    Modifier
                        .fillMaxSize()
                        .liquidDropletContentRefraction(
                            dropletRect = navLocalDroplet,
                            dropletAlpha = navRefractAlpha,
                            config = config
                        )
                ) {
                    Destination.entries.forEachIndexed { index, destination ->
                        val active = if (scrubbing) hoveredTab == index else effectiveSelected == index
                        val scale by animateFloatAsState(
                            targetValue = if (active && scrubbing) 1.07f else if (active) 1.03f else 1f,
                            animationSpec = spring(dampingRatio = 0.80f, stiffness = 480f),
                            label = "tab icon scale"
                        )
                        val color by animateColorAsState(
                            targetValue = if (active) activeContentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                            animationSpec = tween(160),
                            label = "tab color"
                        )
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .semantics {
                                    this.selected = selected == index
                                    contentDescription = destination.label
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (index == 3 && !accountAvatar.isNullOrBlank()) {
                                val ringColor by animateColorAsState(
                                    if (active) activeContentColor else Color.Transparent,
                                    tween(160),
                                    label = "avatar tab ring"
                                )
                                AsyncImage(
                                    model = accountAvatar,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(23.dp)
                                        .graphicsLayer { scaleX = scale; scaleY = scale }
                                        .clip(CircleShape)
                                        .border(1.5.dp, ringColor, CircleShape)
                                )
                            } else {
                                InterfaceIcon(
                                    destination.icon,
                                    null,
                                    Modifier.size(22.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                                    tint = color,
                                    hdr = active && LocalInterfaceHdr.current
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            InterfaceLabel(
                                destination.label,
                                fontSize = 10.5.sp,
                                lineHeight = 12.sp,
                                color = color,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                hdr = active && LocalInterfaceHdr.current
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Apple HIG / Oolong elastic sliding Segmented Control with haptic feedback. */
@Composable
fun LiquidSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 38.dp,
    shape: Shape = CircleShape
) {
    if (options.isEmpty()) return
    val dark = isDarkSurface()
    val haptic = LocalHapticFeedback.current
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (dark) 0.85f else 0.72f)
    val thumbColor = if (dark) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest
    val safeSelected = selectedIndex.coerceIn(0, options.lastIndex)

    BoxWithConstraints(
        modifier
            .height(height)
            .clip(shape)
            .background(trackColor)
            .padding(3.dp)
    ) {
        val segmentWidth = maxWidth / options.size
        val thumbOffset by animateDpAsState(
            targetValue = segmentWidth * safeSelected,
            animationSpec = spring(dampingRatio = 0.76f, stiffness = 460f),
            label = "segmented thumb"
        )
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(shape)
                .background(thumbColor)
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { index, label ->
                val active = index == safeSelected
                val textColor by animateColorAsState(
                    targetValue = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(160),
                    label = "segment label"
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(shape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                if (index != safeSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(index)
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    InterfaceLabel(
                        label,
                        fontSize = 13.sp,
                        color = textColor,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        hdr = active && LocalInterfaceHdr.current
                    )
                }
            }
        }
    }
}

/** Oolong open monochrome list row (clean icon + title + optional trailing value & chevron, no boxed clutter). */
@Composable
fun OolongPlainRow(
    icon: ImageVector,
    title: String,
    trailingText: String? = null,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(interactionSource = interactionSource, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InterfaceIcon(icon, null, Modifier.size(23.dp), tint = tint)
        Spacer(Modifier.width(18.dp))
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            color = tint,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!trailingText.isNullOrBlank()) {
            Text(
                trailingText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 4.dp)
            )
            InterfaceIcon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                null,
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}

/** Apple iOS-style elastic pill switch tinted with Android dynamic primary color. */
@Composable
fun AdaptiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (LocalUiStyle.current.usesGlass) {
        AppleSwitch(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier)
        return
    }
    val haptic = LocalHapticFeedback.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = tween(200),
        label = "pill switch track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "pill switch thumb"
    )
    Box(
        modifier
            .size(width = 50.dp, height = 30.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(!checked)
                }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Surface(
            shape = CircleShape,
            color = Color.White,
            shadowElevation = 1.dp,
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(26.dp)
        ) {}
    }
}

/** Dedicated interactive window for tuning Oolong Liquid Glass transparency, blur radius, and optical refraction live. */
@Composable
fun GlassSettingsDialog(
    transparency: Float,
    blurDp: Float,
    refraction: Float,
    onTransparencyChange: (Float) -> Unit,
    onBlurChange: (Float) -> Unit,
    onRefractionChange: (Float) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val previewHaze = remember { HazeState() }
    val previewTouch = rememberLiquidTouchState()
    val previewPressure by animateFloatAsState(if (previewTouch.pressed) 1f else 0f, label = "preview pressure")
    val previewConfig = GlassConfig(transparency, blurDp, refraction)
    val pillFill = crystalActivePillColor()
    val presetIndex = when {
        abs(transparency - 0.86f) < 0.04f && abs(blurDp - 8f) < 3f -> 0
        abs(transparency - 0.76f) < 0.05f && abs(blurDp - 14f) < 3f -> 1
        abs(transparency - 0.56f) < 0.05f && abs(blurDp - 24f) < 4f -> 2
        else -> -1
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = liquidCardBorder(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(22.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("液态玻璃设置", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onReset) { Text("恢复默认") }
                }
                Spacer(Modifier.height(12.dp))

                // Live interactive Oolong crystal optical glass preview
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(116.dp)
                        .clip(RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .hazeSource(previewHaze)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.80f),
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f)
                                    )
                                )
                            )
                    ) {
                        Row(
                            Modifier.fillMaxSize().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.65f)))
                            Box(Modifier.size(72.dp, 40.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.40f)))
                            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)))
                        }
                    }
                    Box(
                        Modifier
                            .padding(horizontal = 16.dp)
                            .fillMaxWidth()
                            .height(56.dp)
                            .liquidTouchDeform(previewTouch),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .liquidOpticalRefraction(
                                    cornerRadius = 28.dp,
                                    config = previewConfig,
                                    touchPos = previewTouch.position,
                                    touchAlpha = previewPressure,
                                    rippleProgress = previewTouch.rippleProgress,
                                    clipShape = CircleShape,
                                    bezelWidth = 20.dp,
                                    maxDisplacement = 28.dp
                                )
                                .hazeEffect(previewHaze, liquidGlassStyle(previewConfig)) { inputScale = HazeInputScale.Fixed(0.38f) }
                        )
                        Row(
                            Modifier.fillMaxSize().padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                Modifier
                                    .clip(CircleShape)
                                    .background(pillFill)
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    InterfaceIcon(Icons.Rounded.PlayCircle, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
                                    Text("Oolong 晶体折射", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                InterfaceIcon(Icons.Rounded.Search, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
                                InterfaceIcon(Icons.Rounded.Tune, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple("Oolong 晶体", 0.86f, 8f),
                        Triple("清透平衡", 0.76f, 14f),
                        Triple("柔雾磨砂", 0.56f, 24f)
                    ).forEachIndexed { idx, (label, t, b) ->
                        val selected = presetIndex == idx
                        Surface(
                            onClick = { onTransparencyChange(t); onBlurChange(b) },
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("通透度", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text("${(transparency * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Slider(value = transparency, onValueChange = onTransparencyChange, valueRange = 0.20f..0.96f)

                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("玻璃内模糊", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text("${blurDp.roundToInt()} dp", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Slider(value = blurDp, onValueChange = onBlurChange, valueRange = 2f..32f)

                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("边缘折射强度", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text("${(refraction * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Slider(value = refraction, onValueChange = onRefractionChange, valueRange = 0f..1f)

                Spacer(Modifier.height(14.dp))
                Button(onClick = onDismiss, shape = CircleShape, modifier = Modifier.fillMaxWidth()) {
                    Text("完成")
                }
            }
        }
    }
}

/** A published bitmap is immutable and carries the geometry it was sampled with. */
internal data class PlayerBackdropFrame(val image: ImageBitmap, val bounds: Rect)

@Stable
class PlayerBackdropState {
    internal var frame by mutableStateOf<PlayerBackdropFrame?>(null)
    internal var playerWindowBounds by mutableStateOf(Rect.Zero)
    var drawDanmaku: ((canvas: android.graphics.Canvas, surfaceLeft: Float, surfaceTop: Float, scaleX: Float, scaleY: Float) -> Unit)? = null
}

val LocalPlayerBackdrop = staticCompositionLocalOf<PlayerBackdropState?> { null }
val LocalForcePlayerBackdrop = compositionLocalOf { false }

@Composable
internal fun PlayerLiveGlassBackdrop(
    cornerRadius: Dp,
    bezelWidth: Dp,
    maxDisplacement: Dp,
    highlighted: Boolean,
    touchPos: Offset = Offset.Zero,
    touchAlpha: Float = 0f,
    rippleProgress: Float = 0f,
    modifier: Modifier = Modifier,
    clipShape: Shape = CircleShape,
    expansion: Float = 0f
) {
    val backdrop = LocalPlayerBackdrop.current
    val config = LocalGlassConfig.current
    val liquid = isLiquidStyle()
    val density = LocalDensity.current
    var buttonRect by remember { mutableStateOf(Rect.Zero) }
    // Match liquidGlassStyle(config) 1:1 for blur radius, transparency tint, and refraction
    val blurPx = with(density) { config.blurDp.coerceIn(2f, 32f).dp.toPx() }
    val tintAlpha = (1f - config.transparency).coerceIn(0.04f, 0.80f)
    val fallbackAlpha = (tintAlpha + 0.56f).coerceAtMost(0.92f)
    val glassTintBase = Color(0xFF141820)
    val overlayColor = when {
        highlighted -> MaterialTheme.colorScheme.primary.copy(alpha = (tintAlpha + 0.12f).coerceAtMost(0.84f))
        liquid -> lerp(
            glassTintBase.copy(alpha = tintAlpha),
            glassTintBase.copy(alpha = (tintAlpha + 0.22f).coerceAtMost(0.84f)),
            expansion
        )
        expansion > 0f -> Color(0xFF10141C).copy(alpha = 0.67f)
        else -> Color(0xFF10141C).copy(alpha = tintAlpha.coerceIn(0.14f, 0.80f))
    }
    val fallback = when {
        highlighted -> MaterialTheme.colorScheme.primary.copy(alpha = fallbackAlpha)
        liquid -> lerp(
            glassTintBase.copy(alpha = (tintAlpha + 0.24f).coerceAtMost(0.86f)),
            glassTintBase.copy(alpha = fallbackAlpha),
            expansion
        )
        else -> Color(0xFF161B25).copy(alpha = fallbackAlpha)
    }
    val hasFrame by remember(backdrop) { derivedStateOf { backdrop?.frame != null } }
    val sampleOpacity = animateFloatAsState(if (hasFrame) 1f else 0f, tween(135), label = "video glass source")
    Box(
        modifier
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    buttonRect = Rect(coords.localToWindow(Offset.Zero), coords.localToWindow(
                        Offset(coords.size.width.toFloat(), coords.size.height.toFloat())
                    ))
                }
            }
            .then(
                if (liquid && Build.VERSION.SDK_INT >= 33 && config.refraction > 0.01f) {
                    // Single chained RenderEffect (Blur -> Optical Refraction) on ONE graphicsLayer
                    // so drawBehind frame updates directly invalidate this RenderNode on all GPU/Vulkan drivers.
                    Modifier.liquidOpticalRefraction(
                        cornerRadius = cornerRadius,
                        config = config,
                        clipShape = clipShape,
                        touchPos = touchPos,
                        touchAlpha = touchAlpha,
                        rippleProgress = rippleProgress,
                        bezelWidth = bezelWidth,
                        maxDisplacement = maxDisplacement,
                        preBlurPx = if (hasFrame) blurPx else 0f
                    )
                } else {
                    Modifier
                        .clip(clipShape)
                        .then(if (hasFrame) Modifier.gpuBlur { blurPx } else Modifier)
                }
            )
            .drawBehind {
                val frame = backdrop?.frame
                val img = frame?.image
                val surf = frame?.bounds ?: Rect.Zero
                if (img != null && surf.width > 1f && surf.height > 1f && buttonRect.width > 1f && buttonRect.height > 1f) {
                    val alpha = if (liquid) sampleOpacity.value else 1f
                    drawRect(lerp(fallback, Color.Black, alpha))
                    val localX = size.width / buttonRect.width
                    val localY = size.height / buttonRect.height
                    // Fractional coordinates avoid jumps when a control crosses source texels.
                    clipRect {
                        withTransform({
                            translate((surf.left - buttonRect.left) * localX, (surf.top - buttonRect.top) * localY)
                            scale(surf.width * localX / img.width, surf.height * localY / img.height, Offset.Zero)
                        }) {
                            drawImage(image = img, alpha = alpha, filterQuality = FilterQuality.Medium)
                        }
                    }
                    drawRect(overlayColor.copy(alpha = overlayColor.alpha * alpha))
                } else {
                    drawRect(fallback)
                }
            }
    )
}

/**
 * Circular Liquid Glass button specifically tuned for video player overlay controls:
 * blurs & optically refracts live video frames via [LocalPlayerBackdrop] + Oolong AGSL shader,
 * with tactile press-scale bounce and zero thin rim highlight stroke.
 */
@Composable
fun PlayerLiquidCircleButton(
    onClick: () -> Unit,
    @Suppress("UNUSED_PARAMETER") haze: HazeState? = null,
    size: Dp = 44.dp,
    highlighted: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val touchState = rememberLiquidTouchState()
    val touchAlpha by animateFloatAsState(
        targetValue = if (enabled && touchState.pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
        label = "player circle touch"
    )
    Box(
        modifier
            .size(size)
            .liquidTouchDeform(touchState, enabled = enabled, maxTiltDeg = 10f)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        PlayerLiveGlassBackdrop(
            cornerRadius = size / 2,
            bezelWidth = (size * 0.34f).coerceIn(12.dp, 20.dp),
            maxDisplacement = (size * 0.45f).coerceIn(14.dp, 24.dp),
            highlighted = highlighted,
            touchPos = touchState.position,
            touchAlpha = touchAlpha,
            rippleProgress = touchState.rippleProgress,
            modifier = Modifier.matchParentSize()
        )
        CompositionLocalProvider(LocalContentColor provides Color.White.copy(alpha = if (enabled) 1f else 0.45f)) {
            content()
        }
    }
}

/**
 * Capsule Liquid Glass pill for video player overlay controls (quality selector, lock chip, gesture HUD, fullscreen title).
 */
@Composable
fun PlayerLiquidPill(
    @Suppress("UNUSED_PARAMETER") haze: HazeState? = null,
    onClick: (() -> Unit)? = null,
    height: Dp = 36.dp,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
    horizontalSpacing: Dp = 6.dp,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val touchState = rememberLiquidTouchState()
    val touchAlpha by animateFloatAsState(
        targetValue = if (onClick != null && touchState.pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "player pill touch"
    )
    Box(
        modifier
            .heightIn(min = height)
            .then(
                if (onClick != null) Modifier.liquidGlassPressPhysics(
                    pressed = touchState.pressed,
                    shape = CircleShape,
                    expandScaleX = 1.12f,
                    expandScaleY = 1.06f,
                    glowStrength = 1.15f
                ) else Modifier
            )
            .then(if (onClick != null) Modifier.liquidTouchDeform(touchState, maxTiltDeg = 8.5f) else Modifier)
            .then(
                if (onClick != null) Modifier.clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        PlayerLiveGlassBackdrop(
            cornerRadius = height / 2,
            bezelWidth = 14.dp,
            maxDisplacement = 20.dp,
            highlighted = highlighted,
            touchPos = touchState.position,
            touchAlpha = touchAlpha,
            rippleProgress = touchState.rippleProgress,
            modifier = Modifier.matchParentSize().liquidGlassRimHighlight(CircleShape, width = 0.85.dp, intensity = 1.0f)
        )
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Row(
                Modifier.padding(contentPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
                content = content
            )
        }
    }
}

/** Expands the original control in place with elastic spring physics and hold-and-drag option selection. */
@Composable
internal fun ExpandableGlassSelector(
    label: String,
    options: List<Quality>,
    selected: Int,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    inPlayer: Boolean = false
) {
    val liquid = isLiquidStyle()
    val view = LocalView.current
    // True elastic Liquid Glass spring bounce on expand & collapse
    val morph by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = if (expanded) {
            spring(dampingRatio = 0.56f, stiffness = 340f, visibilityThreshold = 0.001f)
        } else {
            spring(dampingRatio = 0.68f, stiffness = 420f, visibilityThreshold = 0.001f)
        },
        label = "quality glass morph"
    )
    val jellyBounce by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 360f),
        label = "quality jelly bounce"
    )
    val progress = if (liquid) morph.coerceIn(0f, 1.24f) else if (expanded) 1f else 0f
    val clampedProgress = progress.coerceIn(0f, 1f)
    val corner = 16.dp + if (liquid) 6.dp * clampedProgress else 0.dp
    val shape = RoundedCornerShape(corner)
    val ink = if (inPlayer) Color.White else MaterialTheme.colorScheme.onSurface
    val press = rememberLiquidTouchState()
    val pressure by animateFloatAsState(if (press.pressed) 1f else 0f, label = "selector press")
    var optionHeightPx by remember { mutableIntStateOf(0) }
    val showOptions = expanded || (liquid && progress > 0.001f)
    val triggerCoords = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val optionBounds = remember { mutableStateMapOf<Int, Rect>() }
    var hoveredOptionId by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(expanded) {
        if (!expanded) {
            hoveredOptionId = null
            optionBounds.clear()
        }
    }
    val sizeAnimation = if (liquid) Modifier else Modifier.animateContentSize(
        animationSpec = spring(dampingRatio = 0.60f, stiffness = 380f),
        alignment = if (inPlayer) Alignment.BottomEnd else Alignment.TopStart
    )
    Box(
        modifier
            .testTag(if (inPlayer) "player_quality_selector" else "preferred_quality_selector")
            .graphicsLayer {
                val overshoot = (jellyBounce - 1f).coerceIn(-0.08f, 0.16f)
                val sx = 1f + overshoot * 0.55f + (if (press.pressed && !expanded) 0.06f else 0f)
                val sy = 1f + overshoot * 0.85f + (if (press.pressed && !expanded) 0.04f else 0f)
                scaleX = sx
                scaleY = sy
                transformOrigin = if (inPlayer) TransformOrigin(1f, 1f) else TransformOrigin(0.5f, 0f)
            }
            .then(sizeAnimation)
            .clip(shape)
    ) {
        if (inPlayer) {
            PlayerLiveGlassBackdrop(
                cornerRadius = corner,
                bezelWidth = 13.dp + (if (liquid) 5.dp * clampedProgress else 0.dp),
                maxDisplacement = 18.dp + (if (liquid) 8.dp * clampedProgress else 0.dp),
                highlighted = false,
                touchPos = press.position + Offset(0f, if (showOptions) optionHeightPx.toFloat() else 0f),
                touchAlpha = pressure,
                rippleProgress = press.rippleProgress,
                modifier = Modifier.matchParentSize(),
                clipShape = shape,
                expansion = clampedProgress
            )
        } else {
            Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.surfaceContainerHigh))
        }
        Column(if (!inPlayer) Modifier.fillMaxWidth() else Modifier.width((92f + 92f * progress).coerceAtLeast(92f).dp)) {
            val header: @Composable () -> Unit = {
                Row(
                    Modifier.fillMaxWidth()
                        .height(if (inPlayer) 32.dp else 46.dp)
                        .onGloballyPositioned { triggerCoords[0] = it }
                        .liquidTouchDeform(press)
                        .pointerInput(expanded, options, selected) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (inPlayer) down.consume()
                                val downPos = down.position
                                val slop = viewConfiguration.touchSlop
                                var liftedEarly = false
                                var cancelled = false
                                val heldLong = withTimeoutOrNull(220L) {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (change.pressed.not()) {
                                            change.consume()
                                            liftedEarly = true
                                            break
                                        }
                                        if ((change.position - downPos).getDistance() > slop) {
                                            cancelled = true
                                            break
                                        }
                                    }
                                    false
                                } == null
                                if (liftedEarly) {
                                    AppleHaptics.tick(view)
                                    onExpandedChange(!expanded)
                                    return@awaitEachGesture
                                }
                                if (cancelled || !heldLong) return@awaitEachGesture

                                // Long-press: expand with elastic spring and track finger over options!
                                AppleHaptics.heavy(view)
                                if (!expanded) onExpandedChange(true)
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    change.consume()
                                    val liveCoords = triggerCoords[0]?.takeIf { it.isAttached }
                                    val rootPos = liveCoords?.localToRoot(change.position) ?: change.position
                                    val hitId = optionBounds.entries.firstOrNull { (_, rect) ->
                                        rootPos.x >= rect.left - 24f && rootPos.x <= rect.right + 24f &&
                                            rootPos.y >= rect.top && rootPos.y <= rect.bottom
                                    }?.key
                                    if (hitId != hoveredOptionId) {
                                        hoveredOptionId = hitId
                                        if (hitId != null) AppleHaptics.tick(view)
                                    }
                                    if (!change.pressed) {
                                        val target = options.firstOrNull { it.id == hoveredOptionId && it.available }
                                        if (target != null) {
                                            if (target.id != selected) {
                                                AppleHaptics.impact(view)
                                                onSelect(target.id)
                                            }
                                            onExpandedChange(false)
                                        }
                                        hoveredOptionId = null
                                        break
                                    }
                                }
                            }
                        }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(label, Modifier.weight(1f), color = ink, fontSize = if (inPlayer) 11.sp else 14.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val rotation by animateFloatAsState(if (expanded) 180f else 0f, AppleMotion.snappy(), label = "selector arrow")
                    Icon(Icons.Rounded.ExpandMore, if (expanded) "收起选项" else "展开选项",
                        Modifier.size(15.dp).graphicsLayer { rotationZ = if (liquid) clampedProgress * 180f else rotation }, tint = ink)
                }
            }
            if (!inPlayer) header()
            if (showOptions) {
                val reveal = if (liquid) {
                    Modifier.onSizeChanged { optionHeightPx = it.height }
                        .clipToBounds()
                        .layout { measurable, constraints ->
                            val body = measurable.measure(constraints)
                            val visibleHeight = (body.height * progress).roundToInt().coerceAtLeast(0)
                            layout(body.width, visibleHeight) {
                                body.placeRelative(0, if (inPlayer) visibleHeight - body.height else 0)
                            }
                        }
                        .graphicsLayer { alpha = ((clampedProgress - 0.12f) / 0.88f).coerceIn(0f, 1f) }
                } else Modifier
                Box(reveal.then(if (expanded) Modifier else Modifier.clearAndSetSemantics {})) {
                    if (options.isEmpty()) {
                        Text("正在加载清晰度", Modifier.padding(12.dp), color = ink, fontSize = 12.sp)
                    } else {
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = if (inPlayer) 140.dp else 220.dp)) {
                            items(options, key = { it.id }) { option ->
                                val checked = selected == option.id
                                val hovered = hoveredOptionId == option.id && option.available
                                val rowBg = when {
                                    hovered -> ink.copy(alpha = 0.22f)
                                    checked -> ink.copy(alpha = 0.11f)
                                    else -> Color.Transparent
                                }
                                Row(
                                    Modifier.fillMaxWidth().height(if (inPlayer) 34.dp else 44.dp)
                                        .onGloballyPositioned { coords ->
                                            if (coords.isAttached) optionBounds[option.id] = coords.boundsInRoot()
                                        }
                                        .background(rowBg)
                                        .semantics { this.selected = checked }
                                        .clickable(enabled = expanded && option.available, role = Role.RadioButton) {
                                            if (!checked) {
                                                AppleHaptics.impact(view)
                                                onSelect(option.id)
                                            }
                                            onExpandedChange(false)
                                        }
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(option.label, Modifier.weight(1f), color = ink.copy(alpha = if (option.available) 1f else 0.45f),
                                        fontSize = if (inPlayer) 12.sp else 14.sp,
                                        fontWeight = if (hovered || checked) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (checked) Icon(Icons.Rounded.Check, null, Modifier.size(15.dp), tint = ink)
                                }
                            }
                        }
                    }
                }
            }
            if (inPlayer) header()
        }
    }
}
