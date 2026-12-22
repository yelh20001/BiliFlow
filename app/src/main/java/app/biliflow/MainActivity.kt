@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package app.biliflow

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

class MainActivity : PlaybackActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val model = mainModel
            val style = parseUiStyle(model.uiStyle)
            val accent = AppleAccent.parse(model.accentColor)
            val glass = GlassConfig(
                transparency = model.glassTransparency,
                blurDp = model.glassBlur,
                refraction = model.glassRefraction,
                lensHeight = model.glassLensHeight,
                opticalColor = model.glassOpticalColor,
                blurType = parseGlassBlurType(model.glassBlurType),
                pillWidthScale = model.glassPillWidth,
                pillHeightScale = model.glassPillHeight,
                edgeSlope = model.glassEdgeSlope,
                dispersion = model.glassDispersion
            )
            val motion = MotionConfig(
                bounce = model.motionBounce,
                speed = model.motionSpeed,
                deform = model.motionDeform
            )
            val backdropBlur = remember { BackdropBlurState() }
            BiliTheme(model.theme, style, accent) {
                CompositionLocalProvider(
                    LocalInterfaceHdr provides model.interfaceHdr,
                    LocalUiStyle provides style,
                    LocalGlassConfig provides glass,
                    LocalMotionConfig provides motion,
                    LocalTopEdgeBlur provides model.topEdgeBlur,
                    LocalBackdropBlur provides backdropBlur,
                    LocalEdgeHighlightConfig provides EdgeHighlightConfig(model.uiEdgeHighlight, model.glassRimHighlight)
                ) { BiliApp(model) }
            }
        }
    }
}

@Composable fun BiliTheme(mode: String, uiStyle: UiStyle = UiStyle.Liquid, accent: AppleAccent = AppleAccent.Blue, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val themeActivity = LocalActivity.current
    val dark = when (mode) {
        "dark" -> true
        "white" -> false
        else -> isSystemInDarkTheme()
    }
    SideEffect {
        themeActivity?.let { activity ->
            androidx.core.view.WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val resolvedAccent = remember(context, dark, accent) { resolveAccent(context, dark, accent) }
    val appleTokens = remember(context, dark, accent) { appleColors(dark, accent, context) }
    val baseColors = when {
        uiStyle == UiStyle.Refined -> appleColorScheme(dark, accent, context)
        mode == "white" -> lightColorScheme(primary = resolvedAccent.accent, onPrimary = resolvedAccent.onAccent,
            primaryContainer = resolvedAccent.container, onPrimaryContainer = resolvedAccent.onContainer,
            secondary = Color(0xFF526575), onSecondaryContainer = Color(0xFF20394F),
            background = Color.White, surface = Color.White, surfaceContainer = Color(0xFFF5F6F8),
            surfaceContainerLow = Color(0xFFF5F6F8), secondaryContainer = Color(0xFFE9EFF5))
        Build.VERSION.SDK_INT >= 31 -> {
            val dynamic = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (uiStyle == UiStyle.Liquid) {
                if (dark) dynamic.copy(background = Color(0xFF000000), surface = Color(0xFF000000))
                else dynamic.copy(background = Color(0xFFFFFFFF), surface = Color(0xFFFFFFFF))
            } else dynamic
        }
        uiStyle == UiStyle.Liquid -> liquidColorScheme(dark)
        dark -> darkColorScheme(primary = Color(0xFFA1C9F2), background = Color(0xFF101418), surface = Color(0xFF101418))
        else -> lightColorScheme(primary = Color(0xFF426887), background = Color(0xFFF8FAFC), surface = Color(0xFFF8FAFC))
    }
    val colors = baseColors.copy(
        primary = resolvedAccent.accent,
        onPrimary = resolvedAccent.onAccent,
        primaryContainer = resolvedAccent.container,
        onPrimaryContainer = resolvedAccent.onContainer,
        inversePrimary = resolvedAccent.inverseAccent
    )
    val refined = uiStyle == UiStyle.Refined
    CompositionLocalProvider(LocalAppleColors provides appleTokens) {
        MaterialTheme(
            colorScheme = colors,
            typography = appleTypography,
            shapes = if (refined) appleShapes else Shapes(medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp)),
            content = content
        )
    }
}

enum class Destination(val label: String, val icon: ImageVector) {
    Live("直播", Icons.Rounded.Sensors), Video("视频", Icons.Rounded.PlayCircle),
    Dynamic("动态", Icons.Rounded.Forum), Me("我的", Icons.Rounded.PersonOutline)
}

@Composable fun BiliApp(model: MainViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(1) }
    val videoStack = rememberSaveable(saver = VideoBackStack.StateSaver) { VideoBackStack() }
    val selected = videoStack.current?.video
    val coverTransition = remember { CoverTransitionState() }
    val homeExit = remember { Animatable(0f) }
    val navigationScope = rememberCoroutineScope()
    var returningHome by remember { mutableStateOf(false) }
    val savedScenes = rememberSaveableStateHolder()
    var previousKeys by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(videoStack.entries) {
        val keys = videoStack.entries.map { it.key }.toSet()
        (previousKeys - keys).forEach(savedScenes::removeState)
        previousKeys = keys
    }
    var selectedLive by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedAuthor by rememberSaveable { mutableStateOf<Long?>(null) }
    var authorBehindVideo by rememberSaveable { mutableStateOf(false) }
    var webUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var library by rememberSaveable { mutableStateOf<String?>(null) }
    var dynamicRoutes by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var glassSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var input by rememberSaveable { mutableStateOf("") }
    var loginOpen by rememberSaveable { mutableStateOf(false) }
    var webLogin by rememberSaveable { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val activity = LocalActivity.current as? PlaybackActivity
    val density = LocalDensity.current
    val miniTouchSlop = LocalViewConfiguration.current.touchSlop
    val engine = model.playback
    SideEffect { engine.miniDraggingEnabled = model.miniDragging }
    LaunchedEffect(selected?.id, selectedLive) { if (selected == null && selectedLive == null) engine.close() }
    val minimized = engine.minimized
    var bottomBarHeight by remember { mutableStateOf(92.dp) }
    LaunchedEffect(minimized) { if (minimized) coverTransition.cancel() }
    val playerVisible = (selected != null || selectedLive != null) && !loginOpen && webUrl == null && (selectedAuthor == null || authorBehindVideo)
    SideEffect { activity?.videoPageVisible(playerVisible) }
    val predictedPlayerBounds = remember { arrayOf<Rect?>(null) }
    val currentAccount by rememberUpdatedState(model.account)
    val openVideo: (Video) -> Unit = remember(engine, coverTransition, videoStack, model) {
        {
            engine.clearQueue()
            engine.restoreFromMini()
            selectedLive = null
            coverTransition.start(it, predictedPlayerBounds[0])
            videoStack.open(it)
            model.record(it)
        }
    }
    val watchLaterAction: (Video) -> Unit = remember(model) {
        { video -> if (currentAccount == null) loginOpen = true else model.watchLater.add(video) }
    }
    val openRelated: (Video) -> Unit = { if (videoStack.current?.video?.id != it.id) { engine.clearQueue(); coverTransition.start(it, predictedPlayerBounds[0]); videoStack.push(it); model.record(it) } }
    LaunchedEffect(engine.queue.current?.id) {
        engine.queue.current?.let { video ->
            selectedLive = null
            if (videoStack.current?.video?.id != video.id) { coverTransition.cancel(); videoStack.open(video); model.record(video) }
        }
    }
    val playQueue: (List<Video>, Video) -> Unit = { videos, video ->
        engine.restoreFromMini(); selectedLive = null; engine.startQueue(videos, video.id)
        if (videoStack.current?.video?.id != video.id) { coverTransition.start(video, predictedPlayerBounds[0]); videoStack.open(video); model.record(video) }
    }
    val backVideo: () -> Unit = { coverTransition.cancel(); engine.clearQueue(); videoStack.pop() }
    // Dismiss only the playback layer. The page under it owns its own navigation.
    val videoHome: () -> Unit = { coverTransition.cancel(); engine.clearQueue(); videoStack.clear(); selectedLive = null }
    val animatedVideoHome: () -> Unit = {
        if (minimized) videoHome()
        else if (!returningHome) {
            returningHome = true
            navigationScope.launch {
                try {
                    homeExit.snapTo(0f)
                    homeExit.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
                    withFrameNanos { }
                    videoHome()
                } finally { homeExit.snapTo(0f); returningHome = false }
            }
        }
    }
    val openLive: (Long) -> Unit = { coverTransition.cancel(); videoStack.clear(); dynamicRoutes = emptyList(); selectedLive = it }
    val openDynamic: (String) -> Unit = { id -> if (dynamicRoutes.lastOrNull() != id) dynamicRoutes = (dynamicRoutes + id).takeLast(16) }
    val openWeb: (String) -> Unit = { url ->
        val room = Regex("https://live\\.bilibili\\.com/(\\d+)(?:[/?#].*)?").matchEntire(url)?.groupValues?.get(1)?.toLongOrNull()
        if (room != null) openLive(room) else { model.syncWebCookies(); webUrl = url }
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) model.refreshAccount(importWeb = false)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(model.account?.id, model.appAuthorized, webLogin, model.qrState.qr?.url) {
        if (model.account != null && model.appAuthorized) {
            loginOpen = false
            if (webLogin) { webUrl = null; webLogin = false }
        } else if (webLogin && model.account != null && !model.qrState.expired) {
            model.qrState.qr?.url?.let { webUrl = it }
        }
    }
    val closeWeb = { webUrl = null; webLogin = false; model.refreshAccount(); Unit }
    val backdropBlur = LocalBackdropBlur.current
    val contextMenu = remember { AppleContextMenuController() }
    val rootHaze = remember { HazeState() }
    val useContextMenuHaze by produceState(false, contextMenu.visible) {
        if (!contextMenu.visible) kotlinx.coroutines.delay(180)
        value = contextMenu.visible
    }
    BackHandler(contextMenu.visible) { contextMenu.dismiss() }
    RegisterBackdropBlur(glassSettingsOpen && !engine.pipPresentation)
    CompositionLocalProvider(LocalCoverTransition provides coverTransition, LocalAuthorAvatars provides model.authorAvatars,
        LocalAppleContextMenu provides contextMenu,
        LocalWatchLaterAction provides watchLaterAction) {
    Box(Modifier.fillMaxSize()) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .then(if (useContextMenuHaze) Modifier.hazeSource(rootHaze) else Modifier)
            .background(MaterialTheme.colorScheme.background)
            .backdropDepthBlur((backdropBlur?.blurred == true) && !engine.pipPresentation)
            .semantics { testTagsAsResourceId = true }
    ) {
    val screenWidth = maxWidth; val screenHeight = maxHeight
    val miniTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    SideEffect {
        with(density) {
            val w = screenWidth.toPx()
            val h = screenHeight.toPx()
            val topBar = miniTopInset.toPx() + 64.dp.toPx()
            val wide = useSideBySidePlayer(screenWidth.value.toInt(), screenHeight.value.toInt())
            predictedPlayerBounds[0] = if (wide) {
                Rect(0f, topBar, w * 0.62f, h)
            } else {
                val playerTop = if (model.playerTopToolbarBelow) miniTopInset.toPx() else topBar
                val ph = (w * 9f / 16f).coerceAtMost((h - topBar).coerceAtLeast(1f))
                Rect(0f, playerTop, w, playerTop + ph)
            }
        }
    }
    val showHomeVeil = coverTransition.flight != null || engine.miniDragProgress > 0.001f || returningHome
    var playerBackRevealing by remember { mutableStateOf(false) }
    LaunchedEffect(selected?.id, selectedLive) {
        if (selected == null && selectedLive == null) playerBackRevealing = false
    }
    // Skip drawing HomeShell (and its 4 Haze effects + full-screen hazeSource) while an opaque
    // full-screen VideoScreen / LiveScreen completely covers it — immediately revealing HomeShell
    // on frame 0 of predictive back gestures, mini-drag, or return transitions!
    val homeOccludedByPlayer = (selected != null || selectedLive != null) &&
        !minimized && !showHomeVeil && !playerBackRevealing && !engine.pipPresentation &&
        library == null && dynamicRoutes.isEmpty() && selectedAuthor == null &&
        webUrl == null && !loginOpen && !settings && !glassSettingsOpen
    Box(
        Modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    if (!homeOccludedByPlayer) {
                        placeable.placeRelative(0, 0)
                    }
                }
            }
    ) {
    PredictiveBackSurface(enabled = (selected == null || minimized) && selectedLive == null && dynamicRoutes.isEmpty() && webUrl == null && library == null && !loginOpen && !settings && (searchOpen || tab != 1), resetKey = tab to searchOpen, retainedDestination = true, onBack = {
        if (searchOpen) { searchOpen = false; input = ""; model.search("") } else tab = 1
    }) {
        HomeShell(
            model, tab, { tab = it }, openVideo, openLive, { loginOpen = true }, openWeb, { library = it }, { settings = true },
            searchOpen, { searchOpen = it }, input, { input = it },
            onBottomBarHeight = { if (!engine.pipPresentation) bottomBarHeight = with(density) { it.toDp() } },
            openDynamic = openDynamic,
            showGestureBlurVeil = showHomeVeil,
            gestureBlurAlpha = {
                when {
                    engine.miniDragProgress > 0.001f -> (1f - engine.miniDragProgress).coerceIn(0f, 1f)
                    returningHome -> (1f - homeExit.value).coerceIn(0f, 1f)
                    coverTransition.flight != null -> (coverTransition.progress * 2.4f).coerceIn(0f, 1f)
                    else -> 0f
                }
            }
        )
    }
    }
    AnimatedOverlayRoute(library) { currentLibrary ->
        PredictiveBackSurface(enabled = library != null, onBack = { library = null }) {
            val libraryHaze = remember { HazeState() }
            val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 68.dp
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().hazeSource(libraryHaze).background(MaterialTheme.colorScheme.background)) {
                    if (currentLibrary == "稍后再看") WatchLaterScreen(model, playQueue, topPadding = topInset)
                    else if (currentLibrary in setOf("账号收藏夹", "已点赞的视频", "已投币的视频")) AccountLibraryScreen(currentLibrary, model, openVideo, topPadding = topInset)
                    else LibraryScreen(currentLibrary, model, openVideo, topPadding = topInset)
                }
                OolongFloatingOverlayTopBar(
                    title = currentLibrary,
                    haze = libraryHaze,
                    onBack = { library = null },
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
    }
    AnimatedOverlayRoute(dynamicRoutes.lastOrNull()) { id -> key("dynamic-$id") {
        val visible = dynamicRoutes.isNotEmpty() && (selected == null || minimized)
        Box(if (visible) Modifier.fillMaxSize() else Modifier.fillMaxSize().clearAndSetSemantics { }) {
            PredictiveBackSurface(enabled = visible && selectedLive == null, onBack = { dynamicRoutes = dynamicRoutes.dropLast(1) }) {
                NativeDynamicDetail(model, id, { dynamicRoutes = dynamicRoutes.dropLast(1) }, openVideo, openDynamic, openWeb)
            }
        }
    } }
    AnimatedOverlayRoute(selectedAuthor, modifier = Modifier.fillMaxSize().zIndex(if (authorBehindVideo) 0f else 1f)) { authorId ->
        val authorVisible = selectedAuthor != null && (!authorBehindVideo || selected == null || minimized)
        Box(Modifier.fillMaxSize().then(if (authorVisible) Modifier else Modifier.clearAndSetSemantics { })) {
            PredictiveBackSurface(enabled = authorVisible, onBack = { selectedAuthor = null; authorBehindVideo = false }) {
                AuthorScreen(authorId, model, back = { selectedAuthor = null; authorBehindVideo = false }, openVideo = { video ->
                    authorBehindVideo = true
                    openVideo(video)
                })
            }
        }
    }
    videoStack.entries.takeLast(2).forEach { route -> key(route.key, route.key == videoStack.current?.key) {
        val active = route.key == videoStack.current?.key
        val floating = active && minimized && !engine.inPip
        var wasPip by remember { mutableStateOf(engine.inPip) }
        LaunchedEffect(engine.inPip) { wasPip = engine.inPip }
        val mini = miniLayout(screenWidth.value, screenHeight.value, bottomBarHeight.value, miniTopInset.value, engine.videoAspectRatio, engine.miniPositionX, engine.miniPositionY)
        val miniWidth = mini.width.dp
        val miniHeight = mini.height.dp
        SideEffect {
            if (active) with(density) {
                val x = mini.left.dp.toPx()
                val y = mini.top.dp.toPx()
                engine.miniTarget = Rect(x, y, x + miniWidth.toPx(), y + miniHeight.toPx())
                engine.miniMovementBounds = Rect(mini.minLeft.dp.toPx(), mini.minTop.dp.toPx(), mini.maxLeft.dp.toPx(), mini.maxTop.dp.toPx())
            }
        }
        val miniMotion = updateTransition(floating, label = "in app mini player")
        SideEffect { if (active) engine.miniCanDrag = floating && miniMotion.currentState == miniMotion.targetState }
        LaunchedEffect(active, miniMotion.currentState, miniMotion.targetState, miniMotion.isRunning) {
            if (active && !miniMotion.isRunning && !miniMotion.currentState && !miniMotion.targetState) engine.miniRestoring = false
        }
        val appMotion = LocalMotionConfig.current
        val motionSpec: @Composable Transition.Segment<Boolean>.() -> FiniteAnimationSpec<Dp> = {
            if (engine.pipPresentation || wasPip || engine.miniHandoff || initialState == targetState) snap()
            else appMotion.smoothSpring(340f)
        }
        val width by miniMotion.animateDp(transitionSpec = motionSpec, label = "mini width") { if (it) miniWidth else screenWidth }
        val height by miniMotion.animateDp(transitionSpec = motionSpec, label = "mini height") { if (it) miniHeight else screenHeight }
        val left by miniMotion.animateDp(transitionSpec = motionSpec, label = "mini left") { if (it) mini.left.dp else 0.dp }
        val top by miniMotion.animateDp(transitionSpec = motionSpec, label = "mini top") { if (it) mini.top.dp else 0.dp }
        val radius by miniMotion.animateDp(transitionSpec = motionSpec, label = "mini corners") { if (it) 16.dp else 0.dp }
        // A snap transition still exposes its old value until the transition updates.
        // At gesture handoff use the final bounds immediately, in the same frame that
        // the player switches to compact controls.
        val handoff = floating && engine.miniHandoff
        val actualWidth = if (handoff) miniWidth else width
        val actualHeight = if (handoff) miniHeight else height
        val actualLeft = if (handoff) mini.left.dp else left
        val actualTop = if (handoff) mini.top.dp else top
        val actualRadius = if (handoff) 16.dp else radius
        val entering = remember { active && coverTransition.flight?.video?.id == route.video.id }
        val plainEnter = remember { active && !entering && !minimized && route.key !in previousKeys }
        val sceneOpacity = remember { Animatable(if (entering || plainEnter) 0f else 1f) }
        val sceneOffset = remember { Animatable(if (plainEnter) 1f else 0f) }
        val enterBlurPx = with(density) { 16.dp.toPx() }
        LaunchedEffect(Unit) {
            if (entering) sceneOpacity.animateTo(1f, appMotion.smoothSpring(360f))
            else if (plainEnter) {
                launch { sceneOpacity.animateTo(1f, appMotion.smoothSpring(380f)) }
                launch { sceneOffset.animateTo(0f, appMotion.smoothSpring(320f)) }
            }
        }
        savedScenes.SaveableStateProvider(route.key) {
        Box((if (active) Modifier.offset(x = actualLeft, y = actualTop).size(actualWidth, actualHeight).clip(RoundedCornerShape(actualRadius)).testTag(if (floating) "in_app_mini_player" else "video_stack_depth_${videoStack.entries.size}") else Modifier.size(if (minimized) 0.dp else screenWidth, if (minimized) 0.dp else screenHeight).clipToBounds().clearAndSetSemantics { }).shareMiniPointerInput(floating && !model.miniDragging, miniTouchSlop) { point, bounds ->
            val cornerButton = with(density) { 36.dp.toPx() }
            val centerButton = with(density) { 22.dp.toPx() }
            when {
                point.y <= cornerButton && point.x >= bounds.width - cornerButton -> animatedVideoHome()
                point.y <= cornerButton && point.x <= cornerButton -> engine.restoreFromMini()
                kotlin.math.abs(point.x - bounds.width / 2f) <= centerButton && kotlin.math.abs(point.y - bounds.height / 2f) <= centerButton -> engine.toggle()
                else -> engine.restoreFromMini()
            }
        }.graphicsLayer {
            // Reveal the feed during a downward handoff, including nested videos.
            // Retain the previous route without leaving its detail page behind the mini player.
            val op = sceneOpacity.value
            alpha = if (!active && (returningHome || minimized || engine.miniDragProgress > 0f)) 0f else op * (if (active) 1f - homeExit.value else 1f)
            if (active && entering && op < 0.999f) {
                val s = 0.975f + 0.025f * op
                scaleX = s
                scaleY = s
            }
            if (active) translationX = size.width * (.18f * homeExit.value + .12f * sceneOffset.value)
        }) {
        PredictiveBackSurface(
            enabled = active && !minimized && !model.playback.fullScreen && !model.playback.pipPresentation && !loginOpen && webUrl == null && (selectedAuthor == null || authorBehindVideo),
            onBack = backVideo,
            color = if (floating || engine.miniDragProgress > 0f) Color.Transparent else MaterialTheme.colorScheme.background,
            onRevealUnderneath = { if (active) playerBackRevealing = it }
        ) {
            VideoScreen(route.video, model, onBack = backVideo, onLogin = { loginOpen = true }, onAuthor = { authorBehindVideo = false; selectedAuthor = it }, onRelated = openRelated, onHome = animatedVideoHome, active = active, routeKey = route.key)
        }
        }
        }
    }
    }
    AnimatedOverlayRoute(selectedLive) { roomId ->
        PredictiveBackSurface(
            enabled = selectedLive != null && !model.playback.fullScreen && !model.playback.pipPresentation,
            onBack = { selectedLive = null },
            onRevealUnderneath = { playerBackRevealing = it }
        ) {
            LiveScreen(roomId, model, onBack = { selectedLive = null })
        }
    }
    val loginMotion = LocalMotionConfig.current
    AnimatedOverlayRoute(if (loginOpen) Unit else null, modifier = Modifier.fillMaxSize().zIndex(2f), enter = AppMotion.modalEnter(loginMotion), exit = AppMotion.modalExit(loginMotion)) {
        PredictiveBackSurface(enabled = loginOpen, onBack = { loginOpen = false }) {
            LoginScreen(model, { loginOpen = false }) {
                webLogin = true
                webUrl = "https://passport.bilibili.com/h5-app/passport/login?gourl=https%3A%2F%2Fwww.bilibili.com"
            }
        }
    }
    AnimatedOverlayRoute(webUrl, modifier = Modifier.fillMaxSize().zIndex(2f)) { currentUrl ->
        PredictiveBackSurface(enabled = webUrl != null, onBack = closeWeb) {
            Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                key(currentUrl) { OfficialPage(currentUrl, onBack = closeWeb, login = webLogin, model = model) }
            }
        }
    }
    AnimatedOverlayRoute(if (settings && !engine.pipPresentation) Unit else null, modifier = Modifier.fillMaxSize().zIndex(2f)) {
        PredictiveBackSurface(enabled = settings && !glassSettingsOpen, onBack = { settings = false }) {
            AppleSettingsScreen(
                model = model,
                onOpenGlassSettings = { glassSettingsOpen = true },
                onBack = { settings = false }
            )
        }
    }
    Box(Modifier.fillMaxSize().zIndex(3f)) { CoverFlightOverlay(coverTransition) }
    }
    AppleContextMenuOverlay(
        controller = contextMenu,
        haze = rootHaze,
        modifier = Modifier.fillMaxSize().zIndex(10f)
    )
    }
    }
    if (glassSettingsOpen && !engine.pipPresentation) {
        GlassSettingsDialog(
            transparency = model.glassTransparency,
            blurDp = model.glassBlur,
            refraction = model.glassRefraction,
            lensHeight = model.glassLensHeight,
            edgeSlope = model.glassEdgeSlope,
            dispersion = model.glassDispersion,
            pillWidthScale = model.glassPillWidth,
            pillHeightScale = model.glassPillHeight,
            onTransparencyChange = model::updateGlassTransparency,
            onBlurChange = model::updateGlassBlur,
            onRefractionChange = model::updateGlassRefraction,
            onLensHeightChange = model::updateGlassLensHeight,
            onEdgeSlopeChange = model::updateGlassEdgeSlope,
            onDispersionChange = model::updateGlassDispersion,
            onPillWidthChange = model::updateGlassPillWidth,
            onPillHeightChange = model::updateGlassPillHeight,
            onReset = model::resetGlassConfig,
            onDismiss = { glassSettingsOpen = false }
        )
    }
}

@Composable fun SectionHeading(title: String, subtitle: String, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        action?.invoke()
    }
}

@Composable fun VideoFeed(model: MainViewModel, onVideo: (Video) -> Unit, onLogin: () -> Unit, listState: LazyStaggeredGridState, topPadding: Dp, refreshTrigger: Int = 0) {
    val state = model.feed
    val liquid = isLiquidStyle()
    val context = LocalContext.current
    val density = LocalDensity.current
    val modeBlur = remember { Animatable(0f) }
    val modeBlurPx = with(density) { 12.dp.toPx() }
    var lastFeedMode by remember { mutableStateOf(model.popularMode to model.query) }
    LaunchedEffect(model.popularMode, model.query) {
        val currentMode = model.popularMode to model.query
        if (currentMode != lastFeedMode) {
            lastFeedMode = currentMode
            modeBlur.snapTo(1f)
            modeBlur.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
        }
    }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(model.feedMessage) { model.feedMessage?.let { snack.showSnackbar(it); model.clearFeedMessage() } }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .then(if (modeBlur.value > 0.001f) Modifier.gpuBlur { modeBlur.value.coerceIn(0f, 1f) * modeBlurPx } else Modifier)
    ) {
    val columns = feedColumns(maxWidth.value.toInt(), model.doubleColumn)
    val compact = columns > 1
    LaunchedEffect(listState, model.doubleColumn, columns) {
        snapshotFlow {
            if (listState.isScrollInProgress) null
            else listState.firstVisibleItemIndex to model.feed.videos.size
        }
            .distinctUntilChanged()
            .collect { settled ->
                if (settled != null) {
                    val info = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { listState.layoutInfo }
                    val ids = info.visibleItemsInfo.mapNotNull { (it.key as? String)?.takeIf { k -> k.startsWith("BV") } }
                    if (ids.isNotEmpty()) model.markRecommendationsSeen(ids)
                }
            }
    }
    LaunchedEffect(listState, columns) {
        snapshotFlow {
            val feed = model.feed
            val firstIdx = listState.firstVisibleItemIndex
            val canForward = listState.canScrollForward
            val scrolling = listState.isScrollInProgress
            @Suppress("UNUSED_EXPRESSION")
            firstIdx + if (scrolling) 1 else 0
            val info = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { listState.layoutInfo }
            val lastVisible = info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1
            val shouldLoad = shouldLoadNextFeedPage(
                loading = feed.loading,
                hasError = feed.error != null,
                hasMore = feed.more,
                videoCount = feed.videos.size,
                totalItemsCount = info.totalItemsCount,
                lastVisibleItemIndex = lastVisible,
                canScrollForward = canForward,
                columns = columns
            )
            if (shouldLoad) Triple(feed.page, feed.videos.size, info.totalItemsCount) else null
        }.distinctUntilChanged().collect { trigger ->
            if (trigger != null) model.loadFeed(true)
        }
    }
    val refreshState = rememberPullToRefreshState()
    var pullRefreshing by remember { mutableStateOf(false) }
    val refreshView = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(refreshTrigger) {
        if (refreshTrigger > 0) {
            AppleHaptics.tick(refreshView)
            pullRefreshing = true
        }
    }
    LaunchedEffect(state.loading) { if (!state.loading) pullRefreshing = false }
    val refreshing = pullRefreshing && state.loading
    val refreshReveal = remember { Animatable(1f) }
    var wasRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing) {
        if (refreshing) {
            wasRefreshing = true
        } else if (wasRefreshing) {
            wasRefreshing = false
            refreshReveal.snapTo(0f)
            launch {
                modeBlur.snapTo(0.45f)
                modeBlur.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
            }
            refreshReveal.animateTo(1f, spring(dampingRatio = 0.84f, stiffness = 360f))
        }
    }
    val refreshingHold = animateFloatAsState(
        targetValue = if (refreshing) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "video feed refresh hold"
    )
    val pullDropPx = with(density) { 52.dp.toPx() }
    val revealOffsetPx = with(density) { 18.dp.toPx() }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            AppleHaptics.tick(refreshView)
            pullRefreshing = true
            model.loadFeed(false, forceRefresh = true)
        },
        state = refreshState,
        indicator = {
            VideoFeedRefreshPill(
                pullFraction = { refreshState.distanceFraction },
                refreshing = refreshing,
                holdProgress = { refreshingHold.value },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topPadding + 8.dp)
            )
        },
        modifier = Modifier.fillMaxSize()
    ) {
    val sideInset = if (!compact) 0.dp else if (liquid) 14.dp else 12.dp
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(columns),
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val pull = refreshState.distanceFraction.coerceIn(0f, 1.35f)
                val dampedPull = if (pull <= 1f) pull else 1f + (pull - 1f) * 0.35f
                val activeShift = maxOf(dampedPull, refreshingHold.value) * pullDropPx
                val reveal = refreshReveal.value.coerceIn(0f, 1f)
                translationY = activeShift + (1f - reveal) * revealOffsetPx
                val s = 0.978f + 0.022f * reveal
                scaleX = s
                scaleY = s
                alpha = (0.76f + 0.24f * reveal) * (1f - 0.14f * refreshingHold.value)
            }
            .testTag("video_feed_page_${state.page}_count_${state.videos.size}"),
        contentPadding = PaddingValues(start = sideInset, end = sideInset, top = topPadding + 6.dp, bottom = 112.dp),
        verticalItemSpacing = if (compact) 12.dp else 0.dp,
        horizontalArrangement = Arrangement.spacedBy(if (liquid) 12.dp else 10.dp)
    ) {
        if (!model.appAuthorized) item(span = StaggeredGridItemSpan.FullLine) {
            Row(Modifier.fillMaxWidth().padding(horizontal = if (compact) 4.dp else if (liquid) 14.dp else 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = onLogin,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        InterfaceIcon(Icons.Rounded.PersonOutline, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(if (model.account == null) "登录账号解锁个性化推荐" else "完成 App 授权解锁账号推荐", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        items(state.videos.size, key = { state.videos[it].id }, contentType = { "video" }) { index ->
            val video = state.videos[index]
            val canDislike = model.query.isBlank() && !model.popularMode
            val openCard = remember(video.id, onVideo) { { onVideo(video) } }
            val dislikeCard = remember(video.id, canDislike, model) {
                if (canDislike) { { model.dislike(video) } } else null
            }
            VideoCard(video, openCard, compact = compact, onDislike = dislikeCard)
        }
        if (state.loading) item(span = StaggeredGridItemSpan.FullLine) { LoadingCards(state.videos.isEmpty(), compact = compact) }
        if (state.error != null) item(span = StaggeredGridItemSpan.FullLine) {
            ErrorCard(state.error, { model.retryFeed() }) {
                openExternal(context, if (model.query.isBlank()) "https://www.bilibili.com" else "https://search.bilibili.com/all?keyword=${Uri.encode(model.query)}")
            }
        }
        if (!state.loading && state.error == null && (state.videos.isEmpty() || !state.more)) item(span = StaggeredGridItemSpan.FullLine) {
            if (state.videos.isEmpty()) EmptyState(Icons.Rounded.SearchOff, "还没有找到相关视频", "换一个关键词再试试看")
            else Text("已经看到这里的全部内容", Modifier.fillMaxWidth().padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
    }
    SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = 100.dp))
    }
}

@Composable
private fun VideoFeedRefreshPill(
    pullFraction: () -> Float,
    refreshing: Boolean,
    holdProgress: () -> Float,
    modifier: Modifier = Modifier
) {
    val dark = isDarkSurface()
    val pillBg = if (dark) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f)
        else MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
    val contentColor = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val thresholdReached by remember { derivedStateOf { pullFraction() >= 1f } }
    val visible by remember(refreshing) {
        derivedStateOf { refreshing || pullFraction() > 0.04f || holdProgress() > 0.01f }
    }
    if (!visible) return
    val label = when {
        refreshing -> "正在刷新"
        thresholdReached -> "松手刷新"
        else -> "下拉刷新"
    }
    Surface(
        shape = CircleShape,
        color = pillBg,
        shadowElevation = 6.dp,
        modifier = modifier.graphicsLayer {
            val p = maxOf(pullFraction().coerceIn(0f, 1.2f), holdProgress().coerceIn(0f, 1f))
            val vis = p.coerceIn(0f, 1f)
            alpha = vis
            val s = 0.78f + 0.22f * vis
            scaleX = s
            scaleY = s
            translationY = (vis - 1f) * 14.dp.toPx() + (p - vis) * 10.dp.toPx()
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (refreshing) {
                SpinningRefreshIcon(
                    loading = true,
                    contentDescription = "正在刷新",
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            } else {
                InterfaceIcon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = label,
                    tint = if (thresholdReached) accent else contentColor.copy(alpha = 0.82f),
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer {
                            rotationZ = pullFraction().coerceIn(0f, 1.4f) * 240f
                        }
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = contentColor
            )
        }
    }
}

fun videoFeedTitle(model: MainViewModel) = if (model.query.isNotBlank()) "搜索结果" else if (model.popularMode) "全站热门" else "为你推荐"
fun videoFeedSubtitle(model: MainViewModel) = if (model.query.isNotBlank()) "“${model.query}”" else if (model.popularMode) "此刻热门 · 独立于账号推荐" else if (model.appAuthorized) "${model.account?.name ?: "此账号"} 的安卓 App 推荐" else "安卓 App 游客推荐 · 登录关联你的兴趣"

@Composable fun Cover(url: String, title: String, modifier: Modifier = Modifier, crossfade: Boolean = true) {
    val context = LocalContext.current
    val thumbUrl = remember(url) { biliThumbUrl(url, 672, 378) }
    val placeholderColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val placeholderPainter = remember(placeholderColor) { androidx.compose.ui.graphics.painter.ColorPainter(placeholderColor) }
    val request = remember(context, thumbUrl, crossfade) {
        ImageRequest.Builder(context)
            .data(thumbUrl)
            .addHeader("Referer", "https://www.bilibili.com/")
            .size(672, 378)
            .precision(coil.size.Precision.INEXACT)
            .allowRgb565(true)
            .crossfade(if (crossfade) 110 else 0)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = title,
        placeholder = placeholderPainter,
        error = placeholderPainter,
        fallback = placeholderPainter,
        modifier = modifier,
        contentScale = ContentScale.Crop
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable fun VideoCard(video: Video, onClick: () -> Unit, compact: Boolean = false, onDislike: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val liquid = isLiquidStyle()
    val refined = LocalUiStyle.current == UiStyle.Refined
    val liquidRadius = when {
        refined -> if (compact) 14.dp else 18.dp
        compact -> 18.dp
        else -> 22.dp
    }
    val watchLater = LocalWatchLaterAction.current
    val transition = LocalCoverTransition.current
    val contextMenu = LocalAppleContextMenu.current
    val anchor = remember(video.id) { CoverAnchor() }
    val coverCoordinates = remember(video.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val cardCoordinates = remember(video.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val moreButtonCoordinates = remember(video.id) { arrayOfNulls<LayoutCoordinates>(1) }
    var menu by remember(video.id) { mutableStateOf(false) }
    // Zero-LaunchedEffect lazy press & flash animatables: scroll-in mounts 0 coroutines per card!
    val pressScaleAnim = remember(video.id) { Animatable(1f) }
    val touchFlashAnim = remember(video.id) { Animatable(0f) }
    val lastTouchPoint = remember(video.id) { arrayOf(Offset.Unspecified) }
    val cardGestureScope = rememberCoroutineScope()
    val darkCard = LocalAppleColors.current.isDark
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val view = androidx.compose.ui.platform.LocalView.current
    val cardMotion = LocalMotionConfig.current
    val currentCardMotion by rememberUpdatedState(cardMotion)
    val triggerPressDown: (Offset) -> Unit = { pos ->
        lastTouchPoint[0] = pos
        cardGestureScope.launch {
            val m = currentCardMotion
            pressScaleAnim.animateTo(m.deformScale(0.968f), m.jellySpring(480f))
        }
        cardGestureScope.launch {
            touchFlashAnim.snapTo(0f)
            touchFlashAnim.animateTo(1f, tween(75, easing = FastOutSlowInEasing))
            touchFlashAnim.animateTo(0f, tween(210, easing = FastOutSlowInEasing))
        }
    }
    val triggerPressRelease: () -> Unit = {
        if (pressScaleAnim.targetValue != 1f) {
            cardGestureScope.launch {
                val m = currentCardMotion
                pressScaleAnim.animateTo(1f, m.jellySpring(460f))
            }
        }
    }
    val triggerOpen: () -> Unit = {
        anchor.bounds = coverCoordinates[0]?.takeIf { it.isAttached }?.boundsInRoot()
        transition?.capture(
            video, anchor.bounds,
            topCornerDp = if (liquid) liquidRadius.value else 16f,
            bottomCornerDp = if (refined) liquidRadius.value else if (liquid || compact) 0f else 16f
        )
        onClick()
    }
    val menuItems = remember(video.id, watchLater, onDislike) {
        buildList {
            watchLater?.let { add ->
                add(AppleContextMenuItem("稍后再看", Icons.Rounded.WatchLater) { add(video) })
            }
            onDislike?.let { dismiss ->
                add(AppleContextMenuItem("不感兴趣", Icons.Rounded.NotInterested, destructive = true) { dismiss() })
            }
        }
    }
    val useAppleMenu = liquid && contextMenu != null && menuItems.isNotEmpty()
    val hideForFlight = transition?.flight?.let { it.video.id == video.id && it.from == anchor.bounds } == true
    val badgeBg = Color.Black.copy(alpha = .56f)
    if (liquid) {
        val cardShape = remember(liquidRadius) { RoundedCornerShape(liquidRadius) }
        Column(
            modifier.fillMaxWidth()
                .then(if (compact) Modifier else Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                // onPlaced fires only on layout size/parent placement change, NEVER on every 120Hz scroll frame!
                .onPlaced { cardCoordinates[0] = it }
                .graphicsLayer {
                    val s = pressScaleAnim.value
                    scaleX = s
                    scaleY = s
                    if (!refined) {
                        shape = cardShape
                        clip = true
                    }
                }
                .drawWithContent {
                    drawContent()
                    val fp = touchFlashAnim.value.coerceIn(0f, 1f)
                    if (fp > 0.01f) {
                        val rawCenter = lastTouchPoint[0]
                        val glowCenter = if (rawCenter != Offset.Unspecified && rawCenter.x.isFinite() && rawCenter.y.isFinite()) {
                            Offset(rawCenter.x.coerceIn(0f, size.width.coerceAtLeast(1f)), rawCenter.y.coerceIn(0f, size.height.coerceAtLeast(1f)))
                        } else center
                        val radius = (size.maxDimension * 0.56f).coerceAtLeast(52.dp.toPx())
                        val coreAlpha = ((if (darkCard) 0.34f else 0.50f) * 1.05f * fp).coerceIn(0f, 0.64f)
                        val midAlpha = ((if (darkCard) 0.13f else 0.20f) * 1.05f * fp).coerceIn(0f, 0.32f)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White.copy(alpha = coreAlpha), Color.White.copy(alpha = midAlpha), Color.Transparent),
                                center = glowCenter,
                                radius = radius
                            )
                        )
                    }
                }
                .testTag("liquid_video_card")
                .then(
                    if (refined) Modifier else Modifier
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .subtleWhiteEdge(cardShape)
                )
                .then(
                    if (useAppleMenu) {
                        Modifier.pointerInput(video.id, menuItems) {
                            awaitEachGesture {
                                // requireUnconsumed = true prevents tapping to stop an active fling from opening a video
                                val down = awaitFirstDown(requireUnconsumed = true)
                                val downPos = down.position
                                val downRoot = cardCoordinates[0]?.takeIf { it.isAttached }?.localToRoot(downPos) ?: downPos
                                val slop = viewConfiguration.touchSlop
                                triggerPressDown(downPos)
                                var cancelled = false
                                var liftedEarly = false
                                val longPressReached = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        if (event.changes.size > 1) {
                                            cancelled = true
                                            break
                                        }
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        val curRoot = cardCoordinates[0]?.takeIf { it.isAttached }?.localToRoot(change.position) ?: change.position
                                        val movedTooFar = (curRoot - downRoot).getDistance() > slop ||
                                            (change.position - downPos).getDistance() > slop
                                        if (change.isConsumed || movedTooFar) {
                                            cancelled = true
                                            break
                                        }
                                        if (change.changedToUp()) {
                                            liftedEarly = true
                                            break
                                        }
                                    }
                                    false
                                } == null
                                if (liftedEarly) {
                                    triggerPressRelease()
                                    if (!cancelled) triggerOpen()
                                    return@awaitEachGesture
                                }
                                if (cancelled || !longPressReached) {
                                    triggerPressRelease()
                                    return@awaitEachGesture
                                }
                                val coords = cardCoordinates[0]?.takeIf { it.isAttached }
                                val anchorRoot = coords?.localToRoot(downPos) ?: downPos
                                AppleHaptics.heavy(view)
                                contextMenu!!.show(anchorRoot, menuItems)
                                var maxDragDist = 0f
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    change.consume()
                                    val dist = (change.position - downPos).getDistance()
                                    if (dist > maxDragDist) maxDragDist = dist
                                    val liveCoords = cardCoordinates[0]?.takeIf { it.isAttached }
                                    val pointerRoot = liveCoords?.localToRoot(change.position) ?: change.position
                                    if (contextMenu.updateDragPointer(pointerRoot)) {
                                        AppleHaptics.tick(view)
                                    }
                                    if (change.changedToUpIgnoreConsumed()) {
                                        triggerPressRelease()
                                        val invoked = contextMenu.finishDrag(didDragSignificantly = maxDragDist > slop * 2f)
                                        if (invoked) AppleHaptics.impact(view)
                                        break
                                    }
                                }
                                triggerPressRelease()
                            }
                        }
                    } else {
                        Modifier.combinedClickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            onClick = triggerOpen,
                            onLongClick = if (watchLater != null || onDislike != null) {
                                {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menu = true
                                }
                            } else null
                        )
                    }
                )
        ) {
            Box(
                (if (refined) Modifier.clip(RoundedCornerShape(liquidRadius)).subtleWhiteEdge(RoundedCornerShape(liquidRadius)) else Modifier)
                    .then(if (hideForFlight) Modifier.graphicsLayer { alpha = 0f } else Modifier)
            ) {
                Cover(video.cover, video.title, Modifier.fillMaxWidth().aspectRatio(16f / 9f).onPlaced { coverCoordinates[0] = it }, crossfade = false)
                if (video.duration.isNotBlank()) {
                    Text(
                        video.duration,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(7.dp)
                            .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.5.dp)
                    )
                }
            }
            val textInset = if (refined) 2.dp else if (compact) 10.dp else 12.dp
            Column(Modifier.padding(start = textInset, top = if (compact) 8.dp else 9.dp, end = textInset, bottom = if (compact) 7.dp else 8.dp)) {
                Text(video.title, maxLines = if (compact) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                    style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(if (compact) 3.dp else 4.dp))
                Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 30.dp else 40.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!compact && video.author.isNotBlank()) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            VideoAuthorAvatar(video, Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Column(Modifier.weight(1f).padding(end = 3.dp)) {
                        if (video.author.isNotBlank()) {
                            Text(video.author, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium,
                                fontSize = if (compact) 12.sp else 13.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f))
                        }
                        Text(remember(video.views) { "${count(video.views)} 次观看" }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = if (compact) 11.5.sp else 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (watchLater != null || onDislike != null) {
                        Box(Modifier.onPlaced { moreButtonCoordinates[0] = it }) {
                            if (!compact) {
                                IconButton(
                                    onClick = {
                                        if (useAppleMenu) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val rect = moreButtonCoordinates[0]?.takeIf { it.isAttached }?.boundsInRoot()
                                            contextMenu!!.show(rect?.center ?: Offset(360f, 800f), menuItems)
                                        } else {
                                            menu = true
                                        }
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.MoreVert, "更多选项", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (!useAppleMenu) {
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    watchLater?.let { add ->
                                        DropdownMenuItem(text = { Text("稍后再看") }, onClick = { menu = false; add(video) })
                                    }
                                    onDislike?.let { dismiss ->
                                        DropdownMenuItem(text = { Text("不感兴趣") }, onClick = { menu = false; dismiss() })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }
    if (!compact) {
        // Oolong editorial open feed item: clean author bar, bold title, rounded 16:9 cover, hairline divider
        Column(
            modifier = modifier
                .fillMaxWidth()
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = triggerOpen,
                    onLongClick = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); menu = true }
                )
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        VideoAuthorAvatar(video, Modifier.fillMaxSize())
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(video.author, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                        Text(remember(video.views) { "${count(video.views)} 次观看" }, maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box {
                        IconButton(onClick = { menu = true }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.MoreVert, "更多选项", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (menu) {
                            DropdownMenu(expanded = true, onDismissRequest = { menu = false }) {
                                watchLater?.let { add -> DropdownMenuItem(text = { Text("稍后再看") }, onClick = { menu = false; add(video) }) }
                                if (onDislike != null) DropdownMenuItem(text = { Text("不感兴趣") }, onClick = { menu = false; onDislike() })
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(video.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.clip(RoundedCornerShape(16.dp)).then(if (hideForFlight) Modifier.graphicsLayer { alpha = 0f } else Modifier)) {
                    Cover(video.cover, video.title, Modifier.fillMaxWidth().aspectRatio(16f / 9f).onPlaced { coverCoordinates[0] = it })
                    Box(Modifier.align(Alignment.BottomEnd).padding(9.dp).clip(RoundedCornerShape(8.dp)).background(badgeBg)) {
                        Text(video.duration, color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 16.dp))
        }
        return
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = triggerOpen,
                onLongClick = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); menu = true }
            )
    ) {
        Box(if (hideForFlight) Modifier.graphicsLayer { alpha = 0f } else Modifier) {
            Cover(video.cover, video.title, Modifier.fillMaxWidth().aspectRatio(16f / 9f).onPlaced { coverCoordinates[0] = it })
            Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer)) {
                VideoAuthorAvatar(video, Modifier.fillMaxSize())
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(7.dp).clip(RoundedCornerShape(8.dp)).background(badgeBg)) {
                Text(video.duration, color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
        Row(Modifier.padding(9.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(video.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Text(remember(video.author, video.views) { "${video.author} · ${count(video.views)}" }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (menu) {
                DropdownMenu(expanded = true, onDismissRequest = { menu = false }) {
                    watchLater?.let { add -> DropdownMenuItem(text = { Text("稍后再看") }, onClick = { menu = false; add(video) }) }
                    if (onDislike != null) DropdownMenuItem(text = { Text("不感兴趣") }, onClick = { menu = false; onDislike() })
                }
            }
        }
    }
}

@Composable fun LoadingCards(first: Boolean, compact: Boolean = false) {
    if (!first) { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp) }; return }
    val transition = rememberInfiniteTransition(label = "loading")
    val alpha by transition.animateFloat(.3f, .7f, infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "pulse")
    Row(Modifier.fillMaxWidth().padding(horizontal = if (compact) 0.dp else 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(if (compact) 2 else 1) { column ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(if (compact) 4 else 2) { index ->
                    Column(Modifier.clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).graphicsLayer { this.alpha = alpha }.background(MaterialTheme.colorScheme.surfaceContainerHighest))
                        Box(Modifier.padding(if (compact) 8.dp else 16.dp).fillMaxWidth(.8f).height(if (compact) (if ((column + index) % 2 == 0) 40.dp else 60.dp) else 18.dp).clip(if (compact) RoundedCornerShape(6.dp) else CircleShape).graphicsLayer { this.alpha = alpha }.background(MaterialTheme.colorScheme.surfaceContainerHighest))
                    }
                }
            }
        }
    }
}

@Composable fun ErrorCard(message: String, retry: () -> Unit, official: (() -> Unit)? = null) {
    if (LocalUiStyle.current == UiStyle.Refined) {
        AppleErrorCard(message = message, retry = retry, official = official)
        return
    }
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().padding(20.dp)) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            InterfaceIcon(Icons.Rounded.CloudOff, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp)); Text(message, style = MaterialTheme.typography.bodyMedium)
            Row { TextButton(onClick = retry) { Text("重试") }; if (official != null) TextButton(onClick = official) { Text("官方页面") } }
        }
    }
}

@Composable fun EmptyState(icon: ImageVector, title: String, subtitle: String) {
    if (LocalUiStyle.current == UiStyle.Refined) {
        AppleEmptyState(icon = icon, title = title, subtitle = subtitle)
        return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(80.dp)) {
            Box(contentAlignment = Alignment.Center) { InterfaceIcon(icon, null, Modifier.size(34.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer) }
        }
        Spacer(Modifier.height(24.dp)); Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp)); Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable fun MenuRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(onClick = onClick, interactionSource = interactionSource, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp).pressScale(interactionSource, 0.985f)) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            InterfaceIcon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(title, fontWeight = FontWeight.Medium); Spacer(Modifier.height(3.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            InterfaceIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable fun LibraryScreen(title: String, model: MainViewModel, open: (Video) -> Unit, topPadding: Dp = 12.dp) {
    val videos = if (title == "我的收藏") model.favorites else model.history
    var confirm by remember { mutableStateOf(false) }
    RegisterBackdropBlur(confirm)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(0.dp), contentPadding = PaddingValues(top = topPadding, bottom = 32.dp)) {
        if (title == "观看历史" && videos.isNotEmpty()) item { TextButton(onClick = { confirm = true }, modifier = Modifier.padding(horizontal = 20.dp)) { Text("清空观看历史") } }
        if (videos.isEmpty()) item { EmptyState(if (title == "我的收藏") Icons.Rounded.BookmarkBorder else Icons.Rounded.History,
            "这里，等待你的第一份喜欢", if (title == "我的收藏") "打开视频，点击收藏即可保存在这里" else "浏览过的视频会出现在这里") }
        items(videos, key = { it.id }) { VideoCard(it, { open(it) }, modifier = Modifier.animateItem()) }
    }
    if (confirm) AppleAlertDialog(
        title = "清空观看历史？",
        message = "将删除此设备上的所有观看记录。",
        confirmLabel = "清空",
        destructive = true,
        onConfirm = { model.clearHistory(); confirm = false },
        onDismiss = { confirm = false }
    )
}

fun openExternal(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure { android.widget.Toast.makeText(context, "没有可用的浏览器", android.widget.Toast.LENGTH_SHORT).show() }
}
