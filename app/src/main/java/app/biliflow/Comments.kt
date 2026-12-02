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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.distinctUntilChanged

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
    private var job: Job? = null
    private var generation = 0
    fun snapshot() = CommentsSnapshot(items, page, count, more, refreshCount)
    fun pause() { job?.cancel(); ++generation; loading = false; refreshing = false }
    fun load(refresh: Boolean = false) {
        if (!refresh && (loading || !more)) return
        job?.cancel(); val version = ++generation
        loading = true; refreshing = refresh && page > 0; error = null
        val next = if (refresh) 1 else page + 1
        job = scope.launch {
            try {
                val result = fetch(next)
                if (version == generation) {
                    items = ((if (refresh) emptyList() else items) + result.items).distinctBy { it.id }
                    page = next; count = result.count; more = result.more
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
        snapshotFlow { Triple(list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1, list.layoutInfo.totalItemsCount, state.loading) }
            .distinctUntilChanged().collect { (last, total, loading) ->
                if (!loading && state.page > 0 && total > 0 && last >= total - 4 && state.error == null) state.load()
            }
    }
}

fun LazyListScope.commentItems(
    state: CommentsState,
    showHeader: Boolean = true,
    inlineReplies: InlineRepliesStore? = null,
    onToggleReplies: ((Comment) -> Unit)? = null,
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
            onToggleReplies = toggleAction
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
    modifier: Modifier = Modifier
) {
    val liquid = isLiquidStyle()
    val rawExpandProgress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
        label = "comment thread expand progress"
    )
    val expandProgress = rawExpandProgress.coerceIn(0f, 1f)
    // Keep outerMargin + innerPadding == 20.dp so root avatar & text never shift horizontally!
    val outerHorizontal = (10f * expandProgress).dp
    val innerHorizontal = (20f - 10f * expandProgress).dp
    val outerVertical = (6f * expandProgress).dp
    val cornerRadius = (22f * expandProgress).dp
    val targetBg = MaterialTheme.colorScheme.surfaceContainerLow
    val containerColor = targetBg.copy(alpha = targetBg.alpha * expandProgress)
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f * expandProgress)
    val shape = RoundedCornerShape(cornerRadius)

    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = outerHorizontal, vertical = outerVertical)
                .clip(shape)
                .background(containerColor, shape)
                .then(if (!liquid && expandProgress > 0.02f) Modifier.border(0.6.dp, borderColor, shape) else Modifier)
        ) {
            CommentRow(
                comment = root,
                onReplies = onToggleReplies,
                showPreview = true,
                expanded = expanded,
                expandProgress = expandProgress,
                horizontalPadding = innerHorizontal
            )

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 1f, stiffness = 360f),
                    expandFrom = Alignment.Top
                ) + fadeIn(tween(220, easing = FastOutSlowInEasing)),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = 1f, stiffness = 420f),
                    shrinkTowards = Alignment.Top
                ) + fadeOut(tween(170, easing = FastOutSlowInEasing))
            ) {
                val blurMod = if (liquid) Modifier else blurTransitionModifier(
                    maxBlur = 8.dp,
                    enterDurationMs = 250,
                    exitDurationMs = 170,
                    edgeTreatment = BlurredEdgeTreatment.Rectangle
                )
                val rawReplies = remember(replyState?.items, root.preview) {
                    val loaded = replyState?.items.orEmpty()
                    if (loaded.isNotEmpty()) loaded else root.preview
                }
                val threaded = remember(root.id, rawReplies) {
                    buildReplyTree(root, rawReplies, maxDepth = 3)
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .animateContentSize(spring(dampingRatio = 1f, stiffness = 360f))
                        .then(blurMod)
                        .padding(bottom = 10.dp)
                ) {
                    threaded.forEach { item ->
                        ThreadedReplyRow(
                            reply = item,
                            rootPaddingStart = innerHorizontal,
                            onCollapseThread = onToggleReplies
                        )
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
                            Surface(
                                onClick = onToggleReplies,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f)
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
        val dividerAlpha = 0.32f * (1f - expandProgress)
        if (dividerAlpha > 0.01f) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 66.dp, end = 20.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = dividerAlpha)
            )
        }
    }
}

@Composable private fun ThreadedReplyRow(
    reply: ThreadedReply,
    rootPaddingStart: Dp,
    onCollapseThread: (() -> Unit)?
) {
    val comment = reply.comment
    var viewing by remember(comment.id) { mutableIntStateOf(-1) }
    val rootSpineColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
    val branchColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f)
    val indentStep = 22.dp
    val avatarSize = 22.dp
    val topPadding = 8.dp
    val baseX = rootPaddingStart + 17.dp
    val avatarStart = baseX + indentStep * reply.depth + 11.dp
    val cleanedText = remember(comment.text, reply.parentName) {
        stripReplyPrefix(comment.text, reply.parentName)
    }

    Box(
        Modifier
            .fillMaxWidth()
            .then(if (onCollapseThread != null) Modifier.clickable(onClick = onCollapseThread) else Modifier)
            .drawBehind {
                val baseXPx = baseX.toPx()
                val stepPx = indentStep.toPx()
                val strokeWidth = 1.5.dp.toPx()
                val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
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
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round
                        )
                    }
                }

                // 2. Curved Reddit-style L-branch into this reply's avatar
                val ownX = baseXPx + reply.depth * stepPx
                val ownColor = if (reply.depth == 0) rootSpineColor else branchColor
                val path = Path().apply {
                    moveTo(ownX, 0f)
                    lineTo(ownX, (branchY - curveR).coerceAtLeast(0f))
                    quadraticTo(ownX, branchY, ownX + curveR, branchY)
                    lineTo(ownX + elbowEnd, branchY)
                }
                drawPath(path = path, color = ownColor, style = stroke)

                // 3. Vertical continuation down to next sibling at same depth
                if (!reply.isLastSibling) {
                    drawLine(
                        color = ownColor,
                        start = Offset(ownX, (branchY - curveR).coerceAtLeast(0f)),
                        end = Offset(ownX, size.height),
                        strokeWidth = strokeWidth,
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
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
            .padding(start = avatarStart, end = rootPaddingStart, top = topPadding, bottom = 8.dp)
    ) {
        Row(Modifier.fillMaxWidth()) {
            AsyncImage(comment.avatar, "回复者头像", Modifier.size(avatarSize).clip(CircleShape))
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
                Text(
                    metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                )
            }
        }
    }
    if (viewing >= 0 && viewing < comment.pictures.size) CommentPictureViewer(comment.pictures, viewing) { viewing = -1 }
}
