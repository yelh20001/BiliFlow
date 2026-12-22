package app.biliflow

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable fun NativeDynamicScreen(
    model: MainViewModel,
    onVideo: (Video) -> Unit,
    onWeb: (String) -> Unit,
    onLogin: () -> Unit,
    topPadding: Dp,
    list: LazyListState,
    onDynamic: (String) -> Unit,
    active: Boolean = true,
    onActiveList: (LazyListState) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") haze: HazeState? = null,
    compactProgress: () -> Float = { 0f }
) {
    var authors by remember(model.account?.id) { mutableStateOf(mergeDynamicAuthorOrder(emptyList(), model.dynamicAuthors, model.dynamicAuthor)) }
    val pager = rememberPagerState(initialPage = authors.indexOfFirst { it.id == model.dynamicAuthor?.id }.let { if (it < 0) 0 else it + 1 },
        pageCount = { authors.size + 1 })
    val holder = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    val dynamicFeedHaze = remember { HazeState() }
    LaunchedEffect(model.dynamicAuthors, model.dynamicAuthor?.id) {
        authors = if (pager.settledPage == 0 && !pager.isScrollInProgress && model.dynamicAuthor == null) model.dynamicAuthors
            else mergeDynamicAuthorOrder(authors, model.dynamicAuthors, model.dynamicAuthor)
    }
    LaunchedEffect(active, model.account?.id) {
        if (active && model.account != null && !model.dynamicFeed().loaded && !model.dynamicLoading && model.dynamicError == null) model.loadDynamic()
    }
    LaunchedEffect(active, model.dynamicAuthor?.id) {
        val target = authors.indexOfFirst { it.id == model.dynamicAuthor?.id }.let { if (it < 0) 0 else it + 1 }
        if (active && !pager.isScrollInProgress && pager.settledPage != target) pager.scrollToPage(target)
    }
    LaunchedEffect(pager, active) {
        if (!active) return@LaunchedEffect
        snapshotFlow { pager.settledPage to pager.isScrollInProgress }.distinctUntilChanged().collect { (page, scrolling) ->
            if (!scrolling) model.selectDynamicAuthor(authors.getOrNull(page - 1))
        }
    }
    val select: (FollowedAuthor?) -> Unit = { author ->
        val target = authors.indexOfFirst { it.id == author?.id }.let { if (it < 0) 0 else it + 1 }
        scope.launch { pager.animateScrollToPage(target) }
    }
    val showAuthorRail = model.account != null
    val feedTopPadding = if (showAuthorRail) topPadding + 60.dp else topPadding + 8.dp
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pager,
            key = { page -> authors.getOrNull(page - 1)?.id ?: 0L },
            beyondViewportPageCount = 1,
            userScrollEnabled = active && model.account != null && authors.isNotEmpty(),
            modifier = Modifier
                .fillMaxSize()
                .then(if (showAuthorRail) Modifier.hazeSource(dynamicFeedHaze) else Modifier)
                .background(MaterialTheme.colorScheme.background)
                .testTag("dynamic_author_pager")
        ) { page ->
            val author = authors.getOrNull(page - 1)
            holder.SaveableStateProvider(author?.id ?: 0L) {
                val pageList = if (author == null) list else rememberLazyListState()
                val pageActive = active && pager.settledPage == page && !pager.isScrollInProgress && model.dynamicAuthor?.id == author?.id
                SideEffect { if (pageActive) onActiveList(pageList) }
                Box(Modifier.fillMaxSize().testTag("dynamic_author_page_${author?.id ?: 0L}")
                    .then(if (pager.currentPage != page) Modifier.clearAndSetSemantics { } else Modifier)) {
                    DynamicAuthorPage(model, author, model.dynamicFeed(author?.id), onVideo, onWeb, onLogin, pageList, onDynamic, pageActive, { select(null) }, feedTopPadding)
                }
            }
        }
        if (showAuthorRail) {
            DynamicAuthorSelector(
                model = model,
                authors = authors,
                activePage = pager.currentPage,
                pageOffsetFraction = pager.currentPageOffsetFraction,
                select = select,
                haze = dynamicFeedHaze,
                topOffset = topPadding,
                compactProgress = compactProgress,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}

@Composable private fun DynamicAuthorSelector(
    model: MainViewModel,
    authors: List<FollowedAuthor>,
    activePage: Int,
    pageOffsetFraction: Float,
    select: (FollowedAuthor?) -> Unit,
    haze: HazeState,
    topOffset: Dp,
    compactProgress: () -> Float,
    modifier: Modifier = Modifier
) {
    val authorRow = rememberLazyListState()
    val config = LocalGlassConfig.current
    val liquid = isLiquidStyle()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val view = androidx.compose.ui.platform.LocalView.current
    val livePosition = (activePage + pageOffsetFraction).coerceIn(0f, authors.size.toFloat())
    val liveSelectedPage = kotlin.math.round(livePosition).toInt().coerceIn(0, authors.size)
    LaunchedEffect(liveSelectedPage) {
        val visible = authorRow.layoutInfo.visibleItemsInfo
        if (liveSelectedPage == 0) authorRow.animateScrollToItem(0)
        else {
            val targetId = authors.getOrNull(liveSelectedPage - 1)?.id
            if (targetId != null && visible.none { it.key == targetId }) {
                if (visible.isEmpty()) authorRow.scrollToItem((liveSelectedPage - 2).coerceAtLeast(0))
                else authorRow.animateScrollToItem((liveSelectedPage - 2).coerceAtLeast(0))
            }
        }
    }
    val hf = config.pillHeightScale.coerceIn(0.74f, 1.25f)
    val railHeight = (50f * hf).coerceIn(38f, 64f).dp
    val avatarSize = (36f * hf).coerceIn(28f, 44f).dp
    val railShape = CircleShape

    val wf = config.pillWidthScale.coerceIn(0.74f, 1.05f)
    Column(
        modifier
            .widthIn(max = 860.dp)
            .fillMaxWidth()
            .padding(top = topOffset + 2.dp, start = 14.dp, end = 14.dp)
            .offset {
                val cp = compactProgress().coerceIn(0f, 1f)
                IntOffset(0, -with(density) { (10f * cp).dp.toPx() }.roundToInt())
            }
            .testTag("dynamic_author_selector"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScaledGlassLayout(
            scale = { 1f - 0.12f * compactProgress().coerceIn(0f, 1f) },
            contentModifier = Modifier
                .fillMaxWidth(wf.coerceIn(0.76f, 1.0f))
                .height(railHeight),
            backdrop = {
                // Permanent floating Liquid Glass backdrop matching the top bar (fixed-size GPU scaling!)
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (liquid) {
                                Modifier
                                    .liquidOpticalRefraction(
                                        cornerRadius = railHeight / 2,
                                        config = config,
                                        clipShape = railShape,
                                        bezelWidth = 20.dp,
                                        maxDisplacement = 28.dp
                                    )
                                    .hazeEffect(haze, liquidGlassStyle(config)) { inputScale = glassHazeInputScale(config.blurDp) }
                            } else {
                                Modifier.clip(railShape).hazeEffect(haze, glassStyle()) { inputScale = HazeInputScale.Fixed(0.38f) }
                            }
                        )
                )
            }
        ) {
            LazyRow(
                state = authorRow,
                contentPadding = PaddingValues(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(railShape)
                    .testTag("followed_authors_count_${authors.size}")
            ) {
                item {
                    val allProximity = (1f - kotlin.math.abs(livePosition - 0f)).coerceIn(0f, 1f)
                    val allColor = androidx.compose.ui.graphics.lerp(
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                        MaterialTheme.colorScheme.primaryContainer,
                        allProximity
                    )
                    val allScale = 1f + 0.06f * allProximity
                    val allInteraction = remember { MutableInteractionSource() }
                    val allPressed by allInteraction.collectIsPressedAsState()
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(avatarSize)
                            .graphicsLayer { scaleX = allScale; scaleY = allScale }
                            .liquidGlassTouchFlash(pressed = allPressed, shape = CircleShape, glowStrength = 1.0f)
                            .clickable(
                                interactionSource = allInteraction,
                                indication = null
                            ) {
                                AppleHaptics.tick(view)
                                select(null)
                            }
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = allColor,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                InterfaceIcon(Icons.Rounded.DynamicFeed, "全部关注动态", Modifier.size(18.dp))
                            }
                        }
                    }
                }
                items(authors.size, key = { authors[it].id }) { index ->
                    val candidate = authors[index]
                    val slotPosition = (index + 1).toFloat()
                    val proximity = (1f - kotlin.math.abs(livePosition - slotPosition)).coerceIn(0f, 1f)
                    val borderWidth = (1.2f + 1.6f * proximity).dp
                    val borderColor = androidx.compose.ui.graphics.lerp(
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        MaterialTheme.colorScheme.primary,
                        proximity
                    )
                    val avatarScale = 1f + 0.06f * proximity
                    val avatarInteraction = remember(candidate.id) { MutableInteractionSource() }
                    val avatarPressed by avatarInteraction.collectIsPressedAsState()
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(avatarSize)
                            .graphicsLayer { scaleX = avatarScale; scaleY = avatarScale }
                            .liquidGlassTouchFlash(pressed = avatarPressed, shape = CircleShape, glowStrength = 1.0f)
                            .clickable(
                                interactionSource = avatarInteraction,
                                indication = null
                            ) {
                                AppleHaptics.tick(view)
                                select(candidate)
                            }
                            .testTag("followed_author_${candidate.id}")
                    ) {
                        Surface(shape = CircleShape, border = BorderStroke(borderWidth, borderColor), modifier = Modifier.fillMaxSize()) {
                            AsyncImage(candidate.avatar, "关注的 UP 主", Modifier.padding(2.dp).clip(CircleShape))
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = candidate.updated,
                            enter = scaleIn(spring(dampingRatio = 0.65f, stiffness = 500f)) + fadeIn(tween(150)),
                            exit = scaleOut(tween(180)) + fadeOut(tween(150)),
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            Box(Modifier.size(9.dp).background(MaterialTheme.colorScheme.surface, CircleShape).padding(1.5.dp).background(MaterialTheme.colorScheme.primary, CircleShape).testTag("author_update_dot"))
                        }
                    }
                }
                if (model.authorsMore) item {
                    TextButton(
                        onClick = { model.loadDynamicAuthors(true) },
                        enabled = !model.authorsLoading,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) { Text("更多", fontSize = 12.sp) }
                }
            }
        }
        if (model.authorsLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp))
    }
}

@Composable private fun DynamicAuthorPage(model: MainViewModel, author: FollowedAuthor?, feed: DynamicFeedSnapshot,
    onVideo: (Video) -> Unit, onWeb: (String) -> Unit, onLogin: () -> Unit, list: LazyListState,
    onDynamic: (String) -> Unit, active: Boolean, onAll: () -> Unit, topPadding: Dp = 12.dp) {
    LaunchedEffect(list, model.account?.id, active) {
        if (!active) return@LaunchedEffect
        snapshotFlow {
            val first = list.firstVisibleItemIndex
            val canForward = list.canScrollForward
            val scrolling = list.isScrollInProgress
            val loading = model.dynamicLoading
            val hasError = model.dynamicError != null
            val more = model.dynamicMore
            val postCount = feed.posts.size
            @Suppress("UNUSED_EXPRESSION")
            first + postCount + if (scrolling) 1 else 0
            val info = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { list.layoutInfo }
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = info.totalItemsCount
            val shouldLoad = !loading && total > 1 && last >= 0 &&
                (last >= total - 3 || !canForward) &&
                !hasError && more
            if (shouldLoad) postCount to total else null
        }.distinctUntilChanged().collect { trigger ->
            if (trigger != null) model.loadDynamic(true)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cols = dynamicColumns(maxWidth.value.toInt())
        val wideSingle = cols == 1 && maxWidth >= 680.dp
        val postRows = remember(feed.posts, cols) { if (cols > 1) feed.posts.chunked(cols) else emptyList() }
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().testTag("dynamic_list_request_${model.dynamicEpoch}"),
            contentPadding = PaddingValues(top = topPadding, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(if (cols > 1) 14.dp else 12.dp)
        ) {
            item {
                if (model.account == null) {
                    EmptyState(Icons.Rounded.Forum, "登录后查看关注动态", "连接你的账号，发现 UP 主的新内容")
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Button(onClick = onLogin) { Text("登录账号") } }
                } else if (!model.appAuthorized) {
                    EmptyState(Icons.Rounded.Forum, "完成 App 授权后查看动态", "安卓动态需要使用账号的 App 授权")
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Button(onClick = onLogin) { Text("完成 App 授权") } }
                }
            }
            if (author != null) item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onAll) { Text("全部关注") }
                }
            }
            model.authorsError?.let { message -> item { ErrorCard(message, { if (active) model.loadDynamicAuthors() }) } }
            if (model.dynamicAuthor?.id == author?.id) model.dynamicReadError?.let { message -> item { ErrorCard("已读状态同步失败：$message", model::retryDynamicReadSync) } }
            if (cols > 1) {
                items(postRows, key = { row -> row.joinToString("_") { it.id } }, contentType = { "dynamic_row" }) { row ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .animateItem(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        row.forEach { post ->
                            DynamicCard(
                                post = post,
                                onVideo = onVideo,
                                onWeb = onWeb,
                                onDynamic = onDynamic,
                                boxed = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                items(feed.posts, key = { it.id }, contentType = { "dynamic_post" }) { post ->
                    if (wideSingle) {
                        Box(Modifier.fillMaxWidth().animateItem(), contentAlignment = Alignment.TopCenter) {
                            DynamicCard(
                                post = post,
                                onVideo = onVideo,
                                onWeb = onWeb,
                                onDynamic = onDynamic,
                                boxed = true,
                                modifier = Modifier.widthIn(max = 680.dp).padding(horizontal = 16.dp)
                            )
                        }
                    } else {
                        DynamicCard(post, onVideo, onWeb, onDynamic, modifier = Modifier.animateItem())
                    }
                }
            }
            if (feed.loading || (!feed.loaded && feed.error == null && model.account != null)) item { LoadingCards(feed.posts.isEmpty(), compact = cols > 1) }
            feed.error?.let { error -> item { ErrorCard(error, { if (active) model.loadDynamic(feed.posts.isNotEmpty()) }) } }
            if (model.account != null && feed.loaded && !feed.loading && feed.error == null && feed.posts.isEmpty()) item { EmptyState(Icons.Rounded.Forum, "暂时没有新动态", "关注更多喜欢的 UP 主，或稍后刷新") }
        }
    }
}

@Composable private fun DynamicCard(post: DynamicPost, onVideo: (Video) -> Unit, onWeb: (String) -> Unit, onDynamic: (String) -> Unit, nested: Boolean = false, boxed: Boolean = false, modifier: Modifier = Modifier) {
    val cardTag = "dynamic_card_${if (nested) "original" else if (post.original != null) "forward" else if (post.video != null) "video" else "post"}_${post.id}"
    val body: @Composable () -> Unit = {
        Column(Modifier.padding(if (nested) 14.dp else 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(biliThumbUrl(post.avatar, 96, 96), "UP 主头像", Modifier.size(if (nested) 26.dp else 36.dp).clip(CircleShape))
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(post.author, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                    Text(post.time, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (post.text.isNotBlank()) {
                var expanded by remember(post.id) { mutableStateOf(false) }
                Column(Modifier.animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f))) {
                    Text(post.text, modifier = Modifier.padding(top = 10.dp).blurPulse(expanded, maxBlur = 5.dp, durationMs = 220), maxLines = if (expanded) Int.MAX_VALUE else 8, overflow = TextOverflow.Ellipsis)
                    if (post.text.length > 240) TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "收起" else "展开") }
                }
            }
            if (post.articleTitle.isNotBlank()) Text(post.articleTitle, Modifier.padding(vertical = 8.dp), fontWeight = FontWeight.SemiBold)
            if (post.pictures.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                if (post.pictures.size == 1) AsyncImage(post.pictures.first(), "动态配图", Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 360.dp).clip(RoundedCornerShape(14.dp)).clickable { onDynamic(post.id) }, contentScale = ContentScale.Fit)
                else Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    post.pictures.take(9).chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            row.forEach { picture -> AsyncImage(biliThumbUrl(picture, 360, 360), "动态配图", Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).clickable { onDynamic(post.id) }, contentScale = ContentScale.Crop) }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            post.video?.let { video ->
                Spacer(Modifier.height(10.dp))
                VideoCard(video, { onVideo(video) }, compact = true)
            }
            post.original?.let { original -> Spacer(Modifier.height(10.dp)); DynamicCard(original, onVideo, onWeb, onDynamic, true) }
            post.attachments.forEach { attachment ->
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp).then(if (attachment.url.startsWith("https://") || attachment.url.startsWith("http://")) Modifier.clickable { onWeb(attachment.url) } else Modifier)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (attachment.cover.isNotBlank()) AsyncImage(attachment.cover, null, Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                        Column(Modifier.weight(1f).padding(start = if (attachment.cover.isNotBlank()) 10.dp else 0.dp)) {
                            Text(attachment.label, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                            if (attachment.title.isNotBlank()) Text(attachment.title, fontWeight = FontWeight.SemiBold, maxLines = 2)
                            if (attachment.description.isNotBlank()) Text(attachment.description, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                        }
                    }
                }
            }
            if (post.liveRoom > 0) FilledTonalButton(onClick = { onWeb("https://live.bilibili.com/${post.liveRoom}") }, shape = CircleShape, modifier = Modifier.padding(top = 10.dp)) { Text("进入直播间") }
            if (!nested) Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("${count(post.forwards)} 转发", style = MaterialTheme.typography.labelMedium, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${count(post.comments)} 评论", style = MaterialTheme.typography.labelMedium, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${count(post.likes)} 赞", style = MaterialTheme.typography.labelMedium, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val target = dynamicDestination(post)
                TextButton(enabled = post.id.all(Char::isDigit) && post.id.isNotEmpty(), onClick = { when (target) {
                    is DynamicDestination.VideoPage -> onVideo(target.video)
                    is DynamicDestination.PostPage -> onDynamic(target.id)
                } }, modifier = Modifier.testTag(if (post.original != null) "dynamic_view_original" else if (post.video != null) "dynamic_view_video" else "dynamic_view_post")) { Text("查看") }
            }
        }
    }
    if (nested) {
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier.fillMaxWidth().testTag(cardTag)) { body() }
    } else if (boxed) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = if (isLiquidStyle()) liquidCardBorder() else null,
            modifier = modifier.fillMaxWidth().testTag(cardTag)
        ) { body() }
    } else {
        Column(modifier.fillMaxWidth().testTag(cardTag)) {
            body()
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable fun NativeLiveScreen(model: MainViewModel, open: (Long) -> Unit, onLogin: () -> Unit, topPadding: Dp, listState: LazyListState = rememberLazyListState()) {
    LaunchedEffect(model.account?.id) { if (model.rooms.isEmpty()) model.loadLive() else model.loadFollowedLive() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cols = liveColumns(maxWidth.value.toInt())
        val roomRows = remember(model.rooms, cols) { if (cols > 1) model.rooms.chunked(cols) else emptyList() }
        val followedCardWidth = if (cols > 1) 182.dp else 156.dp
        val followedCoverHeight = if (cols > 1) 102.dp else 88.dp
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (cols > 1) 14.dp else 16.dp),
            contentPadding = PaddingValues(top = topPadding + 12.dp, bottom = 108.dp)
        ) {
            item {
                SectionHeading("关注的直播", if (model.account == null) "登录后看关注 UP 主的直播" else "${model.followedRooms.size} 位关注的 UP 主正在直播") {
                    IconButton(onClick = { model.loadFollowedLive() }, enabled = !model.followedLiveLoading) { SpinningRefreshIcon(model.followedLiveLoading, "刷新关注直播") }
                }
                when {
                    model.account == null -> TextButton(onClick = onLogin, modifier = Modifier.padding(horizontal = 20.dp)) { Text("登录查看关注直播") }
                    model.followedLiveLoading && model.followedRooms.isEmpty() -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(20.dp))
                    model.followedLiveError != null -> ErrorCard(model.followedLiveError!!, model::loadFollowedLive)
                    model.followedRooms.isEmpty() -> Text("关注的 UP 主暂时没有开播", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> LazyRow(contentPadding = PaddingValues(horizontal = if (cols > 1) 16.dp else 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(model.followedRooms, key = { it.id }) { room ->
                            val interactionSource = remember { MutableInteractionSource() }
                            Surface(onClick = { open(room.id) }, interactionSource = interactionSource, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, border = if (isLiquidStyle()) liquidCardBorder() else null, modifier = Modifier.width(followedCardWidth).animateItem().pressScale(interactionSource)) {
                                Column {
                                    Cover(room.cover, room.title, Modifier.fillMaxWidth().height(followedCoverHeight))
                                    Column(Modifier.padding(10.dp)) {
                                        Text("● ${room.author}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(room.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { SectionHeading("正在发生的精彩", "发现新的直播间") { IconButton(onClick = model::loadLive, enabled = !model.liveLoading) { SpinningRefreshIcon(model.liveLoading, "刷新直播") } } }
            if (cols > 1) {
                items(roomRows, key = { row -> row.joinToString("_") { it.id.toString() } }, contentType = { "live_row" }) { row ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .animateItem(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        row.forEach { room ->
                            val interactionSource = remember(room.id) { MutableInteractionSource() }
                            Surface(
                                onClick = { open(room.id) },
                                interactionSource = interactionSource,
                                shape = RoundedCornerShape(18.dp),
                                border = if (isLiquidStyle()) liquidCardBorder() else null,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.weight(1f).pressScale(interactionSource)
                            ) {
                                Column {
                                    Cover(room.cover, room.title, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                                    Column(Modifier.padding(12.dp)) {
                                        Text(room.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text("${room.author} · 人气 ${count(room.online)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
                                    }
                                }
                            }
                        }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                items(model.rooms, key = { it.id }, contentType = { "live_room" }) { room ->
                    val interactionSource = remember { MutableInteractionSource() }
                    Surface(onClick = { open(room.id) }, interactionSource = interactionSource, shape = RoundedCornerShape(22.dp), border = if (isLiquidStyle()) liquidCardBorder() else null, modifier = Modifier.padding(horizontal = 20.dp).animateItem().pressScale(interactionSource), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Column {
                            Cover(room.cover, room.title, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                            Column(Modifier.padding(16.dp)) {
                                Text(room.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("${room.author} · 人气 ${count(room.online)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
            }
            if (model.liveLoading) item { LoadingCards(model.rooms.isEmpty(), compact = cols > 1) }
            model.liveError?.let { error -> item { ErrorCard(error, model::loadLive) } }
        }
    }
}
