package app.biliflow

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.roundToInt

/**
 * Kept as a no-op so native Oolong Liquid Glass optical bevel refraction remains unaltered.
 */
fun Modifier.liquidGlassRimHighlight(
    shape: Shape,
    width: Dp = 0.85.dp,
    intensity: Float = 1f
): Modifier = this

private val DarkSubtleWhiteEdgeBrush = Brush.linearGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.14f),
        Color.White.copy(alpha = 0.06f),
        Color.White.copy(alpha = 0.10f)
    )
)

private val LightSubtleWhiteEdgeBrush = Brush.linearGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.72f),
        Color.White.copy(alpha = 0.25f),
        Color.White.copy(alpha = 0.45f)
    )
)

/**
 * Subtle, restrained white edge highlight for standard elevated UI cards and sheets.
 * Implemented as a `@Composable` modifier factory (instead of `Modifier.composed`) to avoid
 * non-skippable per-card sub-allocations during fast feed scrolling.
 */
@Composable
fun Modifier.subtleWhiteEdge(
    shape: Shape,
    width: Dp = 0.6.dp
): Modifier {
    if (!LocalEdgeHighlightConfig.current.uiEdge) return this
    val dark = LocalAppleColors.current.isDark
    val edgeBrush = if (dark) DarkSubtleWhiteEdgeBrush else LightSubtleWhiteEdgeBrush
    val density = LocalDensity.current
    val stroke = remember(width, density) { Stroke(width = with(density) { width.toPx() }) }
    val outlineCache = remember(shape) { object {
        var lastW = -1f
        var lastH = -1f
        var outline: androidx.compose.ui.graphics.Outline? = null
    } }
    return this.drawWithContent {
        drawContent()
        val cached = if (outlineCache.outline != null && outlineCache.lastW == size.width && outlineCache.lastH == size.height) {
            outlineCache.outline!!
        } else {
            shape.createOutline(size, layoutDirection, this).also {
                outlineCache.lastW = size.width
                outlineCache.lastH = size.height
                outlineCache.outline = it
            }
        }
        drawOutline(
            outline = cached,
            brush = edgeBrush,
            style = stroke
        )
    }
}

/**
 * Transient touch-down specular flash drawn in the exact coordinate space of its host shape,
 * anchored to the **actual finger touch position** (via a passive, non-consuming Initial-pass
 * pointer observer or an explicit [touchPoint] override).
 * Blooms immediately on touch-down (~75ms) and smoothly fades out (~200ms) even on quick taps.
 */
fun Modifier.liquidGlassTouchFlash(
    pressed: Boolean,
    shape: Shape,
    glowStrength: Float = 1f,
    touchPoint: Offset? = null,
    cancel: Boolean = false
): Modifier = composed {
    val dark = LocalAppleColors.current.isDark
    val flash = remember { Animatable(0f) }
    var wasPressed by remember { mutableStateOf(false) }
    var pulseToken by remember { mutableIntStateOf(0) }
    // Store latest touch in a plain holder (non-State) so 120Hz scroll pointer moves NEVER trigger draw/recomposition invalidations!
    val trackedTouch = remember { arrayOf(Offset.Unspecified) }

    LaunchedEffect(pressed, cancel) {
        if (cancel) {
            wasPressed = false
            if (flash.value > 0.01f) {
                flash.animateTo(0f, tween(70, easing = FastOutSlowInEasing))
            }
            return@LaunchedEffect
        }
        if (pressed && !wasPressed) {
            pulseToken += 1
        }
        wasPressed = pressed
    }
    LaunchedEffect(pulseToken) {
        if (pulseToken == 0 || cancel) return@LaunchedEffect
        flash.snapTo(0f)
        flash.animateTo(1f, tween(75, easing = FastOutSlowInEasing))
        flash.animateTo(0f, tween(210, easing = FastOutSlowInEasing))
    }

    val observerModifier = if (touchPoint == null) {
        Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val active = event.changes.firstOrNull { it.pressed }
                        ?: event.changes.firstOrNull()
                    if (active != null) {
                        trackedTouch[0] = active.position
                    }
                }
            }
        }
    } else Modifier

    this
        .then(observerModifier)
        .drawWithContent {
            drawContent()
            val p = flash.value.coerceIn(0f, 1f)
            if (p > 0.01f) {
                val outline = shape.createOutline(size, layoutDirection, this)
                val rawCenter = touchPoint ?: trackedTouch[0]
                val glowCenter = if (rawCenter != Offset.Unspecified && rawCenter.x.isFinite() && rawCenter.y.isFinite()) {
                    Offset(
                        rawCenter.x.coerceIn(0f, size.width.coerceAtLeast(1f)),
                        rawCenter.y.coerceIn(0f, size.height.coerceAtLeast(1f))
                    )
                } else {
                    center
                }
                val radius = (size.maxDimension * 0.56f).coerceAtLeast(52.dp.toPx())
                val coreAlpha = ((if (dark) 0.34f else 0.50f) * glowStrength * p).coerceIn(0f, 0.64f)
                val midAlpha = ((if (dark) 0.13f else 0.20f) * glowStrength * p).coerceIn(0f, 0.32f)
                drawOutline(
                    outline = outline,
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = coreAlpha),
                            Color.White.copy(alpha = midAlpha),
                            Color.Transparent
                        ),
                        center = glowCenter,
                        radius = radius
                    )
                )
            }
        }
}

/**
 * Liquid Glass interactive press physics for standalone buttons/pills:
 * Combines elastic expand/squish with a finger-anchored transient specular flash drawn in the
 * same transformed coordinate space (so the highlight aligns 1:1 with the touch point and shape).
 */
fun Modifier.liquidGlassPressPhysics(
    pressed: Boolean,
    shape: Shape,
    expandScaleX: Float = 1.13f,
    expandScaleY: Float = 1.06f,
    glowStrength: Float = 1f,
    touchPoint: Offset? = null
): Modifier = composed {
    val motion = LocalMotionConfig.current
    val sx = motion.deformScale(expandScaleX)
    val sy = motion.deformScale(expandScaleY)
    val progress by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = motion.jellySpring(380f),
        label = "liquid glass press scale"
    )
    this
        .graphicsLayer {
            val p = progress.coerceAtLeast(0f)
            scaleX = (1f + (sx - 1f) * p).coerceIn(0.75f, 1.55f)
            scaleY = (1f + (sy - 1f) * p).coerceIn(0.75f, 1.55f)
        }
        .liquidGlassTouchFlash(pressed = pressed, shape = shape, glowStrength = glowStrength, touchPoint = touchPoint)
}

@Immutable
data class AppleContextMenuItem(
    val title: String,
    val icon: ImageVector,
    val destructive: Boolean = false,
    val onClick: () -> Unit
)

@Stable
class AppleContextMenuController {
    var visible by mutableStateOf(false)
        private set
    var anchorPoint by mutableStateOf(Offset.Zero)
        private set
    var items by mutableStateOf<List<AppleContextMenuItem>>(emptyList())
        private set
    var hoveredIndex by mutableStateOf<Int?>(null)
        private set
    private val itemBounds = mutableMapOf<Int, Rect>()
    private var menuContainerBounds: Rect? = null

    fun show(anchorRoot: Offset, menuItems: List<AppleContextMenuItem>) {
        if (menuItems.isEmpty()) return
        itemBounds.clear()
        menuContainerBounds = null
        anchorPoint = anchorRoot
        items = menuItems
        hoveredIndex = null
        visible = true
    }

    fun registerMenuBounds(bounds: Rect) {
        menuContainerBounds = bounds
    }

    fun registerItemBounds(index: Int, bounds: Rect) {
        itemBounds[index] = bounds
    }

    /** Returns true if the hovered item changed to a non-null option (for haptic tick). */
    fun updateDragPointer(rootOffset: Offset): Boolean {
        if (!visible || items.isEmpty()) return false
        val container = menuContainerBounds
        val hit = if (container != null && container.height > 1f && container.width > 1f) {
            if (rootOffset.x in (container.left - 24f)..(container.right + 24f) &&
                rootOffset.y in container.top..container.bottom
            ) {
                val frac = ((rootOffset.y - container.top) / container.height).coerceIn(0f, 0.9999f)
                (frac * items.size).toInt().coerceIn(0, items.lastIndex)
            } else null
        } else {
            itemBounds.entries.firstOrNull { (_, rect) ->
                rootOffset.x >= rect.left - 20f &&
                    rootOffset.x <= rect.right + 20f &&
                    rootOffset.y >= rect.top &&
                    rootOffset.y <= rect.bottom
            }?.key
        }
        val changed = hit != hoveredIndex
        hoveredIndex = hit
        return changed && hit != null
    }

    /**
     * Completes a hold-and-drag gesture.
     * - If releasing on a hovered item: invokes it and dismisses.
     * - If finger barely moved from press point: keeps menu open for tap selection.
     * - Otherwise: dismisses cleanly.
     */
    fun finishDrag(didDragSignificantly: Boolean): Boolean {
        if (!visible) return false
        val target = hoveredIndex?.let { items.getOrNull(it) }
        if (target != null) {
            dismiss()
            target.onClick()
            return true
        }
        if (didDragSignificantly) {
            dismiss()
        }
        return false
    }

    fun dismiss() {
        visible = false
        hoveredIndex = null
        itemBounds.clear()
        menuContainerBounds = null
    }
}

val LocalAppleContextMenu = staticCompositionLocalOf<AppleContextMenuController?> { null }

/**
 * Full-screen overlay rendering the blurred backdrop veil and the compact rounded Liquid Glass
 * context menu with continuous hold-and-drag selection and concentric sliding highlight pill.
 */
@Composable
fun AppleContextMenuOverlay(
    controller: AppleContextMenuController,
    haze: HazeState? = null,
    modifier: Modifier = Modifier
) {
    val apple = LocalAppleColors.current
    val config = LocalGlassConfig.current
    val density = LocalDensity.current
    val view = LocalView.current

    RegisterBackdropBlur(controller.visible)

    val scrimAlpha by animateFloatAsState(
        targetValue = if (controller.visible) 1f else 0f,
        animationSpec = tween(220),
        label = "context menu scrim"
    )

    if (!controller.visible && scrimAlpha <= 0.01f) return

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (if (apple.isDark) 0.34f else 0.16f) * scrimAlpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { controller.dismiss() }
            )
    ) {
        val screenW = constraints.maxWidth.toFloat()
        val screenH = constraints.maxHeight.toFloat()
        // Sleek, narrowed iOS context menu width
        val menuWidthDp = 180.dp
        val itemHeightDp = 48.dp
        val outerPadDp = 5.dp
        val menuWidthPx = with(density) { menuWidthDp.toPx() }
        val estimatedMenuHeightPx = with(density) { (controller.items.size * itemHeightDp.value + outerPadDp.value * 2f).dp.toPx() }
        val marginPx = with(density) { 18.dp.toPx() }
        val gapPx = with(density) { 18.dp.toPx() }

        val showAbove = controller.anchorPoint.y + gapPx + estimatedMenuHeightPx > screenH - marginPx * 2f
        val menuX = (controller.anchorPoint.x - menuWidthPx / 2f)
            .coerceIn(marginPx, (screenW - menuWidthPx - marginPx).coerceAtLeast(marginPx))
        val menuY = if (showAbove) {
            (controller.anchorPoint.y - estimatedMenuHeightPx - gapPx).coerceAtLeast(marginPx * 2.5f)
        } else {
            (controller.anchorPoint.y + gapPx).coerceAtMost((screenH - estimatedMenuHeightPx - marginPx).coerceAtLeast(marginPx))
        }

        val originX = ((controller.anchorPoint.x - menuX) / menuWidthPx).coerceIn(0.15f, 0.85f)
        val originY = if (showAbove) 1f else 0f

        // Static unscaled hit-test anchor wrapper so drag hit-testing is accurate from frame 0
        Box(
            modifier = Modifier
                .offset { IntOffset(menuX.roundToInt(), menuY.roundToInt()) }
                .width(menuWidthDp)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) controller.registerMenuBounds(coords.boundsInRoot())
                }
        ) {
            AnimatedVisibility(
                visible = controller.visible,
                enter = scaleIn(
                    animationSpec = spring(dampingRatio = 0.74f, stiffness = 460f),
                    initialScale = 0.84f,
                    transformOrigin = TransformOrigin(originX, originY)
                ) + fadeIn(tween(140)),
                exit = scaleOut(
                    animationSpec = spring(dampingRatio = 0.92f, stiffness = 560f),
                    targetScale = 0.88f,
                    transformOrigin = TransformOrigin(originX, originY)
                ) + fadeOut(tween(110))
            ) {
                val menuShape = RoundedCornerShape(20.dp)
                val innerPillShape = RoundedCornerShape(15.dp) // concentric: 20dp - 5dp padding
                var pressedRowIdx by remember(controller.items) { mutableStateOf<Int?>(null) }
                val activeHighlightIdx = controller.hoveredIndex ?: pressedRowIdx
                val hoveredItem = activeHighlightIdx?.let { controller.items.getOrNull(it) }
                val highlightAlpha by animateFloatAsState(
                    targetValue = if (activeHighlightIdx != null) 1f else 0f,
                    animationSpec = tween(90),
                    label = "context hover alpha"
                )
                val lastValidIndex = remember { mutableIntStateOf(0) }
                if (activeHighlightIdx != null) lastValidIndex.intValue = activeHighlightIdx
                val highlightOffsetY by animateDpAsState(
                    targetValue = itemHeightDp * lastValidIndex.intValue,
                    animationSpec = AppleMotion.snappy(),
                    label = "context hover offset"
                )
                val pillFill = crystalActivePillColor()
                val highlightColor by animateColorAsState(
                    targetValue = when {
                        hoveredItem?.destructive == true -> apple.systemRed.copy(alpha = if (apple.isDark) 0.30f else 0.18f)
                        else -> pillFill
                    },
                    animationSpec = tween(120),
                    label = "context hover color"
                )

                // Pure crystal Oolong Liquid Glass container (dedicated refraction + haze backdrop, no opaque cover!)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = 20.dp,
                            shape = menuShape,
                            ambientColor = Color.Black.copy(alpha = 0.20f),
                            spotColor = Color.Black.copy(alpha = 0.24f)
                        )
                        .testTag("apple_context_menu")
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .then(
                                if (haze != null) {
                                    Modifier
                                        .liquidOpticalRefraction(
                                            cornerRadius = 20.dp,
                                            config = config,
                                            clipShape = menuShape,
                                            bezelWidth = 20.dp,
                                            maxDisplacement = 28.dp
                                        )
                                        .hazeEffect(haze, liquidGlassStyle(config)) {
                                            inputScale = glassHazeInputScale(config.blurDp)
                                        }
                                } else {
                                    Modifier
                                        .clip(menuShape)
                                        .background(if (apple.isDark) Color(0xAA202024) else Color(0xBBF4F4F8))
                                }
                            )
                    )
                    Box(Modifier.fillMaxWidth().padding(outerPadDp)) {
                    // Single smooth concentric sliding highlight pill behind the menu items (active on BOTH drag hover and tap press!)
                    if (highlightAlpha > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(itemHeightDp)
                                .offset(y = highlightOffsetY)
                                .graphicsLayer { alpha = highlightAlpha }
                                .clip(innerPillShape)
                                .background(highlightColor)
                                .liquidGlassTouchFlash(pressed = activeHighlightIdx != null, shape = innerPillShape, glowStrength = 1.0f)
                        )
                    }

                    Column(Modifier.fillMaxWidth()) {
                        controller.items.forEachIndexed { index, item ->
                            val rowInteraction = remember(index) { MutableInteractionSource() }
                            val isRowPressed by rowInteraction.collectIsPressedAsState()
                            LaunchedEffect(isRowPressed) {
                                if (isRowPressed) pressedRowIdx = index
                                else if (pressedRowIdx == index) pressedRowIdx = null
                            }
                            val isHighlighted = activeHighlightIdx == index
                            val tint by animateColorAsState(
                                targetValue = when {
                                    item.destructive -> apple.systemRed
                                    else -> apple.label
                                },
                                animationSpec = tween(100),
                                label = "context item tint"
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(itemHeightDp)
                                    .onGloballyPositioned { coords ->
                                        if (coords.isAttached) controller.registerItemBounds(index, coords.boundsInRoot())
                                    }
                                    .clickable(
                                        interactionSource = rowInteraction,
                                        indication = null
                                    ) {
                                        AppleHaptics.impact(view)
                                        controller.dismiss()
                                        item.onClick()
                                    }
                                    .testTag("context_menu_item_$index")
                            ) {
                                if (index > 0) {
                                    val hideDivider = activeHighlightIdx == index || activeHighlightIdx == index - 1
                                    val divAlpha by animateFloatAsState(
                                        targetValue = if (hideDivider) 0f else 1f,
                                        animationSpec = tween(100),
                                        label = "context divider alpha"
                                    )
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = apple.separator.copy(alpha = apple.separator.alpha * divAlpha),
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(horizontal = 10.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontSize = 15.5.sp,
                                        fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Medium,
                                        color = tint,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }
        }
    }
}
