@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package app.biliflow

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.distinctUntilChanged

@Immutable
data class ReplyTarget(val root: Comment, val target: Comment) {
    val isSubReply: Boolean get() = target.id != root.id
    val targetName: String get() = target.name
    val previewText: String get() = stripReplyPrefix(target.text, extractReplyTargetName(target.text))
}

@Immutable data class CommentsSnapshot(val items: List<Comment> = emptyList(), val page: Int = 0, val count: Int = 0, val more: Boolean = true, val refreshCount: Int = 0)
@Stable class CommentsState(private val scope: CoroutineScope, initial: CommentsSnapshot = CommentsSnapshot(), private val fetch: suspend (Int) -> CommentPage) {
    var items by mutableStateOf(initial.items); private set
    var page by mutableIntStateOf(initial.page); private set
    var count by mutableIntStateOf(initial.count); private set
    var loading by mutableStateOf(false); private set
    var refreshing by mutableStateOf(false); private set
    var more by mutableStateOf(initial.more); private set
    var error by mutableStateOf<String?>(null); private set
    var refreshCount by mutableIntStateOf(initial.refreshCount); private set
    private val localPrepended = mutableListOf<Comment>()
    private val localAppended = mutableListOf<Comment>()
    private var job: Job? = null
    private var generation = 0
    fun snapshot() = CommentsSnapshot(items, page, count, more, refreshCount)
    fun pause() { job?.cancel(); ++generation; loading = false; refreshing = false }
    fun prepend(comment: Comment) {
        val existed = items.any { it.id == comment.id }
        localPrepended.removeAll { it.id == comment.id }
        localPrepended.add(0, comment)
        items = (listOf(comment) + items).distinctBy { it.id }
        if (!existed) count = (count + 1).coerceAtLeast(items.size)
        error = null
    }
    fun append(comment: Comment) {
        val existed = items.any { it.id == comment.id }
        localAppended.removeAll { it.id == comment.id }
        localAppended.add(comment)
        items = (items + comment).distinctBy { it.id }
        if (!existed) count = (count + 1).coerceAtLeast(items.size)
        error = null
    }
    fun recordReply(rootId: Long, reply: Comment) {
        var updated = false
        items = items.map { item ->
            if (item.id == rootId) {
                updated = true
                val preview = if (item.preview.any { it.id == reply.id } || item.preview.size >= 2) item.preview
                else item.preview + reply
                item.copy(replies = item.replies + 1, preview = preview)
            } else item
        }
        if (updated) {
            for (i in localPrepended.indices) {
                val item = localPrepended[i]
                if (item.id == rootId) {
                    val preview = if (item.preview.any { it.id == reply.id } || item.preview.size >= 2) item.preview
                    else item.preview + reply
                    localPrepended[i] = item.copy(replies = item.replies + 1, preview = preview)
                }
            }
        }
    }
    fun load(refresh: Boolean = false) {
        if (!refresh && (loading || !more)) return
        job?.cancel(); val version = ++generation
        loading = true; refreshing = refresh && page > 0; error = null
        val next = if (refresh) 1 else page + 1
        job = scope.launch {
            try {
                val result = fetch(next)
                if (version == generation) {
                    val serverIds = result.items.mapTo(HashSet()) { it.id }
                    if (refresh) {
                        localPrepended.removeAll { it.id in serverIds }
                        localAppended.removeAll { it.id in serverIds }
                    }
                    val merged = buildList {
                        if (refresh) addAll(localPrepended) else addAll(items)
                        addAll(result.items)
                        if (refresh) addAll(localAppended)
                    }.distinctBy { it.id }
                    items = merged
                    page = next
                    count = maxOf(result.count, merged.size)
                    more = result.more
                    if (refresh) refreshCount++
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (version == generation) error = networkMessage(e) }
            finally { if (version == generation) { loading = false; refreshing = false } }
        }
    }
}

private val replyPrefixRegex = Regex("^回复\\s*@([^:：\\s]+)\\s*[:：]\\s*")

@Immutable
data class ThreadedReply(
    val comment: Comment,
    val depth: Int,
    val isLastSibling: Boolean,
    val hasChild: Boolean,
    val ancestorGuides: List<Boolean>,
    val parentName: String? = null
)

fun extractReplyTargetName(text: String): String? =
    replyPrefixRegex.find(text)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }

fun stripReplyPrefix(text: String, targetName: String?): String {
    if (targetName.isNullOrBlank()) return text
    val match = replyPrefixRegex.find(text) ?: return text
    return if (match.groupValues.getOrNull(1) == targetName) {
        text.substring(match.range.last + 1).ifBlank { text }
    } else text
}

/**
 * Reconstructs a Reddit-style nested reply tree from Bilibili's flat sub-reply list using
 * authoritative `parent` rpid links and a `"回复 @用户名 :"` fallback, clamping visual depth
 * while keeping vertical guide lines geometrically exact.
 */
fun buildReplyTree(root: Comment, replies: List<Comment>, maxDepth: Int = 3): List<ThreadedReply> {
    if (replies.isEmpty()) return emptyList()
    val byId = replies.associateBy { it.id }
    val childrenByParent = LinkedHashMap<Long, MutableList<Comment>>()
    val parentOf = HashMap<Long, Long>()
    val parentNameById = HashMap<Long, String>()

    fun createsCycle(childId: Long, candidateParentId: Long): Boolean {
        var cursor = candidateParentId
        var steps = 0
        while (cursor != 0L && steps <= replies.size) {
            if (cursor == childId) return true
            cursor = parentOf[cursor] ?: return false
            steps++
        }
        return false
    }

    replies.forEachIndexed { index, reply ->
        val explicitParent = reply.parent.takeIf {
            it != 0L && it != root.id && it != reply.id && it in byId && !createsCycle(reply.id, it)
        }
        val targetName = extractReplyTargetName(reply.text)
        val inferredParent = if (explicitParent == null && targetName != null && targetName != root.name) {
            val prior = replies.subList(0, index)
            val matched = (if (reply.dialog != 0L) prior.lastOrNull { it.dialog == reply.dialog && it.name == targetName } else null)
                ?: prior.lastOrNull { it.name == targetName }
            matched?.id?.takeIf { it != reply.id && !createsCycle(reply.id, it) }
        } else null
        val resolvedParent = explicitParent ?: inferredParent ?: root.id
        if (resolvedParent != root.id) {
            parentOf[reply.id] = resolvedParent
            parentNameById[reply.id] = byId[resolvedParent]?.name.orEmpty()
        }
        childrenByParent.getOrPut(resolvedParent) { mutableListOf() }.add(reply)
    }

    val raw = mutableListOf<Triple<Comment, Int, String?>>()
    val visited = HashSet<Long>()
    fun visit(parentId: Long, depth: Int) {
        childrenByParent[parentId].orEmpty().forEach { child ->
            if (!visited.add(child.id)) return@forEach
            raw += Triple(child, depth.coerceAtMost(maxDepth), parentNameById[child.id]?.takeIf { it.isNotBlank() })
            visit(child.id, depth + 1)
        }
    }
    visit(root.id, 0)
    replies.forEach { reply ->
        if (visited.add(reply.id)) {
            raw += Triple(reply, 0, parentNameById[reply.id]?.takeIf { it.isNotBlank() })
        }
    }

    return raw.mapIndexed { i, (comment, depth, parentName) ->
        val guides = List(depth) { col ->
            var continues = false
            for (j in i + 1 until raw.size) {
                val nextDepth = raw[j].second
                if (nextDepth < col) break
                if (nextDepth == col) {
                    continues = true
                    break
                }
            }
            continues
        }
        var hasNextSibling = false
        for (j in i + 1 until raw.size) {
            val nextDepth = raw[j].second
            if (nextDepth < depth) break
            if (nextDepth == depth) {
                hasNextSibling = true
                break
            }
        }
        val hasChild = i + 1 < raw.size && raw[i + 1].second > depth
        ThreadedReply(
            comment = comment,
            depth = depth,
            isLastSibling = !hasNextSibling,
            hasChild = hasChild,
            ancestorGuides = guides,
            parentName = parentName
        )
    }
}

class InlineRepliesStore(
    private val scope: CoroutineScope,
    private val fetch: suspend (rootId: Long, page: Int) -> CommentPage
) {
    private val states = mutableStateMapOf<Long, CommentsState>()
    private val expandedMap = mutableStateMapOf<Long, Boolean>()

    fun isExpanded(rootId: Long): Boolean = expandedMap[rootId] == true

    fun stateFor(rootId: Long): CommentsState? = states[rootId]

    fun toggle(root: Comment): Boolean {
        val next = !isExpanded(root.id)
        expandedMap[root.id] = next
        if (next) {
            val state = states.getOrPut(root.id) {
                CommentsState(scope) { page -> fetch(root.id, page) }
            }
            if (state.page == 0 && !state.loading) state.load(true)
        }
        return next
    }

    fun expandAndAddReply(root: Comment, reply: Comment) {
        expandedMap[root.id] = true
        val hadExistingReplies = root.replies > 0
        val state = states.getOrPut(root.id) {
            CommentsState(
                scope = scope,
                initial = if (!hadExistingReplies) CommentsSnapshot(more = false) else CommentsSnapshot()
            ) { page -> fetch(root.id, page) }
        }
        state.append(reply)
        if (hadExistingReplies && state.page == 0 && !state.loading) {
            state.load(true)
        }
    }

    fun clear() {
        states.values.forEach { it.pause() }
        states.clear()
        expandedMap.clear()
    }
}

@Composable fun rememberInlineReplies(api: BiliApi, aid: Long): InlineRepliesStore {
    val scope = rememberCoroutineScope()
    val store = remember(api, aid) {
        InlineRepliesStore(scope) { rootId, page -> api.comments(aid, page, rootId) }
    }
    DisposableEffect(store) { onDispose { store.clear() } }
    return store
}

@Composable fun rememberComments(api: BiliApi, aid: Long, root: Long? = null, enabled: Boolean = true, initial: CommentsSnapshot = CommentsSnapshot()): CommentsState {
    val scope = rememberCoroutineScope()
    val state = remember(api, aid, root) { CommentsState(scope, initial) { api.comments(aid, it, root) } }
    LaunchedEffect(state, enabled) { if (enabled && aid > 0 && state.page == 0) state.load(true) else if (!enabled) state.pause() }
    return state
}

@Composable fun AutoLoadComments(list: LazyListState, state: CommentsState) {
    LaunchedEffect(list, state) {
        snapshotFlow {
            val first = list.firstVisibleItemIndex
            val canForward = list.canScrollForward
            val scrolling = list.isScrollInProgress
            val itemCount = state.items.size
            val page = state.page
            val loading = state.loading
            val more = state.more
            val hasError = state.error != null
            @Suppress("UNUSED_EXPRESSION")
            first + itemCount + if (scrolling) 1 else 0
            val info = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { list.layoutInfo }
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = info.totalItemsCount
            val shouldLoad = !loading && page > 0 && more && !hasError &&
                total > 0 && last >= 0 && (last >= total - 4 || !canForward)
            if (shouldLoad) page to itemCount else null
        }.distinctUntilChanged().collect { trigger ->
            if (trigger != null) state.load()
        }
    }
}

fun LazyListScope.commentItems(
    state: CommentsState,
    showHeader: Boolean = true,
    inlineReplies: InlineRepliesStore? = null,
    onToggleReplies: ((Comment) -> Unit)? = null,
    onReply: ((ReplyTarget) -> Unit)? = null,
    activeReplyTargetId: Long? = null,
    onRefresh: (() -> Unit)? = null
) {
    if (showHeader) item("comments_header", contentType = "comments_header") {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp).testTag("comments_page_${state.page}_count_${state.items.size}_refresh_${state.refreshCount}"), verticalAlignment = Alignment.CenterVertically) {
            Text(if (isLiquidStyle()) "全部评论" else "评论 · ${state.count}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = { (onRefresh ?: { state.load(true) }).invoke() }, enabled = !state.loading) { SpinningRefreshIcon(state.loading, "刷新评论") }
        }
    }
    items(state.items, key = { "comment_${it.id}" }, contentType = { "comment" }) { value ->
        val expanded = inlineReplies?.isExpanded(value.id) == true
        val replyState = inlineReplies?.stateFor(value.id)
        val toggleAction: (() -> Unit)? = remember(value.id, value.replies, onToggleReplies, inlineReplies) {
            if (value.replies > 0 && (onToggleReplies != null || inlineReplies != null)) {
                {
                    if (onToggleReplies != null) onToggleReplies(value)
                    else inlineReplies?.toggle(value)
                }
            } else null
        }
        CommentThreadItem(
            root = value,
            expanded = expanded,
            replyState = replyState,
            onToggleReplies = toggleAction,
            onReply = onReply,
            activeReplyTargetId = activeReplyTargetId
        )
    }
    if (state.loading) item("comments_loading", contentType = "comments_loading") { LinearProgressIndicator(Modifier.fillMaxWidth().padding(20.dp)) }
    state.error?.let { error -> item("comments_error", contentType = "comments_error") { ErrorCard(error, { state.load(state.page == 0) }) } }
    if (!state.loading && state.error == null) item("comments_end", contentType = "comments_end") {
        Text(if (state.items.isEmpty()) "还没有评论" else if (!state.more) "已经到底了" else "继续向下查看评论", Modifier.fillMaxWidth().padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable private fun CommentThreadItem(
    root: Comment,
    expanded: Boolean,
    replyState: CommentsState?,
    onToggleReplies: (() -> Unit)?,
    onReply: ((ReplyTarget) -> Unit)? = null,
    activeReplyTargetId: Long? = null,
    modifier: Modifier = Modifier
) {
    val liquid = isLiquidStyle()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val view = androidx.compose.ui.platform.LocalView.current
    val maxCollapseBlurPx = with(density) { 10.dp.toPx() }
    // Lazily mount expand animation & AnimatedVisibility ONLY once a thread is actually expanded
    // (eliminates 1 LaunchedEffect + 1 Transition per scrolling collapsed comment row),
    // while initializing Animatable(0f) & MutableTransitionState(false) so the VERY FIRST expand plays full spring animation!
    var everExpanded by remember(root.id) { mutableStateOf(expanded) }
    if (expanded) everExpanded = true
    val expandAnim = if (everExpanded) {
        val anim = remember(root.id) { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(root.id, expanded) {
            anim.animateTo(
                targetValue = if (expanded) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 380f)
            )
        }
        anim
    } else null
    val expandProgressProvider: () -> Float = { expandAnim?.value ?: 0f }
    // Constant horizontal geometry (10dp outer + 10dp inner == 20dp) eliminates per-frame relayout
    // of the root comment and every nested reply row during expand/collapse!
    val outerHorizontal = 10.dp
    val innerHorizontal = 10.dp
    val targetBg = MaterialTheme.colorScheme.surfaceContainerLow
    val targetBorder = MaterialTheme.colorScheme.outlineVariant
    val replyToRoot: (() -> Unit)? = remember(root, onReply) {
        onReply?.let { cb -> { cb(ReplyTarget(root = root, target = root)) } }
    }

    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = outerHorizontal, vertical = 2.dp)
                .then(
                    if (everExpanded) {
                        Modifier
                            .graphicsLayer {
                                shape = RoundedCornerShape(22.dp)
                                clip = true
                            }
                            .drawBehind {
                                val p = expandProgressProvider().coerceIn(0f, 1f)
                                if (p > 0.01f) {
                                    val r = 22.dp.toPx()
                                    val cr = CornerRadius(r, r)
                                    drawRoundRect(
                                        color = targetBg.copy(alpha = targetBg.alpha * p),
                                        cornerRadius = cr
                                    )
                                    drawRoundRect(
                                        color = if (liquid) Color.White.copy(alpha = 0.14f * p) else targetBorder.copy(alpha = 0.28f * p),
                                        cornerRadius = cr,
                                        style = Stroke(width = 0.65.dp.toPx())
                                    )
                                }
                            }
                    } else Modifier
                )
        ) {
            CommentRow(
                comment = root,
                onReplies = onToggleReplies,
                onReply = replyToRoot,
                highlighted = activeReplyTargetId == root.id,
                showPreview = true,
                expanded = expanded,
                expandProgressProvider = expandProgressProvider,
                horizontalPadding = innerHorizontal
            )

            if (everExpanded) {
            val visibleState = remember(root.id) {
                androidx.compose.animation.core.MutableTransitionState(false)
            }
            visibleState.targetState = expanded
            AnimatedVisibility(
                visibleState = visibleState,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
                    expandFrom = Alignment.Top,
                    clip = false
                ) + fadeIn(tween(200, easing = FastOutSlowInEasing)),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = 0.96f, stiffness = 430f),
                    shrinkTowards = Alignment.Top,
                    clip = false
                ) + fadeOut(tween(180, easing = FastOutSlowInEasing))
            ) {
                val loadedReplies = replyState?.items.orEmpty()
                val rawReplies = remember(loadedReplies, root.preview) {
                    if (loadedReplies.isNotEmpty()) loadedReplies else root.preview
                }
                val threaded by produceState(
                    initialValue = remember(root.id) { buildReplyTree(root, root.preview, maxDepth = 3) },
                    key1 = root.id,
                    key2 = rawReplies
                ) {
                    value = if (rawReplies.size <= 6) {
                        buildReplyTree(root, rawReplies, maxDepth = 3)
                    } else {
                        withContext(Dispatchers.Default) {
                            buildReplyTree(root, rawReplies, maxDepth = 3)
                        }
                    }
                }
                // Progressive frame-sliced composition prevents main-thread jank when 20+ replies arrive at once:
                // renders the first 5 rows immediately (filling the viewport) then steps +5 per vsync frame.
                var renderedCount by remember(root.id) { mutableIntStateOf(5) }
                LaunchedEffect(root.id, threaded.size) {
                    val target = threaded.size
                    if (renderedCount > target) {
                        renderedCount = target.coerceAtLeast(5)
                    } else if (renderedCount < target) {
                        while (renderedCount < target) {
                            withFrameNanos { }
                            renderedCount = (renderedCount + 5).coerceAtMost(target)
                        }
                    }
                }
                val visibleCount = renderedCount.coerceAtMost(threaded.size)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .gpuBlur {
                            // Only blur during collapse (zero offscreen bitmap cost during expand!)
                            if (!expanded) {
                                val blurFactor = (1f - expandProgressProvider()).coerceIn(0f, 1f)
                                blurFactor * maxCollapseBlurPx
                            } else 0f
                        }
                        .padding(bottom = 10.dp)
                ) {
                    for (i in 0 until visibleCount) {
                        val item = threaded[i]
                        key(item.comment.id) {
                            val replyToChild: (() -> Unit)? = remember(root.id, item.comment.id, onReply) {
                                onReply?.let { cb -> { cb(ReplyTarget(root = root, target = item.comment)) } }
                            }
                            ThreadedReplyRow(
                                reply = item,
                                rootPaddingStart = innerHorizontal,
                                onReply = replyToChild,
                                highlighted = activeReplyTargetId == item.comment.id,
                                onCollapseThread = onToggleReplies
                            )
                        }
                    }
                    if (replyState?.loading == true) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = innerHorizontal + 36.dp, end = innerHorizontal, top = 8.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 1.8.dp)
                            Text("正在加载回复…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    replyState?.error?.let { err ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = innerHorizontal + 36.dp, end = innerHorizontal, top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            TextButton(onClick = { replyState.load(replyState.page == 0) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                                Text("重试", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    if (replyState != null && !replyState.loading && replyState.error == null && threaded.isEmpty()) {
                        Text(
                            "暂无更多回复",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = innerHorizontal + 36.dp, top = 6.dp, bottom = 4.dp)
                        )
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = innerHorizontal + 28.dp, end = innerHorizontal, top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (replyState != null && !replyState.loading && replyState.more) {
                            TextButton(
                                onClick = { replyState.load() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("展开更多回复", style = MaterialTheme.typography.labelMedium)
                            }
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }
                        if (onToggleReplies != null) {
                            val collapseInteraction = remember { MutableInteractionSource() }
                            val collapsePressed by collapseInteraction.collectIsPressedAsState()
                            Box(
                                modifier = Modifier
                                    .liquidGlassPressPhysics(
                                        pressed = collapsePressed,
                                        shape = CircleShape,
                                        expandScaleX = 1.07f,
                                        expandScaleY = 1.09f,
                                        glowStrength = 1.15f
                                    )
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f))
                                    .clickable(
                                        interactionSource = collapseInteraction,
                                        indication = null,
                                        onClick = {
                                            AppleHaptics.impact(view)
                                            onToggleReplies()
                                        }
                                    )
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text("收起回复", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    InterfaceIcon(Icons.Rounded.KeyboardArrowUp, "收起回复", Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            }
        }
        HorizontalDivider(
            modifier = Modifier
                .padding(start = 66.dp, end = 20.dp)
                .then(
                    if (everExpanded) {
                        Modifier.graphicsLayer {
                            alpha = (1f - expandProgressProvider()).coerceIn(0f, 1f)
                        }
                    } else Modifier
                ),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f)
        )
    }
}

@Composable private fun ThreadedReplyRow(
    reply: ThreadedReply,
    rootPaddingStart: Dp,
    onReply: (() -> Unit)? = null,
    highlighted: Boolean = false,
    onCollapseThread: (() -> Unit)?
) {
    val comment = reply.comment
    var viewing by remember(comment.id) { mutableIntStateOf(-1) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val rootSpineColor = primaryColor.copy(alpha = 0.36f)
    val branchColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f)
    val indentStep = 22.dp
    val avatarSize = 22.dp
    val topPadding = 8.dp
    val baseX = rootPaddingStart + 17.dp
    val avatarStart = baseX + indentStep * reply.depth + 11.dp
    val cleanedText = remember(comment.text, reply.parentName) {
        stripReplyPrefix(comment.text, reply.parentName)
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val strokeWidthPx = with(density) { 1.5.dp.toPx() }
    val branchStroke = remember(strokeWidthPx) { Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    val branchPath = remember { Path() }
    val view = androidx.compose.ui.platform.LocalView.current
    // Tapping a reply row toggles/collapses the reply thread; the explicit "回复" button opens the comment composer.
    val rowClick = onCollapseThread
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(
                if (rowClick != null) Modifier.clickable(
                    onClick = {
                        AppleHaptics.tick(view)
                        rowClick()
                    }
                ) else Modifier
            )
            .drawBehind {
                if (highlighted) {
                    val r = 14.dp.toPx()
                    drawRoundRect(
                        color = primaryColor.copy(alpha = 0.10f),
                        cornerRadius = CornerRadius(r, r)
                    )
                }
                val baseXPx = baseX.toPx()
                val stepPx = indentStep.toPx()
                val branchY = topPadding.toPx() + avatarSize.toPx() * 0.5f
                val curveR = 7.dp.toPx()
                val elbowEnd = 9.5.dp.toPx()

                // 1. Ancestor vertical pass-through guide lines
                reply.ancestorGuides.forEachIndexed { col, continues ->
                    if (continues) {
                        val x = baseXPx + col * stepPx
                        drawLine(
                            color = if (col == 0) rootSpineColor else branchColor,
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = strokeWidthPx,
                            cap = StrokeCap.Round
                        )
                    }
                }

                // 2. Curved Reddit-style L-branch into this reply's avatar (reuses cached Path & Stroke!)
                val ownX = baseXPx + reply.depth * stepPx
                val ownColor = if (reply.depth == 0) rootSpineColor else branchColor
                branchPath.reset()
                branchPath.moveTo(ownX, 0f)
                branchPath.lineTo(ownX, (branchY - curveR).coerceAtLeast(0f))
                branchPath.quadraticTo(ownX, branchY, ownX + curveR, branchY)
                branchPath.lineTo(ownX + elbowEnd, branchY)
                drawPath(path = branchPath, color = ownColor, style = branchStroke)

                // 3. Vertical continuation down to next sibling at same depth
                if (!reply.isLastSibling) {
                    drawLine(
                        color = ownColor,
                        start = Offset(ownX, (branchY - curveR).coerceAtLeast(0f)),
                        end = Offset(ownX, size.height),
                        strokeWidth = strokeWidthPx,
                        cap = StrokeCap.Round
                    )
                }

                // 4. Child spine starting cleanly below this reply's avatar center
                if (reply.hasChild) {
                    val childX = baseXPx + (reply.depth + 1) * stepPx
                    val childStartY = topPadding.toPx() + avatarSize.toPx() + 4.dp.toPx()
                    if (size.height > childStartY) {
                        drawLine(
                            color = branchColor,
                            start = Offset(childX, childStartY),
                            end = Offset(childX, size.height),
                            strokeWidth = strokeWidthPx,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
            .padding(start = avatarStart, end = rootPaddingStart, top = topPadding, bottom = 8.dp)
    ) {
        Row(Modifier.fillMaxWidth()) {
            val context = LocalContext.current
            val avatarRequest = remember(context, comment.avatar) {
                ImageRequest.Builder(context)
                    .data(biliThumbUrl(comment.avatar, 72, 72))
                    .size(72, 72)
                    .precision(coil.size.Precision.INEXACT)
                    .allowRgb565(true)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(avatarRequest, "回复者头像", Modifier.size(avatarSize).clip(CircleShape))
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        comment.name,
                        fontWeight = FontWeight.Medium,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!reply.parentName.isNullOrBlank()) {
                        Text(
                            "▸ ${reply.parentName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                CommentMessage(comment, textOverride = cleanedText, style = MaterialTheme.typography.bodySmall)
                CommentPictureGrid(comment.pictures, thumbSize = 68.dp) { viewing = it }
                Spacer(Modifier.height(4.dp))
                val metaText = remember(comment.time, comment.likes) { "${displayDate(comment.time)}  ·  ${count(comment.likes)} 赞" }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        metaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (onReply != null) {
                        Row(
                            Modifier
                                .clip(CircleShape)
                                .background(
                                    if (highlighted) primaryColor.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
                                )
                                .clickable(
                                    onClick = {
                                        AppleHaptics.tick(view)
                                        onReply()
                                    }
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                .testTag("reply_sub_button_${comment.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            InterfaceIcon(
                                Icons.Rounded.ChatBubbleOutline,
                                null,
                                Modifier.size(11.dp),
                                tint = if (highlighted) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "回复",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = if (highlighted) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
    if (viewing >= 0 && viewing < comment.pictures.size) CommentPictureViewer(comment.pictures, viewing) { viewing = -1 }
}
