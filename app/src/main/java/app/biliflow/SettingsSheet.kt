@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package app.biliflow

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlin.math.roundToInt

/**
 * Apple Settings-grade full-screen push page (slides in from right to left like other secondary pages).
 */
@Composable
fun AppleSettingsScreen(
    model: MainViewModel,
    onOpenGlassSettings: () -> Unit,
    onBack: () -> Unit
) {
    val apple = LocalAppleColors.current
    val view = LocalView.current
    val currentStyle = parseUiStyle(model.uiStyle)
    val currentAccent = AppleAccent.parse(model.accentColor)
    var qualityExpanded by remember { mutableStateOf(false) }
    val settingsHaze = remember { HazeState() }
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 68.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(apple.systemGroupedBackground)
            .semantics { testTagsAsResourceId = true }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(settingsHaze)
                .background(apple.systemGroupedBackground)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = topInset + 10.dp, bottom = 44.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
                // Section 1: Appearance & Theme (clean Apple hierarchy: style -> mode -> accent -> display)
                AppleGroupedSection(header = "外观与主题") {
                    UiStyle.entries.forEachIndexed { index, style ->
                        if (index > 0) AppleInsetDivider(hasLeadingIcon = false)
                        val active = style == currentStyle
                        AppleListRow(
                            title = style.title,
                            onClick = {
                                AppleHaptics.tick(view)
                                model.updateUiStyle(style.preference)
                            },
                            trailing = {
                                if (active) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = "已选中",
                                        tint = apple.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            },
                            modifier = Modifier.testTag("ui_style_${style.preference}")
                        )
                    }
                    AppleInsetDivider(hasLeadingIcon = false)
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            "外观模式",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = apple.label
                        )
                        Spacer(Modifier.height(10.dp))
                        val themeOptions = listOf("system" to "自动", "white" to "浅色", "dark" to "深色")
                        val selectedThemeIdx = themeOptions.indexOfFirst { it.first == model.theme }.coerceAtLeast(0)
                        AppleSegmentedControl(
                            options = themeOptions.map { it.second },
                            selectedIndex = selectedThemeIdx,
                            onSelect = { model.updateTheme(themeOptions[it].first) },
                            modifier = Modifier.fillMaxWidth().testTag("theme_mode_selector")
                        )
                    }
                    AppleInsetDivider(hasLeadingIcon = false)
                    // Accent Color Swatches (Phone-theme-derived harmonies + curated classics)
                    val swatchContext = androidx.compose.ui.platform.LocalContext.current
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "强调色",
                                style = MaterialTheme.typography.bodyLarge,
                                fontSize = 15.5.sp,
                                color = apple.label,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                currentAccent.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = apple.accent
                            )
                        }
                        @Composable
                        fun AccentSwatchRow(groupLabel: String, items: List<AppleAccent>) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    groupLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = apple.secondaryLabel
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    items.forEach { accent ->
                                        val selected = accent == currentAccent
                                        val swatchColor = remember(swatchContext, apple.isDark, accent) {
                                            resolveAccent(swatchContext, apple.isDark, accent).accent
                                        }
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    AppleHaptics.tick(view)
                                                    model.updateAccentColor(accent.preference)
                                                }
                                                .padding(horizontal = 2.dp, vertical = 2.dp)
                                                .testTag("accent_${accent.preference}")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .then(
                                                        if (selected) Modifier.border(2.dp, apple.label, CircleShape).padding(3.dp)
                                                        else Modifier
                                                    )
                                                    .clip(CircleShape)
                                                    .background(swatchColor),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (selected) {
                                                    Icon(
                                                        Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = if ((swatchColor.red * 0.299f + swatchColor.green * 0.587f + swatchColor.blue * 0.114f) > 0.62f) Color(0xFF141619) else Color.White,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = accent.title.removePrefix("主题"),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 10.sp,
                                                color = if (selected) apple.accent else apple.secondaryLabel,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        AccentSwatchRow("跟随手机主题色", AppleAccent.dynamicEntries)
                        AccentSwatchRow("精选配色", AppleAccent.curatedEntries)
                    }
                    AppleInsetDivider(hasLeadingIcon = false)
                    AppleListRow(
                        title = "界面 HDR 显示",
                        subtitle = "Android 14+ 为标题、图标与导航控件提供 HDR 高光",
                        leading = { AppleIconBadge(Icons.Rounded.AutoAwesome, apple.systemOrange) },
                        trailing = {
                            AppleSwitch(
                                checked = model.interfaceHdr,
                                onCheckedChange = model::updateInterfaceHdr,
                                modifier = Modifier.testTag("interface_hdr")
                            )
                        }
                    )
                    AppleInsetDivider(hasLeadingIcon = true)
                    AppleListRow(
                        title = "普通 UI 边缘高光",
                        subtitle = "为卡片、缩略图与按钮添加柔和白色微描边",
                        leading = { AppleIconBadge(Icons.Rounded.CropSquare, apple.systemBlue) },
                        trailing = {
                            AppleSwitch(
                                checked = model.uiEdgeHighlight,
                                onCheckedChange = model::updateUiEdgeHighlight,
                                modifier = Modifier.testTag("ui_edge_highlight")
                            )
                        }
                    )
                }

                // Section 2: Liquid Glass (only visible when using a glass style)
                AnimatedVisibility(visible = currentStyle.usesGlass) {
                    AppleGroupedSection(
                        header = "液态玻璃",
                        footer = "点击“液态玻璃材质”可在实时预览弹窗中调节通透度、0–48 dp 模糊与折射强度。"
                    ) {
                        AppleListRow(
                            title = "液态玻璃材质",
                            subtitle = "通透 ${(model.glassTransparency * 100).roundToInt()}% · 模糊 ${formatBlurDp(model.glassBlur)} · 高度 ${(model.glassLensHeight * 100).roundToInt()}% · 坡度 ${(model.glassEdgeSlope * 100).roundToInt()}% · 散射 ${(model.glassDispersion * 100).roundToInt()}%",
                            leading = { AppleIconBadge(Icons.Rounded.BlurOn, apple.systemTeal) },
                            showChevron = true,
                            onClick = onOpenGlassSettings,
                            modifier = Modifier.testTag("open_glass_settings")
                        )
                        AppleInsetDivider(hasLeadingIcon = true)
                        AppleListRow(
                            title = "顶部边缘模糊",
                            subtitle = "为状态栏与顶栏下方提供柔和渐进模糊过渡",
                            leading = { AppleIconBadge(Icons.Rounded.Gradient, apple.systemIndigo) },
                            trailing = {
                                AppleSwitch(
                                    checked = model.topEdgeBlur,
                                    onCheckedChange = model::updateTopEdgeBlur,
                                    modifier = Modifier.testTag("top_edge_blur")
                                )
                            }
                        )
                        AppleInsetDivider(hasLeadingIcon = true)
                        AppleListRow(
                            title = "折射光学色彩增强",
                            subtitle = "依据物理光学模拟折射聚光增亮、光程色深与鲜艳度变化",
                            leading = { AppleIconBadge(Icons.Rounded.AutoAwesome, apple.systemPurple) },
                            trailing = {
                                AppleSwitch(
                                    checked = model.glassOpticalColor,
                                    onCheckedChange = model::updateGlassOpticalColor,
                                    modifier = Modifier.testTag("glass_optical_color")
                                )
                            }
                        )
                        AppleInsetDivider(hasLeadingIcon = true)
                        val activeBlurType = parseGlassBlurType(model.glassBlurType)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AppleIconBadge(Icons.Rounded.LensBlur, apple.systemBlue)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "模糊种类",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontSize = 15.5.sp,
                                        color = apple.label
                                    )
                                    Text(
                                        text = activeBlurType.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = apple.secondaryLabel
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GlassBlurType.entries.forEach { blurType ->
                                    val selected = blurType == activeBlurType
                                    Surface(
                                        onClick = {
                                            AppleHaptics.tick(view)
                                            model.updateGlassBlurType(blurType.preference)
                                        },
                                        shape = CircleShape,
                                        color = if (selected) apple.accent else apple.systemFill,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("glass_blur_type_${blurType.preference}")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = blurType.title,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (selected) Color.White else apple.label,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        AppleInsetDivider(hasLeadingIcon = true)
                        AppleGlassTuneRow(
                            icon = Icons.Rounded.Layers,
                            badgeColor = apple.systemBlue,
                            title = "液态玻璃高度",
                            subtitle = "越低越像轻薄清透的浅弧玻璃，折射干净不杂乱；越高越厚凸",
                            valueText = "${(model.glassLensHeight * 100).roundToInt()}%",
                            value = model.glassLensHeight,
                            range = 0.15f..1f,
                            presets = listOf("超薄" to 0.22f, "轻薄" to 0.36f, "适中" to 0.60f, "厚凸" to 0.90f),
                            presetTolerance = 0.07f,
                            presetTagPrefix = "glass_lens_height",
                            sliderTag = "glass_lens_height_slider",
                            onValueChange = model::updateGlassLensHeight
                        )
                        AppleInsetDivider(hasLeadingIcon = true)
                        AppleGlassTuneRow(
                            icon = Icons.Rounded.Waves,
                            badgeColor = apple.systemIndigo,
                            title = "边缘坡度",
                            subtitle = "越低边缘过渡越平缓宽柔，越高折射边越陡峭集中",
                            valueText = "${(model.glassEdgeSlope * 100).roundToInt()}%",
                            value = model.glassEdgeSlope,
                            range = 0f..1f,
                            presets = listOf("极缓" to 0.15f, "平缓" to 0.38f, "适中" to 0.65f, "陡峭" to 0.95f),
                            presetTolerance = 0.08f,
                            presetTagPrefix = "glass_edge_slope",
                            sliderTag = "glass_edge_slope_slider",
                            onValueChange = model::updateGlassEdgeSlope
                        )
                        AppleInsetDivider(hasLeadingIcon = true)
                        AppleGlassTuneRow(
                            icon = Icons.Rounded.ColorLens,
                            badgeColor = apple.systemPink,
                            title = "色彩散射",
                            subtitle = "调整边缘红蓝棱镜色散强度",
                            valueText = "${(model.glassDispersion * 100).roundToInt()}%",
                            value = model.glassDispersion,
                            range = 0f..1f,
                            presets = listOf("无" to 0.0f, "轻柔" to 0.25f, "适中" to 0.50f, "强烈" to 0.90f),
                            presetTolerance = 0.08f,
                            presetTagPrefix = "glass_dispersion",
                            sliderTag = "glass_dispersion_slider",
                            onValueChange = model::updateGlassDispersion
                        )
                        AppleInsetDivider(hasLeadingIcon = true)
                        AppleGlassTuneRow(
                            icon = Icons.Rounded.SwapHoriz,
                            badgeColor = apple.systemTeal,
                            title = "胶囊横向宽度",
                            subtitle = "调整非正圆胶囊（底栏、顶栏、分段标签等）的宽度",
                            valueText = "${(model.glassPillWidth * 100).roundToInt()}%",
                            value = model.glassPillWidth,
                            range = 0.74f..1.05f,
                            presets = listOf("紧凑" to 0.78f, "偏窄" to 0.86f, "适中" to 0.94f, "标准" to 1.00f),
                            presetTolerance = 0.025f,
                            presetTagPrefix = "glass_pill_width",
                            sliderTag = "glass_pill_width_slider",
                            onValueChange = model::updateGlassPillWidth
                        )
                        AppleInsetDivider(hasLeadingIcon = true)
                        AppleGlassTuneRow(
                            icon = Icons.Rounded.Height,
                            badgeColor = apple.systemTeal,
                            title = "胶囊纵向高度",
                            subtitle = "调整非正圆胶囊（底栏、顶栏、分段标签等）的高度",
                            valueText = "${(model.glassPillHeight * 100).roundToInt()}%",
                            value = model.glassPillHeight,
                            range = 0.74f..1.25f,
                            presets = listOf("紧凑" to 0.82f, "偏矮" to 0.90f, "标准" to 1.00f, "偏高" to 1.14f),
                            presetTolerance = 0.03f,
                            presetTagPrefix = "glass_pill_height",
                            sliderTag = "glass_pill_height_slider",
                            onValueChange = model::updateGlassPillHeight
                        )
                    }
                }

                // Section 3: Motion Curves & UI Jelly Deformation
                AppleMotionSettingsSection(model)

                // Section 4: Home & Layout
                AppleGroupedSection(header = "首页与布局") {
                    AppleListRow(
                        title = "首页双列排版",
                        leading = { AppleIconBadge(Icons.Rounded.GridView, apple.systemIndigo) },
                        trailing = {
                            AppleSwitch(
                                checked = model.doubleColumn,
                                onCheckedChange = model::updateDoubleColumn
                            )
                        }
                    )
                    AppleInsetDivider(hasLeadingIcon = true)
                    AppleListRow(
                        title = "视频页标签移至顶栏",
                        subtitle = "将「简介与推荐 / 评论」移至顶部原「正在观看」位置，释放更多浏览空间",
                        leading = { AppleIconBadge(Icons.Rounded.ViewAgenda, apple.systemTeal) },
                        trailing = {
                            AppleSwitch(
                                checked = model.toolbarVideoTabs,
                                onCheckedChange = model::updateToolbarVideoTabs,
                                modifier = Modifier.testTag("toolbar_video_tabs")
                            )
                        }
                    )
                    AppleInsetDivider(hasLeadingIcon = true)
                    AppleListRow(
                        title = "播放器置顶（工具栏下移）",
                        subtitle = "视频播放器紧贴黑色状态栏，液态玻璃控件移至播放器下方并关闭顶部模糊",
                        leading = { AppleIconBadge(Icons.Rounded.SmartDisplay, apple.systemIndigo) },
                        trailing = {
                            AppleSwitch(
                                checked = model.playerTopToolbarBelow,
                                onCheckedChange = model::updatePlayerTopToolbarBelow,
                                modifier = Modifier.testTag("player_top_toolbar_below")
                            )
                        }
                    )
                }

                // Section 4: Playback & Quality
                val qualityTriggerCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
                val qualityOptionBounds = remember { mutableStateMapOf<Int, Rect>() }
                var hoveredQualityId by remember { mutableStateOf<Int?>(null) }
                LaunchedEffect(qualityExpanded) {
                    if (!qualityExpanded) {
                        hoveredQualityId = null
                        qualityOptionBounds.clear()
                    }
                }
                AppleGroupedSection(
                    header = "播放与画质",
                    footer = "新视频优先使用首选清晰度，实际可用画质取决于账号权限与片源。长按“首选清晰度”可直接滑动选择。"
                ) {
                    AppleListRow(
                        title = "首选清晰度",
                        leading = { AppleIconBadge(Icons.Rounded.HighQuality, apple.systemBlue) },
                        trailingText = qualityLabel(model.preferredQuality),
                        showChevron = true,
                        modifier = Modifier
                            .onGloballyPositioned { qualityTriggerCoords[0] = it }
                            .pointerInput(qualityExpanded, model.preferredQuality) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val downPos = down.position
                                    val slop = viewConfiguration.touchSlop
                                    var liftedEarly = false
                                    var cancelled = false
                                    val heldLong = withTimeoutOrNull(220L) {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Main)
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!change.pressed) {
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
                                        qualityExpanded = !qualityExpanded
                                        return@awaitEachGesture
                                    }
                                    if (cancelled || !heldLong) return@awaitEachGesture
                                    AppleHaptics.heavy(view)
                                    if (!qualityExpanded) qualityExpanded = true
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        change.consume()
                                        val liveCoords = qualityTriggerCoords[0]?.takeIf { it.isAttached }
                                        val rootPos = liveCoords?.localToRoot(change.position) ?: change.position
                                        val hitId = qualityOptionBounds.entries.firstOrNull { (_, rect) ->
                                            rootPos.x >= rect.left - 24f && rootPos.x <= rect.right + 24f &&
                                                rootPos.y >= rect.top && rootPos.y <= rect.bottom
                                        }?.key
                                        if (hitId != hoveredQualityId) {
                                            hoveredQualityId = hitId
                                            if (hitId != null) AppleHaptics.tick(view)
                                        }
                                        if (!change.pressed) {
                                            hoveredQualityId?.let { chosen ->
                                                AppleHaptics.impact(view)
                                                model.updatePreferredQuality(chosen)
                                                qualityExpanded = false
                                            }
                                            hoveredQualityId = null
                                            break
                                        }
                                    }
                                }
                            }
                    )
                    AnimatedVisibility(
                        visible = qualityExpanded,
                        enter = expandVertically(
                            animationSpec = spring(dampingRatio = 0.56f, stiffness = 340f),
                            expandFrom = Alignment.Top
                        ) + scaleIn(
                            animationSpec = spring(dampingRatio = 0.56f, stiffness = 360f),
                            initialScale = 0.90f,
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        ) + fadeIn(tween(150)),
                        exit = shrinkVertically(
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                            shrinkTowards = Alignment.Top
                        ) + scaleOut(
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 440f),
                            targetScale = 0.92f,
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        ) + fadeOut(tween(120))
                    ) {
                        val panelShape = RoundedCornerShape(14.dp)
                        Column(
                            Modifier
                                .padding(start = 14.dp, end = 14.dp, bottom = 12.dp)
                                .clip(panelShape)
                                .background(apple.tertiarySystemFill)
                                .padding(4.dp)
                        ) {
                            preferredQualities.forEach { (id, label) ->
                                val selected = model.preferredQuality == id
                                val hovered = hoveredQualityId == id
                                val rowBg = when {
                                    hovered -> apple.accent.copy(alpha = 0.22f)
                                    selected -> apple.accentContainer
                                    else -> Color.Transparent
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { coords ->
                                            if (coords.isAttached) qualityOptionBounds[id] = coords.boundsInRoot()
                                        }
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(rowBg)
                                        .clickable {
                                            AppleHaptics.impact(view)
                                            model.updatePreferredQuality(id)
                                            qualityExpanded = false
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (selected || hovered) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected || hovered) apple.accent else apple.label,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (selected) {
                                        Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = apple.accent)
                                    }
                                }
                            }
                        }
                    }
                    AppleInsetDivider(hasLeadingIcon = true)
                    AppleListRow(
                        title = "画质变更提醒",
                        subtitle = "打开视频时提示首选画质的自动调整",
                        leading = { AppleIconBadge(Icons.Rounded.NotificationsNone, apple.systemPink) },
                        trailing = {
                            AppleSwitch(
                                checked = model.qualityChangeNotice,
                                onCheckedChange = model::updateQualityChangeNotice,
                                modifier = Modifier.testTag("quality_change_notice")
                            )
                        }
                    )
                    AppleInsetDivider(hasLeadingIcon = true)
                    AppleListRow(
                        title = "视频电影灯光",
                        subtitle = "类似 YouTube 的环境光效，全屏与非全屏均随画面色彩呼吸并映入液态玻璃",
                        leading = { AppleIconBadge(Icons.Rounded.WbTwilight, apple.systemOrange) },
                        trailing = {
                            AppleSwitch(
                                checked = model.playerAmbientLight,
                                onCheckedChange = model::updatePlayerAmbientLight,
                                modifier = Modifier.testTag("player_ambient_light")
                            )
                        }
                    )
                    AppleInsetDivider(hasLeadingIcon = true)
                    AppleListRow(
                        title = "左右滑动调整进度",
                        leading = { AppleIconBadge(Icons.Rounded.FastForward, apple.systemGreen) },
                        trailing = {
                            AppleSwitch(
                                checked = model.horizontalSeek,
                                onCheckedChange = model::updateHorizontalSeek
                            )
                        }
                    )
                    AppleInsetDivider(hasLeadingIcon = true)
                    AppleListRow(
                        title = "应用内小窗拖动",
                        subtitle = "关闭后可透过小窗直接滚动下方列表",
                        leading = { AppleIconBadge(Icons.Rounded.PictureInPictureAlt, apple.systemPurple) },
                        trailing = {
                            AppleSwitch(
                                checked = model.miniDragging,
                                onCheckedChange = model::updateMiniDragging,
                                modifier = Modifier.testTag("mini_dragging")
                            )
                        }
                    )
                    AppleInsetDivider(hasLeadingIcon = true)
                    AppleListRow(
                        title = "离开应用时自动画中画",
                        leading = { AppleIconBadge(Icons.AutoMirrored.Rounded.OpenInNew, apple.systemTeal) },
                        trailing = {
                            AppleSwitch(
                                checked = model.pipEnabled,
                                onCheckedChange = model::updatePipEnabled
                            )
                        }
                    )
                }

                // Section 5: Danmaku Style (Apple Grouped)
                AppleDanmakuSettingsSection(model)

                // Footer About
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "BiliFlow ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.labelMedium,
                        color = apple.secondaryLabel
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "原生客户端 · 非官方应用",
                        style = MaterialTheme.typography.labelSmall,
                        color = apple.tertiaryLabel
                    )
                }
        }
        OolongFloatingOverlayTopBar(
            title = "设置",
            haze = settingsHaze,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun AppleDanmakuSettingsSection(model: MainViewModel) {
    val apple = LocalAppleColors.current
    val style = model.danmakuStyle
    AppleGroupedSection(
        header = "弹幕样式",
        footer = "三种类型可独立开启；播放器总开关控制全部弹幕。视频与直播共用样式。"
    ) {
        AppleDanmakuSliderRow("透明度", "${(style.opacity * 100).roundToInt()}%", "dm_opacity", style.opacity, 0f..1f) {
            model.updateDanmakuStyle(style.copy(opacity = it))
        }
        AppleInsetDivider(hasLeadingIcon = false)
        AppleDanmakuSliderRow("描边粗细", "${style.outlineDp.roundToInt()} dp", "dm_outline", style.outlineDp, 0f..4f) {
            model.updateDanmakuStyle(style.copy(outlineDp = it))
        }
        AppleInsetDivider(hasLeadingIcon = false)
        AppleDanmakuSliderRow("字体大小", "${(style.fontScale * 100).roundToInt()}%", "dm_font", style.fontScale, 0.5f..2f) {
            model.updateDanmakuStyle(style.copy(fontScale = it))
        }
        AppleInsetDivider(hasLeadingIcon = false)
        AppleDanmakuSliderRow("弹幕速度", "${(style.speed * 100).roundToInt()}%", "dm_speed", style.speed, 0.5f..2f) {
            model.updateDanmakuStyle(style.copy(speed = it))
        }
        AppleInsetDivider(hasLeadingIcon = false)
        AppleDanmakuSliderRow("显示区域", "${(style.area * 100).roundToInt()}%", "dm_area", style.area, 0.25f..1f) {
            model.updateDanmakuStyle(style.copy(area = it))
        }
        AppleInsetDivider(hasLeadingIcon = false)
        AppleListRow(
            title = "滚动弹幕",
            trailing = {
                AppleSwitch(style.scrollingEnabled, { model.updateDanmakuStyle(style.copy(scrollingEnabled = it)) }, Modifier.testTag("dm_scrolling"))
            }
        )
        AppleInsetDivider(hasLeadingIcon = false)
        AppleListRow(
            title = "顶部弹幕",
            trailing = {
                AppleSwitch(style.topEnabled, { model.updateDanmakuStyle(style.copy(topEnabled = it)) }, Modifier.testTag("dm_top"))
            }
        )
        AppleInsetDivider(hasLeadingIcon = false)
        AppleListRow(
            title = "底部弹幕",
            trailing = {
                AppleSwitch(style.bottomEnabled, { model.updateDanmakuStyle(style.copy(bottomEnabled = it)) }, Modifier.testTag("dm_bottom"))
            }
        )
        AppleInsetDivider(hasLeadingIcon = false)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { model.updateDanmakuStyle(DanmakuStyle()) }
                .padding(vertical = 13.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "恢复默认弹幕样式",
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                color = apple.accent
            )
        }
    }
}

@Composable
private fun AppleDanmakuSliderRow(
    title: String,
    valueText: String,
    tag: String,
    current: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val apple = LocalAppleColors.current
    val motion = LocalMotionConfig.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val dragged by interactionSource.collectIsDraggedAsState()
    val active = pressed || dragged
    val thumbW by animateDpAsState(if (active) (26f * motion.deformScale(1.31f)).coerceIn(26f, 38f).dp else 26.dp, motion.jellySpring(400f), label = "slider thumb w")
    val thumbH by animateDpAsState(if (active) (20f * motion.deformScale(1.20f)).coerceIn(20f, 28f).dp else 20.dp, motion.jellySpring(400f), label = "slider thumb h")
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontSize = 15.sp, color = apple.label, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.bodyMedium, fontSize = 13.5.sp, color = apple.secondaryLabel)
        }
        Slider(
            value = current,
            onValueChange = onChange,
            valueRange = range,
            interactionSource = interactionSource,
            thumb = {
                Box(
                    Modifier
                        .size(width = thumbW, height = thumbH)
                        .liquidGlassPressPhysics(
                            pressed = active,
                            shape = CircleShape,
                            expandScaleX = 1.12f,
                            expandScaleY = 1.08f,
                            glowStrength = 1.2f
                        )
                        .shadow(if (active) 6.dp else 2.dp, CircleShape, clip = false)
                        .clip(CircleShape)
                        .background(if (active) Color.White.copy(alpha = 0.84f) else Color.White)
                        .liquidGlassRimHighlight(CircleShape, width = 0.85.dp, intensity = if (active) 1.3f else 0.75f)
                )
            },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = apple.accent,
                inactiveTrackColor = apple.systemFill
            ),
            modifier = Modifier.fillMaxWidth().testTag(tag)
        )
    }
}

@Composable
private fun AppleGlassTuneRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    badgeColor: Color,
    title: String,
    subtitle: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    presets: List<Pair<String, Float>>,
    presetTolerance: Float,
    presetTagPrefix: String,
    sliderTag: String,
    onValueChange: (Float) -> Unit
) {
    val apple = LocalAppleColors.current
    val view = LocalView.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppleIconBadge(icon, badgeColor)
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontSize = 15.5.sp,
                    color = apple.label
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = apple.secondaryLabel
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = apple.accent
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presets.forEach { (label, presetVal) ->
                val selected = kotlin.math.abs(value - presetVal) < presetTolerance
                Surface(
                    onClick = {
                        AppleHaptics.tick(view)
                        onValueChange(presetVal)
                    },
                    shape = CircleShape,
                    color = if (selected) apple.accent else apple.systemFill,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${presetTagPrefix}_${(presetVal * 100).roundToInt()}")
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) Color.White else apple.label,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = apple.accent,
                inactiveTrackColor = apple.systemFill
            ),
            modifier = Modifier.fillMaxWidth().testTag(sliderTag)
        )
    }
}

@Composable
private fun AppleMotionSettingsSection(model: MainViewModel) {
    val apple = LocalAppleColors.current
    val view = LocalView.current
    val motion = LocalMotionConfig.current
    val activePreset = motion.matchingPreset()
    var demoToggled by remember { mutableStateOf(false) }
    val demoTouch = rememberLiquidTouchState()
    val demoOffset by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (demoToggled) 1f else 0f,
        animationSpec = motion.jellySpring(360f),
        label = "motion demo offset"
    )
    AppleGroupedSection(
        header = "动效与形变",
        footer = "全局应用 Apple 弹簧物理曲线与液态果冻按压形变；数值越大，回弹与形变越饱满 Q 弹。"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppleIconBadge(Icons.Rounded.Animation, apple.systemPurple)
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "动画曲线预设",
                        style = MaterialTheme.typography.bodyLarge,
                        fontSize = 15.5.sp,
                        color = apple.label
                    )
                    Text(
                        text = activePreset?.subtitle ?: "自定义弹性回弹、速度与 UI 形变参数",
                        style = MaterialTheme.typography.bodySmall,
                        color = apple.secondaryLabel
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MotionPreset.entries.forEach { preset ->
                    val selected = activePreset == preset
                    Surface(
                        onClick = {
                            AppleHaptics.tick(view)
                            model.applyMotionPreset(preset)
                        },
                        shape = CircleShape,
                        color = if (selected) apple.accent else apple.systemFill,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("motion_preset_${preset.preference}")
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = preset.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) Color.White else apple.label,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            // Live interactive jelly preview pill
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(apple.tertiarySystemFill)
                    .clickable {
                        AppleHaptics.impact(view)
                        demoToggled = !demoToggled
                    }
                    .padding(5.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                val pillW = maxWidth * 0.42f
                val travel = maxWidth - pillW
                Box(
                    modifier = Modifier
                        .offset(x = travel * demoOffset)
                        .width(pillW)
                        .fillMaxHeight()
                        .liquidTouchDeform(demoTouch)
                        .then(
                            Modifier.liquidGlassPressPhysics(
                                pressed = demoTouch.pressed,
                                shape = CircleShape,
                                expandScaleX = 1.12f,
                                expandScaleY = 1.14f,
                                glowStrength = 1.0f
                            )
                        )
                        .shadow(3.dp, CircleShape, clip = false)
                        .clip(CircleShape)
                        .background(apple.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (demoToggled) "再次点击回弹" else "点击体验果冻",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }
        AppleInsetDivider(hasLeadingIcon = true)
        AppleDanmakuSliderRow(
            title = "弹性回弹强度",
            valueText = "${(model.motionBounce * 100).roundToInt()}%",
            tag = "motion_bounce_slider",
            current = model.motionBounce,
            range = 0f..1f,
            onChange = model::updateMotionBounce
        )
        AppleInsetDivider(hasLeadingIcon = false)
        AppleDanmakuSliderRow(
            title = "动画响应速度",
            valueText = String.format(java.util.Locale.US, "%.2fx", model.motionSpeed),
            tag = "motion_speed_slider",
            current = model.motionSpeed,
            range = 0.6f..1.5f,
            onChange = model::updateMotionSpeed
        )
        AppleInsetDivider(hasLeadingIcon = false)
        AppleDanmakuSliderRow(
            title = "UI 按压形变",
            valueText = "${(model.motionDeform * 100).roundToInt()}%",
            tag = "motion_deform_slider",
            current = model.motionDeform,
            range = 0f..2f,
            onChange = model::updateMotionDeform
        )
        AppleInsetDivider(hasLeadingIcon = false)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    AppleHaptics.tick(view)
                    model.resetMotionConfig()
                }
                .padding(vertical = 13.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "恢复默认果冻动效",
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                color = apple.accent
            )
        }
    }
}
