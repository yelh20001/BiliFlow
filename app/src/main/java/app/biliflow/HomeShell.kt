@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package app.biliflow

import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.TextStyle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlin.math.roundToInt

@Composable fun HomeShell(model: MainViewModel, tab: Int, onTab: (Int) -> Unit, openVideo: (Video) -> Unit, openLive: (Long) -> Unit,
    login: () -> Unit, web: (String) -> Unit, library: (String) -> Unit, settings: () -> Unit,
    searchOpen: Boolean, setSearchOpen: (Boolean) -> Unit, input: String, setInput: (String) -> Unit, onBottomBarHeight: (Int) -> Unit = {}, openDynamic: (String) -> Unit,
    showGestureBlurVeil: Boolean = false, gestureBlurAlpha: () -> Float = { 0f }) {
    val haze = remember { HazeState() }
    val liveList = rememberLazyListState()
    val list = rememberLazyStaggeredGridState()
    val rootDynamicList = rememberLazyListState()
    var dynamicList by remember { mutableStateOf(rootDynamicList) }
    val pageStates = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val statusHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val refined = LocalUiStyle.current == UiStyle.Refined
    val toolbarHeight = if (refined) 72.dp else 64.dp
    val initialHeaderHeight = toolbarHeight + statusHeight
    var headerPx by remember { mutableFloatStateOf(with(density) { initialHeaderHeight.toPx() }) }
    var videoRefreshTrigger by remember { mutableIntStateOf(0) }
    // Enable scroll-driven top/bottom glass compaction across ALL three feed tabs: Live (0), Video (1), Dynamic (2)
    val chrome = rememberScrollChromeState(tab in 0..2 && !(tab == 1 && searchOpen))
    val liveAtTop = !liveList.canScrollBackward
    val atTop = !list.canScrollBackward
    val dynamicAtTop = !dynamicList.canScrollBackward
    LaunchedEffect(tab, searchOpen, model.dynamicAuthor?.id) { chrome.expand() }
    LaunchedEffect(liveAtTop, atTop, dynamicAtTop, tab) {
        if ((tab == 0 && liveAtTop) || (tab == 1 && atTop) || (tab == 2 && dynamicAtTop)) chrome.expand()
    }
    LaunchedEffect(model.query) { list.scrollToItem(0); chrome.expand() }
    LaunchedEffect(model.popularMode) { if (model.popularMode) model.search("") }

    // Permanent bars that smoothly compact on downward scroll & expand on upward scroll
    // Driven via Animatable + snapshotFlow so flipping chrome.compact causes ZERO HomeShell recomposition!
    val motion = LocalMotionConfig.current
    val compactProgressAnim = remember { Animatable(0f) }
    LaunchedEffect(chrome, tab, searchOpen, motion) {
        snapshotFlow { chrome.compact && tab in 0..2 && !searchOpen }
            .distinctUntilChanged()
            .collectLatest { isCompact ->
                compactProgressAnim.animateTo(
                    targetValue = if (isCompact) 1f else 0f,
                    animationSpec = motion.smoothSpring(360f)
                )
            }
    }
    val compactProgressState = compactProgressAnim.asState()
    val initialTab = remember { tab }
    val visitedTabs = remember { mutableStateListOf(tab) }
    val tabOrder = remember { mutableStateListOf(tab) }
    val pageAlphas = remember { Array(4) { idx -> Animatable(if (idx == initialTab) 1f else 0f) } }
    LaunchedEffect(tab) {
        if (tab !in visitedTabs) visitedTabs.add(tab)
        val incoming = pageAlphas[tab]
        if (incoming.value == 0f) {
            tabOrder.remove(tab)
            tabOrder.add(tab)
        }
        val incomingIndex = tabOrder.indexOf(tab)
        // If the user returns to a page already visible mid-dissolve, keep its
        // layer in place and fade the pages covering it.
        coroutineScope {
            for (page in tabOrder.drop(incomingIndex + 1)) {
                launch { pageAlphas[page].animateTo(0f, motion.smoothSpring(440f)) }
            }
            incoming.animateTo(1f, motion.smoothSpring(400f))
        }
        for (page in tabOrder.take(incomingIndex)) pageAlphas[page].snapTo(0f)
    }
    val searchExpand by animateFloatAsState(
        targetValue = if (searchOpen && tab == 1) 1f else 0f,
        animationSpec = motion.jellySpring(380f),
        label = "continuous search morph"
    )
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(searchOpen, tab) {
        if (searchOpen && tab == 1) {
            kotlinx.coroutines.delay(120)
            runCatching { searchFocus.requestFocus() }
        }
    }
    val title = when (tab) { 1 -> videoFeedTitle(model); 2 -> model.dynamicAuthor?.let { "${it.name}的动态" } ?: "关注动态"; else -> Destination.entries[tab].label }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .nestedScroll(chrome)
                .hazeSource(haze)
                .background(MaterialTheme.colorScheme.background)
        ) {
            for (page in 0..3) {
                if (page !in visitedTabs) continue
                val isCurrent = page == tab
                val pageAlpha = pageAlphas[page]
                key(page) {
                    pageStates.SaveableStateProvider(page) {
                        val pageBackground = if (page == 3 && refined) LocalAppleColors.current.systemGroupedBackground
                            else MaterialTheme.colorScheme.background
                        Box(
                            Modifier
                                .fillMaxSize()
                                .zIndex(tabOrder.indexOf(page).toFloat())
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(constraints)
                                    layout(placeable.width, placeable.height) {
                                        if (isCurrent || pageAlpha.value > 0f) {
                                            placeable.placeRelative(0, 0)
                                        }
                                    }
                                }
                                .graphicsLayer { alpha = pageAlpha.value }
                                .background(pageBackground)
                                .testTag("home_page_$page")
                                .then(if (!isCurrent) Modifier.clearAndSetSemantics { } else Modifier)
                        ) {
                            when (page) {
                                0 -> NativeLiveScreen(model, openLive, login, initialHeaderHeight, liveList)
                                1 -> VideoFeed(model, openVideo, login, list, initialHeaderHeight, refreshTrigger = videoRefreshTrigger)
                                2 -> key(model.account?.id) {
                                    NativeDynamicScreen(
                                        model = model,
                                        onVideo = openVideo,
                                        onWeb = web,
                                        onLogin = login,
                                        topPadding = initialHeaderHeight,
                                        list = rootDynamicList,
                                        onDynamic = openDynamic,
                                        active = isCurrent,
                                        onActiveList = { dynamicList = it },
                                        haze = haze,
                                        compactProgress = { compactProgressState.value.coerceIn(0f, 1f) }
                                    )
                                }
                                else -> Box(
                                    Modifier
                                        .fillMaxSize()
                                        .padding(top = statusHeight)
                                ) { ProfileScreen(model, library, settings, login) }
                            }
                        }
                    }
                }
            }
        }
        val liquid = isLiquidStyle()
        val showFloatingTopBar = tab != 3
        val glassConfig = LocalGlassConfig.current
        // Permanent top progressive edge blur that smoothly scales with scroll compaction
        val blurHeight = initialHeaderHeight + 56.dp * density.fontScale.coerceAtLeast(1f)
        val visibleTopBlur = statusHeight + 18.dp
        val captureTopBlur = visibleTopBlur + 28.dp
        val showTopEdgeBlur = LocalTopEdgeBlur.current
        AnimatedVisibility(
            visible = showFloatingTopBar,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.fillMaxSize()
        ) { Box(Modifier.fillMaxSize()) {
            if (showTopEdgeBlur) {
                if (liquid) {
                    LiquidTopBarGlass(
                        haze = haze,
                        captureHeight = captureTopBlur,
                        visibleHeightPx = {
                            val cp = compactProgressState.value.coerceIn(0f, 1f)
                            with(density) { (visibleTopBlur - 6.dp * cp).toPx() }
                        },
                        opacity = { 1f },
                        modifier = Modifier.align(Alignment.TopCenter).testTag("home_top_bar_blur")
                    )
                } else {
                    TopBarGlass(
                        haze = haze,
                        captureHeight = visibleTopBlur,
                        visibleHeightPx = {
                            val cp = compactProgressState.value.coerceIn(0f, 1f)
                            with(density) { (visibleTopBlur - 6.dp * cp).toPx() }
                        },
                        opacity = { 1f },
                        modifier = Modifier.align(Alignment.TopCenter).testTag("home_top_bar_blur")
                    )
                }
            }
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .testTag("home_top_bar")
                    .onSizeChanged { headerPx = it.height.toFloat() }
                    .statusBarsPadding()
                    .height(toolbarHeight)
                    .offset {
                        val cp = compactProgressState.value.coerceIn(0f, 1f)
                        IntOffset(0, -with(density) { (6f * cp).dp.toPx() }.roundToInt())
                    }
                    .padding(horizontal = 16.dp)
            ) {
                val barMaxWidth = maxWidth
                val topBarScale: () -> Float = { 1f - 0.14f * compactProgressState.value.coerceIn(0f, 1f) }
                // On tablet widths where the Dynamic tab uses a centered single column (680..899dp),
                // outer edge buttons sit in a permanently blank margin with no feed cards behind them.
                val dynamicBlankMargin = tab == 2 && barMaxWidth.value >= 760f && dynamicColumns(barMaxWidth.value.toInt()) == 1
                val edgeActionScale: () -> Float = if (dynamicBlankMargin) { { 1f } } else topBarScale

                if (refined && (tab != 1 || searchExpand < 0.40f)) {
                    val headerAlpha = if (tab == 1) (1f - searchExpand / 0.40f).coerceIn(0f, 1f) else 1f
                    val apple = LocalAppleColors.current
                    Row(
                        Modifier.fillMaxWidth().align(Alignment.Center).testTag("refined_home_header")
                            .graphicsLayer { alpha = headerAlpha },
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val author = model.dynamicAuthor
                        Text(
                            if (tab == 1 && model.query.isBlank()) "视频" else title,
                            Modifier.weight(1f).then(
                                if (tab == 2 && author != null) Modifier.clickable { model.selectDynamicAuthor(null) } else Modifier
                            ),
                            style = MaterialTheme.typography.headlineMedium,
                            color = apple.label,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        if (tab == 1) {
                            if (model.query.isNotBlank()) {
                                LiquidGlassCircleButton(onClick = { setInput(""); model.search("") }, haze = haze, size = 40.dp) {
                                    InterfaceIcon(Icons.Rounded.Close, "清除搜索", Modifier.size(19.dp))
                                }
                            }
                        } else {
                            val refreshing = if (tab == 0) model.liveLoading || model.followedLiveLoading else model.dynamicLoading
                            LiquidGlassCircleButton(
                                onClick = { if (tab == 0) { model.loadFollowedLive(); model.loadLive() } else model.loadDynamic() },
                                haze = haze, enabled = !refreshing, size = 40.dp, scale = edgeActionScale
                            ) {
                                SpinningRefreshIcon(refreshing, if (tab == 0) "刷新直播" else "刷新动态", Modifier.size(19.dp))
                            }
                        }
                    }
                }

                // Left floating glass action on Dynamic / Live
                if (!refined && tab != 1) {
                    val refreshing = if (tab == 0) model.liveLoading || model.followedLiveLoading else model.dynamicLoading
                    LiquidGlassCircleButton(
                        onClick = {
                            if (tab == 0) { model.loadFollowedLive(); model.loadLive() }
                            else model.loadDynamic()
                        },
                        haze = haze,
                        enabled = !refreshing,
                        size = 44.dp,
                        scale = edgeActionScale,
                        modifier = Modifier.align(Alignment.CenterStart)
                    ) {
                        SpinningRefreshIcon(refreshing, if (tab == 2) "刷新动态" else "刷新直播", Modifier.size(20.dp))
                    }
                }

                // Center Oolong floating crystal glass segmented pill / title pill (smoothly yields when search morphs open)
                val centerAlpha = if (tab == 1) (1f - searchExpand * 2.2f).coerceIn(0f, 1f) else 1f
                if (!refined && centerAlpha > 0.01f) {
                    val centerScale: () -> Float = { topBarScale() * (1f - 0.14f * searchExpand) }
                    val centerTitle = when (tab) {
                        1 -> if (model.query.isNotBlank()) "“${model.query}”" else "为你推荐"
                        2 -> model.dynamicAuthor?.name ?: "关注动态"
                        else -> "直播"
                    }
                    val centerClick: (() -> Unit)? = when (tab) {
                        1 -> if (model.query.isNotBlank()) { { setInput(""); model.search("") } } else null
                        2 -> if (model.dynamicAuthor != null) { { model.selectDynamicAuthor(null) } } else null
                        else -> null
                    }
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .graphicsLayer { alpha = centerAlpha }
                    ) {
                        // Single persistent OolongTopGlassTitlePill across tabs prevents Haze/RenderEffect loss on switch
                        OolongTopGlassTitlePill(
                            title = centerTitle,
                            haze = haze,
                            onClick = centerClick,
                            scale = centerScale
                        )
                    }
                }

                // Right floating glass button: on Video tab, continuously morphs between 44dp Search circle and full-width glass search pill!
                if (tab == 1 && (!refined || searchOpen || searchExpand > 0.01f)) {
                    val pillWidth = 44.dp + (barMaxWidth - 44.dp) * searchExpand
                    val pillHeight = 44.dp
                    val searchContentAlpha = ((searchExpand - 0.28f) / 0.72f).coerceIn(0f, 1f)
                    val searchPress = remember { MutableInteractionSource() }
                    val searchTouch = rememberLiquidTouchState()
                    val searchTouchAlpha by animateFloatAsState(
                        targetValue = if (searchTouch.pressed) 1f else 0f,
                        animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
                        label = "search touch alpha"
                    )
                    val searchView = androidx.compose.ui.platform.LocalView.current
                    ScaledGlassLayout(
                        scale = {
                            val ts = topBarScale()
                            ts + (1f - ts) * searchExpand
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .liquidGlassPressPhysics(
                                pressed = searchTouch.pressed && searchExpand < 0.08f,
                                shape = CircleShape,
                                expandScaleX = 1.14f,
                                expandScaleY = 1.08f,
                                glowStrength = 1.25f
                            )
                            .liquidTouchDeform(searchTouch, enabled = searchExpand < 0.08f, maxTiltDeg = 9.5f)
                            .then(
                                if (searchExpand < 0.08f) Modifier
                                    .clickable(interactionSource = searchPress, indication = null) {
                                        AppleHaptics.tick(searchView)
                                        setSearchOpen(true)
                                    }
                                else Modifier
                            ),
                        contentModifier = Modifier
                            .width(pillWidth)
                            .height(pillHeight),
                        backdrop = {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (liquid) {
                                            Modifier
                                                .liquidOpticalRefraction(
                                                    cornerRadius = pillHeight / 2,
                                                    config = glassConfig,
                                                    clipShape = CircleShape,
                                                    touchPos = searchTouch.position,
                                                    touchAlpha = searchTouchAlpha,
                                                    rippleProgress = searchTouch.rippleProgress,
                                                    bezelWidth = 20.dp,
                                                    maxDisplacement = 28.dp,
                                                    haze = haze
                                                )
                                                .reliableLiquidHazeEffect(haze, liquidGlassStyle(glassConfig), glassHazeInputScale(glassConfig.blurDp))
                                        } else {
                                            Modifier.clip(CircleShape).hazeEffect(haze, glassStyle()) { inputScale = HazeInputScale.Fixed(0.38f) }
                                        }
                                    )
                            )
                        }
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (searchExpand < 0.22f) {
                                InterfaceIcon(
                                    Icons.Rounded.Search,
                                    "搜索视频",
                                    Modifier.size(20.dp).graphicsLayer { alpha = (1f - searchExpand * 4.5f).coerceIn(0f, 1f) }
                                )
                            }
                            if (searchContentAlpha > 0.01f) {
                                Row(
                                    Modifier
                                        .fillMaxSize()
                                        .padding(start = 14.dp, end = 6.dp)
                                        .graphicsLayer { alpha = searchContentAlpha },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    InterfaceIcon(Icons.Rounded.Search, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(8.dp))
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                        if (input.isEmpty()) {
                                            Text(
                                                "搜索视频、UP 主或 BV 号",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        BasicTextField(
                                            value = input,
                                            onValueChange = setInput,
                                            singleLine = true,
                                            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); model.search(input) }),
                                            modifier = Modifier.fillMaxWidth().focusRequester(searchFocus)
                                        )
                                    }
                                    if (input.isNotBlank()) {
                                        IconButton(onClick = { keyboard?.hide(); model.search(input) }, modifier = Modifier.size(34.dp)) {
                                            InterfaceIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "开始搜索", Modifier.size(20.dp))
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            keyboard?.hide()
                                            setSearchOpen(false)
                                            if (input.isNotBlank()) { setInput(""); model.search("") }
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        InterfaceIcon(Icons.Rounded.Close, "关闭搜索", Modifier.size(19.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } }
        val selectDestination: (Int) -> Unit = { selected ->
            chrome.expand()
            if (tab == 0 && selected == 0) {
                if (liveAtTop) { model.loadFollowedLive(); model.loadLive() } else scope.launch { liveList.animateScrollToItem(0) }
            } else if (tab == 1 && selected == 1) {
                if (atTop) {
                    videoRefreshTrigger++
                    model.loadFeed(forceRefresh = true)
                } else {
                    scope.launch { list.animateScrollToItem(0) }
                }
            } else if (tab == 2 && selected == 2) {
                if (dynamicAtTop) model.loadDynamic() else scope.launch { dynamicList.animateScrollToItem(0) }
            } else {
                if (selected != tab) keyboard?.hide()
                onTab(selected)
            }
        }
        val navigationModifier = Modifier.align(Alignment.BottomCenter).zIndex(4f).testTag("home_bottom_bar")
            .onSizeChanged { onBottomBarHeight(it.height) }
        if (refined) {
            AppleFloatingTabBar(
                selected = tab,
                onSelect = selectDestination,
                onSearch = {
                    if (tab == 1 && searchOpen) {
                        runCatching { searchFocus.requestFocus() }
                        keyboard?.show()
                    } else {
                        if (tab != 1) onTab(1)
                        setSearchOpen(true)
                    }
                },
                searchOpen = searchOpen && tab == 1,
                haze = haze,
                compact = chrome.compact && tab in 0..2 && !searchOpen,
                modifier = navigationModifier
            )
        } else {
            FloatingBottomBar(
                selected = tab, onSelect = selectDestination, haze = haze,
                modifier = navigationModifier, accountAvatar = model.account?.avatar,
                compactProgress = { compactProgressState.value.coerceIn(0f, 1f) }
            )
        }
        if (showGestureBlurVeil) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = gestureBlurAlpha().coerceIn(0f, 1f) }
                    .hazeEffect(haze, gestureVeilHazeStyle()) { inputScale = HazeInputScale.Fixed(0.25f) }
            )
        }
    }
}
