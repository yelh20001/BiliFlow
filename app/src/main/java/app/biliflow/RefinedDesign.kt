package app.biliflow

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect

internal fun refinedColorScheme(dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
        primary = Color(0xFF89DADE), onPrimary = Color(0xFF10282A),
        primaryContainer = Color(0xFF173A40), onPrimaryContainer = Color(0xFFB6EFF0),
        secondary = Color(0xFF9DBEC7), onSecondary = Color(0xFF122C34),
        secondaryContainer = Color(0xFF213843), onSecondaryContainer = Color(0xFFC7E3EA),
        background = Color(0xFF11181D), onBackground = Color(0xFFE8EEEF),
        surface = Color(0xFF151D23), onSurface = Color(0xFFE8EEEF),
        surfaceVariant = Color(0xFF26333B), onSurfaceVariant = Color(0xFFACBEC4),
        surfaceContainerLowest = Color(0xFF11181D), surfaceContainerLow = Color(0xFF1B252D),
        surfaceContainer = Color(0xFF202C35), surfaceContainerHigh = Color(0xFF26343E),
        surfaceContainerHighest = Color(0xFF2E3D47), outline = Color(0xFF82969E),
        outlineVariant = Color(0xFF3B4B54), inverseSurface = Color(0xFFE5EEEE),
        inverseOnSurface = Color(0xFF18252C), inversePrimary = Color(0xFF16686D)
    )
} else {
    lightColorScheme(
        primary = Color(0xFF17646B), onPrimary = Color.White,
        primaryContainer = Color(0xFFD0EBEC), onPrimaryContainer = Color(0xFF14444A),
        secondary = Color(0xFF426671), onSecondary = Color.White,
        secondaryContainer = Color(0xFFDDEBED), onSecondaryContainer = Color(0xFF244753),
        background = Color(0xFFF5F7F7), onBackground = Color(0xFF172931),
        surface = Color(0xFFFCFEFE), onSurface = Color(0xFF172931),
        surfaceVariant = Color(0xFFE5EDF0), onSurfaceVariant = Color(0xFF455F69),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF0F4F4),
        surfaceContainer = Color(0xFFEAF0F1), surfaceContainerHigh = Color(0xFFE4ECEE),
        surfaceContainerHighest = Color(0xFFDCE7E9), outline = Color(0xFF718993),
        outlineVariant = Color(0xFFC8D8DC), inverseSurface = Color(0xFF293940),
        inverseOnSurface = Color(0xFFEAF4F5), inversePrimary = Color(0xFF89DADE)
    )
}

internal val refinedTypography = Typography().let {
    it.copy(
        headlineSmall = it.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
        titleLarge = it.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = it.titleMedium.copy(fontWeight = FontWeight.SemiBold, lineHeight = 23.sp),
        bodyMedium = it.bodyMedium.copy(lineHeight = 22.sp)
    )
}

@Composable
internal fun AppearanceStylePicker(selected: UiStyle, onSelect: (UiStyle) -> Unit) {
    Column(
        Modifier.fillMaxWidth().testTag("ui_style_switcher")
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .selectableGroup()
    ) {
        UiStyle.entries.forEachIndexed { index, style ->
            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp))
            val active = style == selected
            Row(
                Modifier.fillMaxWidth().heightIn(min = 54.dp)
                    .selectable(selected = active, role = Role.RadioButton, onClick = { onSelect(style) })
                    .padding(horizontal = 15.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(style.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                if (active) Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
internal fun RefinedBottomNavigation(
    selected: Int,
    onSelect: (Int) -> Unit,
    onSearch: () -> Unit,
    searchOpen: Boolean,
    haze: HazeState,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val height by animateDpAsState(if (compact) 48.dp else 58.dp, spring(dampingRatio = 1f, stiffness = 420f), label = "navigation height")
    val haptic = LocalHapticFeedback.current
    Box(
        modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier.widthIn(max = 526.dp).fillMaxWidth().testTag("refined_bottom_navigation"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f).height(height)) {
                RefinedNavigationGlass(haze, height, Modifier.matchParentSize())
                Row(Modifier.fillMaxSize().padding(3.dp).selectableGroup()) {
                    Destination.entries.forEachIndexed { index, destination ->
                        val active = selected == index
                        val prominent = destination == Destination.Video
                        val itemWeight by animateFloatAsState(
                            if (compact && (active || prominent)) 1.15f else 1f,
                            spring(dampingRatio = 1f, stiffness = 420f),
                            label = "tab emphasis"
                        )
                        val tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                        Column(
                            Modifier.weight(itemWeight).fillMaxHeight().clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primaryContainer
                                    else if (compact && prominent) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent
                                )
                                .selectable(selected = active, role = Role.Tab, onClick = {
                                    if (!active) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(index)
                                }),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            InterfaceIcon(destination.icon, null, Modifier.size(if (compact) 18.dp else 21.dp), tint = tint)
                            Text(destination.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = tint, style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                        }
                    }
                }
            }
            LiquidGlassCircleButton(
                onClick = onSearch, haze = haze, size = 48.dp,
                modifier = Modifier.testTag("refined_search_shortcut")
            ) {
                InterfaceIcon(Icons.Rounded.Search, if (searchOpen) "聚焦搜索" else "搜索视频",
                    Modifier.size(21.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun RefinedNavigationGlass(haze: HazeState, height: Dp, modifier: Modifier = Modifier) {
    val config = LocalGlassConfig.current
    Box(
        modifier.liquidOpticalRefraction(
            cornerRadius = height / 2, config = config, bezelWidth = 15.dp, maxDisplacement = 18.dp
        ).hazeEffect(haze, liquidGlassStyle(config)) { inputScale = glassHazeInputScale(config.blurDp) }
    )
}
