@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package app.biliflow

import android.content.Intent
import android.graphics.Bitmap
import android.view.TextureView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.testTag as semanticsTestTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

private val LocalPausePlayerBackdrop = compositionLocalOf { false }
internal val LocalPlayerAmbientLight = compositionLocalOf { true }

private val displayDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
fun displayDate(timestamp: Long): String = if (timestamp <= 0) "" else displayDateFormatter.format(Instant.ofEpochSecond(timestamp))
fun playbackTime(ms: Long): String = duration((ms.coerceAtLeast(0) / 1000).toInt())

@Composable fun VideoScreen(video: Video, model: MainViewModel, onBack: () -> Unit, onLogin: () -> Unit = {},
    onAuthor: (Long) -> Unit = {}, onRelated: (Video) -> Unit = {}, onHome: () -> Unit = onBack, active: Boolean = true, routeKey: String = video.id) {
    val engine = model.playback
    val liquid = isLiquidStyle()
    val context = LocalContext.current
    val activity = LocalActivity.current as? PlaybackActivity
    var coinSheet by remember { mutableStateOf(false) }
    var folderSheet by remember { mutableStateOf(false) }
    val initial = remember(routeKey) { model.videoScenes.get(routeKey) }
    var expandedDescription by rememberSaveable(routeKey) { mutableStateOf(initial.expandedDescription) }
    val scope = rememberCoroutineScope()
    var cachedDetail by remember(routeKey) { mutableStateOf(initial.detail) }
    var cachedRelation by remember(routeKey) { mutableStateOf(initial.interaction) }
    var cachedFans by remember(routeKey) { mutableStateOf(initial.fans) }
    val lastScene = remember(routeKey) { arrayOf(initial) }
    val ready = active && engine.video?.id == video.id
    val info = if (ready) engine.detail ?: cachedDetail else cachedDetail
    val relation = if (ready && !engine.relationLoading) engine.relation else cachedRelation
    val fans = if (ready) engine.fans ?: cachedFans else cachedFans
    SideEffect {
        if (ready) {
            engine.detail?.let { if (it != cachedDetail) cachedDetail = it }
            if (!engine.relationLoading && engine.relation != cachedRelation) cachedRelation = engine.relation
            engine.fans?.let { if (it != cachedFans) cachedFans = it }
        }
    }
    LaunchedEffect(video.id, active) { if (active) engine.open(video) }
    LaunchedEffect(model.account?.id, active) { if (active && model.account != null) engine.refreshRelation() }
    BackHandler(active && engine.fullScreen && !engine.inPip) { engine.updateFullScreen(false) }
    LaunchedEffect(active, if (active) engine.fullScreen else false, if (active) engine.inPip else false, model.pipEnabled) { if (active) activity?.syncPlayerWindow() }
    val snack = remember { SnackbarHostState() }
    val noticeHaze = remember { HazeState() }
    val detailHaze = remember { HazeState() }
    val sharedPlayerBackdrop = remember(routeKey) { PlayerBackdropState() }
    val commentBarCompactAnim = remember(routeKey) { Animatable(0f) }
    val detailTopCompactAnim = remember(routeKey) { Animatable(0f) }
    // Read only inside graphicsLayer/draw (ScaledGlassLayout) -> zero recomposition while scaling
    val videoTopScale: () -> Float = remember(detailTopCompactAnim) { { 1f - 0.14f * detailTopCompactAnim.value.coerceIn(0f, 1f) } }
    val notice = if (active) engine.notice else null
    LaunchedEffect(notice) { notice?.let { snack.showSnackbar(it); engine.notice = null } }
    val pages = rememberPagerState(initialPage = initial.selectedTab.coerceIn(0, 1), pageCount = { 2 })
    val browsing = active && !engine.minimized && !engine.pipPresentation && !engine.miniRestoring
    val comments = rememberComments(model.api, info?.aid ?: 0, enabled = browsing && pages.currentPage == 1, initial = initial.comments)
    val related = rememberRelatedVideos(model.api, video.id, enabled = browsing && pages.currentPage == 0, initial = initial.related, initialVisible = initial.relatedVisible)
    val detailList = rememberLazyListState(initialFirstVisibleItemIndex = initial.detailIndex, initialFirstVisibleItemScrollOffset = initial.detailOffset)
    val commentList = rememberLazyListState(initialFirstVisibleItemIndex = initial.commentIndex, initialFirstVisibleItemScrollOffset = initial.commentOffset)
    val inlineReplies = rememberInlineReplies(model.api, info?.aid ?: 0)
    var composerOpen by remember(routeKey) { mutableStateOf(false) }
    var replyTarget by remember(routeKey) { mutableStateOf<ReplyTarget?>(null) }
    var composerText by remember(routeKey) { mutableStateOf("") }
    var composerSubmitting by remember(routeKey) { mutableStateOf(false) }
    var composerError by remember(routeKey) { mutableStateOf<String?>(null) }
    LaunchedEffect(active, engine.fullScreen, engine.inPip, engine.minimized, pages.currentPage) {
        if (!active || engine.fullScreen || engine.inPip || engine.minimized || pages.currentPage != 1) {
            composerOpen = false
        }
    }
    LaunchedEffect(composerOpen, model.account?.id) {
        if (composerOpen && model.account != null) {
            model.loadMentionFriends()
        }
    }
    BackHandler(active && composerOpen && !composerSubmitting) { composerOpen = false }
    val openReplyComposer: (ReplyTarget) -> Unit = { target ->
        if (model.account == null) {
            onLogin()
        } else {
            replyTarget = target
            composerError = null
            composerOpen = true
        }
    }
    val submitComment: () -> Unit = {
        if (!composerSubmitting) {
            if (model.account == null) {
                onLogin()
            } else {
                val aid = info?.aid ?: 0L
                val raw = composerText.trim()
                if (aid <= 0L) {
                    composerError = "视频信息尚未加载完成，请稍候"
                } else if (raw.isNotEmpty()) {
                    val currentTarget = replyTarget
                    val finalMessage = formatReplyMessage(raw, currentTarget?.targetName, currentTarget?.isSubReply == true)
                    composerSubmitting = true
                    composerError = null
                    scope.launch {
                        try {
                            val posted = model.api.addComment(
                                aid = aid,
                                message = finalMessage,
                                root = currentTarget?.root?.id ?: 0L,
                                parent = currentTarget?.target?.id ?: 0L,
                                account = model.account
                            )
                            if (currentTarget == null) {
                                comments.prepend(posted.comment)
                                launch { commentList.animateScrollToItem(0) }
                            } else {
                                inlineReplies.expandAndAddReply(currentTarget.root, posted.comment)
                                comments.recordReply(currentTarget.root.id, posted.comment)
                            }
                            composerText = ""
                            replyTarget = null
                            composerError = null
                            composerOpen = false
                            launch { snack.showSnackbar(posted.toast) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            composerError = networkMessage(e)
                        } finally {
                            composerSubmitting = false
                        }
                    }
                }
            }
        }
    }
    val toggleInlineReplies: (Comment) -> Unit = { target ->
        val nowExpanded = inlineReplies.toggle(target)
        if (!nowExpanded) {
            val key = "comment_${target.id}"
            val visible = commentList.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
            val itemIndex = visible?.index ?: comments.items.indexOfFirst { it.id == target.id }.let { if (it >= 0) it + 1 else -1 }
            if (itemIndex >= 0 && (visible == null || visible.offset < 0)) {
                scope.launch { commentList.animateScrollToItem(itemIndex, scrollOffset = 0) }
            }
        }
    }
    if (browsing && pages.currentPage == 1) AutoLoadComments(commentList, comments)
    if (browsing && pages.currentPage == 0) AutoRevealRelated(detailList, related)
    fun captureScene(): VideoScene = VideoScene(
        detail = info,
        fans = fans,
        interaction = relation,
        comments = comments.snapshot(),
        related = related.videos,
        relatedVisible = related.visible,
        selectedTab = pages.currentPage,
        detailIndex = detailList.firstVisibleItemIndex,
        detailOffset = detailList.firstVisibleItemScrollOffset,
        commentIndex = commentList.firstVisibleItemIndex,
        commentOffset = commentList.firstVisibleItemScrollOffset,
        expandedDescription = expandedDescription
    )
    LaunchedEffect(routeKey, active, ready, detailList, commentList, pages) {
        if (!active) return@LaunchedEffect
        snapshotFlow {
            if (!ready && cachedDetail == null) null
            else if (detailList.isScrollInProgress || commentList.isScrollInProgress) null
            else captureScene()
        }.collect { scene ->
            if (scene != null && scene != lastScene[0]) {
                lastScene[0] = scene
                model.videoScenes.put(routeKey, scene)
            }
        }
    }
    DisposableEffect(routeKey, active) {
        onDispose {
            if (active && (ready || cachedDetail != null)) {
                val scene = captureScene()
                lastScene[0] = scene
                model.videoScenes.put(routeKey, scene)
            }
        }
    }
    val fullscreen = active && (engine.fullScreen || engine.inPip)
    RegisterBackdropBlur(active && !engine.pipPresentation && (coinSheet || folderSheet))
    val miniDragging by remember(engine) { derivedStateOf { engine.miniDragProgress > 0.001f || engine.minimized } }
    val useNoticeHaze = snack.currentSnackbarData != null && !miniDragging
    val screenBgColor = MaterialTheme.colorScheme.background
    val coverTransition = LocalCoverTransition.current
    val topEdgeBlurEnabled = LocalTopEdgeBlur.current
    CompositionLocalProvider(
        LocalPlayerBackdrop provides sharedPlayerBackdrop,
        LocalPlayerAmbientLight provides model.playerAmbientLight,
        LocalForcePlayerBackdrop provides (composerOpen && active && !engine.pipPresentation && !engine.minimized)
    ) {
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val color = when {
                    engine.minimized && !engine.inPip -> Color.Transparent
                    fullscreen || engine.inPip -> Color.Black
                    else -> screenBgColor.copy(alpha = (1f - engine.miniDragProgress * 1.15f).coerceIn(0f, 1f))
                }
                if (color.alpha > 0f) drawRect(color)
            }
    ) {
        val backdropPauseScroll by remember(pages, detailList, commentList, coverTransition, engine) {
            derivedStateOf {
                pages.isScrollInProgress ||
                    detailList.isScrollInProgress ||
                    commentList.isScrollInProgress ||
                    coverTransition?.flight != null ||
                    engine.miniDragProgress > 0.001f
            }
        }
        CompositionLocalProvider(
            LocalPausePlayerBackdrop provides backdropPauseScroll
        ) {
        Box(Modifier.fillMaxSize().then(if (useNoticeHaze) Modifier.hazeSource(noticeHaze) else Modifier)) {
        PlaybackFrame(
            engine = engine,
            onBack = { if (engine.minimized) onHome() else onBack() },
            active = active,
            poster = video,
            overlayDetails = true,
            toolbarBelowPlayer = model.playerTopToolbarBelow,
            backdropHaze = detailHaze,
            topBackdrop = if (topEdgeBlurEnabled && !model.playerTopToolbarBelow) {
                { VideoTopBarGradientBlur(haze = detailHaze) }
            } else null,
            toolbar = {
                val addWatchLater = LocalWatchLaterAction.current
                val toolbarView = androidx.compose.ui.platform.LocalView.current
                val toolbarDensity = LocalDensity.current
                val shareVideo: () -> Unit = {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "${video.title}\nhttps://www.bilibili.com/video/${video.id}") }, "分享视频"))
                }
                val moveTabsToToolbar = model.toolbarVideoTabs
                val refined = LocalUiStyle.current == UiStyle.Refined
                // In tablet side-by-side mode, the left 62% of the toolbar sits above the video player
                // over a solid blank background with no scrolling content behind it, so keep its glass
                // controls at constant scale instead of shrinking/growing on scroll.
                val sideBySide = LocalPlayerAmbientGeometry.current.sideBySide
                val leftToolbarScale: () -> Float = if (sideBySide) { { 1f } } else videoTopScale
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiquidGlassCircleButton(
                        onClick = {
                            AppleHaptics.tick(toolbarView)
                            onBack()
                        },
                        haze = detailHaze,
                        size = 40.dp,
                        scale = leftToolbarScale
                    ) {
                        InterfaceIcon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", Modifier.size(19.dp))
                    }
                    if (moveTabsToToolbar) {
                        BoxWithConstraints(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            val availW = maxWidth
                            val compactLabels = availW < 192.dp
                            val toolbarTabOptions = if (compactLabels) {
                                listOf("简介", if (comments.count > 0) "评论 ${count(comments.count.toLong())}" else "评论")
                            } else {
                                listOf("简介与推荐", if (comments.count > 0) "评论 · ${if (liquid) count(comments.count.toLong()) else comments.count.toString()}" else "评论")
                            }
                            val capsuleW = availW.coerceIn(132.dp, 260.dp)
                            val capsuleH = 40.dp
                            if (refined) {
                                AppleSegmentedControl(
                                    options = toolbarTabOptions,
                                    selectedIndex = pages.currentPage,
                                    onSelect = { if (active && !composerOpen && it != pages.currentPage) scope.launch { pages.animateScrollToPage(it) } },
                                    height = 38.dp,
                                    modifier = Modifier
                                        .width(capsuleW)
                                        .graphicsLayer {
                                            scaleX = leftToolbarScale()
                                            scaleY = scaleX
                                        }
                                        .testTag("toolbar_video_details_tabs")
                                )
                            } else {
                                OolongTopGlassSegmentedCapsule(
                                    options = toolbarTabOptions,
                                    selectedIndex = pages.currentPage,
                                    onSelect = { if (active && !composerOpen && it != pages.currentPage) scope.launch { pages.animateScrollToPage(it) } },
                                    haze = detailHaze,
                                    width = capsuleW,
                                    height = capsuleH,
                                    fontSize = if (availW < 216.dp) 12.5.sp else 13.5.sp,
                                    scale = leftToolbarScale,
                                    modifier = Modifier.testTag("toolbar_video_details_tabs")
                                )
                            }
                        }
                    } else {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            OolongTopGlassTitlePill(
                                title = "正在观看",
                                haze = detailHaze,
                                scale = leftToolbarScale
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (moveTabsToToolbar) 6.dp else 8.dp)
                    ) {
                        val actionBtnSize = if (moveTabsToToolbar) 38.dp else 40.dp
                        val actionIconSize = if (moveTabsToToolbar) 18.dp else 19.dp
                        LiquidGlassCircleButton(
                            onClick = {
                                AppleHaptics.tick(toolbarView)
                                engine.updateFullScreen(true)
                            },
                            haze = detailHaze,
                            enabled = active,
                            size = actionBtnSize,
                            scale = videoTopScale
                        ) {
                            InterfaceIcon(Icons.Rounded.Fullscreen, "全屏", Modifier.size(actionIconSize))
                        }
                        LiquidGlassCircleButton(
                            onClick = {
                                AppleHaptics.tick(toolbarView)
                                onHome()
                            },
                            haze = detailHaze,
                            size = actionBtnSize,
                            scale = videoTopScale
                        ) {
                            InterfaceIcon(Icons.Rounded.Home, "返回浏览页面", Modifier.size(actionIconSize))
                        }
                        LiquidGlassCircleButton(
                            onClick = {
                                AppleHaptics.tick(toolbarView)
                                addWatchLater?.invoke(info?.video ?: video)
                            },
                            haze = detailHaze,
                            enabled = active && !model.watchLater.busy,
                            size = actionBtnSize,
                            scale = videoTopScale
                        ) {
                            InterfaceIcon(Icons.Rounded.WatchLater, "稍后再看", Modifier.size(actionIconSize))
                        }
                        LiquidGlassCircleButton(
                            onClick = {
                                AppleHaptics.tick(toolbarView)
                                shareVideo()
                            },
                            haze = detailHaze,
                            size = actionBtnSize,
                            scale = videoTopScale
                        ) {
                            InterfaceIcon(Icons.Rounded.Share, "分享", Modifier.size(actionIconSize))
                        }
                    }
                }
            }
        ) {
            VideoDetailsTabs(
                pages = pages,
                enabled = active,
                userScrollEnabled = active && !composerOpen,
                showTabs = !model.toolbarVideoTabs,
                commentCount = comments.count,
                haze = detailHaze,
                onCompactChange = { isCompact ->
                    scope.launch {
                        detailTopCompactAnim.animateTo(
                            targetValue = if (liquid && isCompact) 1f else 0f,
                            animationSpec = spring(dampingRatio = 1f, stiffness = 360f)
                        )
                    }
                },
                onCommentCompactChange = { isCompact ->
                    scope.launch {
                        commentBarCompactAnim.animateTo(
                            targetValue = if (liquid && isCompact) 1f else 0f,
                            animationSpec = spring(dampingRatio = 1f, stiffness = 380f)
                        )
                    }
                },
                atTop = { page -> if (page == 0) !detailList.canScrollBackward else !commentList.canScrollBackward }
            ) { page, scroll, floatingTabPadding ->
                if (page == 0) {
                    val relatedRefreshState = rememberPullToRefreshState()
                    val relatedRefreshing = related.loading && related.videos.isNotEmpty()
                    PullToRefreshBox(
                        isRefreshing = relatedRefreshing,
                        onRefresh = related::load,
                        state = relatedRefreshState,
                        indicator = {
                            PullToRefreshDefaults.Indicator(
                                state = relatedRefreshState,
                                isRefreshing = relatedRefreshing,
                                modifier = Modifier.align(Alignment.TopCenter).padding(top = floatingTabPadding)
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
            LazyColumn(Modifier.fillMaxSize().then(scroll), state = detailList, contentPadding = PaddingValues(top = floatingTabPadding, bottom = 24.dp)) {
                if (active && engine.queue.current != null) item("playback_queue", contentType = "queue") {
                    val queue = engine.queue
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp).testTag("playback_queue")) {
                        Text("稍后再看 · ${queue.index + 1}/${queue.items.size}", style = MaterialTheme.typography.titleSmall)
                        Row {
                            TextButton(onClick = { engine.moveQueue(-1) }, enabled = queue.index > 0) { Text("上一个") }
                            TextButton(onClick = { engine.moveQueue(1) }, enabled = queue.index + 1 < queue.items.size) { Text("下一个") }
                            TextButton(onClick = engine::clearQueue) { Text("退出连播") }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(queue.items, key = { it.id }) { item -> FilterChip(selected = queue.current?.id == item.id, onClick = { engine.selectQueue(item.id) }, label = { Text(item.title, maxLines = 1, modifier = Modifier.widthIn(max = 180.dp), overflow = TextOverflow.Ellipsis) }) }
                        }
                    }
                }
                (if (active) engine.error else null)?.let { message -> item("playback_error", contentType = "error") { ErrorCard(message, engine::retry) { openExternal(context, "https://www.bilibili.com/video/${video.id}") } } }
                item("video_header", contentType = "header") {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            info?.video?.title ?: video.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 17.5.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.2).sp
                            )
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("${count(video.views)} 次观看${info?.publishedAt?.takeIf { it > 0 }?.let { "  ·  ${displayDate(it)}" }.orEmpty()}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(if (liquid) 16.dp else 20.dp))
                        if (liquid) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = if (liquid) Modifier.fillMaxWidth().padding(vertical = 12.dp) else Modifier,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(info?.authorFace, "作者头像", Modifier.size(if (liquid) 40.dp else 44.dp).clip(CircleShape).clickable(enabled = (info?.authorId ?: 0) > 0) { info?.authorId?.let(onAuthor) })
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(info?.video?.author ?: video.author, style = MaterialTheme.typography.titleSmall, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val fanLabel = fans?.let { "${count(it)} 粉丝" }
                                if (fanLabel != null || !liquid) {
                                    Text(fanLabel ?: "粉丝数加载中…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            val followContainer by animateColorAsState(if (relation.following) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primary, tween(220), label = "follow container")
                            val followContent by animateColorAsState(if (relation.following) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimary, tween(220), label = "follow content")
                            val followView = androidx.compose.ui.platform.LocalView.current
                            val followInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            val followPressed by followInteraction.collectIsPressedAsState()
                            val followEnabled = info != null && active && ready && !engine.actionBusy && !engine.relationLoading && info.authorId != model.account?.id
                            Button(
                                onClick = {
                                    AppleHaptics.impact(followView)
                                    if (model.account == null) onLogin() else info?.let { data ->
                                        val follow = !relation.following
                                        engine.action({ it.copy(following = follow) }) { model.api.follow(data.authorId, follow) }
                                    }
                                },
                                enabled = followEnabled,
                                interactionSource = followInteraction,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = followContainer, contentColor = followContent),
                                modifier = Modifier
                                    .liquidGlassPressPhysics(
                                        pressed = followPressed && followEnabled,
                                        shape = CircleShape,
                                        expandScaleX = 1.08f,
                                        expandScaleY = 1.09f,
                                        glowStrength = 1.25f
                                    )
                                    .animateContentSize(spring(dampingRatio = 0.8f, stiffness = 420f))
                            ) {
                                AnimatedContent(
                                    targetState = relation.following,
                                    transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                                    label = "follow label"
                                ) { following ->
                                    InterfaceLabel(if (following) "已关注" else "关注", color = followContent, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        val interactionsEnabled = active && ready && !engine.actionBusy && !engine.relationLoading
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            InteractionButton("like", if (relation.liked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                                if (relation.liked) "已点赞" else "点赞", relation.liked, interactionsEnabled, Modifier.weight(1f)) {
                                if (model.account == null) onLogin() else {
                                    val liked = !relation.liked
                                    engine.action({ it.copy(liked = liked) }) { model.api.like(video.id, liked) }
                                }
                            }
                            InteractionButton("coin", if (relation.coins > 0) Icons.Rounded.Paid else Icons.Outlined.Paid,
                                if (relation.coins > 0) "已投 ${relation.coins} 枚" else "投币", relation.coins > 0, interactionsEnabled, Modifier.weight(1f)) {
                                if (model.account == null) onLogin() else coinSheet = true
                            }
                            InteractionButton("favorite", if (relation.favorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                                if (relation.favorite) "已收藏" else "收藏", relation.favorite, interactionsEnabled, Modifier.weight(1f)) {
                                if (model.account == null) onLogin() else folderSheet = true
                            }
                        }
                    }
                }
                val parts = info?.parts.orEmpty()
                if (parts.size > 1) item("video_parts", contentType = "parts") {
                    Text("选集 · ${parts.size}", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleMedium)
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(parts, key = { _, part -> part.cid }) { index, part -> FilterChip(selected = engine.part == index, onClick = { engine.selectPart(index) }, label = { Text("P${index + 1} ${part.title.take(22)}") }) }
                    }
                }
                item("video_description", contentType = "description") {
                    Column(Modifier.padding(horizontal = 20.dp).animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f))) {
                        val description = (info?.video?.description ?: video.description).ifBlank { "UP 主还没有填写简介" }
                        Text(description, maxLines = if (expandedDescription) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = if (liquid) Modifier else Modifier.blurPulse(expandedDescription, maxBlur = 5.dp, durationMs = 220))
                        if (description.length > 80) TextButton(onClick = { expandedDescription = !expandedDescription }) { Text(if (expandedDescription) "收起简介" else "展开简介") }
                    }
                }
                relatedItems(related, onRelated)
            }
            }
                } else {
                    val commentRefreshState = rememberPullToRefreshState()
                    val refreshComments: () -> Unit = { inlineReplies.clear(); comments.load(true) }
                    PullToRefreshBox(
                        isRefreshing = comments.refreshing,
                        onRefresh = refreshComments,
                        state = commentRefreshState,
                        indicator = {
                            PullToRefreshDefaults.Indicator(
                                state = commentRefreshState,
                                isRefreshing = comments.refreshing,
                                modifier = Modifier.align(Alignment.TopCenter).padding(top = floatingTabPadding)
                            )
                        },
                        modifier = Modifier.fillMaxSize().testTag("comments_feed_page_${comments.page}_count_${comments.items.size}_refresh_${comments.refreshCount}")
                    ) {
                        var settledCommentPos by remember(routeKey) { mutableStateOf("${commentList.firstVisibleItemIndex}_${commentList.firstVisibleItemScrollOffset}") }
                        LaunchedEffect(commentList) {
                            snapshotFlow {
                                if (commentList.isScrollInProgress) null
                                else "${commentList.firstVisibleItemIndex}_${commentList.firstVisibleItemScrollOffset}"
                            }.collect { pos -> if (pos != null && pos != settledCommentPos) settledCommentPos = pos }
                        }
                        LazyColumn(Modifier.fillMaxSize().then(scroll).semantics { semanticsTestTag = "video_comment_position_$settledCommentPos" }, state = commentList, contentPadding = PaddingValues(top = floatingTabPadding, bottom = 96.dp)) {
                            if (info != null) commentItems(
                                state = comments,
                                inlineReplies = inlineReplies,
                                onToggleReplies = toggleInlineReplies,
                                onReply = openReplyComposer,
                                activeReplyTargetId = if (composerOpen) replyTarget?.target?.id else null,
                                onRefresh = refreshComments
                            )
                        }
                    }
                }
            }
        }
        }
        }
        if (active && !engine.pipPresentation && !engine.minimized && !fullscreen) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = useSideBySidePlayer(maxWidth.value.toInt(), maxHeight.value.toInt())
                val composerModifier = if (wide) {
                    Modifier.align(Alignment.BottomEnd).fillMaxHeight().fillMaxWidth(0.38f)
                } else {
                    Modifier.fillMaxSize()
                }
                LiquidCommentComposerOverlay(
                    haze = detailHaze,
                    tabPresence = { (pages.currentPage + pages.currentPageOffsetFraction).coerceIn(0f, 1f) },
                    compactProgress = { commentBarCompactAnim.value.coerceIn(0f, 1f) },
                    expanded = composerOpen,
                    onExpandedChange = { open ->
                        composerOpen = open
                        if (!open) composerError = null
                    },
                    replyTarget = replyTarget,
                    onClearReplyTarget = { replyTarget = null },
                    text = composerText,
                    onTextChange = {
                        composerText = it
                        if (composerError != null) composerError = null
                    },
                    submitting = composerSubmitting,
                    error = composerError,
                    onDismissError = { composerError = null },
                    account = model.account,
                    onRequireLogin = onLogin,
                    onSubmit = submitComment,
                    recentMentions = if (composerOpen) model.recentMentions else emptyList(),
                    friendMentions = if (composerOpen) model.friendMentions else emptyList(),
                    followedAuthors = if (composerOpen) model.dynamicAuthors else emptyList(),
                    videoAuthor = if (composerOpen) info?.let { MentionCandidate(it.authorId, it.video.author, it.authorFace, "UP主") } else null,
                    commenters = if (composerOpen) comments.items else emptyList(),
                    onMentionSelected = model::recordRecentMention,
                    modifier = composerModifier
                )
            }
        }
        if (active && !engine.pipPresentation && !engine.minimized) {
            PlaybackNoticeHost(
                snack,
                noticeHaze,
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (pages.currentPage == 1) 72.dp else 0.dp)
            )
        }
    }
    }
    if (active && !engine.pipPresentation && coinSheet && info != null) CoinDialog(engine, info.aid, model.api) { coinSheet = false }
    if (active && !engine.pipPresentation && folderSheet && info != null && model.account != null) FavoriteSheet(model.api, model.account!!.id, info.aid, engine) { folderSheet = false }
}

/**
 * Aesthetic vertical progressive blur + soft atmospheric gradient bridging the system
 * status bar into the top edge of the video player, allowing scrolled details & comments
 * to softly shine and refract through the independent top Liquid Glass controls.
 */
@Composable
private fun VideoTopBarGradientBlur(
    haze: HazeState,
    modifier: Modifier = Modifier
) {
    val dark = isDarkSurface()
    val density = LocalDensity.current
    val cushionPx = with(density) { 28.dp.toPx() }
    val background = MaterialTheme.colorScheme.background
    val maskCache = remember { object { var h = -1f; var brush: Brush? = null } }
    val tintCache = remember(dark, background) { object { var h = -1f; var brush: Brush? = null } }
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    val h = size.height.coerceAtLeast(1f)
                    drawContent()
                    val maskBrush = if (maskCache.brush != null && maskCache.h == h) {
                        maskCache.brush!!
                    } else {
                        val visibleBottom = (h - cushionPx).coerceAtLeast(h * 0.65f)
                        val endFrac = (visibleBottom / h).coerceIn(0.1f, 0.96f)
                        val hiddenFade = (endFrac + (1f - endFrac) * 0.65f).coerceIn(endFrac, 1f)
                        // Progressive gradient from 100% at screen top down to 28% right at the video player's top edge
                        // (remaining 28% -> 0% fades strictly inside the hidden cushion behind the player -> zero flicker!)
                        Brush.verticalGradient(
                            0.00f to Color.Black,
                            (endFrac * 0.42f) to Color.Black.copy(alpha = 0.86f),
                            (endFrac * 0.76f) to Color.Black.copy(alpha = 0.56f),
                            endFrac to Color.Black.copy(alpha = 0.28f),
                            hiddenFade to Color.Transparent,
                            1.00f to Color.Transparent
                        ).also { maskCache.h = h; maskCache.brush = it }
                    }
                    drawRect(brush = maskBrush, blendMode = BlendMode.DstIn)
                }
                .hazeEffect(haze, oolongEdgeBlurStyle()) { inputScale = HazeInputScale.Fixed(0.32f) }
        )
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val h = size.height.coerceAtLeast(1f)
                    val tintBrush = if (tintCache.brush != null && tintCache.h == h) {
                        tintCache.brush!!
                    } else {
                        val visibleBottom = (h - cushionPx).coerceAtLeast(h * 0.65f)
                        val endFrac = (visibleBottom / h).coerceIn(0.1f, 0.96f)
                        Brush.verticalGradient(
                            0.00f to background.copy(alpha = if (dark) 0.54f else 0.58f),
                            (endFrac * 0.50f) to background.copy(alpha = if (dark) 0.30f else 0.34f),
                            endFrac to background.copy(alpha = if (dark) 0.14f else 0.16f),
                            1.00f to Color.Transparent
                        ).also { tintCache.h = h; tintCache.brush = it }
                    }
                    drawRect(brush = tintBrush)
                }
        )
    }
}

@Composable
internal fun VideoDetailsTabs(
    pages: PagerState,
    enabled: Boolean,
    commentCount: Int,
    haze: HazeState = remember { HazeState() },
    onCompactChange: (Boolean) -> Unit = {},
    onCommentCompactChange: (Boolean) -> Unit = {},
    atTop: (Int) -> Boolean,
    modifier: Modifier = Modifier,
    userScrollEnabled: Boolean = enabled,
    showTabs: Boolean = true,
    bottomOverlay: @Composable BoxScope.(tabPresence: () -> Float, commentCompact: () -> Float) -> Unit = { _, _ -> },
    content: @Composable (page: Int, scroll: Modifier, contentTop: Dp) -> Unit
) {
    val liquid = isLiquidStyle()
    val refined = LocalUiStyle.current == UiStyle.Refined
    val scope = rememberCoroutineScope()
    val details = rememberScrollChromeState(liquid && enabled && pages.currentPage == 0, dragOnly = true)
    val comments = rememberScrollChromeState(liquid && enabled && pages.currentPage == 1, dragOnly = true)
    val detailAtTop = atTop(0)
    val commentsAtTop = atTop(1)
    LaunchedEffect(detailAtTop) { if (detailAtTop) details.expand() }
    LaunchedEffect(commentsAtTop) { if (commentsAtTop) comments.expand() }
    val currentOnCompactChange by rememberUpdatedState(onCompactChange)
    val currentOnCommentCompactChange by rememberUpdatedState(onCommentCompactChange)
    val progressAnim = remember { Animatable(0f) }
    val commentCompactAnim = remember { Animatable(0f) }
    LaunchedEffect(details, comments, pages, liquid) {
        snapshotFlow { if (pages.currentPage == 0) details.compact else comments.compact }
            .distinctUntilChanged()
            .collectLatest { isCompact ->
                currentOnCompactChange(isCompact)
                progressAnim.animateTo(
                    targetValue = if (liquid && isCompact) 1f else 0f,
                    animationSpec = spring(dampingRatio = 1f, stiffness = 380f)
                )
            }
    }
    LaunchedEffect(comments, liquid) {
        snapshotFlow { comments.compact }
            .distinctUntilChanged()
            .collectLatest { isCompact ->
                currentOnCommentCompactChange(isCompact)
                commentCompactAnim.animateTo(
                    targetValue = if (liquid && isCompact) 1f else 0f,
                    animationSpec = spring(dampingRatio = 1f, stiffness = 380f)
                )
            }
    }
    val progress = progressAnim.asState()
    val commentCompactProgress = commentCompactAnim.asState()
    val density = LocalDensity.current
    val topInset = LocalDetailTopInset.current
    val height = if (refined) 40.dp * density.fontScale.coerceIn(1f, 1.35f) else if (liquid) 56.dp * density.fontScale.coerceIn(1f, 1.5f) else 42.dp
    val top = if (refined) 10.dp else if (liquid) 8.dp else 10.dp
    val contentTop = topInset + if (!showTabs) 4.dp else if (refined) top + height + 10.dp else if (liquid) top + height + 10.dp else 62.dp
    val background = MaterialTheme.colorScheme.background
    val detailAmbientBackdrop = LocalPlayerBackdrop.current
    val detailAmbientEnabled = LocalPlayerAmbientLight.current
    val ambientGeometry = LocalPlayerAmbientGeometry.current
    val detailAmbientAlpha = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (detailAmbientEnabled && detailAmbientBackdrop?.ambient?.active == true) 1f else 0f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "detail ambient fade"
    )
    val darkSurface = isDarkSurface()

    var settleTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(enabled, pages.settledPage) {
        if (enabled) {
            kotlinx.coroutines.delay(180)
            settleTick += 1
            kotlinx.coroutines.delay(320)
            settleTick += 1
        }
    }
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .hazeSource(haze, zIndex = 1f)
                .background(background)
                .drawBehind {
                    // Refresh HazeArea cleanly after video-detail entry transition and page changes
                    @Suppress("UNUSED_EXPRESSION")
                    settleTick + pages.currentPage
                }
        ) {
            // Dedicated ambient-light sibling layer inside hazeSource:
            // spills flush out of the player's actual edge so it connects seamlessly with the video
            // AND illuminates the Liquid Glass toolbar without invalidating HorizontalPager.
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val amb = detailAmbientBackdrop?.ambient
                        val fade = detailAmbientAlpha.value.coerceIn(0f, 1f)
                        if (amb != null && amb.active && fade > 0.002f) {
                            val glowStrength = (if (darkSurface) 0.42f else 0.22f) * fade
                            if (ambientGeometry.sideBySide) {
                                // Tablet landscape: spill horizontally from the player's right border (x = 0)
                                val spillW = 136.dp.toPx()
                                drawRect(
                                    Brush.horizontalGradient(
                                        0.0f to amb.topRight.copy(alpha = glowStrength * 0.90f),
                                        0.38f to amb.bottomRight.copy(alpha = glowStrength * 0.42f),
                                        0.75f to amb.dominant.copy(alpha = glowStrength * 0.12f),
                                        1.0f to Color.Transparent,
                                        startX = 0f,
                                        endX = spillW
                                    ),
                                    size = androidx.compose.ui.geometry.Size(spillW, size.height)
                                )
                            } else {
                                val bottomEdge = ambientGeometry.playerBottom.toPx().coerceIn(0f, size.height * 0.72f)
                                val spillH = 136.dp.toPx()
                                val bottomEnd = (bottomEdge + spillH).coerceAtMost(size.height)
                                if (bottomEnd > bottomEdge + 1f) {
                                    // Full-width flush vertical spill directly attached to the player's bottom edge
                                    val edgeMid = androidx.compose.ui.graphics.lerp(amb.bottomLeft, amb.bottomRight, 0.5f)
                                    drawRect(
                                        Brush.verticalGradient(
                                            0.0f to edgeMid.copy(alpha = glowStrength * 0.92f),
                                            0.34f to edgeMid.copy(alpha = glowStrength * 0.52f),
                                            0.70f to amb.dominant.copy(alpha = glowStrength * 0.16f),
                                            1.0f to Color.Transparent,
                                            startY = bottomEdge,
                                            endY = bottomEnd
                                        ),
                                        topLeft = androidx.compose.ui.geometry.Offset(0f, bottomEdge),
                                        size = androidx.compose.ui.geometry.Size(size.width, bottomEnd - bottomEdge)
                                    )
                                    // Subtle left/right color-directional modulation clipped cleanly below player bottom
                                    val sideR = 128.dp.toPx()
                                    drawContext.canvas.save()
                                    drawContext.canvas.clipRect(0f, bottomEdge, size.width, bottomEnd)
                                    drawRect(
                                        Brush.radialGradient(
                                            0.0f to amb.bottomLeft.copy(alpha = glowStrength * 0.55f),
                                            0.62f to amb.bottomLeft.copy(alpha = glowStrength * 0.16f),
                                            1.0f to Color.Transparent,
                                            center = androidx.compose.ui.geometry.Offset(size.width * 0.16f, bottomEdge),
                                            radius = sideR
                                        ),
                                        topLeft = androidx.compose.ui.geometry.Offset(0f, bottomEdge),
                                        size = androidx.compose.ui.geometry.Size(size.width, bottomEnd - bottomEdge)
                                    )
                                    drawRect(
                                        Brush.radialGradient(
                                            0.0f to amb.bottomRight.copy(alpha = glowStrength * 0.55f),
                                            0.62f to amb.bottomRight.copy(alpha = glowStrength * 0.16f),
                                            1.0f to Color.Transparent,
                                            center = androidx.compose.ui.geometry.Offset(size.width * 0.84f, bottomEdge),
                                            radius = sideR
                                        ),
                                        topLeft = androidx.compose.ui.geometry.Offset(0f, bottomEdge),
                                        size = androidx.compose.ui.geometry.Size(size.width, bottomEnd - bottomEdge)
                                    )
                                    drawContext.canvas.restore()
                                }
                                // When toolbar is above the player (!swapped), also spill softly upward into top bar
                                val topEdge = ambientGeometry.playerTop.toPx().coerceIn(0f, size.height * 0.5f)
                                if (topEdge > 48.dp.toPx()) {
                                    val upStart = (topEdge - 72.dp.toPx()).coerceAtLeast(0f)
                                    val topMid = androidx.compose.ui.graphics.lerp(amb.topLeft, amb.topRight, 0.5f)
                                    drawRect(
                                        Brush.verticalGradient(
                                            0.0f to Color.Transparent,
                                            0.55f to topMid.copy(alpha = glowStrength * 0.30f),
                                            1.0f to topMid.copy(alpha = glowStrength * 0.72f),
                                            startY = upStart,
                                            endY = topEdge
                                        ),
                                        topLeft = androidx.compose.ui.geometry.Offset(0f, upStart),
                                        size = androidx.compose.ui.geometry.Size(size.width, topEdge - upStart)
                                    )
                                }
                            }
                        }
                    }
            )
            HorizontalPager(
                state = pages,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("video_details_page_${pages.currentPage}"),
                userScrollEnabled = userScrollEnabled
            ) { page ->
                val chrome = if (page == 0) details else comments
                content(page, if (liquid) Modifier.nestedScroll(chrome) else Modifier, contentTop)
            }
        }
        val tabOptions = listOf("简介与推荐", if (commentCount > 0) "评论 · ${if (liquid) count(commentCount.toLong()) else commentCount.toString()}" else "评论")
        if (showTabs) {
        if (refined) {
            val apple = LocalAppleColors.current
            val glassConfig = LocalGlassConfig.current
            Column(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(top = topInset)
                    .hazeEffect(haze, liquidGlassStyle(glassConfig)) { inputScale = glassHazeInputScale(glassConfig.blurDp) }
                    .background(apple.systemBackground.copy(alpha = 0.72f))
                    .testTag("liquid_video_details_tabs")
            ) {
                AppleSegmentedControl(
                    options = tabOptions,
                    selectedIndex = pages.currentPage,
                    onSelect = { if (enabled && it != pages.currentPage) scope.launch { pages.animateScrollToPage(it) } },
                    height = height,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                        .graphicsLayer {
                            scaleX = 1f - 0.14f * progress.value
                            scaleY = scaleX
                        }
                )
                HorizontalDivider(thickness = 0.5.dp, color = apple.separator)
            }
        } else {
            OolongTopGlassSegmentedCapsule(
                options = tabOptions,
                selectedIndex = pages.currentPage,
                onSelect = { if (enabled && it != pages.currentPage) scope.launch { pages.animateScrollToPage(it) } },
                haze = haze,
                width = if (liquid) 284.dp else 252.dp,
                height = height,
                scale = { 1f - 0.28f * progress.value.coerceIn(0f, 1f) },
                modifier = Modifier.align(Alignment.TopCenter)
                    .padding(top = topInset + top, start = 12.dp, end = 12.dp)
                    .testTag(if (liquid) "liquid_video_details_tabs" else "classic_video_details_tabs")
            )
        }
        }
        bottomOverlay(
            { (pages.currentPage + pages.currentPageOffsetFraction).coerceIn(0f, 1f) },
            { commentCompactProgress.value.coerceIn(0f, 1f) }
        )
        if (LocalPlayerGestureActive.current) {
            val opacity = LocalPlayerGestureBlur.current
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = opacity().coerceIn(0f, 1f) }
                    .hazeEffect(haze, gestureVeilHazeStyle()) { inputScale = HazeInputScale.Fixed(0.25f) }
            )
        }
    }
}

@Composable private fun InteractionButton(
    kind: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    action: () -> Unit
) {
    val view = androidx.compose.ui.platform.LocalView.current
    val apple = LocalAppleColors.current
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    LaunchedEffect(pressed) { if (pressed && enabled) AppleHaptics.tick(view) }
    val pop = remember(kind) { Animatable(1f) }
    var previous by remember(kind) { mutableStateOf(selected) }
    LaunchedEffect(selected) {
        if (selected && !previous) {
            pop.snapTo(0.8f)
            pop.animateTo(1.24f, spring(dampingRatio = 0.44f, stiffness = 620f))
            pop.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 450f))
        }
        previous = selected
    }
    val colors = MaterialTheme.colorScheme
    val tint by animateColorAsState(
        when {
            !enabled -> colors.onSurface.copy(alpha = 0.38f)
            selected -> colors.primary
            else -> colors.onSurface
        },
        tween(180), label = "interaction tint"
    )
    val fill by animateColorAsState(
        when {
            selected -> colors.primary.copy(alpha = if (apple.isDark) 0.22f else 0.13f)
            else -> apple.secondarySystemFill
        },
        tween(180), label = "interaction background"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        modifier = modifier
            .height(42.dp)
            .liquidGlassPressPhysics(
                pressed = pressed && enabled,
                shape = CircleShape,
                expandScaleX = 1.06f,
                expandScaleY = 1.09f,
                glowStrength = 1.28f
            )
            .clip(CircleShape)
            .background(fill)
            .subtleWhiteEdge(CircleShape)
            .testTag("interaction_${kind}_${if (selected) "selected" else "idle"}")
            .semantics {
                contentDescription = label
                this.selected = selected
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null
            ) {
                AppleHaptics.impact(view)
                action()
            }
            .padding(horizontal = 12.dp)
    ) {
        AnimatedContent(
            targetState = icon,
            transitionSpec = { (scaleIn(tween(150), 0.78f) + fadeIn(tween(130))) togetherWith (scaleOut(tween(120), 0.78f) + fadeOut(tween(100))) },
            label = "interaction icon"
        ) { currentIcon ->
            InterfaceIcon(
                currentIcon,
                null,
                Modifier.size(18.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value },
                tint = tint,
                hdr = enabled && LocalInterfaceHdr.current
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontSize = 13.5.sp,
            color = tint,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// Retire the collector's buffers on cancellation. PixelCopy may still own the destination.
private suspend fun copyVideoBackdrop(
    view: android.view.SurfaceView,
    dest: Bitmap,
    handler: android.os.Handler
): Boolean = suspendCancellableCoroutine { continuation ->
    try {
        android.view.PixelCopy.request(view, dest, { result ->
            if (continuation.isActive) continuation.resume(result == android.view.PixelCopy.SUCCESS)
        }, handler)
    } catch (_: IllegalArgumentException) {
        if (continuation.isActive) continuation.resume(false)
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable fun PlayerSurface(engine: PlaybackController, modifier: Modifier, onBack: () -> Unit, motion: PlayerMotion) {
    val activity = LocalActivity.current as? PlaybackActivity
    val compact = engine.minimized && !engine.inPip
    var controls by remember { mutableStateOf(false) }
    var locked by rememberSaveable { mutableStateOf(false) }
    var gesture by remember { mutableStateOf<String?>(null) }
    var held by remember { mutableStateOf(false) }
    var slider by remember { mutableStateOf<Float?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var dragStart by remember { mutableLongStateOf(0) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var playerBounds by remember { mutableStateOf(Rect.Zero) }
    var nativePlayerView by remember { mutableStateOf<PlayerView?>(null) }
    var handoffFrame by remember { mutableStateOf<Bitmap?>(null) }
    val scope = rememberCoroutineScope()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    LaunchedEffect(compact, engine.inPip) {
        if (compact || engine.inPip) locked = false
    }

    var clearGesture: kotlinx.coroutines.Job? by remember { mutableStateOf(null) }
    fun feedback(text: String) { gesture = text; clearGesture?.cancel(); clearGesture = scope.launch { delay(850); gesture = null } }

    // Intercept accidental system back when locked in fullscreen
    BackHandler(enabled = locked && engine.fullScreen && !engine.inPip && !compact) {
        controls = true
        feedback("屏幕已锁定，点击左侧解锁")
    }

    LaunchedEffect(engine.miniDragProgress) {
        if (engine.miniDragProgress >= .99f && handoffFrame == null && !engine.pipPresentation) {
            handoffFrame = (nativePlayerView?.videoSurfaceView as? TextureView)?.bitmap
        }
        if (engine.miniDragProgress == 0f && !compact && !engine.minimized) handoffFrame = null
    }
    LaunchedEffect(compact) {
        if (compact && handoffFrame != null) {
            val texture = nativePlayerView?.videoSurfaceView as? TextureView
            val initialTimestamp = texture?.surfaceTexture?.timestamp ?: 0L
            withTimeoutOrNull(100) {
                do {
                    withFrameNanos { }
                } while (engine.playing && initialTimestamp != 0L && (texture?.surfaceTexture?.timestamp ?: 0L) <= initialTimestamp)
            }
            handoffFrame = null
        }
    }
    LaunchedEffect(controls, locked, engine.playing, dragging, engine.inPip) {
        if (controls && (engine.playing || locked) && !dragging && !engine.inPip) {
            delay(if (locked) 2600L else 3500L)
            controls = false
        }
    }

    val liquidPlayer = isLiquidStyle()
    val useSurfaceView = engine.hdrSurface || (engine.isLive && android.os.Build.VERSION.SDK_INT >= 34)
    val controlsHaze: HazeState? = null
    val videoView = nativePlayerView?.videoSurfaceView
    val externalBackdrop = LocalPlayerBackdrop.current
    val playerBackdrop = externalBackdrop ?: remember(engine.video?.id, engine.liveRoomId, videoView) { PlayerBackdropState() }
    val forceBackdrop = LocalForcePlayerBackdrop.current
    val ambientEnabled = LocalPlayerAmbientLight.current && !engine.pipPresentation && !compact
    val playerAmbientAlpha = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (ambientEnabled && playerBackdrop.ambient.active) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "player ambient fade"
    )
    val visibleGlass = (controls || gesture != null || compact || forceBackdrop) && !engine.pipPresentation
    val captureGlass by produceState(false, visibleGlass, engine.pipPresentation) {
        if (!visibleGlass && !engine.pipPresentation) delay(180)
        value = visibleGlass
    }
    val captureAny = captureGlass || ambientEnabled
    val pauseBackdrop by rememberUpdatedState(LocalPausePlayerBackdrop.current)
    LaunchedEffect(ambientEnabled, playerBackdrop) {
        if (!ambientEnabled) playerBackdrop.ambient = PlayerAmbientColors.None
    }
    LaunchedEffect(playerBackdrop, videoView, captureAny, captureGlass, ambientEnabled, compact) {
        if (!captureAny || videoView == null) return@LaunchedEffect
        val copyThread = (videoView as? android.view.SurfaceView)?.let {
            android.os.HandlerThread("PlayerPixelCopy").apply { start() }
        }
        val copyHandler = copyThread?.let { android.os.Handler(it.looper) }
        val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        val smoothPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply { alpha = 160 }
        var raw: Bitmap? = null
        var smoothed: Bitmap? = null
        var smoothedCanvas: android.graphics.Canvas? = null
        var hasSmoothed = false
        var staging: Bitmap? = null
        var tinyAmbientBitmap: Bitmap? = null
        var hdrBuffer: Bitmap? = null
        var composite: Bitmap? = null
        var compositeCanvas: android.graphics.Canvas? = null
        val location = IntArray(2)
        var lastVideoTime = Long.MIN_VALUE
        var lastAttemptedTime = Long.MIN_VALUE
        var lastAttempt = 0L
        var lastCaptureNs = 0L
        var lastAmbientNs = 0L
        var lastPublishNs = 0L
        var lastStyle: DanmakuStyle? = null
        try {
            while (true) {
                val gestureBusy = motion.dragging || abs(motion.offset) > 0.5f || dragging || engine.miniDragProgress > 0.001f
                // Always pause GPU-to-CPU video readback while scrolling comments/details/pager or dragging
                // so scrolling stays locked at 120fps with zero main-thread TextureView.getBitmap stalls!
                if (pauseBackdrop || gestureBusy) {
                    delay(32)
                    continue
                }
                val frameTime = withFrameNanos { it }
                val width = videoView.width
                val height = videoView.height
                if (!videoView.isAttachedToWindow || width <= 0 || height <= 0) continue
                // Use an ultra-lightweight 24x14 readback (84x fewer pixels) when only ambient light is active;
                // use full downsampled frame only when player glass controls are actually visible.
                val w = if (captureGlass) (width / 5).coerceIn(96, 224) else 24
                val h = if (captureGlass) (height / 5).coerceIn(54, 126) else 14
                val texture = videoView as? TextureView
                val videoTime = texture?.surfaceTexture?.timestamp ?: engine.backdropFrameTimeNs
                val sizeChanged = if (captureGlass) (raw?.width != w || raw?.height != h) else (tinyAmbientBitmap == null)
                val eligible = if (texture != null) {
                    texture.isAvailable && (videoTime != 0L || engine.firstFrameReady)
                } else videoTime > 0 && videoTime <= frameTime
                // ~30fps when glass controls are visible; ~12fps (80ms) for smooth ambient color breathing when idle
                val captureIntervalNs = if (captureGlass) 30_000_000L else 80_000_000L
                val cadenceReady = sizeChanged || (!captureGlass && !playerBackdrop.ambient.active) || (captureGlass && !hasSmoothed) || frameTime - lastCaptureNs >= captureIntervalNs
                val retryReady = videoTime != lastAttemptedTime || frameTime - lastAttempt >= 40_000_000L
                var captured = false
                if (eligible && cadenceReady && retryReady && (sizeChanged || videoTime != lastVideoTime || (texture != null && videoTime == 0L && engine.playing))) {
                    val sample = if (captureGlass) {
                        staging?.takeIf { it.width == w && it.height == h }
                            ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { staging = it }
                    } else {
                        tinyAmbientBitmap ?: Bitmap.createBitmap(24, 14, Bitmap.Config.ARGB_8888).also { tinyAmbientBitmap = it }
                    }
                    lastAttempt = frameTime
                    lastAttemptedTime = videoTime
                    captured = when {
                        texture?.isAvailable == true -> {
                            sample.eraseColor(android.graphics.Color.TRANSPARENT)
                            try {
                                texture.getBitmap(sample)
                                sample.getPixel(w / 2, h / 2) ushr 24 >= 240
                            } catch (_: IllegalStateException) {
                                false
                            }
                        }
                        videoView is android.view.SurfaceView && copyHandler != null && videoView.holder.surface.isValid -> {
                            if (engine.hdrSurface) {
                                val hdr = hdrBuffer?.takeIf { it.width == w && it.height == h }
                                    ?: Bitmap.createBitmap(w, h, Bitmap.Config.RGBA_F16).also { hdrBuffer = it }
                                if (copyVideoBackdrop(videoView, hdr, copyHandler)) {
                                    android.graphics.Canvas(sample).drawBitmap(hdr, 0f, 0f, paint)
                                    true
                                } else copyVideoBackdrop(videoView, sample, copyHandler)
                            } else copyVideoBackdrop(videoView, sample, copyHandler)
                        }
                        else -> false
                    }
                    if (captured) {
                        lastVideoTime = videoTime
                        lastCaptureNs = frameTime
                        if (captureGlass) {
                            staging = raw
                            raw = sample
                            val smoothTarget = smoothed?.takeIf { it.width == w && it.height == h }
                                ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                                    smoothed = it
                                    smoothedCanvas = android.graphics.Canvas(it)
                                    hasSmoothed = false
                                }
                            val sc = checkNotNull(smoothedCanvas)
                            if (!hasSmoothed || sizeChanged) {
                                sc.drawBitmap(sample, 0f, 0f, paint)
                                hasSmoothed = true
                            } else {
                                sc.drawBitmap(sample, 0f, 0f, smoothPaint)
                            }
                        }
                    }
                }
                val ambientSource = if (captureGlass) (raw ?: smoothed) else tinyAmbientBitmap
                if (ambientEnabled && ambientSource != null && (captured || !playerBackdrop.ambient.active)) {
                    val dtSec = if (lastAmbientNs == 0L) 0.08f
                        else ((frameTime - lastAmbientNs).coerceIn(16_000_000L, 250_000_000L)) / 1_000_000_000f
                    // Smooth YouTube-like exponential breathing (tau ~ 0.36s): calm on flashes, responsive on scene cuts
                    val smoothAlpha = (1f - kotlin.math.exp(-dtSec / 0.36f)).coerceIn(0.06f, 0.30f)
                    val targetAmbient = sampleAmbientPalette(ambientSource)
                    val nextAmbient = blendAmbientPalette(playerBackdrop.ambient, targetAmbient, smoothAlpha)
                    if (!playerBackdrop.ambient.active || ambientDelta(playerBackdrop.ambient, nextAmbient) > 0.004f) {
                        playerBackdrop.ambient = nextAmbient
                    }
                    lastAmbientNs = frameTime
                }
                if (!captureGlass) {
                    delay(if (engine.playing) 48 else 120)
                    continue
                }
                val image = smoothed?.takeIf { hasSmoothed } ?: raw ?: continue
                videoView.getLocationInWindow(location)
                val bounds = Rect(location[0].toFloat(), location[1].toFloat(),
                    (location[0] + width).toFloat(), (location[1] + height).toFloat())
                val drawDanmaku = playerBackdrop.drawDanmaku.takeIf {
                    engine.danmakuEnabled && !compact && engine.visibleDanmaku.isNotEmpty()
                }
                val style = engine.danmakuStyle.takeIf { drawDanmaku != null }
                val movingDanmaku = drawDanmaku != null && (engine.playing || engine.isLive) && (frameTime - lastPublishNs >= 33_000_000L)
                val previous = playerBackdrop.frame
                val drawNewImage = captured || previous == null || style != lastStyle || movingDanmaku ||
                    (drawDanmaku != null && bounds != previous?.bounds)
                if (drawNewImage) {
                    val pixels = if (drawDanmaku != null) {
                        val buffer = composite?.takeIf { it.width == image.width && it.height == image.height }
                            ?: Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888).also {
                                composite = it
                                compositeCanvas = android.graphics.Canvas(it)
                            }
                        val canvas = checkNotNull(compositeCanvas)
                        canvas.drawBitmap(image, 0f, 0f, paint)
                        drawDanmaku(canvas, bounds.left, bounds.top, image.width / bounds.width, image.height / bounds.height)
                        buffer
                    } else image
                    // RenderThread may still be drawing any previously published frame.
                    val snapshot = pixels.copy(Bitmap.Config.ARGB_8888, false)
                    if (snapshot != null) {
                        playerBackdrop.frame = PlayerBackdropFrame(snapshot.asImageBitmap(), bounds)
                        lastStyle = style
                        lastPublishNs = frameTime
                    }
                } else if (previous != null && previous.bounds != bounds) {
                    playerBackdrop.frame = previous.copy(bounds = bounds)
                } else if (!engine.playing) {
                    delay(48)
                }
            }
        } finally {
            copyThread?.quitSafely()
        }
    }

    CompositionLocalProvider(LocalPlayerBackdrop provides playerBackdrop) {
    Box(
        modifier
            .onGloballyPositioned { coords ->
                playerBounds = coords.boundsInRoot()
                if (coords.isAttached) {
                    playerBackdrop.playerWindowBounds = Rect(
                        coords.localToWindow(androidx.compose.ui.geometry.Offset.Zero),
                        coords.localToWindow(androidx.compose.ui.geometry.Offset(coords.size.width.toFloat(), coords.size.height.toFloat()))
                    )
                }
            }
            .testTag("video_player")
            .semantics { contentDescription = "视频播放器" }
            .pointerInput(engine.inPip, compact, locked) {
                if (engine.inPip) return@pointerInput
                detectTapGestures(
                    onTap = {
                        when {
                            compact -> engine.restoreFromMini()
                            else -> controls = !controls
                        }
                    },
                    onDoubleTap = { point ->
                        if (compact) { engine.restoreFromMini(); return@detectTapGestures }
                        if (locked) { controls = true; feedback("已锁定"); return@detectTapGestures }
                        when {
                            !engine.isLive && point.x < size.width * .35f -> { engine.skip(-10_000); feedback("后退 10 秒") }
                            !engine.isLive && point.x > size.width * .65f -> { engine.skip(10_000); feedback("前进 10 秒") }
                            else -> { engine.toggle(); controls = true }
                        }
                    },
                    onLongPress = {
                        if (locked) { controls = true; feedback("已锁定"); return@detectTapGestures }
                        if (!engine.isLive) { held = true; engine.player.setPlaybackSpeed(2f); clearGesture?.cancel(); gesture = "2× 倍速播放" }
                    },
                    onPress = {
                        try { tryAwaitRelease() } finally { if (held) { held = false; engine.player.setPlaybackSpeed(1f); gesture = null } }
                    }
                )
            }
            .pointerInput(engine.fullScreen, engine.inPip, compact, locked, engine.horizontalSeek, engine.miniDraggingEnabled) {
                if (engine.inPip) return@pointerInput
                if (compact) {
                    if (!engine.miniDraggingEnabled) return@pointerInput
                    detectDragGestures { change, amount -> change.consume(); engine.moveMiniBy(amount.x, amount.y) }
                    return@pointerInput
                }
                if (locked) return@pointerInput
                try {
                    detectDragGestures(
                        onDragStart = { dragging = true; controls = false; dragX = 0f; dragY = 0f; dragStart = engine.currentPosition(); motion.begin() },
                        onDrag = { change, amount ->
                            dragX += amount.x; dragY += amount.y
                            if (abs(dragY) > abs(dragX) && abs(dragY) > 16f) {
                                change.consume()
                                if (dragY > 0 && !engine.fullScreen && !engine.isLive && engine.miniTarget.top > playerBounds.top) {
                                    motion.drag(0f, size.height.toFloat())
                                    engine.dragToMini(dragY / (engine.miniTarget.top - playerBounds.top))
                                } else {
                                    if (engine.miniDragProgress > 0f) engine.dragToMini(0f)
                                    motion.drag(dragY, size.height.toFloat())
                                }
                            } else if (engine.horizontalSeek && !engine.isLive && abs(dragX) > abs(dragY) && abs(dragX) > 24f) {
                                change.consume()
                                slider = (dragStart + dragX / size.width * 120_000).coerceIn(0f, engine.duration.toFloat().coerceAtLeast(1f))
                                gesture = playbackTime(slider!!.toLong())
                            }
                        },
                        onDragEnd = {
                            val target = if (slider == null && abs(dragY) > 80f && abs(dragY) > abs(dragX)) {
                                when { dragY < 0 && !engine.fullScreen -> true; dragY > 0 && engine.fullScreen -> false; else -> null }
                            } else null
                            if (slider != null) engine.seek(slider!!.toLong())
                            val minimize = slider == null && dragY > 80f && abs(dragY) > abs(dragX) && !engine.fullScreen && !engine.isLive && target == null
                            if (minimize || engine.miniDragProgress > 0f) { motion.releaseToMini(); engine.finishMiniDrag(minimize, scope) } else motion.release(engine, target)
                            slider = null; dragging = false; gesture = null
                        },
                        onDragCancel = {
                            if (engine.miniDragProgress > 0f) engine.finishMiniDrag(false, scope) else motion.release(engine)
                            slider = null; dragging = false; gesture = null
                        }
                    )
                } finally {
                    if (dragging) {
                        if (engine.miniDragProgress > 0f) engine.finishMiniDrag(false, scope) else motion.release(engine)
                        slider = null; dragging = false; gesture = null
                    }
                }
            }
    ) {
        val isDraggingTag by remember(motion, engine) {
            derivedStateOf { motion.dragging && (abs(motion.offset) > 1f || engine.miniDragProgress > 0f) }
        }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val progress = if (engine.pipPresentation || compact) 0f else engine.miniDragProgress
                    val offset = if (engine.pipPresentation || progress > 0f) 0f else motion.offset
                    translationY = offset
                    val fraction = (abs(offset) / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    if (progress > 0f && playerBounds.width > 0f && playerBounds.height > 0f) {
                        val videoWidth = minOf(playerBounds.width, playerBounds.height * engine.videoAspectRatio)
                        val videoHeight = videoWidth / engine.videoAspectRatio
                        val insetX = (playerBounds.width - videoWidth) / 2f
                        val insetY = (playerBounds.height - videoHeight) / 2f
                        val targetScale = engine.miniTarget.width / videoWidth
                        scaleX = 1f + (targetScale - 1f) * progress; scaleY = scaleX
                        translationX = (engine.miniTarget.left - playerBounds.left - insetX * targetScale) * progress
                        translationY = (engine.miniTarget.top - playerBounds.top - insetY * targetScale) * progress
                        shape = MiniPlayerShape(insetX * progress, insetY * progress, 16.dp.toPx() * progress / scaleX)
                    } else {
                        scaleX = 1f - fraction * .08f; scaleY = scaleX
                        shape = RoundedCornerShape((fraction * 20f).dp)
                    }
                    clip = fraction > .001f || progress > .001f
                }
                .background(Color.Black)
                .drawBehind {
                    val amb = playerBackdrop.ambient
                    val fade = playerAmbientAlpha.value.coerceIn(0f, 1f)
                    if (amb.active && fade > 0.002f) {
                        val r = maxOf(size.width, size.height) * 0.56f
                        val strength = (if (engine.fullScreen) 0.42f else 0.32f) * fade
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(amb.topLeft.copy(alpha = strength), Color.Transparent),
                                center = androidx.compose.ui.geometry.Offset(size.width * 0.2f, size.height * 0.2f),
                                radius = r
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(amb.topRight.copy(alpha = strength), Color.Transparent),
                                center = androidx.compose.ui.geometry.Offset(size.width * 0.8f, size.height * 0.2f),
                                radius = r
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(amb.bottomLeft.copy(alpha = strength), Color.Transparent),
                                center = androidx.compose.ui.geometry.Offset(size.width * 0.2f, size.height * 0.82f),
                                radius = r
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(amb.bottomRight.copy(alpha = strength), Color.Transparent),
                                center = androidx.compose.ui.geometry.Offset(size.width * 0.8f, size.height * 0.82f),
                                radius = r
                            )
                        )
                    }
                }
                .testTag(if (isDraggingTag) "player_motion_dragging" else "player_motion_rest")
        ) {
            key(useSurfaceView) {
                AndroidView(
                    factory = { ctx ->
                        val layout = if (useSurfaceView) R.layout.player_surface_view else R.layout.player_view
                        (android.view.LayoutInflater.from(ctx).inflate(layout, android.widget.FrameLayout(ctx), false) as PlayerView).apply {
                            nativePlayerView = this
                            player = engine.player; useController = false; keepScreenOn = true
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setKeepContentOnPlayerReset(true)
                            setEnableComposeSurfaceSyncWorkaround(true)
                            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> post { activity?.videoBounds(videoSurfaceView ?: this) } }
                            videoSurfaceView?.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ -> activity?.videoBounds(view) }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    update = { view ->
                        view.keepScreenOn = engine.playing
                        if (nativePlayerView !== view) nativePlayerView = view
                    },
                    onRelease = {
                        it.player = null
                        it.keepScreenOn = false
                        if (nativePlayerView === it) nativePlayerView = null
                    }
                )
            }
            if (compact && !engine.pipPresentation) handoffFrame?.let { frame ->
                Image(frame.asImageBitmap(), null, Modifier.fillMaxSize().background(Color.Black), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
            }
            if (engine.danmakuEnabled && !engine.pipPresentation && !compact) {
                DanmakuLayer(engine, Modifier.clipToBounds().graphicsLayer { alpha = miniDanmakuAlpha(engine.miniDragProgress) }, backdrop = playerBackdrop)
            }

            val darkPlayerTheme = isDarkSurface()
            val playerInk = playerControlContentColor()
            AnimatedVisibility(visible = (engine.loading || engine.buffering) && !engine.pipPresentation, enter = fadeIn(tween(160)), exit = fadeOut(tween(160)), modifier = Modifier.align(Alignment.Center)) {
                PlayerLiquidCircleButton(onClick = {}, haze = controlsHaze, size = 48.dp, enabled = false) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = playerInk, strokeWidth = 2.dp)
                }
            }

            var lastGesture by remember { mutableStateOf("") }
            if (gesture != null) lastGesture = gesture!!
            AnimatedVisibility(
                visible = gesture != null && !engine.pipPresentation,
                enter = fadeIn(tween(120)) + scaleIn(tween(150, easing = FastOutSlowInEasing), initialScale = 0.88f),
                exit = fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.92f),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = if (engine.fullScreen) 54.dp else 14.dp)
            ) {
                PlayerLiquidPill(
                    haze = controlsHaze,
                    height = 38.dp,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(lastGesture, color = playerInk, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                }
            }

            // Mini-player Liquid Glass controls
            AnimatedVisibility(visible = compact && !engine.pipPresentation, enter = fadeIn(tween(170)), exit = ExitTransition.None, modifier = Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().testTag("mini_player_controls")) {
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = if (liquidPlayer) 0.12f else 0.24f), Color.Transparent, Color.Black.copy(alpha = if (liquidPlayer) 0.10f else 0.20f)))))
                    PlayerLiquidCircleButton(
                        onClick = engine::restoreFromMini,
                        haze = controlsHaze,
                        size = 32.dp,
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                    ) {
                        InterfaceIcon(Icons.Rounded.OpenInFull, "展开小窗", tint = playerInk, modifier = Modifier.size(17.dp))
                    }
                    PlayerLiquidCircleButton(
                        onClick = onBack,
                        haze = controlsHaze,
                        size = 32.dp,
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                    ) {
                        InterfaceIcon(Icons.Rounded.Close, "关闭小窗", tint = playerInk, modifier = Modifier.size(17.dp))
                    }
                    PlayerLiquidCircleButton(
                        onClick = engine::toggle,
                        haze = controlsHaze,
                        size = 44.dp,
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        AnimatedContent(
                            targetState = engine.playing,
                            transitionSpec = { (scaleIn(tween(140), 0.78f) + fadeIn(tween(120))) togetherWith (scaleOut(tween(120), 0.78f) + fadeOut(tween(100))) },
                            label = "mini play pause"
                        ) { playing ->
                            InterfaceIcon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "暂停小窗" else "播放小窗", tint = playerInk, modifier = Modifier.size(26.dp))
                        }
                    }
                }
            }

            // Main Liquid Glass Player Controls + Screen Lock Button
            AnimatedVisibility(
                visible = controls && !engine.pipPresentation && !compact,
                enter = fadeIn(tween(170)),
                exit = if (engine.pipPresentation || compact) ExitTransition.None else fadeOut(tween(160)),
                modifier = Modifier.fillMaxSize().testTag("player_controls")
            ) {
                Box(Modifier.fillMaxSize()) {
                    AnimatedVisibility(
                        visible = !locked,
                        enter = fadeIn(tween(190, easing = FastOutSlowInEasing)),
                        exit = fadeOut(tween(160, easing = FastOutSlowInEasing)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Black.copy(alpha = if (liquidPlayer) (if (darkPlayerTheme) 0.12f else 0.06f) else 0.32f),
                                                Color.Transparent,
                                                Color.Black.copy(alpha = if (liquidPlayer) (if (darkPlayerTheme) 0.24f else 0.12f) else 0.48f)
                                            )
                                        )
                                    )
                            )

                            // Fullscreen top Liquid Glass back + title capsule
                            if (engine.fullScreen) {
                                Row(
                                    Modifier
                                        .align(Alignment.TopStart)
                                        .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility.only(WindowInsetsSides.Top))
                                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    PlayerLiquidCircleButton(
                                        onClick = { engine.updateFullScreen(false) },
                                        haze = controlsHaze,
                                        size = 40.dp
                                    ) {
                                        InterfaceIcon(Icons.AutoMirrored.Rounded.ArrowBack, "退出全屏", tint = playerInk, modifier = Modifier.size(20.dp))
                                    }
                                    if (engine.title.isNotBlank()) {
                                        PlayerLiquidPill(
                                            haze = controlsHaze,
                                            height = 38.dp,
                                            modifier = Modifier.widthIn(max = 460.dp),
                                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 7.dp)
                                        ) {
                                            Text(engine.title, color = playerInk, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                                        }
                                    }
                                }
                            }

                            // Center Liquid Glass transport controls
                            Row(
                                Modifier.align(Alignment.Center),
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                            if (!engine.isLive) {
                                PlayerLiquidCircleButton(
                                    onClick = { engine.skip(-10_000); feedback("后退 10 秒") },
                                    haze = controlsHaze,
                                    size = 44.dp
                                ) {
                                    InterfaceIcon(Icons.Rounded.Replay10, "后退 10 秒", Modifier.size(24.dp), tint = playerInk)
                                }
                            }
                            PlayerLiquidCircleButton(
                                onClick = { engine.toggle(); controls = true },
                                haze = controlsHaze,
                                size = 60.dp
                            ) {
                                AnimatedContent(
                                    targetState = engine.playing,
                                    transitionSpec = { (scaleIn(tween(140), 0.78f) + fadeIn(tween(120))) togetherWith (scaleOut(tween(120), 0.78f) + fadeOut(tween(100))) },
                                    label = "main play pause"
                                ) { playing ->
                                    InterfaceIcon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "暂停" else "播放", Modifier.size(34.dp), tint = playerInk)
                                }
                            }
                            if (!engine.isLive) {
                                PlayerLiquidCircleButton(
                                    onClick = { engine.skip(10_000); feedback("前进 10 秒") },
                                    haze = controlsHaze,
                                    size = 44.dp
                                ) {
                                    InterfaceIcon(Icons.Rounded.Forward10, "前进 10 秒", Modifier.size(24.dp), tint = playerInk)
                                }
                            }
                        }

                        // Keep the inline quality trigger clear of the three right-side controls.
                        val controlsInset = 12.dp
                        val controlSize = 34.dp
                        val controlGap = 6.dp
                        val bottomInset = if (engine.fullScreen) 10.dp else 4.dp
                        // Bottom Liquid Glass controls + seekbar
                        Column(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                                .padding(horizontal = controlsInset)
                                .padding(bottom = bottomInset)
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                PlayerLiquidPill(
                                    haze = controlsHaze,
                                    height = 30.dp,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        if (engine.isLive) "● 直播中" else "${playbackTime(slider?.toLong() ?: engine.position)} / ${playbackTime(engine.duration)}",
                                        color = playerInk,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(controlGap)
                                ) {
                                    PlayerLiquidCircleButton(
                                        onClick = engine::toggleDanmaku,
                                        haze = controlsHaze,
                                        highlighted = false,
                                        size = controlSize
                                    ) {
                                        InterfaceIcon(
                                            if (engine.danmakuEnabled) Icons.Rounded.Subtitles else Icons.Rounded.SubtitlesOff,
                                            if (engine.danmakuEnabled) "关闭弹幕" else "开启弹幕",
                                            tint = playerInk,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    PlayerLiquidCircleButton(
                                        onClick = { activity?.enterPip() },
                                        haze = controlsHaze,
                                        size = controlSize
                                    ) {
                                        InterfaceIcon(Icons.Rounded.PictureInPictureAlt, "画中画", tint = playerInk, modifier = Modifier.size(17.dp))
                                    }
                                    PlayerLiquidCircleButton(
                                        onClick = { engine.updateFullScreen(!engine.fullScreen) },
                                        haze = controlsHaze,
                                        size = controlSize
                                    ) {
                                        InterfaceIcon(
                                            if (engine.fullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                            if (engine.fullScreen) "退出全屏" else "全屏",
                                            tint = playerInk,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                            val thumbWidth by animateDpAsState(if (dragging) 22.dp else 14.dp, spring(dampingRatio = 0.78f, stiffness = 500f), label = "seek thumb width")
                            val thumbHeight by animateDpAsState(if (dragging) 20.dp else 14.dp, spring(dampingRatio = 0.78f, stiffness = 500f), label = "seek thumb height")
                            val trackHeight by animateDpAsState(if (dragging) 12.dp else 8.dp, spring(dampingRatio = 0.82f, stiffness = 480f), label = "seek track height")
                            if (!engine.isLive) {
                                val durationF = engine.duration.toFloat().coerceAtLeast(1f)
                                val currentValue = (slider ?: engine.position.toFloat()).coerceIn(0f, durationF)
                                val fraction = (currentValue / durationF).coerceIn(0f, 1f)
                                Slider(
                                    value = currentValue,
                                    onValueChange = { slider = it; dragging = true },
                                    valueRange = 0f..durationF,
                                    onValueChangeFinished = { slider?.let { engine.seek(it.toLong()) }; slider = null; dragging = false },
                                    modifier = Modifier.fillMaxWidth().height(32.dp).testTag("playback_seekbar"),
                                    track = {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .height(trackHeight)
                                                .clip(CircleShape),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            PlayerLiveGlassBackdrop(
                                                cornerRadius = trackHeight / 2,
                                                bezelWidth = 6.dp,
                                                maxDisplacement = 10.dp,
                                                highlighted = false,
                                                modifier = Modifier.matchParentSize()
                                            )
                                            Box(
                                                Modifier
                                                    .fillMaxWidth(fraction)
                                                    .fillMaxHeight()
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (darkPlayerTheme) Color.White.copy(alpha = 0.88f)
                                                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.90f)
                                                    )
                                            )
                                        }
                                    },
                                    thumb = {
                                        Box(
                                            Modifier
                                                .size(thumbWidth, thumbHeight)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(Color.White, Color.White.copy(alpha = 0.90f))
                                                    )
                                                )
                                                .testTag("playback_seek_thumb")
                                        )
                                    }
                                )
                            }
                        }
                        }
                    }

                    // Continuous morphing Liquid Glass Lock / Unlock capsule (always keeps live video + danmaku refraction!)
                    Box(
                        Modifier
                            .align(Alignment.CenterStart)
                            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                            .padding(start = 14.dp)
                    ) {
                        val lockInk = playerControlContentColor(highlighted = locked)
                        val lockPadHorizontal by animateDpAsState(
                            targetValue = if (locked) 14.dp else 10.dp,
                            animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f),
                            label = "lock pill padding"
                        )
                        PlayerLiquidPill(
                            haze = controlsHaze,
                            highlighted = locked,
                            height = 40.dp,
                            horizontalSpacing = 0.dp,
                            onClick = {
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                locked = !locked
                                controls = true
                                feedback(if (locked) "已锁定控制" else "已解锁控制")
                            },
                            contentPadding = PaddingValues(horizontal = lockPadHorizontal, vertical = 8.dp),
                            modifier = Modifier
                                .widthIn(min = 40.dp)
                                .testTag("player_lock_button")
                        ) {
                            AnimatedContent(
                                targetState = locked,
                                transitionSpec = {
                                    (scaleIn(tween(180, easing = FastOutSlowInEasing), 0.7f) + fadeIn(tween(150))) togetherWith
                                        (scaleOut(tween(130), 0.7f) + fadeOut(tween(110)))
                                },
                                label = "lock icon morph"
                            ) { isLocked ->
                                InterfaceIcon(
                                    if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                    if (isLocked) "点击解锁" else "锁定控制",
                                    tint = lockInk,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            AnimatedVisibility(
                                visible = locked,
                                enter = expandHorizontally(spring(dampingRatio = 0.88f, stiffness = 420f), expandFrom = Alignment.Start) + fadeIn(tween(170)),
                                exit = shrinkHorizontally(spring(dampingRatio = 0.94f, stiffness = 440f), shrinkTowards = Alignment.Start) + fadeOut(tween(120))
                            ) {
                                val labelBlur = blurTransitionModifier(maxBlur = 4.dp, enterDurationMs = 170, exitDurationMs = 120)
                                Text(
                                    "点击解锁",
                                    color = lockInk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(start = 6.dp).then(labelBlur)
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

private fun sampleAmbientPalette(bitmap: Bitmap): PlayerAmbientColors {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 4 || h < 4) return PlayerAmbientColors.None
    fun sampleQuadrant(x0: Int, x1: Int, y0: Int, y1: Int): Color {
        var rSum = 0f
        var gSum = 0f
        var bSum = 0f
        var count = 0
        val dx = ((x1 - x0) / 3).coerceAtLeast(1)
        val dy = ((y1 - y0) / 2).coerceAtLeast(1)
        var y = y0 + dy / 2
        while (y < y1) {
            var x = x0 + dx / 2
            while (x < x1) {
                val px = bitmap.getPixel(x.coerceIn(0, w - 1), y.coerceIn(0, h - 1))
                rSum += ((px shr 16) and 0xFF) / 255f
                gSum += ((px shr 8) and 0xFF) / 255f
                bSum += (px and 0xFF) / 255f
                count++
                x += dx
            }
            y += dy
        }
        if (count == 0) return Color.Black
        val r = rSum / count
        val g = gSum / count
        val b = bSum / count
        // Gentle cinematic vibrancy & soft lift so ambient glow feels rich like YouTube Ambient Mode
        val luma = 0.299f * r + 0.587f * g + 0.114f * b
        val satBoost = 1.38f
        val nr = (luma + (r - luma) * satBoost).coerceIn(0f, 1f)
        val ng = (luma + (g - luma) * satBoost).coerceIn(0f, 1f)
        val nb = (luma + (b - luma) * satBoost).coerceIn(0f, 1f)
        return Color(nr, ng, nb, 1f)
    }
    val mx = w / 2
    val my = h / 2
    val tl = sampleQuadrant(0, mx, 0, my)
    val tr = sampleQuadrant(mx, w, 0, my)
    val bl = sampleQuadrant(0, mx, my, h)
    val br = sampleQuadrant(mx, w, my, h)
    val dom = Color(
        red = (tl.red + tr.red + bl.red + br.red) * 0.25f,
        green = (tl.green + tr.green + bl.green + br.green) * 0.25f,
        blue = (tl.blue + tr.blue + bl.blue + br.blue) * 0.25f,
        alpha = 1f
    )
    return PlayerAmbientColors(tl, tr, bl, br, dom, active = true)
}

private fun blendAmbientPalette(
    prev: PlayerAmbientColors,
    target: PlayerAmbientColors,
    fraction: Float
): PlayerAmbientColors {
    if (!target.active) return PlayerAmbientColors.None
    if (!prev.active) return target
    val f = fraction.coerceIn(0f, 1f)
    return PlayerAmbientColors(
        topLeft = androidx.compose.ui.graphics.lerp(prev.topLeft, target.topLeft, f),
        topRight = androidx.compose.ui.graphics.lerp(prev.topRight, target.topRight, f),
        bottomLeft = androidx.compose.ui.graphics.lerp(prev.bottomLeft, target.bottomLeft, f),
        bottomRight = androidx.compose.ui.graphics.lerp(prev.bottomRight, target.bottomRight, f),
        dominant = androidx.compose.ui.graphics.lerp(prev.dominant, target.dominant, f),
        active = true
    )
}

private fun ambientDelta(a: PlayerAmbientColors, b: PlayerAmbientColors): Float {
    fun cDiff(c1: Color, c2: Color) = maxOf(abs(c1.red - c2.red), abs(c1.green - c2.green), abs(c1.blue - c2.blue))
    return maxOf(
        cDiff(a.topLeft, b.topLeft),
        cDiff(a.topRight, b.topRight),
        cDiff(a.bottomLeft, b.bottomLeft),
        cDiff(a.bottomRight, b.bottomRight)
    )
}
