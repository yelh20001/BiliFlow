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
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.LayoutCoordinates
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
            val glass = GlassConfig(model.glassTransparency, model.glassBlur, model.glassRefraction)
            val backdropBlur = remember { BackdropBlurState() }
            BiliTheme(model.theme, style) {
                CompositionLocalProvider(
                    LocalInterfaceHdr provides model.interfaceHdr,
                    LocalUiStyle provides style,
                    LocalGlassConfig provides glass,
                    LocalBackdropBlur provides backdropBlur
                ) { BiliApp(model) }
            }
        }
    }
}

@Composable fun BiliTheme(mode: String, uiStyle: UiStyle = UiStyle.Classic, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val themeActivity = LocalActivity.current
    val dark = mode == "system" && isSystemInDarkTheme()
    SideEffect {
        themeActivity?.let { activity ->
            androidx.core.view.WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val colors = when {
        uiStyle == UiStyle.Refined -> refinedColorScheme(dark)
        mode == "white" -> lightColorScheme(primary = Color(0xFF426887), onPrimary = Color.White,
            primaryContainer = Color(0xFFE9EFF5), onPrimaryContainer = Color(0xFF20394F),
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
    val refined = uiStyle == UiStyle.Refined
    MaterialTheme(
        colorScheme = colors,
        typography = if (refined) refinedTypography else Typography(),
        shapes = Shapes(medium = RoundedCornerShape(if (refined) 14.dp else 18.dp), large = RoundedCornerShape(24.dp)),
        content = content
    )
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
    val openVideo: (Video) -> Unit = { engine.clearQueue(); engine.restoreFromMini(); selectedLive = null; coverTransition.start(it, predictedPlayerBounds[0]); videoStack.open(it); model.record(it) }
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
    RegisterBackdropBlur((settings || glassSettingsOpen) && !engine.pipPresentation)
    CompositionLocalProvider(LocalCoverTransition provides coverTransition, LocalAuthorAvatars provides model.authorAvatars,
        LocalWatchLaterAction provides { video -> if (model.account == null) loginOpen = true else model.watchLater.add(video) }) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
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
                val ph = (w * 9f / 16f).coerceAtMost((h - topBar).coerceAtLeast(1f))
                Rect(0f, topBar, w, topBar + ph)
            }
        }
    }
    val showHomeVeil = coverTransition.flight != null || engine.miniDragProgress > 0.001f || returningHome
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
                    coverTransition.flight != null -> coverTransition.progress.coerceIn(0f, 1f)
                    else -> 0f
                }
            }
        )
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
        val motionSpec: @Composable Transition.Segment<Boolean>.() -> FiniteAnimationSpec<Dp> = {
            if (engine.pipPresentation || wasPip || engine.miniHandoff || initialState == targetState) snap() else tween(320, easing = FastOutSlowInEasing)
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
        LaunchedEffect(Unit) {
            if (entering) sceneOpacity.animateTo(1f, tween(220))
            else if (plainEnter) {
                launch { sceneOpacity.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
                launch { sceneOffset.animateTo(0f, tween(260, easing = FastOutSlowInEasing)) }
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
            alpha = if (!active && (returningHome || minimized || engine.miniDragProgress > 0f)) 0f else sceneOpacity.value * (if (active) 1f - homeExit.value else 1f)
            if (active) translationX = size.width * (.18f * homeExit.value + .12f * sceneOffset.value)
        }) {
        PredictiveBackSurface(enabled = active && !minimized && !model.playback.fullScreen && !model.playback.pipPresentation && !loginOpen && webUrl == null && (selectedAuthor == null || authorBehindVideo), onBack = backVideo,
            color = if (floating || engine.miniDragProgress > 0f) Color.Transparent else MaterialTheme.colorScheme.background) {
            VideoScreen(route.video, model, onBack = backVideo, onLogin = { loginOpen = true }, onAuthor = { authorBehindVideo = false; selectedAuthor = it }, onRelated = openRelated, onHome = animatedVideoHome, active = active, routeKey = route.key)
        }
        }
        }
    }
    }
    AnimatedOverlayRoute(selectedLive) { roomId ->
        PredictiveBackSurface(enabled = selectedLive != null && !model.playback.fullScreen && !model.playback.pipPresentation, onBack = { selectedLive = null }) {
            LiveScreen(roomId, model, onBack = { selectedLive = null })
        }
    }
    AnimatedOverlayRoute(if (loginOpen) Unit else null, modifier = Modifier.fillMaxSize().zIndex(2f), enter = AppMotion.ModalEnter, exit = AppMotion.ModalExit) {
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
    Box(Modifier.fillMaxSize().zIndex(3f)) { CoverFlightOverlay(coverTransition) }
    }
    }
    if (settings && !engine.pipPresentation) ModalBottomSheet(
        onDismissRequest = { settings = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = liquidSheetContainerColor(),
        scrimColor = liquidSheetScrimColor(),
        dragHandle = null
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 700.dp)) {
        OolongSheetHeader(title = "外观与播放设置", onClose = { settings = false })
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(top = 16.dp, bottom = 36.dp)
                .semantics { testTagsAsResourceId = true }
        ) {
            Text("玻璃与材质", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(10.dp))
            AppearanceStylePicker(
                selected = parseUiStyle(model.uiStyle),
                onSelect = { model.updateUiStyle(it.preference) }
            )
            AnimatedVisibility(visible = parseUiStyle(model.uiStyle).usesGlass) {
                Surface(
                    onClick = { glassSettingsOpen = true },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = liquidCardBorder(),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp).testTag("open_glass_settings")
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        InterfaceIcon(Icons.Rounded.BlurOn, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text("液态玻璃通透度与折射设置", fontWeight = FontWeight.SemiBold)
                            Text(
                                "通透度 ${(model.glassTransparency * 100).toInt()}%  ·  模糊 ${model.glassBlur.toInt()} dp  ·  折射 ${(model.glassRefraction * 100).toInt()}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        InterfaceIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("明暗配色", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(10.dp))
            val refined = parseUiStyle(model.uiStyle) == UiStyle.Refined
            val themes = if (refined) listOf("system" to "跟随系统", "white" to "始终使用浅色")
                else listOf("system" to "跟随系统 · 原生取色", "white" to "纯白 · 清爽明亮")
            themes.forEach { (key, title) ->
                val selectedTheme = model.theme == key
                val containerColor by animateColorAsState(if (selectedTheme) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow, tween(200), label = "theme option")
                Surface(onClick = { model.updateTheme(key) }, shape = RoundedCornerShape(20.dp), color = containerColor,
                    border = if (isLiquidStyle()) liquidCardBorder() else null,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        InterfaceIcon(if (key == "system") Icons.Rounded.Palette else Icons.Rounded.LightMode, null)
                        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                            Text(title, fontWeight = FontWeight.SemiBold)
                            Text(if (refined) {
                                    if (key == "system") "随系统切换浅色和深色" else "使用浅色背景与青色强调色"
                                } else if (key == "system") "Android 12+ 使用壁纸配色，明暗随系统" else "始终使用白色背景与柔和蓝灰色", style = MaterialTheme.typography.bodySmall)
                        }
                        RadioButton(selected = model.theme == key, onClick = null)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("播放设置", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            DanmakuSettings(model)
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("小窗拖动"); Text("允许拖动应用内小窗，关闭后保留当前位置", style = MaterialTheme.typography.bodySmall) }
                AdaptiveSwitch(model.miniDragging, model::updateMiniDragging, Modifier.testTag("mini_dragging"))
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("首页双排排列", Modifier.weight(1f)); AdaptiveSwitch(model.doubleColumn, model::updateDoubleColumn)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("界面 HDR 显示")
                    Text("Android 14 及以上为标题、图标、导航与操作按钮添加 HDR 高光；视频 HDR 独立输出", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                AdaptiveSwitch(model.interfaceHdr, model::updateInterfaceHdr, Modifier.testTag("interface_hdr"))
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("左右滑动调整进度", Modifier.weight(1f)); AdaptiveSwitch(model.horizontalSeek, model::updateHorizontalSeek)
            }
            var qualityExpanded by remember { mutableStateOf(false) }
            ExpandableGlassSelector(
                label = "首选清晰度：${qualityLabel(model.preferredQuality)}",
                options = preferredQualities,
                selected = model.preferredQuality,
                expanded = qualityExpanded,
                onExpandedChange = { qualityExpanded = it },
                onSelect = model::updatePreferredQuality,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            Text("新视频使用首选清晰度，实际画质取决于账号权限与视频片源", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("画质变更提醒")
                    Text("打开视频时，提示首选画质的自动调整", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                AdaptiveSwitch(model.qualityChangeNotice, model::updateQualityChangeNotice, Modifier.testTag("quality_change_notice"))
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("离开应用时小窗播放", Modifier.weight(1f)); AdaptiveSwitch(model.pipEnabled, model::updatePipEnabled)
            }
            Spacer(Modifier.height(16.dp))
            Text("BiliFlow ${BuildConfig.VERSION_NAME} · 非官方客户端", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        }
    }
    if (glassSettingsOpen && !engine.pipPresentation) {
        GlassSettingsDialog(
            transparency = model.glassTransparency,
            blurDp = model.glassBlur,
            refraction = model.glassRefraction,
            onTransparencyChange = model::updateGlassTransparency,
            onBlurChange = model::updateGlassBlur,
            onRefractionChange = model::updateGlassRefraction,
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

@Composable fun VideoFeed(model: MainViewModel, onVideo: (Video) -> Unit, onLogin: () -> Unit, listState: LazyStaggeredGridState, topPadding: Dp) {
    val state = model.feed
    val liquid = isLiquidStyle()
    val width = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val columns = feedColumns(width, model.doubleColumn)
    val compact = columns > 1
    val context = LocalContext.current
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(model.feedMessage) { model.feedMessage?.let { snack.showSnackbar(it); model.clearFeedMessage() } }
    LaunchedEffect(listState, model.doubleColumn) {
        snapshotFlow { listState.firstVisibleItemIndex to model.feed.videos.size }
            .distinctUntilChanged()
            .collect {
                val ids = listState.layoutInfo.visibleItemsInfo.mapNotNull { (it.key as? String)?.takeIf { k -> k.startsWith("BV") } }
                if (ids.isNotEmpty()) model.markRecommendationsSeen(ids)
            }
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            val feed = model.feed
            if (feed.loading || feed.error != null || !feed.more || feed.videos.isEmpty()) {
                null
            } else {
                val first = listState.firstVisibleItemIndex
                val total = feed.videos.size
                feed.page.takeIf { total > 0 && first + 8 >= total }
            }
        }.distinctUntilChanged().collect { page ->
            if (page != null) model.loadFeed(true)
        }
    }
    Box(Modifier.fillMaxSize()) {
    val refreshState = rememberPullToRefreshState()
    var pullRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(state.loading) { if (!state.loading) pullRefreshing = false }
    val refreshing = pullRefreshing && state.loading
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { pullRefreshing = true; model.loadFeed(false) },
        state = refreshState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = refreshState,
                isRefreshing = refreshing,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = topPadding)
            )
        },
        modifier = Modifier.fillMaxSize()
    ) {
    val sideInset = if (!compact) 0.dp else if (liquid) 14.dp else 12.dp
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(columns),
        state = listState,
        modifier = Modifier.testTag("video_feed_page_${state.page}_count_${state.videos.size}"),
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
            val canDislike = model.query.isBlank() && !model.popularMode && model.api.hasRecommendationMetadata(video.id)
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
        if (!state.loading && state.error == null) item(span = StaggeredGridItemSpan.FullLine) {
            if (state.videos.isEmpty()) EmptyState(Icons.Rounded.SearchOff, "还没有找到相关视频", "换一个关键词再试试看")
            else if (!state.more) Text("已经看到这里的全部内容", Modifier.fillMaxWidth().padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
    }
    SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = 100.dp))
    }
}

fun videoFeedTitle(model: MainViewModel) = if (model.query.isNotBlank()) "搜索结果" else if (model.popularMode) "全站热门" else "为你推荐"
fun videoFeedSubtitle(model: MainViewModel) = if (model.query.isNotBlank()) "“${model.query}”" else if (model.popularMode) "此刻热门 · 独立于账号推荐" else if (model.appAuthorized) "${model.account?.name ?: "此账号"} 的安卓 App 推荐" else "安卓 App 游客推荐 · 登录关联你的兴趣"

@Composable fun Cover(url: String, title: String, modifier: Modifier = Modifier, crossfade: Boolean = true) {
    val context = LocalContext.current
    val request = remember(context, url, crossfade) {
        ImageRequest.Builder(context)
            .data(url)
            .addHeader("Referer", "https://www.bilibili.com/")
            .precision(coil.size.Precision.INEXACT)
            .allowRgb565(true)
            .crossfade(if (crossfade) 140 else 0)
            .build()
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        AsyncImage(
            model = request,
            contentDescription = title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    }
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
    val anchor = remember(video.id) { CoverAnchor() }
    val coverCoordinates = remember(video.id) { arrayOfNulls<LayoutCoordinates>(1) }
    var menu by remember(video.id) { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val triggerOpen: () -> Unit = {
        anchor.bounds = coverCoordinates[0]?.takeIf { it.isAttached }?.boundsInRoot()
        transition?.capture(
            video, anchor.bounds,
            topCornerDp = if (liquid) liquidRadius.value else 16f,
            bottomCornerDp = if (refined) liquidRadius.value else if (liquid || compact) 0f else 16f
        )
        onClick()
    }
    val hideForFlight = transition?.flight?.let { it.video.id == video.id && it.from == anchor.bounds } == true
    val badgeBg = Color.Black.copy(alpha = .56f)
    if (liquid) {
        Column(
            modifier.fillMaxWidth()
                .then(if (compact) Modifier else Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                .testTag("liquid_video_card")
                .then(
                    if (refined) Modifier else Modifier.clip(RoundedCornerShape(liquidRadius))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                )
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = triggerOpen,
                    onLongClick = if (watchLater != null || onDislike != null) {
                        {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            menu = true
                        }
                    } else null
                )
        ) {
            Box(
                (if (refined) Modifier.clip(RoundedCornerShape(liquidRadius)) else Modifier)
                    .then(if (hideForFlight) Modifier.graphicsLayer { alpha = 0f } else Modifier)
            ) {
                Cover(video.cover, video.title, Modifier.fillMaxWidth().aspectRatio(16f / 9f).onPlaced { coverCoordinates[0] = it })
                if (video.duration.isNotBlank()) {
                    Text(
                        video.duration,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                            .background(badgeBg, RoundedCornerShape(7.dp)).padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            val textInset = if (refined) 2.dp else 12.dp
            Column(Modifier.padding(start = textInset, top = 9.dp, end = textInset, bottom = 6.dp)) {
                Text(video.title, maxLines = if (compact) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                    style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 34.dp else 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!compact && video.author.isNotBlank()) {
                        Box(Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            VideoAuthorAvatar(video, Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Column(Modifier.weight(1f).padding(end = 3.dp)) {
                        if (video.author.isNotBlank()) {
                            Text(video.author, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Text("${count(video.views)} 次观看", maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (watchLater != null || onDislike != null) {
                        Box {
                            if (!compact) {
                                IconButton(onClick = { menu = true }) {
                                    Icon(Icons.Rounded.MoreVert, "更多选项", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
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
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().padding(20.dp)) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            InterfaceIcon(Icons.Rounded.CloudOff, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp)); Text(message, style = MaterialTheme.typography.bodyMedium)
            Row { TextButton(onClick = retry) { Text("重试") }; if (official != null) TextButton(onClick = official) { Text("官方页面") } }
        }
    }
}

@Composable fun EmptyState(icon: ImageVector, title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(80.dp)) {
            Box(contentAlignment = Alignment.Center) { InterfaceIcon(icon, null, Modifier.size(34.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer) }
        }
        Spacer(Modifier.height(24.dp)); Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp)); Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable fun ProfileScreen(model: MainViewModel, library: (String) -> Unit, settings: () -> Unit, login: () -> Unit) {
    val liquid = isLiquidStyle()
    val refined = LocalUiStyle.current == UiStyle.Refined
    var confirmLogout by remember { mutableStateOf(false) }
    RegisterBackdropBlur(confirmLogout)
    val favPress = remember { MutableInteractionSource() }
    val histPress = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 128.dp)) {
        // Oolong-style minimal top-right action row
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            val toggleTheme = { model.updateTheme(if (model.theme == "white") "system" else "white") }
            val themeIcon = if (model.theme == "white") Icons.Rounded.LightMode else Icons.Rounded.DarkMode
            if (liquid) {
                LiquidGlassCircleButton(onClick = toggleTheme) { InterfaceIcon(themeIcon, "切换明暗主题", Modifier.size(21.dp)) }
                Spacer(Modifier.width(8.dp))
                LiquidGlassCircleButton(onClick = settings) { InterfaceIcon(Icons.Rounded.Tune, "外观设置", Modifier.size(21.dp)) }
            } else {
                IconButton(onClick = toggleTheme) { InterfaceIcon(themeIcon, "切换明暗主题", Modifier.size(23.dp)) }
                IconButton(onClick = settings) { InterfaceIcon(Icons.Rounded.Tune, "外观设置", Modifier.size(23.dp)) }
            }
        }
        Spacer(Modifier.height(10.dp))
        // Oolong-style bold left username + right 66dp circular avatar
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(enabled = !model.appAuthorized, onClick = login)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Text(
                    model.account?.name ?: "你好，探索者",
                    style = MaterialTheme.typography.headlineMedium,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (model.appAuthorized) "App 授权已连接" else if (model.account == null) "点击登录哔哩哔哩" else "点击完成 App 授权",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (model.appAuthorized) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                    )
                    if (!model.appAuthorized) {
                        InterfaceIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.size(66.dp)) {
                if (model.account != null) AsyncImage(model.account!!.avatar, "账号头像", Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                else Box(contentAlignment = Alignment.Center) { InterfaceIcon(Icons.Rounded.AccountCircle, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        Spacer(Modifier.height(22.dp))
        if (!liquid) {
            // Oolong-style big bold numeral stats
            Row(horizontalArrangement = Arrangement.spacedBy(34.dp)) {
                Column(Modifier.clickable { library("我的收藏") }) {
                    Text("${model.favorites.size}", fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                    Spacer(Modifier.height(2.dp))
                    Text("收藏", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.clickable { library("观看历史") }) {
                    Text("${model.history.size}", fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                    Spacer(Modifier.height(2.dp))
                    Text("足迹", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.clickable { if (model.account == null) login() else library("稍后再看") }) {
                    Text("${model.watchLater.entries.size}", fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                    Spacer(Modifier.height(2.dp))
                    Text("稍后再看", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        // Oolong-style side-by-side rounded shortcut cards
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
                onClick = { library("我的收藏") },
                interactionSource = favPress,
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.weight(1f).pressScale(favPress, 0.965f)
            ) {
                Column(Modifier.padding(18.dp)) {
                    InterfaceIcon(Icons.Rounded.BookmarkBorder, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(14.dp))
                    Text("我的收藏", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (model.favorites.isEmpty()) "保存在此设备" else "${model.favorites.size} 个本地收藏",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                onClick = { library("观看历史") },
                interactionSource = histPress,
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.weight(1f).pressScale(histPress, 0.965f)
            ) {
                Column(Modifier.padding(18.dp)) {
                    InterfaceIcon(Icons.Rounded.History, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(14.dp))
                    Text("观看历史", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        model.history.firstOrNull()?.title ?: "暂无观看记录",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        val libraryLinks = listOf(
            "稍后再看" to Icons.Rounded.WatchLater,
            "账号收藏夹" to Icons.Rounded.Folder,
            "已点赞的视频" to Icons.Rounded.ThumbUp,
            "已投币的视频" to Icons.Rounded.Paid
        )
        val libraryRows: @Composable () -> Unit = {
            libraryLinks.forEachIndexed { index, (title, icon) ->
                if (refined && index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                OolongPlainRow(icon, title, onClick = { if (model.account == null) login() else library(title) })
            }
        }
        if (refined) {
            Text("账号资料库", Modifier.padding(start = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth()) { libraryRows() }
            }
        } else {
            libraryRows()
        }
        Spacer(Modifier.height(18.dp))
        OolongPlainRow(
            Icons.Rounded.Palette,
            "外观与液态玻璃",
            trailingText = parseUiStyle(model.uiStyle).title,
            onClick = settings
        )
        if (model.account != null) {
            OolongPlainRow(
                Icons.Rounded.Logout,
                "退出登录",
                onClick = { confirmLogout = true },
                tint = MaterialTheme.colorScheme.error
            )
        }
        model.accountError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp)) }
        Spacer(Modifier.height(28.dp))
        Text("BiliFlow · ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (confirmLogout) AlertDialog(onDismissRequest = { confirmLogout = false }, title = { Text("退出此账号？") }, text = { Text("本地收藏和历史会保留。") },
        confirmButton = { TextButton(onClick = { model.logout(); confirmLogout = false }) { Text("退出登录") } }, dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("取消") } })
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
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("清空观看历史？") }, text = { Text("将删除此设备上的所有观看记录。") },
        confirmButton = { TextButton(onClick = { model.clearHistory(); confirm = false }) { Text("清空") } }, dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } })
}

fun openExternal(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure { android.widget.Toast.makeText(context, "没有可用的浏览器", android.widget.Toast.LENGTH_SHORT).show() }
}
