package app.biliflow

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Authentic iOS-style 51x31dp toggle switch with spring thumb and haptic feedback.
 */
@Composable
fun AppleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val apple = LocalAppleColors.current
    val motion = LocalMotionConfig.current
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    LaunchedEffect(pressed) { if (pressed && enabled) AppleHaptics.tick(view) }
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> apple.tertiarySystemFill
            checked -> apple.systemGreen
            else -> if (apple.isDark) Color(0xFF39393D) else Color(0xFFE9E9EA)
        },
        animationSpec = motion.smoothSpring(440f),
        label = "apple switch track"
    )
    // Enlarged liquid glass thumb expands past BOTH top and bottom of the 31dp track when pressed
    val thumbWidth by animateDpAsState(
        targetValue = if (pressed && enabled) (27f * motion.deformScale(1.33f)).coerceIn(27f, 40f).dp else 27.dp,
        animationSpec = motion.jellySpring(400f),
        label = "apple switch thumb width"
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (pressed && enabled) (27f * motion.deformScale(1.30f)).coerceIn(27f, 38f).dp else 27.dp,
        animationSpec = motion.jellySpring(400f),
        label = "apple switch thumb height"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) (47.dp - thumbWidth) else 0.dp,
        animationSpec = motion.snappySpring(480f),
        label = "apple switch thumb"
    )
    val thumbFill by animateColorAsState(
        targetValue = when {
            !enabled -> Color.White.copy(alpha = 0.7f)
            pressed -> Color.White.copy(alpha = 0.86f)
            else -> Color.White
        },
        animationSpec = motion.smoothSpring(520f),
        label = "apple switch thumb fill"
    )
    Box(
        modifier = modifier
            .size(width = 51.dp, height = 31.dp)
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null
            ) {
                AppleHaptics.impact(view)
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.CenterStart
    ) {
        // Clipped track lives in its own layer so the pressed thumb can overflow top & bottom cleanly
        Box(
            Modifier
                .matchParentSize()
                .clip(CircleShape)
                .background(trackColor)
        )
        Box(
            Modifier
                .padding(horizontal = 2.dp)
                .offset(x = thumbOffset)
                .requiredSize(width = thumbWidth, height = thumbHeight)
                .shadow(elevation = if (enabled) (if (pressed) 6.dp else 2.dp) else 0.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .background(thumbFill)
                .liquidGlassTouchFlash(pressed = pressed && enabled, shape = CircleShape, glowStrength = 1.15f)
        )
    }
}

/**
 * Authentic iOS segmented control with spring-animated sliding pill indicator.
 */
@Composable
fun AppleSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 36.dp
) {
    val apple = LocalAppleColors.current
    val view = LocalView.current
    val safeIndex = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))
    val trackColor = if (apple.isDark) Color(0xFF2C2C2E) else Color(0x1F767680)
    val thumbColor = if (apple.isDark) Color(0xFF48484A) else Color.White

    Box(
        modifier = modifier
            .height(height)
            .selectableGroup()
    ) {
        // Dedicated clipped track layer so the pressed pill overflows above & below cleanly
        Box(
            Modifier
                .matchParentSize()
                .clip(CircleShape)
                .background(trackColor)
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp)
        ) {
            val segMotion = LocalMotionConfig.current
            val count = options.size.coerceAtLeast(1)
            val segmentWidth = maxWidth / count
            val indicatorOffset by animateDpAsState(
                targetValue = segmentWidth * safeIndex,
                animationSpec = segMotion.interactiveSpring(420f),
                label = "apple segment indicator"
            )
            var anyPressed by remember { mutableStateOf(false) }
            val pressScaleX by animateFloatAsState(
                targetValue = if (anyPressed) segMotion.deformScale(1.08f) else 1f,
                animationSpec = segMotion.jellySpring(380f),
                label = "apple segment scaleX"
            )
            val pressScaleY by animateFloatAsState(
                targetValue = if (anyPressed) segMotion.deformScale(1.30f) else 1f,
                animationSpec = segMotion.jellySpring(380f),
                label = "apple segment scaleY"
            )
            Box(
                Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = pressScaleX
                        scaleY = pressScaleY
                    }
                    .shadow(if (apple.isDark) 0.dp else 1.5.dp, CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(thumbColor)
                    .liquidGlassTouchFlash(pressed = anyPressed, shape = CircleShape, glowStrength = 1.0f)
            )
            val density = LocalDensity.current
            val glassConfig = LocalGlassConfig.current
            val targetOffset = segmentWidth * safeIndex
            val segSlideMotion = if (segmentWidth.value > 0.1f) {
                (abs(indicatorOffset.value - targetOffset.value) / segmentWidth.value).coerceIn(0f, 1f)
            } else 0f
            val segRefractAlpha = maxOf(if (anyPressed) 0.9f else 0f, (segSlideMotion * 2.2f).coerceIn(0f, 1f))
            val segDropletRect = with(density) {
                val segW = segmentWidth.toPx()
                val innerH = maxHeight.toPx()
                val cx = indicatorOffset.toPx() + segW * 0.5f
                val cy = innerH * 0.5f
                val hw = (segW * 0.5f * pressScaleX).coerceAtLeast(1f)
                val hh = (innerH * 0.5f * pressScaleY).coerceAtLeast(1f)
                Rect(cx - hw, cy - hh, cx + hw, cy + hh)
            }
            Row(
                Modifier
                    .fillMaxSize()
                    .liquidDropletContentRefraction(
                        dropletRect = segDropletRect,
                        dropletAlpha = segRefractAlpha,
                        config = glassConfig
                    )
            ) {
                options.forEachIndexed { index, label ->
                    val active = index == safeIndex
                    val segInteraction = remember(index) { MutableInteractionSource() }
                    val segPressed by segInteraction.collectIsPressedAsState()
                    LaunchedEffect(segPressed) { if (segPressed) anyPressed = true else if (!segPressed) anyPressed = false }
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .selectable(
                                selected = active,
                                role = Role.Tab,
                                interactionSource = segInteraction,
                                indication = null
                            ) {
                                if (!active) {
                                    AppleHaptics.tick(view)
                                    onSelect(index)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelLarge,
                            fontSize = 13.5.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) apple.label else apple.secondaryLabel
                        )
                    }
                }
            }
        }
    }
}

/**
 * Classic iOS Settings rounded-square tinted icon badge (30x30dp).
 */
@Composable
fun AppleIconBadge(
    icon: ImageVector,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    size: Dp = 30.dp,
    iconSize: Dp = 17.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * iOS Inset Grouped List Section container with optional header and footer captions.
 */
@Composable
fun AppleGroupedSection(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    cardColor: Color = LocalAppleColors.current.secondarySystemGroupedBackground,
    content: @Composable ColumnScope.() -> Unit
) {
    val apple = LocalAppleColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        if (!header.isNullOrBlank()) {
            Text(
                text = header,
                style = MaterialTheme.typography.bodySmall,
                color = apple.secondaryLabel,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 7.dp)
            )
        }
        Surface(
            color = cardColor,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().subtleWhiteEdge(RoundedCornerShape(16.dp))
        ) {
            Column(Modifier.fillMaxWidth(), content = content)
        }
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = apple.secondaryLabel,
                lineHeight = 17.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp)
            )
        }
    }
}

/**
 * Hairline 0.5dp iOS separator, inset to align with text after a leading icon badge.
 */
@Composable
fun AppleInsetDivider(
    hasLeadingIcon: Boolean = true,
    startIndent: Dp = if (hasLeadingIcon) 58.dp else 16.dp
) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startIndent),
        thickness = 0.5.dp,
        color = LocalAppleColors.current.separator
    )
}

/**
 * Standard Apple HIG inset-grouped list row (50dp min height).
 */
@Composable
fun AppleListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailingText: String? = null,
    showChevron: Boolean = false,
    destructive: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val apple = LocalAppleColors.current
    val titleColor = if (destructive) apple.systemRed else apple.label
    val rowModifier = modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = 50.dp)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = 16.dp, vertical = 11.dp)

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 15.5.sp,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = apple.secondaryLabel,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            trailing()
        } else {
            if (!trailingText.isNullOrBlank()) {
                Text(
                    text = trailingText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 14.sp,
                    color = apple.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showChevron) Spacer(Modifier.width(4.dp))
            }
            if (showChevron) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = apple.tertiaryLabel,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

/**
 * Standard iOS modal sheet header with 36x5dp grabber pill, centered title, and circular dismiss button.
 */
@Composable
fun AppleSheetHeader(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val apple = LocalAppleColors.current
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .size(width = 36.dp, height = 5.dp)
                .clip(CircleShape)
                .background(apple.tertiaryLabel)
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = apple.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center)
            )
            Surface(
                onClick = onClose,
                shape = CircleShape,
                color = apple.secondarySystemFill,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(30.dp)
                    .testTag("sheet_close_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = apple.secondaryLabel,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = apple.separator)
    }
}

/**
 * Authentic iOS centered alert dialog with hairline action dividers.
 */
@Composable
fun AppleAlertDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    cancelLabel: String = "取消",
    destructive: Boolean = false
) {
    val apple = LocalAppleColors.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (apple.isDark) Color(0xFF252527) else Color(0xFFF9F9FB),
            tonalElevation = 0.dp,
            shadowElevation = 18.dp,
            modifier = Modifier
                .padding(horizontal = 42.dp)
                .widthIn(max = 310.dp)
                .fillMaxWidth()
                .liquidGlassRimHighlight(RoundedCornerShape(20.dp), width = 0.85.dp, intensity = 0.85f)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = apple.label,
                        textAlign = TextAlign.Center
                    )
                    if (message.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = apple.secondaryLabel,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp
                        )
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = apple.separator)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = cancelLabel,
                            style = MaterialTheme.typography.bodyLarge,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Normal,
                            color = apple.accent
                        )
                    }
                    VerticalDivider(thickness = 0.5.dp, color = apple.separator)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(onClick = onConfirm),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = confirmLabel,
                            style = MaterialTheme.typography.bodyLarge,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (destructive) apple.systemRed else apple.accent
                        )
                    }
                }
            }
        }
    }
}

/**
 * iOS 26 Liquid Glass Floating Tab Bar with spring sliding selection lens and detached Search orb.
 */
@Composable
fun AppleFloatingTabBar(
    selected: Int,
    onSelect: (Int) -> Unit,
    onSearch: () -> Unit,
    searchOpen: Boolean,
    haze: HazeState,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val apple = LocalAppleColors.current
    val config = LocalGlassConfig.current
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val compactState = animateFloatAsState(
        targetValue = if (compact) 1f else 0f,
        animationSpec = motion.smoothSpring(360f),
        label = "apple tabbar compact"
    )
    val barScale: () -> Float = { 1f - 0.14f * compactState.value.coerceIn(0f, 1f) }
    val destinations = Destination.entries
    val safeSelected = selected.coerceIn(0, destinations.lastIndex)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        val wf = config.pillWidthScale.coerceIn(0.74f, 1.05f)
        val hf = config.pillHeightScale.coerceIn(0.74f, 1.25f)
        val barHeight = (58f * hf).coerceIn(44f, 74f).dp
        Row(
            modifier = Modifier
                .widthIn(max = (358f * wf).coerceIn(272f, 440f).dp)
                .fillMaxWidth()
                .testTag("apple_bottom_navigation"),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Main floating Liquid Glass Tab Pill (fixed-size GPU scaling -> zero recomposition/reallocation!)
            ScaledGlassLayout(
                scale = barScale,
                modifier = Modifier.weight(1f),
                contentModifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight),
                backdrop = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .liquidOpticalRefraction(
                                cornerRadius = barHeight / 2,
                                config = config,
                                bezelWidth = 22.dp,
                                maxDisplacement = 30.dp,
                                haze = haze
                            )
                            .reliableLiquidHazeEffect(haze, liquidGlassStyle(config), glassHazeInputScale(config.blurDp))
                            .liquidGlassRimHighlight(CircleShape, width = 0.9.dp, intensity = 1.0f)
                    )
                }
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                        .selectableGroup()
                ) {
                    val slotWidth = maxWidth / destinations.size
                    val lensOffset by animateDpAsState(
                        targetValue = slotWidth * safeSelected,
                        animationSpec = motion.interactiveSpring(420f),
                        label = "apple tab lens"
                    )
                    var tabPressed by remember { mutableStateOf(false) }
                    val lensScaleX by animateFloatAsState(
                        targetValue = if (tabPressed) motion.deformScale(1.12f) else 1f,
                        animationSpec = motion.jellySpring(380f),
                        label = "apple tab lens scaleX"
                    )
                    val lensScaleY by animateFloatAsState(
                        targetValue = if (tabPressed) motion.deformScale(1.26f) else 1f,
                        animationSpec = motion.jellySpring(380f),
                        label = "apple tab lens scaleY"
                    )
                    val density = LocalDensity.current
                    val targetTabOffset = slotWidth * safeSelected
                    val tabSlideMotion = if (slotWidth.value > 0.1f) {
                        (abs(lensOffset.value - targetTabOffset.value) / slotWidth.value).coerceIn(0f, 1f)
                    } else 0f
                    val tabRefractAlpha = maxOf(if (tabPressed) 0.95f else 0f, (tabSlideMotion * 2.2f).coerceIn(0f, 1f))
                    val applePillFill = if (apple.isDark) Color.White.copy(alpha = 0.14f) else apple.accent.copy(alpha = 0.12f)
                    UnifiedSlidingDroplet(
                        haze = haze,
                        config = config,
                        baseWidth = slotWidth,
                        baseHeight = maxHeight,
                        offsetXPx = { with(density) { lensOffset.toPx() } },
                        scaleX = { lensScaleX },
                        scaleY = { lensScaleY },
                        glassAlpha = { tabRefractAlpha },
                        sheenAlpha = { if (tabPressed) 1f else 0f },
                        pillFill = applePillFill,
                        darkSurface = apple.isDark,
                        pressedFlash = tabPressed
                    )
                    val tabDropletRect = with(density) {
                        val segW = slotWidth.toPx()
                        val innerH = maxHeight.toPx()
                        val cx = lensOffset.toPx() + segW * 0.5f
                        val cy = innerH * 0.5f
                        val hw = (segW * 0.5f * lensScaleX).coerceAtLeast(1f)
                        val hh = (innerH * 0.5f * lensScaleY).coerceAtLeast(1f)
                        Rect(cx - hw, cy - hh, cx + hw, cy + hh)
                    }
                    Row(
                        Modifier
                            .fillMaxSize()
                            .liquidDropletContentRefraction(
                                dropletRect = tabDropletRect,
                                dropletAlpha = tabRefractAlpha,
                                config = config
                            )
                    ) {
                        destinations.forEachIndexed { index, destination ->
                            val active = index == safeSelected
                            val tabInteraction = remember(index) { MutableInteractionSource() }
                            val isTabDown by tabInteraction.collectIsPressedAsState()
                            LaunchedEffect(isTabDown) { tabPressed = isTabDown }
                            val tint by animateColorAsState(
                                targetValue = if (active) apple.accent else apple.label.copy(alpha = 0.78f),
                                animationSpec = tween(160),
                                label = "tab tint"
                            )
                            val iconScale by animateFloatAsState(
                                targetValue = if (isTabDown) 1.14f else if (active) 1.06f else 1f,
                                animationSpec = AppleMotion.bouncy(),
                                label = "tab icon scale"
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .selectable(
                                        selected = active,
                                        role = Role.Tab,
                                        interactionSource = tabInteraction,
                                        indication = null
                                    ) {
                                        if (!active) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelect(index)
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                InterfaceIcon(
                                    destination.icon,
                                    null,
                                    Modifier
                                        .size(22.dp)
                                        .graphicsLayer {
                                            val cp = compactState.value.coerceIn(0f, 1f)
                                            val s = iconScale * (1f + 0.16f * cp)
                                            scaleX = s
                                            scaleY = s
                                        },
                                    tint = tint
                                )
                                Box(
                                    modifier = Modifier
                                        .clipToBounds()
                                        .layout { measurable, constraints ->
                                            val label = measurable.measure(constraints)
                                            val cp = compactState.value.coerceIn(0f, 1f)
                                            val height = (label.height * (1f - cp)).roundToInt()
                                            layout(label.width, height) { label.placeRelative(0, 0) }
                                        }
                                        .graphicsLayer {
                                            val cp = compactState.value.coerceIn(0f, 1f)
                                            alpha = (1f - cp * 1.65f).coerceIn(0f, 1f)
                                            val ls = 1f - 0.14f * cp
                                            scaleX = ls
                                            scaleY = ls
                                            transformOrigin = TransformOrigin(0.5f, 0f)
                                        }
                                        .padding(top = 1.5.dp)
                                ) {
                                    Text(
                                        text = destination.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = tint,
                                        fontSize = 10.5.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Detached Liquid Glass Search Orb (iOS 26 Tab Bar pattern)
            LiquidGlassCircleButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSearch()
                },
                haze = haze,
                size = 56.dp,
                scale = barScale,
                modifier = Modifier.testTag("apple_search_shortcut")
            ) {
                InterfaceIcon(
                    Icons.Rounded.Search,
                    if (searchOpen) "聚焦搜索" else "搜索视频",
                    Modifier.size(22.dp).graphicsLayer {
                        val s = 1f + 0.12f * compactState.value.coerceIn(0f, 1f)
                        scaleX = s
                        scaleY = s
                    },
                    tint = if (searchOpen) apple.accent else apple.label
                )
            }
        }
    }
}

/**
 * Apple HIG ContentUnavailableView-style empty state.
 */
@Composable
fun AppleEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val apple = LocalAppleColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = apple.tertiaryLabel,
            modifier = Modifier.size(44.dp)
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = apple.label,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = apple.secondaryLabel,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Apple HIG clean error state with primary tinted retry button.
 */
@Composable
fun AppleErrorCard(
    message: String,
    retry: () -> Unit,
    official: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val apple = LocalAppleColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = apple.secondarySystemGroupedBackground,
        border = BorderStroke(0.5.dp, apple.separator),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = apple.secondaryLabel,
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = apple.label,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = retry,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = apple.accent, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Text("重试", fontWeight = FontWeight.SemiBold)
                }
                if (official != null) {
                    FilledTonalButton(
                        onClick = official,
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = apple.secondarySystemFill,
                            contentColor = apple.label
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                    ) {
                        Text("官方页面", fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}
