@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package app.biliflow

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import coil.request.ImageRequest
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable fun CoinDialog(engine: PlaybackController, aid: Long, api: BiliApi, dismiss: () -> Unit) {
    var amount by remember { mutableIntStateOf(1) }
    var alsoLike by remember { mutableStateOf(true) }
    val remaining = ((engine.detail?.coinLimit ?: 2) - engine.relation.coins).coerceAtLeast(0)
    AlertDialog(onDismissRequest = dismiss, title = { Text("给喜欢的内容投币") }, text = {
        Column {
            Text(if (remaining == 0) "此视频已达到投币上限" else "本次将使用账号中的硬币")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                (1..remaining).forEach { value -> FilterChip(selected = amount == value, onClick = { amount = value }, label = { Text("$value 枚") }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(alsoLike, { alsoLike = it }); Text("同时点赞") }
        }
    }, confirmButton = {
        TextButton(onClick = { engine.action({ it.copy(coins = it.coins + amount, liked = it.liked || alsoLike) }) { api.coin(aid, amount, alsoLike); dismiss() } }, enabled = remaining > 0 && !engine.actionBusy) { InterfaceLabel("确认投 $amount 枚") }
    }, dismissButton = { TextButton(onClick = dismiss) { Text("取消") } })
}

@Composable fun FavoriteSheet(api: BiliApi, accountId: Long, aid: Long, engine: PlaybackController, dismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var folders by remember { mutableStateOf<List<FavoriteFolder>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var before by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var create by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var generation by remember { mutableIntStateOf(0) }
    LaunchedEffect(aid, generation) {
        loading = true; error = null
        try { folders = api.favoriteFolders(accountId, aid); before = folders.filter { it.selected }.map { it.id }.toSet(); selected = before }
        catch (e: CancellationException) { throw e } catch (e: Exception) { error = networkMessage(e) }
        finally { loading = false }
    }
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = liquidSheetContainerColor(),
        scrimColor = liquidSheetScrimColor(),
        dragHandle = null
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * .85f)) {
        OolongSheetHeader(title = "收藏到账号收藏夹", onClose = dismiss) {
            TextButton(onClick = { create = true }) { InterfaceIcon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Text("新建") }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(20.dp))
        error?.let { ErrorCard(it, { generation++ }) }
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 380.dp)) {
            items(folders, key = { it.id }) { folder ->
                ListItem(headlineContent = { Text(folder.title) }, supportingContent = { Text("${folder.count} 个视频") },
                    trailingContent = { Checkbox(folder.id in selected, null) }, colors = ListItemDefaults.colors(containerColor = Color.Transparent), modifier = Modifier.clickable {
                        selected = if (folder.id in selected) selected - folder.id else selected + folder.id
                    })
            }
            if (!loading && folders.isEmpty() && error == null) item { Text("还没有收藏夹，点击右上角新建", Modifier.padding(24.dp)) }
        }
        Button(onClick = {
            if (before == selected) dismiss() else engine.action({ it.copy(favorite = selected.isNotEmpty()) }) { api.favorite(aid, before, selected); dismiss() }
        }, enabled = !loading && error == null && !engine.actionBusy, modifier = Modifier.fillMaxWidth().padding(20.dp)) { InterfaceLabel("保存到所选收藏夹") }
        }
    }
    if (create) AlertDialog(onDismissRequest = { create = false }, title = { Text("新建收藏夹") }, text = {
        OutlinedTextField(name, { name = it.take(20) }, singleLine = true, label = { Text("收藏夹名称") })
    }, confirmButton = { TextButton(onClick = {
        scope.launch {
            try { loading = true; api.createFolder(name); create = false; name = ""; generation++ }
            catch (e: CancellationException) { throw e } catch (e: Exception) { error = networkMessage(e); loading = false }
        }
    }, enabled = name.isNotBlank() && !loading) { Text("创建") } }, dismissButton = { TextButton(onClick = { create = false }) { Text("取消") } })
}

@Composable fun CommentMessage(comment: Comment, textOverride: String? = null, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium) {
    val body = textOverride ?: comment.text
    if (comment.emotes.isEmpty()) { Text(body, style = style); return }
    val context = LocalContext.current
    val value = remember(body, comment.emotes) {
        val keys = comment.emotes.keys.sortedByDescending { it.length }
        val pattern = Regex(keys.joinToString("|") { Regex.escape(it) })
        buildAnnotatedString {
            var cursor = 0
            pattern.findAll(body).forEach { match -> append(body.substring(cursor, match.range.first)); appendInlineContent(match.value, match.value); cursor = match.range.last + 1 }
            append(body.substring(cursor))
        }
    }
    val inline = remember(context, comment.emotes) {
        comment.emotes.mapValues { (_, url) ->
            val req = ImageRequest.Builder(context)
                .data(biliThumbUrl(url, 64, 64))
                .size(64, 64)
                .precision(coil.size.Precision.INEXACT)
                .allowRgb565(true)
                .crossfade(false)
                .build()
            InlineTextContent(Placeholder(22.sp, 22.sp, PlaceholderVerticalAlign.Center)) {
                AsyncImage(req, it, Modifier.fillMaxSize())
            }
        }
    }
    Text(value, inlineContent = inline, style = style)
}

@Composable fun CommentPictureGrid(pictures: List<CommentPicture>, thumbSize: Dp = 82.dp, onOpen: (Int) -> Unit) {
    if (pictures.isEmpty()) return
    val placeholderColor = MaterialTheme.colorScheme.surfaceVariant
    val placeholderPainter = remember(placeholderColor) { androidx.compose.ui.graphics.painter.ColorPainter(placeholderColor) }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        pictures.chunked(3).forEachIndexed { row, rowPics ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                rowPics.forEachIndexed { column, picture ->
                    val index = row * 3 + column
                    var loaded by remember(picture.url) { mutableStateOf(false) }
                    val context = LocalContext.current
                    val isGif = remember(picture.url) { isAnimatedGifUrl(picture.url) }
                    val thumbReq = remember(context, picture.url, isGif) {
                        ImageRequest.Builder(context)
                            .data(if (isGif) secureUrl(picture.url) else biliThumbUrl(picture.url, 320, 320))
                            .addHeader("Referer", "https://www.bilibili.com/")
                            .apply {
                                if (!isGif) {
                                    size(320, 320)
                                    precision(coil.size.Precision.INEXACT)
                                    allowRgb565(true)
                                }
                            }
                            .crossfade(false)
                            .build()
                    }
                    Box(
                        Modifier
                            .size(thumbSize)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpen(index) }
                    ) {
                        AsyncImage(
                            thumbReq,
                            "评论图片 ${index + 1}",
                            Modifier
                                .fillMaxSize()
                                .testTag(if (loaded) "comment_picture_loaded_$index" else "comment_picture_$index"),
                            placeholder = placeholderPainter,
                            error = placeholderPainter,
                            contentScale = ContentScale.Crop,
                            onSuccess = { loaded = true },
                            onError = { loaded = false }
                        )
                        if (isGif) {
                            Text(
                                "GIF",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .background(Color.Black.copy(alpha = 0.58f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable fun CommentRow(
    comment: Comment,
    onReplies: (() -> Unit)? = null,
    onReply: (() -> Unit)? = null,
    highlighted: Boolean = false,
    showPreview: Boolean = true,
    expanded: Boolean = false,
    expandProgress: Float = 0f,
    expandProgressProvider: (() -> Float)? = null,
    horizontalPadding: Dp = 20.dp
) {
    val liquid = isLiquidStyle()
    val view = androidx.compose.ui.platform.LocalView.current
    var viewing by remember(comment.id) { mutableIntStateOf(-1) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val toggleReplies = onReplies?.takeIf { comment.replies > 0 }
    // Tapping a root comment toggles its reply list when replies exist; the explicit "回复" button opens the composer.
    val rowTapAction = toggleReplies
    val metaText = remember(comment.time, comment.likes) { "${displayDate(comment.time)}  ·  ${count(comment.likes)} 赞" }
    // Zero idle coroutines / zero Modifier.composed / zero PointerEventPass.Initial interceptors per comment row!
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .then(
                if (rowTapAction != null) Modifier.clickable(
                    onClick = {
                        if (toggleReplies != null) AppleHaptics.impact(view) else AppleHaptics.tick(view)
                        rowTapAction()
                    }
                ) else Modifier
            )
            .then(
                if (highlighted || comment.replies > 0) {
                    Modifier.drawBehind {
                        if (highlighted) {
                            val r = 18.dp.toPx()
                            drawRoundRect(
                                color = primaryColor.copy(alpha = 0.10f),
                                cornerRadius = CornerRadius(r, r)
                            )
                        }
                        if (comment.replies > 0) {
                            val p = (expandProgressProvider?.invoke() ?: expandProgress).coerceIn(0f, 1f)
                            if (p > 0.02f) {
                                val x = horizontalPadding.toPx() + 17.dp.toPx()
                                val startY = 14.dp.toPx() + 34.dp.toPx() + 5.dp.toPx()
                                if (size.height > startY) {
                                    drawLine(
                                        color = primaryColor.copy(alpha = 0.34f * p),
                                        start = Offset(x, startY),
                                        end = Offset(x, size.height),
                                        strokeWidth = 1.6.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                    }
                } else Modifier
            )
            .padding(horizontal = horizontalPadding, vertical = 14.dp)
    ) {
        val context = LocalContext.current
        val avatarReq = remember(context, comment.avatar) {
            ImageRequest.Builder(context)
                .data(biliThumbUrl(comment.avatar, 96, 96))
                .size(96, 96)
                .precision(coil.size.Precision.INEXACT)
                .allowRgb565(true)
                .crossfade(false)
                .build()
        }
        AsyncImage(avatarReq, "评论者头像", Modifier.size(34.dp).clip(CircleShape))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    comment.name,
                    Modifier.weight(1f),
                    maxLines = if (toggleReplies != null) 1 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (liquid) FontWeight.SemiBold else FontWeight.Medium,
                    style = if (liquid) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,
                    color = if (liquid) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (toggleReplies != null) {
                    val replyTint = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(
                                if (expanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                            )
                            .clickable(
                                role = Role.Button,
                                onClick = {
                                    AppleHaptics.impact(view)
                                    toggleReplies()
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            if (expanded) "收起 ${comment.replies} 条回复" else "${comment.replies} 条回复",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = replyTint
                        )
                        InterfaceIcon(
                            Icons.Rounded.KeyboardArrowDown,
                            if (expanded) "收起回复" else "展开回复",
                            Modifier.size(15.dp).graphicsLayer {
                                rotationZ = 180f * (expandProgressProvider?.invoke() ?: expandProgress).coerceIn(0f, 1f)
                            },
                            tint = replyTint
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            CommentMessage(comment)
            CommentPictureGrid(comment.pictures) { viewing = it }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (onReply != null) {
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(
                                if (highlighted) primaryColor.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                            )
                            .clickable(
                                role = Role.Button,
                                onClick = {
                                    AppleHaptics.tick(view)
                                    onReply()
                                }
                            )
                            .padding(horizontal = 9.dp, vertical = 3.5.dp)
                            .testTag("reply_root_button_${comment.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        InterfaceIcon(
                            Icons.Rounded.ChatBubbleOutline,
                            null,
                            Modifier.size(12.dp),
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
            if (showPreview && comment.preview.isNotEmpty()) {
                var everToggled by remember(comment.id) { mutableStateOf(expanded) }
                if (expanded) everToggled = true
                if (!everToggled) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.75f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        comment.preview.take(2).forEach { preview ->
                            Text(
                                remember(preview.id, preview.name, preview.text) { "${preview.name}：${preview.text}" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    val previewState = remember(comment.id) {
                        androidx.compose.animation.core.MutableTransitionState(true)
                    }
                    previewState.targetState = !expanded
                    AnimatedVisibility(
                        visibleState = previewState,
                        enter = expandVertically(spring(dampingRatio = 1f, stiffness = 380f)) + fadeIn(tween(180)),
                        exit = shrinkVertically(spring(dampingRatio = 1f, stiffness = 420f)) + fadeOut(tween(130))
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.75f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            comment.preview.take(2).forEach { preview ->
                                Text(
                                    remember(preview.id, preview.name, preview.text) { "${preview.name}：${preview.text}" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (viewing >= 0 && viewing < comment.pictures.size) CommentPictureViewer(comment.pictures, viewing) { viewing = -1 }
}

private suspend fun saveCommentImageToGallery(context: Context, rawUrl: String): Result<String> =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val url = secureUrl(rawUrl)
            val client = okhttp3.OkHttpClient()
            val req = okhttp3.Request.Builder()
                .url(url)
                .header("Referer", "https://www.bilibili.com/")
                .header("User-Agent", BiliApi.UA)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("下载失败（HTTP ${resp.code}）")
                val bytes = resp.body?.bytes() ?: error("图片内容为空")
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val (mime, ext) = when {
                    contentType.contains("gif") || isAnimatedGifUrl(url) -> "image/gif" to "gif"
                    contentType.contains("png") || url.substringBefore('?').endsWith(".png", true) -> "image/png" to "png"
                    contentType.contains("webp") || url.substringBefore('?').endsWith(".webp", true) -> "image/webp" to "webp"
                    else -> "image/jpeg" to "jpg"
                }
                val fileName = "BiliFlow_${System.currentTimeMillis()}.$ext"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, mime)
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/BiliFlow")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("无法创建相册文件")
                    try {
                        resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("无法写入相册文件")
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                    } catch (e: Exception) {
                        resolver.delete(uri, null, null)
                        throw e
                    }
                    "已保存到相册 Pictures/BiliFlow"
                } else {
                    val dir = java.io.File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "BiliFlow")
                    dir.mkdirs()
                    val out = java.io.File(dir, fileName)
                    out.writeBytes(bytes)
                    "已保存到 ${out.name}"
                }
            }
        }
    }

@Composable fun CommentPictureViewer(pictures: List<CommentPicture>, initial: Int, close: () -> Unit) {
    val context = LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val pager = rememberPagerState(initialPage = initial, pageCount = { pictures.size })
    val scope = rememberCoroutineScope()
    val enter = remember { Animatable(0f) }
    val dismissDragY = remember { Animatable(0f) }
    var dismissing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saveNotice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(210, easing = FastOutSlowInEasing)) }
    LaunchedEffect(saveNotice) {
        if (saveNotice != null) {
            kotlinx.coroutines.delay(2200)
            saveNotice = null
        }
    }
    val dismissThresholdPx = with(density) { 110.dp.toPx() }
    val dragProgress = (kotlin.math.abs(dismissDragY.value) / (dismissThresholdPx * 3.2f)).coerceIn(0f, 1f)
    val bgAlpha = (enter.value * (1f - dragProgress * 0.85f)).coerceIn(0f, 1f)
    val chromeAlpha = (enter.value * (1f - dragProgress * 2.8f)).coerceIn(0f, 1f)
    val dragScale = (1f - dragProgress * 0.24f).coerceIn(0.72f, 1f)

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = bgAlpha)).testTag("comment_picture_viewer")) {
            HorizontalPager(
                state = pager,
                userScrollEnabled = !dismissing && kotlin.math.abs(dismissDragY.value) < 6f,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    alpha = enter.value
                    val s = (0.92f + 0.08f * enter.value) * dragScale
                    scaleX = s
                    scaleY = s
                    translationY = dismissDragY.value
                }
            ) { page ->
                var zoom by remember(page) { mutableFloatStateOf(1f) }
                var pan by remember(page) { mutableStateOf(Offset.Zero) }
                LaunchedEffect(pager.currentPage) { if (pager.currentPage != page) { zoom = 1f; pan = Offset.Zero } }
                val transform = rememberTransformableState { scale, delta, _ ->
                    zoom = (zoom * scale).coerceIn(1f, 8f)
                    pan = if (zoom > 1f) pan + delta else Offset.Zero
                }
                val verticalDismissState = rememberDraggableState { dy ->
                    if (!dismissing && zoom <= 1.02f) {
                        scope.launch { dismissDragY.snapTo(dismissDragY.value + dy) }
                    }
                }
                val fullReq = remember(context, pictures[page].url) {
                    ImageRequest.Builder(context)
                        .data(secureUrl(pictures[page].url))
                        .addHeader("Referer", "https://www.bilibili.com/")
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    fullReq,
                    "评论原图 ${page + 1}",
                    Modifier
                        .fillMaxSize()
                        .draggable(
                            state = verticalDismissState,
                            orientation = Orientation.Vertical,
                            enabled = !dismissing && zoom <= 1.02f,
                            onDragStopped = { velocity ->
                                if (dismissing) return@draggable
                                val curY = dismissDragY.value
                                if (kotlin.math.abs(curY) > dismissThresholdPx || kotlin.math.abs(velocity) > 900f) {
                                    dismissing = true
                                    val dir = if (curY != 0f) kotlin.math.sign(curY) else kotlin.math.sign(velocity).takeIf { it != 0f } ?: 1f
                                    scope.launch {
                                        launch { dismissDragY.animateTo(dir * 920f, tween(170, easing = FastOutSlowInEasing)) }
                                        enter.animateTo(0f, tween(160, easing = FastOutSlowInEasing))
                                        close()
                                    }
                                } else {
                                    scope.launch {
                                        dismissDragY.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 460f))
                                    }
                                }
                            }
                        )
                        .pointerInput(page) {
                            detectTapGestures(onDoubleTap = {
                                val startZoom = zoom
                                val targetZoom = if (zoom > 1.2f) 1f else 2.5f
                                val startPan = pan
                                scope.launch {
                                    animate(0f, 1f, animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)) { t, _ ->
                                        zoom = startZoom + (targetZoom - startZoom) * t
                                        if (targetZoom == 1f) pan = startPan * (1f - t)
                                    }
                                }
                            })
                        }
                        .transformable(state = transform, canPan = { zoom > 1f })
                        .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y },
                    contentScale = ContentScale.Fit
                )
            }
            AnimatedVisibility(visible = pager.currentPage > 0 && chromeAlpha > 0.1f, enter = fadeIn(tween(150)), exit = fadeOut(tween(150)), modifier = Modifier.align(Alignment.CenterStart)) {
                IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }) {
                    InterfaceIcon(Icons.AutoMirrored.Rounded.ArrowBack, "上一张评论图片", tint = Color.White)
                }
            }
            AnimatedVisibility(visible = pager.currentPage < pictures.lastIndex && chromeAlpha > 0.1f, enter = fadeIn(tween(150)), exit = fadeOut(tween(150)), modifier = Modifier.align(Alignment.CenterEnd)) {
                IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) {
                    InterfaceIcon(Icons.AutoMirrored.Rounded.ArrowForward, "下一张评论图片", tint = Color.White)
                }
            }
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp).graphicsLayer { alpha = chromeAlpha }
            ) {
                Text("${pager.currentPage + 1} / ${pictures.size}", color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
            }
            IconButton(
                onClick = close,
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(end = 6.dp, top = 4.dp).graphicsLayer { alpha = chromeAlpha }
            ) { InterfaceIcon(Icons.Rounded.Close, "关闭评论图片", tint = Color.White) }
            // Bottom-right download button for saving the current comment picture / GIF to gallery
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.16f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 20.dp, bottom = 22.dp)
                    .graphicsLayer { alpha = chromeAlpha }
            ) {
                IconButton(
                    enabled = !saving,
                    onClick = {
                        val currentUrl = pictures.getOrNull(pager.currentPage)?.url ?: return@IconButton
                        saving = true
                        scope.launch {
                            val result = saveCommentImageToGallery(context, currentUrl)
                            saving = false
                            saveNotice = result.getOrElse { it.message ?: "保存失败" }
                        }
                    },
                    modifier = Modifier.testTag("download_comment_picture")
                ) {
                    if (saving) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        InterfaceIcon(Icons.Rounded.Download, "保存评论图片", tint = Color.White)
                    }
                }
            }
            AnimatedVisibility(
                visible = saveNotice != null,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.72f)
                ) {
                    Text(
                        saveNotice.orEmpty(),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
