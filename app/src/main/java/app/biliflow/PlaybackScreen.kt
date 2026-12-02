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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    val notice = if (active) engine.notice else null
    LaunchedEffect(notice) { notice?.let { snack.showSnackbar(it); engine.notice = null } }
    val pages = rememberPagerState(initialPage = initial.selectedTab.coerceIn(0, 1), pageCount = { 2 })
    val browsing = active && !engine.minimized && !engine.pipPresentation && !engine.miniRestoring
    val comments = rememberComments(model.api, info?.aid ?: 0, enabled = browsing && pages.currentPage == 1, initial = initial.comments)
    val related = rememberRelatedVideos(model.api, video.id, enabled = browsing && pages.currentPage == 0, initial = initial.related, initialVisible = initial.relatedVisible)
    val detailList = rememberLazyListState(initialFirstVisibleItemIndex = initial.detailIndex, initialFirstVisibleItemScrollOffset = initial.detailOffset)
    val commentList = rememberLazyListState(initialFirstVisibleItemIndex = initial.commentIndex, initialFirstVisibleItemScrollOffset = initial.commentOffset)
    val inlineReplies = rememberInlineReplies(model.api, info?.aid ?: 0)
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
        Box(Modifier.fillMaxSize().then(if (useNoticeHaze) Modifier.hazeSource(noticeHaze) else Modifier)) {
        PlaybackFrame(engine, { if (engine.minimized) onHome() else onBack() }, active = active, poster = video, toolbar = {
            val addWatchLater = LocalWatchLaterAction.current
            val saved = model.favorites.any { it.id == video.id }
            val bookmarkScale = remember { Animatable(1f) }
            var previousSaved by remember(video.id) { mutableStateOf(saved) }
            LaunchedEffect(saved) {
                if (saved && !previousSaved) {
                    bookmarkScale.snapTo(0.82f)
                    bookmarkScale.animateTo(1.24f, spring(dampingRatio = 0.45f, stiffness = 620f))
                    bookmarkScale.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 460f))
                }
                previousSaved = saved
            }
            val bookmarkTint by animateColorAsState(if (saved) MaterialTheme.colorScheme.primary else LocalContentColor.current, tween(180), label = "bookmark tint")
            val shareVideo: () -> Unit = {
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "${video.title}\nhttps://www.bilibili.com/video/${video.id}") }, "分享视频"))
            }
            LiquidScreenTopBar(title = "正在观看", onBack = onBack, includeStatusBarPadding = false) {
                IconButton(onClick = onHome, modifier = Modifier.size(38.dp)) { InterfaceIcon(Icons.Rounded.Home, "返回浏览页面", Modifier.size(20.dp)) }
                IconButton(onClick = { addWatchLater?.invoke(info?.video ?: video) }, enabled = active && !model.watchLater.busy, modifier = Modifier.size(38.dp)) { InterfaceIcon(Icons.Rounded.WatchLater, "稍后再看", Modifier.size(20.dp)) }
                IconButton(onClick = { model.toggleFavorite(info?.video ?: video) }, modifier = Modifier.size(38.dp)) {
                    AnimatedContent(
                        targetState = saved,
                        transitionSpec = { (scaleIn(tween(150), 0.75f) + fadeIn(tween(130))) togetherWith (scaleOut(tween(120), 0.75f) + fadeOut(tween(100))) },
                        label = "bookmark icon"
                    ) { isSaved ->
                        InterfaceIcon(if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, "本地收藏", Modifier.size(20.dp).graphicsLayer { scaleX = bookmarkScale.value; scaleY = bookmarkScale.value }, tint = bookmarkTint)
                    }
                }
                IconButton(onClick = shareVideo, modifier = Modifier.size(38.dp)) { InterfaceIcon(Icons.Rounded.Share, "分享", Modifier.size(20.dp)) }
            }
        }) {
            VideoDetailsTabs(
                pages = pages,
                enabled = active,
                commentCount = comments.count,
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
                        Text(info?.video?.title ?: video.title, style = if (liquid) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Text("${count(video.views)} 次观看${info?.publishedAt?.takeIf { it > 0 }?.let { "  ·  ${displayDate(it)}" }.orEmpty()}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(if (liquid) 16.dp else 20.dp))
                        if (liquid) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = if (liquid) Modifier.fillMaxWidth().padding(vertical = 12.dp) else Modifier,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(info?.authorFace, "作者头像", Modifier.size(if (liquid) 42.dp else 48.dp).clip(CircleShape).clickable(enabled = (info?.authorId ?: 0) > 0) { info?.authorId?.let(onAuthor) })
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(info?.video?.author ?: video.author, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val fanLabel = fans?.let { "${count(it)} 粉丝" }
                                if (fanLabel != null || !liquid) {
                                    Text(fanLabel ?: "粉丝数加载中…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            val followContainer by animateColorAsState(if (relation.following) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primary, tween(220), label = "follow container")
                            val followContent by animateColorAsState(if (relation.following) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimary, tween(220), label = "follow content")
                            Button(
                                onClick = {
                                    if (model.account == null) onLogin() else info?.let { data ->
                                        val follow = !relation.following
                                        engine.action({ it.copy(following = follow) }) { model.api.follow(data.authorId, follow) }
                                    }
                                },
                                enabled = info != null && active && ready && !engine.actionBusy && !engine.relationLoading && info.authorId != model.account?.id,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = followContainer, contentColor = followContent),
                                modifier = Modifier.animateContentSize(spring(dampingRatio = 0.8f, stiffness = 420f))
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
                        Spacer(Modifier.height(8.dp))
                        val interactionsEnabled = active && ready && !engine.actionBusy && !engine.relationLoading
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                        ) {
                            InteractionButton("like", if (relation.liked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                                if (relation.liked) "已点赞" else "点赞", relation.liked, interactionsEnabled) {
                                if (model.account == null) onLogin() else {
                                    val liked = !relation.liked
                                    engine.action({ it.copy(liked = liked) }) { model.api.like(video.id, liked) }
                                }
                            }
                            InteractionButton("coin", if (relation.coins > 0) Icons.Rounded.Paid else Icons.Outlined.Paid,
                                if (relation.coins > 0) "已投 ${relation.coins} 枚" else "投币", relation.coins > 0, interactionsEnabled) {
                                if (model.account == null) onLogin() else coinSheet = true
                            }
                            InteractionButton("favorite", if (relation.favorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                                if (relation.favorite) "已收藏" else "账号收藏", relation.favorite, interactionsEnabled) {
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
                        LazyColumn(Modifier.fillMaxSize().then(scroll).semantics { semanticsTestTag = "video_comment_position_$settledCommentPos" }, state = commentList, contentPadding = PaddingValues(top = floatingTabPadding, bottom = 24.dp)) {
                            if (info != null) commentItems(comments, inlineReplies = inlineReplies, onToggleReplies = toggleInlineReplies, onRefresh = refreshComments)
                        }
                    }
                }
            }
        }
        }
        if (active && !engine.pipPresentation && !engine.minimized) PlaybackNoticeHost(snack, noticeHaze, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    if (active && !engine.pipPresentation && coinSheet && info != null) CoinDialog(engine, info.aid, model.api) { coinSheet = false }
    if (active && !engine.pipPresentation && folderSheet && info != null && model.account != null) FavoriteSheet(model.api, model.account!!.id, info.aid, engine) { folderSheet = false }
}

@Composable
internal fun VideoDetailsTabs(
    pages: PagerState,
    enabled: Boolean,
    commentCount: Int,
    atTop: (Int) -> Boolean,
    modifier: Modifier = Modifier,
    content: @Composable (page: Int, scroll: Modifier, contentTop: Dp) -> Unit
) {
    val liquid = isLiquidStyle()
    val refined = LocalUiStyle.current == UiStyle.Refined
    val haze = remember { HazeState() }
    val scope = rememberCoroutineScope()
    val details = rememberScrollChromeState(liquid && enabled && pages.currentPage == 0, dragOnly = true)
    val comments = rememberScrollChromeState(liquid && enabled && pages.currentPage == 1, dragOnly = true)
    val detailAtTop = atTop(0)
    val commentsAtTop = atTop(1)
    LaunchedEffect(detailAtTop) { if (detailAtTop) details.expand() }
    LaunchedEffect(commentsAtTop) { if (commentsAtTop) comments.expand() }
    val compact = if (pages.currentPage == 0) details.compact else comments.compact
    val progress = androidx.compose.animation.core.animateFloatAsState(
        if (liquid && compact) 1f else 0f,
        spring(dampingRatio = 1f, stiffness = 380f),
        label = "detail chrome compact"
    )
    val density = LocalDensity.current
    val height = if (liquid) (if (refined) 52.dp else 56.dp) * density.fontScale.coerceIn(1f, 1.5f) else 42.dp
    val top = if (liquid) 8.dp else 10.dp
    val contentTop = if (liquid) top + height + 10.dp else 62.dp
    val background = MaterialTheme.colorScheme.background

    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().hazeSource(haze).background(background)) {
            HorizontalPager(
                state = pages,
                modifier = Modifier.fillMaxSize().testTag("video_details_page_${pages.currentPage}"),
                userScrollEnabled = enabled
            ) { page ->
                val chrome = if (page == 0) details else comments
                content(page, if (liquid) Modifier.nestedScroll(chrome) else Modifier, contentTop)
            }
        }
        OolongTopGlassSegmentedCapsule(
            options = listOf("简介与推荐", if (commentCount > 0) "评论 · ${if (liquid) count(commentCount.toLong()) else commentCount.toString()}" else "评论"),
            selectedIndex = pages.currentPage,
            onSelect = { if (enabled && it != pages.currentPage) scope.launch { pages.animateScrollToPage(it) } },
            haze = haze,
            width = if (refined) 266.dp else if (liquid) 284.dp else 252.dp,
            height = height,
            scale = { 1f - 0.28f * progress.value.coerceIn(0f, 1f) },
            modifier = Modifier.align(if (refined) Alignment.TopStart else Alignment.TopCenter)
                .padding(start = if (refined) 18.dp else 12.dp, end = 12.dp, top = top)
                .testTag(if (liquid) "liquid_video_details_tabs" else "classic_video_details_tabs")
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

@Composable private fun InteractionButton(kind: String, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean, enabled: Boolean, action: () -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val pop = remember(kind) { Animatable(1f) }
    var previous by remember(kind) { mutableStateOf(selected) }
    LaunchedEffect(selected) {
        if (selected && !previous) {
            pop.snapTo(0.8f)
            pop.animateTo(1.26f, spring(dampingRatio = 0.42f, stiffness = 620f))
            pop.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 450f))
        }
        previous = selected
    }
    val colors = MaterialTheme.colorScheme
    val tint by animateColorAsState(
        when {
            !enabled -> colors.onSurface.copy(alpha = 0.38f)
            selected -> colors.onPrimaryContainer
            else -> colors.onSurfaceVariant
        },
        tween(180), label = "interaction tint"
    )
    val fill by animateColorAsState(
        if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        tween(180), label = "interaction background"
    )
    IconButton(
        onClick = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); action() },
        enabled = enabled,
        modifier = Modifier.size(48.dp)
            .testTag("interaction_${kind}_${if (selected) "selected" else "idle"}")
            .semantics {
                contentDescription = label
                this.selected = selected
            }
    ) {
        Box(
            Modifier.size(38.dp).background(fill, RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = icon,
                transitionSpec = { (scaleIn(tween(150), 0.78f) + fadeIn(tween(130))) togetherWith (scaleOut(tween(120), 0.78f) + fadeOut(tween(100))) },
                label = "interaction icon"
            ) { currentIcon ->
                InterfaceIcon(currentIcon, null, Modifier.size(20.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value },
                    tint = tint, hdr = enabled && LocalInterfaceHdr.current)
            }
        }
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
    var qualityExpanded by remember(engine.video?.id, engine.liveRoomId) { mutableStateOf(false) }
    BackHandler(qualityExpanded && !engine.pipPresentation && !compact) { qualityExpanded = false }
    LaunchedEffect(controls, engine.pipPresentation, compact) {
        if (!controls || engine.pipPresentation || compact) qualityExpanded = false
    }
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
    LaunchedEffect(controls, locked, engine.playing, dragging, engine.inPip, qualityExpanded) {
        if (controls && (engine.playing || locked) && !dragging && !engine.inPip && !qualityExpanded) {
            delay(if (locked) 2600L else 3500L)
            controls = false
        }
    }

    val liquidPlayer = isLiquidStyle()
    val useSurfaceView = engine.hdrSurface || (engine.isLive && android.os.Build.VERSION.SDK_INT >= 34)
    val controlsHaze: HazeState? = null
    val videoView = nativePlayerView?.videoSurfaceView
    val playerBackdrop = remember(engine.video?.id, engine.liveRoomId, videoView) { PlayerBackdropState() }
    val visibleGlass = (controls || gesture != null || compact) && !engine.pipPresentation
    val captureGlass by produceState(false, visibleGlass, engine.pipPresentation) {
        if (!visibleGlass && !engine.pipPresentation) delay(180)
        value = visibleGlass
    }
    LaunchedEffect(playerBackdrop, videoView, captureGlass, compact) {
        if (!captureGlass || videoView == null) return@LaunchedEffect
        val copyThread = (videoView as? android.view.SurfaceView)?.let {
            android.os.HandlerThread("PlayerPixelCopy").apply { start() }
        }
        val copyHandler = copyThread?.let { android.os.Handler(it.looper) }
        val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        var raw: Bitmap? = null
        var staging: Bitmap? = null
        var hdrBuffer: Bitmap? = null
        var composite: Bitmap? = null
        var compositeCanvas: android.graphics.Canvas? = null
        val location = IntArray(2)
        var lastVideoTime = Long.MIN_VALUE
        var lastAttemptedTime = Long.MIN_VALUE
        var lastAttempt = 0L
        var lastStyle: DanmakuStyle? = null
        try {
            while (true) {
                val frameTime = withFrameNanos { it }
                val width = videoView.width
                val height = videoView.height
                if (!videoView.isAttachedToWindow || width <= 0 || height <= 0) continue
                val w = (width / 5).coerceIn(96, 288)
                val h = (height / 5).coerceIn(54, 162)
                val texture = videoView as? TextureView
                val videoTime = texture?.surfaceTexture?.timestamp ?: engine.backdropFrameTimeNs
                val sizeChanged = raw?.width != w || raw?.height != h
                val eligible = if (texture != null) {
                    texture.isAvailable && (videoTime != 0L || engine.firstFrameReady)
                } else videoTime > 0 && videoTime <= frameTime
                val retryReady = videoTime != lastAttemptedTime || frameTime - lastAttempt >= 50_000_000L
                var captured = false
                if (eligible && retryReady && (sizeChanged || videoTime != lastVideoTime)) {
                    val sample = staging?.takeIf { it.width == w && it.height == h }
                        ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { staging = it }
                    lastAttempt = frameTime
                    lastAttemptedTime = videoTime
                    captured = when {
                        texture?.isAvailable == true -> {
                            // The destination is otherwise left untouched if TextureView could not copy.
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
                        staging = raw
                        raw = sample
                        lastVideoTime = videoTime
                    }
                }
                val image = raw ?: continue
                videoView.getLocationInWindow(location)
                val bounds = Rect(location[0].toFloat(), location[1].toFloat(),
                    (location[0] + width).toFloat(), (location[1] + height).toFloat())
                val drawDanmaku = playerBackdrop.drawDanmaku.takeIf {
                    engine.danmakuEnabled && !compact && engine.visibleDanmaku.isNotEmpty()
                }
                val style = engine.danmakuStyle.takeIf { drawDanmaku != null }
                val movingDanmaku = drawDanmaku != null && (engine.playing || engine.isLive)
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
            .onGloballyPositioned { playerBounds = it.boundsInRoot() }
            .testTag("video_player")
            .semantics { contentDescription = "视频播放器" }
            .pointerInput(engine.inPip, compact, locked) {
                if (engine.inPip) return@pointerInput
                detectTapGestures(
                    onTap = {
                        when {
                            compact -> engine.restoreFromMini()
                            qualityExpanded -> qualityExpanded = false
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
                .testTag(if (isDraggingTag) "player_motion_dragging" else "player_motion_rest")
        ) {
            key(useSurfaceView) {
                AndroidView(
                    factory = { ctx ->
                        val layout = if (useSurfaceView) R.layout.player_surface_view else R.layout.player_view
                        (android.view.LayoutInflater.from(ctx).inflate(layout, android.widget.FrameLayout(ctx), false) as PlayerView).apply {
                            nativePlayerView = this
                            player = engine.player; useController = false; keepScreenOn = true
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

            AnimatedVisibility(visible = (engine.loading || engine.buffering) && !engine.pipPresentation, enter = fadeIn(tween(160)), exit = fadeOut(tween(160)), modifier = Modifier.align(Alignment.Center)) {
                PlayerLiquidCircleButton(onClick = {}, haze = controlsHaze, size = 48.dp, enabled = false) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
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
                    Text(lastGesture, color = Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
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
                        InterfaceIcon(Icons.Rounded.OpenInFull, "展开小窗", tint = Color.White, modifier = Modifier.size(17.dp))
                    }
                    PlayerLiquidCircleButton(
                        onClick = onBack,
                        haze = controlsHaze,
                        size = 32.dp,
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                    ) {
                        InterfaceIcon(Icons.Rounded.Close, "关闭小窗", tint = Color.White, modifier = Modifier.size(17.dp))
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
                            InterfaceIcon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "暂停小窗" else "播放小窗", tint = Color.White, modifier = Modifier.size(26.dp))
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
                                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = if (liquidPlayer) 0.12f else 0.32f), Color.Transparent, Color.Black.copy(alpha = if (liquidPlayer) 0.24f else 0.48f))))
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
                                        InterfaceIcon(Icons.AutoMirrored.Rounded.ArrowBack, "退出全屏", tint = Color.White, modifier = Modifier.size(20.dp))
                                    }
                                    if (engine.title.isNotBlank()) {
                                        PlayerLiquidPill(
                                            haze = controlsHaze,
                                            height = 38.dp,
                                            modifier = Modifier.widthIn(max = 460.dp),
                                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 7.dp)
                                        ) {
                                            Text(engine.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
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
                                    InterfaceIcon(Icons.Rounded.Replay10, "后退 10 秒", Modifier.size(24.dp), tint = Color.White)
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
                                    InterfaceIcon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "暂停" else "播放", Modifier.size(34.dp), tint = Color.White)
                                }
                            }
                            if (!engine.isLive) {
                                PlayerLiquidCircleButton(
                                    onClick = { engine.skip(10_000); feedback("前进 10 秒") },
                                    haze = controlsHaze,
                                    size = 44.dp
                                ) {
                                    InterfaceIcon(Icons.Rounded.Forward10, "前进 10 秒", Modifier.size(24.dp), tint = Color.White)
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
                                        color = Color.White,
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
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    PlayerLiquidCircleButton(
                                        onClick = { activity?.enterPip() },
                                        haze = controlsHaze,
                                        size = controlSize
                                    ) {
                                        InterfaceIcon(Icons.Rounded.PictureInPictureAlt, "画中画", tint = Color.White, modifier = Modifier.size(17.dp))
                                    }
                                    PlayerLiquidCircleButton(
                                        onClick = { engine.updateFullScreen(!engine.fullScreen) },
                                        haze = controlsHaze,
                                        size = controlSize
                                    ) {
                                        InterfaceIcon(
                                            if (engine.fullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                            if (engine.fullScreen) "退出全屏" else "全屏",
                                            tint = Color.White,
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
                                                    .background(Color.White.copy(alpha = 0.88f))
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
                                                        listOf(Color.White, Color.White.copy(alpha = 0.86f))
                                                    )
                                                )
                                                .testTag("playback_seek_thumb")
                                        )
                                    }
                                )
                            }
                        }
                        val qualityText = when {
                            engine.isLive -> liveQualityLabel(engine.quality)
                            engine.actualQuality == 126 && !engine.dolbyVisionSupported -> "杜比兼容"
                            engine.quality == 0 -> "自动"
                            else -> qualityLabel(engine.quality)
                        } + if (!engine.isLive && engine.hdrPlaying) " · HDR" else ""
                        ExpandableGlassSelector(
                            label = qualityText,
                            options = engine.qualities,
                            selected = engine.quality,
                            expanded = qualityExpanded,
                            onExpandedChange = { qualityExpanded = it },
                            onSelect = engine::selectQuality,
                            inPlayer = true,
                            modifier = Modifier.align(Alignment.BottomEnd)
                                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                                .padding(
                                    end = controlsInset + (controlSize + controlGap) * 3,
                                    bottom = bottomInset + 1.dp + if (engine.isLive) 0.dp else 32.dp
                                )
                        )
                        }
                    }

                    // Continuous morphing Liquid Glass Lock / Unlock capsule (always keeps live video + danmaku refraction!)
                    Box(
                        Modifier
                            .align(Alignment.CenterStart)
                            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                            .padding(start = 14.dp)
                    ) {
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
                                qualityExpanded = false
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
                                    tint = Color.White,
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
                                    color = Color.White,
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
