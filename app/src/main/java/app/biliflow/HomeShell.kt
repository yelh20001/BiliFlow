@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package app.biliflow

import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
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
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable fun HomeShell(model: MainViewModel, tab: Int, onTab: (Int) -> Unit, openVideo: (Video) -> Unit, openLive: (Long) -> Unit,
    login: () -> Unit, web: (String) -> Unit, library: (String) -> Unit, settings: () -> Unit,
    searchOpen: Boolean, setSearchOpen: (Boolean) -> Unit, input: String, setInput: (String) -> Unit, onBottomBarHeight: (Int) -> Unit = {}, openDynamic: (String) -> Unit,
    showGestureBlurVeil: Boolean = false, gestureBlurAlpha: () -> Float = { 0f }) {
    val haze = remember { HazeState() }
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
    val topPadding = if (tab == 3) statusHeight else initialHeaderHeight
    val chrome = rememberScrollChromeState(tab == 2 || (tab == 1 && !searchOpen))
    val atTop by remember { derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0 } }
    val dynamicAtTop by remember { derivedStateOf { dynamicList.firstVisibleItemIndex == 0 && dynamicList.firstVisibleItemScrollOffset == 0 } }
    LaunchedEffect(tab, searchOpen, model.dynamicAuthor?.id) { chrome.expand() }
    LaunchedEffect(atTop, dynamicAtTop, tab) { if ((tab == 1 && atTop) || (tab == 2 && dynamicAtTop)) chrome.expand() }
    LaunchedEffect(model.query, model.popularMode) { list.scrollToItem(0); chrome.expand() }

    // Permanent bars that smoothly compact on downward scroll & expand on upward scroll (zero HomeShell recomposition!)
    val compactProgressState = animateFloatAsState(
        targetValue = if (chrome.compact && tab in 1..2 && !searchOpen) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 360f),
        label = "permanent bars compact"
    )
    val searchExpand by animateFloatAsState(
        targetValue = if (searchOpen && tab == 1) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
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
        // Record an opaque base together with the pages: cross-fades must not
        // temporarily expose a transparent input to either glass surface.
        Box(Modifier.fillMaxSize().nestedScroll(chrome).hazeSource(haze).background(MaterialTheme.colorScheme.background)) {
            AnimatedContent(targetState = tab, modifier = Modifier.fillMaxSize(), contentKey = { it }, label = "bottom navigation page",
                transitionSpec = {
                    val direction = if (targetState > initialState) 1 else -1
                    // Outgoing page stays opaque until the incoming (opaque) page covers it, so the
                    // haze backdrop behind the bars changes monotonically instead of dipping/flashing.
                    ((slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { direction * it / 10 } + fadeIn(tween(220))) togetherWith
                        ExitTransition.None)
                        .using(SizeTransform(clip = false))
                }) { page ->
                pageStates.SaveableStateProvider(page) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("home_page_$page").then(if (page != tab) Modifier.clearAndSetSemantics { } else Modifier)) {
                        when (page) {
                            0 -> NativeLiveScreen(model, openLive, login, topPadding)
                            1 -> VideoFeed(model, openVideo, login, list, topPadding)
                            2 -> key(model.account?.id) { NativeDynamicScreen(model, openVideo, web, login, initialHeaderHeight, rootDynamicList, openDynamic,
                                active = page == tab, onActiveList = { dynamicList = it }) }
                            else -> Box(Modifier.fillMaxSize().padding(top = topPadding)) { ProfileScreen(model, library, settings, login) }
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
        AnimatedVisibility(
            visible = showFloatingTopBar,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.fillMaxSize()
        ) { Box(Modifier.fillMaxSize()) {
            if (liquid) {
                LiquidTopBarGlass(
                    haze = haze,
                    captureHeight = maxOf(blurHeight, topPadding + 24.dp),
                    visibleHeightPx = {
                        val cp = compactProgressState.value.coerceIn(0f, 1f)
                        headerPx + with(density) { (18f - 18f * cp).dp.toPx() }
                    },
                    opacity = { 1f },
                    modifier = Modifier.align(Alignment.TopCenter).testTag("home_top_bar_blur")
                )
            } else {
                TopBarGlass(
                    haze = haze,
                    captureHeight = maxOf(blurHeight, topPadding),
                    visibleHeightPx = {
                        val cp = compactProgressState.value.coerceIn(0f, 1f)
                        headerPx - with(density) { (12f * cp).dp.toPx() }
                    },
                    opacity = { 1f },
                    modifier = Modifier.align(Alignment.TopCenter).testTag("home_top_bar_blur")
                )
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

                if (refined && (tab != 1 || searchExpand < 0.40f)) {
                    val headerAlpha = if (tab == 1) (1f - searchExpand / 0.40f).coerceIn(0f, 1f) else 1f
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
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        if (tab == 1) {
                            if (model.query.isBlank()) {
                                OolongTopGlassSegmentedCapsule(
                                    options = listOf("推荐", "热门"),
                                    selectedIndex = if (model.popularMode) 1 else 0,
                                    onSelect = { if (it == 0) model.search("") else model.showPopular() },
                                    haze = haze,
                                    width = minOf(158.dp, barMaxWidth * 0.52f),
                                    height = 46.dp,
                                    scale = topBarScale
                                )
                            } else {
                                LiquidGlassCircleButton(onClick = { setInput(""); model.search("") }, haze = haze) {
                                    InterfaceIcon(Icons.Rounded.Close, "清除搜索", Modifier.size(20.dp))
                                }
                            }
                        } else {
                            val refreshing = if (tab == 0) model.liveLoading || model.followedLiveLoading else model.dynamicLoading
                            LiquidGlassCircleButton(
                                onClick = { if (tab == 0) model.loadLive() else model.loadDynamic() },
                                haze = haze, enabled = !refreshing, scale = topBarScale
                            ) {
                                SpinningRefreshIcon(refreshing, if (tab == 0) "刷新直播" else "刷新动态", Modifier.size(20.dp))
                            }
                            LiquidGlassCircleButton(onClick = settings, haze = haze, scale = topBarScale) {
                                InterfaceIcon(Icons.Rounded.Tune, "外观设置", Modifier.size(20.dp))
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
                        scale = topBarScale,
                        modifier = Modifier.align(Alignment.CenterStart)
                    ) {
                        SpinningRefreshIcon(refreshing, if (tab == 2) "刷新动态" else "刷新直播", Modifier.size(20.dp))
                    }
                }

                // Center Oolong floating crystal glass segmented pill / title pill (smoothly yields when search morphs open)
                val centerAlpha = if (tab == 1) (1f - searchExpand * 2.2f).coerceIn(0f, 1f) else 1f
                if (!refined && centerAlpha > 0.01f) {
                    val centerScale: () -> Float = { topBarScale() * (1f - 0.14f * searchExpand) }
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .graphicsLayer { alpha = centerAlpha }
                    ) {
                        when (tab) {
                            1 -> if (model.query.isNotBlank()) {
                                OolongTopGlassTitlePill(
                                    title = "“${model.query}”",
                                    haze = haze,
                                    onClick = { setInput(""); model.search("") },
                                    scale = centerScale
                                )
                            } else {
                                OolongTopGlassSegmentedCapsule(
                                    options = listOf("推荐", "热门"),
                                    selectedIndex = if (model.popularMode) 1 else 0,
                                    onSelect = { if (it == 0) model.search("") else model.showPopular() },
                                    haze = haze,
                                    scale = centerScale
                                )
                            }
                            2 -> OolongTopGlassTitlePill(
                                title = model.dynamicAuthor?.name ?: "关注动态",
                                haze = haze,
                                onClick = if (model.dynamicAuthor != null) { { model.selectDynamicAuthor(null) } } else null,
                                scale = centerScale
                            )
                            else -> OolongTopGlassTitlePill(title = "直播", haze = haze, scale = centerScale)
                        }
                    }
                }

                // Right floating glass button: on Video tab, continuously morphs between 44dp Search circle and full-width glass search pill!
                if (tab == 1 && (!refined || searchOpen || searchExpand > 0.01f)) {
                    val pillWidth = 44.dp + (barMaxWidth - 44.dp) * searchExpand
                    val pillHeight = 44.dp + 2.dp * searchExpand
                    val searchContentAlpha = ((searchExpand - 0.28f) / 0.72f).coerceIn(0f, 1f)
                    val searchPress = remember { MutableInteractionSource() }
                    val searchTouch = rememberLiquidTouchState()
                    val searchTouchAlpha by animateFloatAsState(
                        targetValue = if (searchTouch.pressed) 1f else 0f,
                        animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
                        label = "search touch alpha"
                    )
                    ScaledGlassLayout(
                        scale = {
                            val ts = topBarScale()
                            ts + (1f - ts) * searchExpand
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .liquidTouchDeform(searchTouch, enabled = searchExpand < 0.08f, maxTiltDeg = 9.5f)
                            .then(
                                if (searchExpand < 0.08f) Modifier
                                    .clickable(interactionSource = searchPress, indication = null) { setSearchOpen(true) }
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
                                                    bezelWidth = 15.dp,
                                                    maxDisplacement = 20.dp
                                                )
                                                .hazeEffect(haze, liquidGlassStyle(glassConfig)) { inputScale = HazeInputScale.Fixed(0.66f) }
                                        } else {
                                            Modifier.clip(CircleShape).hazeEffect(haze, glassStyle()) { inputScale = HazeInputScale.Fixed(0.66f) }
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
                                    Modifier.size(21.dp).graphicsLayer { alpha = (1f - searchExpand * 4.5f).coerceIn(0f, 1f) }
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
                                    InterfaceIcon(Icons.Rounded.Search, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
                } else if (!refined && tab != 1) {
                    LiquidGlassCircleButton(
                        onClick = settings,
                        haze = haze,
                        size = 44.dp,
                        scale = topBarScale,
                        modifier = Modifier.align(Alignment.CenterEnd)
                    ) {
                        InterfaceIcon(Icons.Rounded.Tune, "外观设置", Modifier.size(20.dp))
                    }
                }
            }
        } }
        val selectDestination: (Int) -> Unit = { selected ->
            chrome.expand()
            if (tab == 1 && selected == 1) {
                if (atTop) model.loadFeed() else scope.launch { list.animateScrollToItem(0) }
            } else if (tab == 2 && selected == 2) {
                if (dynamicAtTop) model.loadDynamic() else scope.launch { dynamicList.animateScrollToItem(0) }
            } else {
                if (selected != tab) keyboard?.hide()
                onTab(selected)
            }
        }
        val navigationModifier = Modifier.align(Alignment.BottomCenter).testTag("home_bottom_bar")
            .onSizeChanged { onBottomBarHeight(it.height) }
        if (refined) {
            RefinedBottomNavigation(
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
                compact = chrome.compact && tab in 1..2 && !searchOpen,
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
