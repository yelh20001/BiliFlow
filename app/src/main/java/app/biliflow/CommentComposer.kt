@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package app.biliflow

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val quickBiliEmotes = listOf(
    "[doge]", "[笑哭]", "[支持]", "[点赞]", "[打call]",
    "[妙啊]", "[滑稽]", "[吃瓜]", "[星星眼]", "[委屈]", "[思考]", "[OK]"
)

@Immutable
data class MentionQuery(val startIndex: Int, val endIndex: Int, val query: String)

fun findActiveMentionQuery(text: String, cursor: Int): MentionQuery? {
    val end = cursor.coerceIn(0, text.length)
    var i = end - 1
    while (i >= 0) {
        val ch = text[i]
        if (ch == '@') {
            val query = text.substring(i + 1, end)
            if (query.length > 24) return null
            return MentionQuery(startIndex = i, endIndex = end, query = query)
        }
        if (ch.isWhitespace() || ch == ':' || ch == '：') return null
        if (end - i > 25) return null
        i--
    }
    return null
}

fun applyMentionSelection(text: String, query: MentionQuery, name: String): Pair<String, Int> {
    val start = query.startIndex.coerceIn(0, text.length)
    val end = query.endIndex.coerceIn(start, text.length)
    val inserted = "@${name.trim()} "
    val updated = buildString {
        append(text.substring(0, start))
        append(inserted)
        append(text.substring(end))
    }.take(1000)
    val nextCursor = (start + inserted.length).coerceAtMost(updated.length)
    return updated to nextCursor
}

fun mergeMentionCandidates(
    recent: List<MentionCandidate>,
    friends: List<MentionCandidate>,
    followed: List<FollowedAuthor>,
    videoAuthor: MentionCandidate?,
    commenters: List<Comment>,
    query: String,
    limit: Int = 20
): List<MentionCandidate> {
    val needle = query.trim().lowercase()
    val seen = LinkedHashSet<String>()
    val result = ArrayList<MentionCandidate>(limit)
    fun offer(candidate: MentionCandidate?) {
        if (candidate == null || result.size >= limit) return
        val name = candidate.name.trim()
        if (name.isBlank()) return
        val key = name.lowercase()
        if (needle.isNotEmpty() && !key.contains(needle)) return
        if (seen.add(key)) result.add(candidate.copy(name = name))
    }
    recent.forEach(::offer)
    friends.forEach(::offer)
    offer(videoAuthor)
    followed.forEach { offer(MentionCandidate(it.id, it.name, it.avatar, "关注")) }
    commenters.forEach { c ->
        offer(MentionCandidate(c.id, c.name, c.avatar, "评论区"))
        c.preview.forEach { p -> offer(MentionCandidate(p.id, p.name, p.avatar, "评论区")) }
    }
    return result
}

/**
 * iOS 27 Liquid Glass floating comment & reply composer.
 *
 * Continuously morphs a single real-time Haze + AGSL optical refraction glass surface between:
 * - Collapsed floating bottom capsule (subtle scroll compaction, touch deform, live backdrop bending)
 * - Expanded floating glass composer card above the IME keyboard (spring-driven physical layout morph,
 *   dynamic bezel refraction surge, specular sheen pulse, GPU blur-dissolve content crossfade,
 *   animated reply-target banner, quick-emote drawer, and morphing Send pill).
 */
@Composable
fun LiquidCommentComposerOverlay(
    haze: HazeState,
    tabPresence: () -> Float,
    compactProgress: () -> Float,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    replyTarget: ReplyTarget?,
    onClearReplyTarget: () -> Unit,
    text: String,
    onTextChange: (String) -> Unit,
    submitting: Boolean,
    error: String?,
    onDismissError: () -> Unit,
    account: Account?,
    onRequireLogin: () -> Unit,
    onSubmit: () -> Unit,
    recentMentions: List<MentionCandidate> = emptyList(),
    friendMentions: List<MentionCandidate> = emptyList(),
    followedAuthors: List<FollowedAuthor> = emptyList(),
    videoAuthor: MentionCandidate? = null,
    commenters: List<Comment> = emptyList(),
    onMentionSelected: (MentionCandidate) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val liquid = isLiquidStyle()
    val apple = LocalAppleColors.current
    val config = LocalGlassConfig.current
    val edgeConfig = LocalEdgeHighlightConfig.current
    val dark = isDarkSurface()
    val density = LocalDensity.current
    val view = LocalView.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    // Continuous iOS 27 spring morph: 0f = floating capsule, 1f = expanded glass card
    val morphAnim = remember { Animatable(if (expanded) 1f else 0f) }
    LaunchedEffect(expanded) {
        if (expanded) {
            morphAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = 340f,
                    visibilityThreshold = 0.0005f
                )
            )
        } else {
            morphAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = 460f,
                    visibilityThreshold = 0.0005f
                )
            )
        }
    }

    var emotesOpen by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (!expanded) {
            emotesOpen = false
            keyboard?.hide()
            focusManager.clearFocus()
        } else {
            // Let the first frames of the 120Hz liquid spring expand smoothly before IME rises
            delay(70L)
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }

    // Safely keep TextFieldValue synced with external text resets without mutating state in composition
    var fieldValue by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    LaunchedEffect(text) {
        if (fieldValue.text != text) {
            fieldValue = TextFieldValue(text, TextRange(text.length))
        }
    }

    // Mount gate driven by derivedStateOf so HorizontalPager swipes never recompose the composer per frame
    val currentTabPresence by rememberUpdatedState(tabPresence)
    val currentCompactProgress by rememberUpdatedState(compactProgress)
    val shouldMount by remember(expanded) {
        derivedStateOf { expanded || morphAnim.value > 0.005f || currentTabPresence() > 0.005f }
    }
    if (!shouldMount) return

    val rawMorph = morphAnim.value
    val p = rawMorph.coerceIn(0f, 1f)
    val transitionEnergy = sin(p * PI).toFloat().coerceIn(0f, 1f)
    val maxBlurPx = with(density) { 6.5.dp.toPx() }
    val pillTouch = rememberLiquidTouchState()
    val pillTouchAlpha by animateFloatAsState(
        targetValue = if (pillTouch.pressed && !expanded) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
        label = "comment pill touch alpha"
    )
    val pillInteraction = remember { MutableInteractionSource() }

    val activeMention = remember(expanded, fieldValue.text, fieldValue.selection.end) {
        if (!expanded) null else findActiveMentionQuery(fieldValue.text, fieldValue.selection.end)
    }
    val mentionCandidates = remember(activeMention?.query, recentMentions, friendMentions, followedAuthors, videoAuthor, commenters) {
        if (activeMention == null) emptyList()
        else mergeMentionCandidates(
            recent = recentMentions,
            friends = friendMentions,
            followed = followedAuthors,
            videoAuthor = videoAuthor,
            commenters = commenters,
            query = activeMention.query
        )
    }

    Box(modifier.fillMaxSize()) {
        // Breathy translucent depth scrim while expanded; tapping outside smoothly collapses back to pill
        if (p > 0.01f || expanded) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = (if (dark) 0.42f else 0.17f) * p))
                    .then(
                        if (expanded) Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!submitting) {
                                AppleHaptics.tick(view)
                                onExpandedChange(false)
                            }
                        } else Modifier
                    )
            )
        }

        // Unified continuously-morphing Liquid Glass container
        val horizontalInset = (16f - 6f * p).coerceAtLeast(10f).dp
        val bottomSpacing = (10f + 2f * p).dp
        val cornerRadiusDp = (25f + 2f * p).dp
        val containerShape = RoundedCornerShape(cornerRadiusDp)
        val bezelWidthDp = (20f + 2f * transitionEnergy).dp
        val displacementDp = (28f + 3.5f * transitionEnergy).dp
        val shadowElev = (8f + 12f * p).dp

        val wf = config.pillWidthScale.coerceIn(0.74f, 1.05f)
        val widthFraction = (wf + (1f - wf) * p).coerceIn(0.76f, 1f)
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(widthFraction)
                .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility.union(WindowInsets.ime))
                .padding(horizontal = horizontalInset, vertical = bottomSpacing)
                // NEVER apply scaleX/scaleY on an ancestor of hazeEffect — only alpha + translationY!
                .graphicsLayer {
                    val eff = maxOf(currentTabPresence().coerceIn(0f, 1f), p)
                    alpha = eff
                    translationY = (1f - eff) * with(density) { 26.dp.toPx() }
                }
                .then(
                    if (!expanded) {
                        Modifier
                            .liquidGlassTouchFlash(
                                pressed = pillTouch.pressed,
                                shape = containerShape,
                                glowStrength = 1.15f
                            )
                            .clickable(
                                interactionSource = pillInteraction,
                                indication = null,
                                role = Role.Button
                            ) {
                                if (account == null) {
                                    AppleHaptics.tick(view)
                                    onRequireLogin()
                                } else {
                                    AppleHaptics.impact(view)
                                    onExpandedChange(true)
                                }
                            }
                    } else {
                        // Intercept taps inside card so scrim doesn't dismiss it
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                    }
                )
                .testTag(if (expanded) "comment_composer_expanded" else "comment_composer_collapsed")
        ) {
            val pillScaleX: () -> Float = { 1f - 0.14f * (currentCompactProgress().coerceIn(0f, 1f) * (1f - p)) }
            val pillScaleY: () -> Float = { 1f - 0.10f * (currentCompactProgress().coerceIn(0f, 1f) * (1f - p)) }
            MorphingLiquidGlassSurface(
                rawMorph = rawMorph,
                scaleX = pillScaleX,
                scaleY = pillScaleY,
                containerShape = containerShape,
                shadowElevation = if (expanded || p > 0.02f) shadowElev else 0.dp,
                backdrop = {
                    // Exact Home top/bottom bar crystal Liquid Glass recipe — fixed-size Haze + GPU lensScale!
                    val playerBackdrop = LocalPlayerBackdrop.current
                    val backdropWindowRect = remember { arrayOf(Rect.Zero) }
                    val rimTopAlpha = (if (dark) 0.28f else 0.72f) + 0.16f * transitionEnergy
                    val rimMidAlpha = (if (dark) 0.08f else 0.22f) + 0.06f * transitionEnergy
                    val rimBotAlpha = (if (dark) 0.14f else 0.36f) + 0.08f * transitionEnergy
                    val rimBrush = remember(dark, rimTopAlpha, rimMidAlpha, rimBotAlpha) {
                        Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = rimTopAlpha.coerceAtMost(0.95f)),
                            0.45f to Color.White.copy(alpha = rimMidAlpha.coerceAtMost(0.65f)),
                            1.0f to Color.White.copy(alpha = rimBotAlpha.coerceAtMost(0.75f))
                        )
                    }
                    val rimStrokePx = with(density) { (0.85f + 0.45f * transitionEnergy).dp.toPx() }
                    val rimStroke = remember(rimStrokePx) { Stroke(width = rimStrokePx) }
                    val expandedTintAlpha = (if (dark) 0.24f else 0.22f) * p
                    val baseTintAlpha = (1f - config.transparency).coerceIn(0.04f, 0.80f)
                    val blurPx = with(density) { config.blurDp.coerceIn(0f, 48f).dp.toPx() }
                    val surfaceColor = MaterialTheme.colorScheme.surface
                    Box(
                        Modifier
                            .fillMaxSize()
                            .then(
                                if (playerBackdrop != null && (expanded || p > 0.02f)) {
                                    Modifier.onGloballyPositioned { coords ->
                                        if (coords.isAttached) {
                                            backdropWindowRect[0] = Rect(
                                                coords.localToWindow(Offset.Zero),
                                                coords.localToWindow(Offset(coords.size.width.toFloat(), coords.size.height.toFloat()))
                                            )
                                        }
                                    }
                                } else Modifier
                            )
                            .then(
                                if (liquid) {
                                    Modifier.liquidOpticalRefraction(
                                        cornerRadius = cornerRadiusDp,
                                        config = config,
                                        clipShape = containerShape,
                                        touchPos = pillTouch.position,
                                        touchAlpha = pillTouchAlpha,
                                        rippleProgress = pillTouch.rippleProgress,
                                        bezelWidth = bezelWidthDp,
                                        maxDisplacement = displacementDp,
                                        lensScaleX = pillScaleX,
                                        lensScaleY = pillScaleY
                                    )
                                } else {
                                    Modifier.clip(containerShape)
                                }
                            )
                            .drawWithContent {
                                drawContent()
                                if (edgeConfig.glassRim) {
                                    val r = cornerRadiusDp.toPx()
                                    drawRoundRect(
                                        brush = rimBrush,
                                        cornerRadius = CornerRadius(r, r),
                                        style = rimStroke
                                    )
                                }
                                if (transitionEnergy > 0.02f) {
                                    val sweepY = size.height * (1f - p)
                                    drawRoundRect(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                Color.White.copy(alpha = (if (dark) 0.16f else 0.28f) * transitionEnergy),
                                                Color.Transparent
                                            ),
                                            center = Offset(size.width * 0.5f, sweepY),
                                            radius = size.maxDimension * 0.72f
                                        ),
                                        cornerRadius = CornerRadius(cornerRadiusDp.toPx(), cornerRadiusDp.toPx())
                                    )
                                }
                            }
                    ) {
                        // Layer 1: Haze backdrop for the comments region
                        Box(
                            Modifier
                                .matchParentSize()
                                .reliableLiquidHazeEffect(
                                    haze = haze,
                                    style = if (liquid) liquidGlassStyle(config) else glassStyle(),
                                    inputScale = if (liquid) glassHazeInputScale(config.blurDp) else HazeInputScale.Fixed(0.38f)
                                )
                        )
                        // Layer 2: Live playing video + danmaku backdrop wherever the composer overlaps the video player
                        // (prevents skipping the video and showing hidden comments underneath the player!)
                        if (playerBackdrop != null && (expanded || p > 0.02f)) {
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .drawWithContent {
                                        val myWin = backdropWindowRect[0]
                                        val playerWin = playerBackdrop.playerWindowBounds
                                        if (myWin.width > 1f && myWin.height > 1f && playerWin.width > 1f && playerWin.height > 1f) {
                                            val sx = size.width / myWin.width
                                            val sy = size.height / myWin.height
                                            val leftL = ((playerWin.left - myWin.left) * sx).coerceIn(0f, size.width)
                                            val topL = ((playerWin.top - myWin.top) * sy).coerceIn(0f, size.height)
                                            val rightL = ((playerWin.right - myWin.left) * sx).coerceIn(0f, size.width)
                                            val bottomL = ((playerWin.bottom - myWin.top) * sy).coerceIn(0f, size.height)
                                            if (rightL > leftL + 0.5f && bottomL > topL + 0.5f) {
                                                clipRect(left = leftL, top = topL, right = rightL, bottom = bottomL) {
                                                    this@drawWithContent.drawContent()
                                                    drawRect(surfaceColor.copy(alpha = if (liquid) baseTintAlpha else 0.82f))
                                                }
                                            }
                                        }
                                    }
                            ) {
                                Box(
                                    Modifier
                                        .matchParentSize()
                                        .gpuBlur { blurPx }
                                        .drawBehind {
                                            val myWin = backdropWindowRect[0]
                                            val playerWin = playerBackdrop.playerWindowBounds
                                            if (myWin.width > 1f && myWin.height > 1f && playerWin.width > 1f && playerWin.height > 1f) {
                                                drawRect(Color(0xFF0E1015))
                                                val frame = playerBackdrop.frame
                                                val img = frame?.image
                                                val surf = frame?.bounds ?: Rect.Zero
                                                if (img != null && surf.width > 1f && surf.height > 1f) {
                                                    val sx = size.width / myWin.width
                                                    val sy = size.height / myWin.height
                                                    withTransform({
                                                        translate((surf.left - myWin.left) * sx, (surf.top - myWin.top) * sy)
                                                        scale(surf.width * sx / img.width, surf.height * sy / img.height, Offset.Zero)
                                                    }) {
                                                        drawImage(image = img, filterQuality = FilterQuality.Medium)
                                                    }
                                                }
                                            }
                                        }
                                )
                            }
                        }
                        // Layer 3: Subtle uniform expanded readability tint across both regions
                        if (!liquid) {
                            Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)))
                        } else if (expandedTintAlpha > 0.01f) {
                            Box(Modifier.matchParentSize().background(surfaceColor.copy(alpha = expandedTintAlpha)))
                        }
                    }
                },
                collapsedContent = {
                    val collapsedHeight = 50.dp
                    val collapsedAlpha = (1f - p * 2.5f).coerceIn(0f, 1f)
                    val collapsedBlur = (p * 2.3f).coerceIn(0f, 1f) * maxBlurPx
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(collapsedHeight)
                            .padding(start = 10.dp, end = 8.dp)
                            .graphicsLayer {
                                alpha = collapsedAlpha
                                translationY = -with(density) { (6.dp * p).toPx() }
                            }
                            .gpuBlur { if (p > 0.01f && p < 0.65f) collapsedBlur else 0f }
                            .then(if (expanded) Modifier.clearAndSetSemantics { } else Modifier),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (account != null && account.avatar.isNotBlank()) {
                            AsyncImage(
                                model = account.avatar,
                                contentDescription = "当前账号头像",
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Box(
                                Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.22f else 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                InterfaceIcon(
                                    imageVector = if (account == null) Icons.Rounded.Lock else Icons.Rounded.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        val placeholder = when {
                            account == null -> "登录后发表评论…"
                            text.isNotBlank() -> "草稿：$text"
                            replyTarget != null -> "回复 @${replyTarget.targetName}…"
                            else -> "发一条友善的评论…"
                        }
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (text.isNotBlank() && account != null) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    if (text.isNotBlank() && account != null) MaterialTheme.colorScheme.primary
                                    else apple.secondarySystemFill
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            InterfaceIcon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = "写评论",
                                modifier = Modifier.size(18.dp),
                                tint = if (text.isNotBlank() && account != null) Color.White
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                expandedContent = {
                    val contentReveal = ((p - 0.14f) / 0.86f).coerceIn(0f, 1f)
                    val contentBlur = (1f - ((p - 0.08f) / 0.92f).coerceIn(0f, 1f)) * maxBlurPx
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .graphicsLayer {
                                alpha = contentReveal
                                translationY = with(density) { (10.dp * (1f - p)).toPx() }
                            }
                            .gpuBlur { if (p > 0.02f && p < 0.98f) contentBlur else 0f }
                            .then(if (!expanded) Modifier.clearAndSetSemantics { } else Modifier),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Reply target inner liquid glass capsule (smoothly morphs in/out)
                        AnimatedVisibility(
                            visible = replyTarget != null,
                            enter = expandVertically(
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
                                expandFrom = Alignment.Top
                            ) + fadeIn(tween(180)),
                            exit = shrinkVertically(
                                animationSpec = spring(dampingRatio = 0.92f, stiffness = 440f),
                                shrinkTowards = Alignment.Top
                            ) + fadeOut(tween(130))
                        ) {
                            val currentTarget = replyTarget
                            if (currentTarget != null) {
                                val clearInteraction = remember { MutableInteractionSource() }
                                val clearPressed by clearInteraction.collectIsPressedAsState()
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .then(blurTransitionModifier(maxBlur = 5.dp, enterDurationMs = 190, exitDurationMs = 130))
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.16f else 0.10f))
                                        .subtleWhiteEdge(RoundedCornerShape(16.dp))
                                        .padding(start = 11.dp, end = 6.dp, top = 7.dp, bottom = 7.dp)
                                        .testTag("comment_reply_target_banner"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    InterfaceIcon(
                                        Icons.AutoMirrored.Rounded.Reply,
                                        null,
                                        Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "回复 @${currentTarget.targetName}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (currentTarget.previewText.isNotBlank()) {
                                            Text(
                                                text = currentTarget.previewText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Box(
                                        Modifier
                                            .size(26.dp)
                                            .liquidGlassPressPhysics(
                                                pressed = clearPressed,
                                                shape = CircleShape,
                                                expandScaleX = 1.12f,
                                                expandScaleY = 1.12f
                                            )
                                            .clip(CircleShape)
                                            .background(apple.secondarySystemFill)
                                            .clickable(
                                                interactionSource = clearInteraction,
                                                indication = null,
                                                role = Role.Button
                                            ) {
                                                AppleHaptics.tick(view)
                                                onClearReplyTarget()
                                            }
                                            .testTag("comment_clear_reply_target"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        InterfaceIcon(
                                            Icons.Rounded.Close,
                                            "取消回复目标",
                                            Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        // Inline error capsule (preserves draft text for immediate retry)
                        AnimatedVisibility(
                            visible = !error.isNullOrBlank(),
                            enter = expandVertically(spring(dampingRatio = 0.82f, stiffness = 420f)) + fadeIn(tween(160)),
                            exit = shrinkVertically(spring(dampingRatio = 0.92f, stiffness = 460f)) + fadeOut(tween(120))
                        ) {
                            val errMsg = error.orEmpty()
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.error.copy(alpha = if (dark) 0.22f else 0.12f))
                                    .padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                InterfaceIcon(
                                    Icons.Rounded.ErrorOutline,
                                    null,
                                    Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = errMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = onDismissError),
                                    contentAlignment = Alignment.Center
                                ) {
                                    InterfaceIcon(
                                        Icons.Rounded.Close,
                                        "关闭错误提示",
                                        Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }

                        // Liquid Glass @ mention suggestions tray (recent @, friends, UP host, commenters)
                        AnimatedVisibility(
                            visible = activeMention != null && mentionCandidates.isNotEmpty(),
                            enter = expandVertically(
                                animationSpec = spring(dampingRatio = 0.86f, stiffness = 400f),
                                expandFrom = Alignment.Top
                            ) + fadeIn(tween(160)),
                            exit = shrinkVertically(
                                animationSpec = spring(dampingRatio = 0.94f, stiffness = 460f),
                                shrinkTowards = Alignment.Top
                            ) + fadeOut(tween(120))
                        ) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (dark) Color.White.copy(alpha = 0.065f)
                                        else Color.Black.copy(alpha = 0.038f)
                                    )
                                    .subtleWhiteEdge(RoundedCornerShape(16.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("comment_mention_tray"),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (activeMention?.query.isNullOrBlank()) "提及好友与最近 @" else "搜索 “@${activeMention?.query}”",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(mentionCandidates, key = { "${it.tag}_${it.name}" }) { candidate ->
                                        val itemInteraction = remember(candidate.name) { MutableInteractionSource() }
                                        val itemPressed by itemInteraction.collectIsPressedAsState()
                                        Row(
                                            Modifier
                                                .liquidGlassPressPhysics(
                                                    pressed = itemPressed,
                                                    shape = CircleShape,
                                                    expandScaleX = 1.06f,
                                                    expandScaleY = 1.09f,
                                                    glowStrength = 1.12f
                                                )
                                                .clip(CircleShape)
                                                .background(
                                                    if (candidate.tag == "最近") MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.20f else 0.12f)
                                                    else apple.secondarySystemFill
                                                )
                                                .subtleWhiteEdge(CircleShape)
                                                .clickable(
                                                    enabled = !submitting,
                                                    interactionSource = itemInteraction,
                                                    indication = null
                                                ) {
                                                    val currentQuery = activeMention ?: return@clickable
                                                    AppleHaptics.tick(view)
                                                    val (updated, nextCursor) = applyMentionSelection(fieldValue.text, currentQuery, candidate.name)
                                                    fieldValue = TextFieldValue(updated, TextRange(nextCursor))
                                                    onTextChange(updated)
                                                    onMentionSelected(candidate)
                                                }
                                                .padding(start = 5.dp, end = 10.dp, top = 4.dp, bottom = 4.dp)
                                                .testTag("mention_candidate_${candidate.name}"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (candidate.avatar.isNotBlank()) {
                                                AsyncImage(
                                                    model = candidate.avatar,
                                                    contentDescription = candidate.name,
                                                    modifier = Modifier.size(22.dp).clip(CircleShape)
                                                )
                                            } else {
                                                Box(
                                                    Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        candidate.name.take(1),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                            Text(
                                                text = candidate.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.widthIn(max = 112.dp)
                                            )
                                            if (candidate.tag.isNotBlank()) {
                                                Text(
                                                    text = candidate.tag,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 10.sp,
                                                    color = if (candidate.tag == "最近" || candidate.tag == "好友") MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Multi-line glass text input
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (dark) Color.White.copy(alpha = 0.07f)
                                    else Color.Black.copy(alpha = 0.045f)
                                )
                                .padding(horizontal = 13.dp, vertical = 10.dp)
                                .heightIn(min = 52.dp, max = 128.dp)
                        ) {
                            if (fieldValue.text.isEmpty()) {
                                Text(
                                    text = replyTarget?.let { "回复 @${it.targetName}…" } ?: "发一条友善的评论…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f)
                                )
                            }
                            BasicTextField(
                                value = fieldValue,
                                onValueChange = { incoming ->
                                    val bounded = if (incoming.text.length > 1000) {
                                        val clipped = incoming.text.take(1000)
                                        incoming.copy(
                                            text = clipped,
                                            selection = TextRange(
                                                incoming.selection.start.coerceAtMost(clipped.length),
                                                incoming.selection.end.coerceAtMost(clipped.length)
                                            )
                                        )
                                    } else incoming
                                    fieldValue = bounded
                                    onTextChange(bounded.text)
                                },
                                enabled = !submitting,
                                minLines = 2,
                                maxLines = 5,
                                textStyle = TextStyle(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    lineHeight = 21.sp
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .testTag("comment_input_field")
                            )
                        }

                        // Expandable iOS 27 Liquid Glass quick-emote tray
                        AnimatedVisibility(
                            visible = emotesOpen,
                            enter = expandVertically(
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
                                expandFrom = Alignment.Top
                            ) + fadeIn(tween(180)),
                            exit = shrinkVertically(
                                animationSpec = spring(dampingRatio = 0.90f, stiffness = 440f),
                                shrinkTowards = Alignment.Top
                            ) + fadeOut(tween(130))
                        ) {
                            LazyRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(blurTransitionModifier(maxBlur = 5.dp, enterDurationMs = 180, exitDurationMs = 130)),
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                items(quickBiliEmotes, key = { it }) { emote ->
                                    val emoteInteraction = remember(emote) { MutableInteractionSource() }
                                    val emotePressed by emoteInteraction.collectIsPressedAsState()
                                    Box(
                                        Modifier
                                            .liquidGlassPressPhysics(
                                                pressed = emotePressed,
                                                shape = CircleShape,
                                                expandScaleX = 1.09f,
                                                expandScaleY = 1.12f,
                                                glowStrength = 1.15f
                                            )
                                            .clip(CircleShape)
                                            .background(apple.secondarySystemFill)
                                            .subtleWhiteEdge(CircleShape)
                                            .clickable(
                                                enabled = !submitting,
                                                interactionSource = emoteInteraction,
                                                indication = null
                                            ) {
                                                AppleHaptics.tick(view)
                                                val selStart = fieldValue.selection.start.coerceIn(0, fieldValue.text.length)
                                                val selEnd = fieldValue.selection.end.coerceIn(selStart, fieldValue.text.length)
                                                val updated = buildString {
                                                    append(fieldValue.text.substring(0, selStart))
                                                    append(emote)
                                                    append(fieldValue.text.substring(selEnd))
                                                }.take(1000)
                                                val nextCursor = (selStart + emote.length).coerceAtMost(updated.length)
                                                fieldValue = TextFieldValue(updated, TextRange(nextCursor))
                                                onTextChange(updated)
                                            }
                                            .padding(horizontal = 11.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = emote,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        // Bottom action row: emote toggle, character count, collapse orb, morphing send pill
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val emoteBtnInteraction = remember { MutableInteractionSource() }
                                val emoteBtnPressed by emoteBtnInteraction.collectIsPressedAsState()
                                val emoteBg by animateColorAsState(
                                    targetValue = if (emotesOpen) MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.24f else 0.14f)
                                    else apple.secondarySystemFill,
                                    animationSpec = tween(180),
                                    label = "emote toggle bg"
                                )
                                val emoteTint by animateColorAsState(
                                    targetValue = if (emotesOpen) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    animationSpec = tween(180),
                                    label = "emote toggle tint"
                                )
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .liquidGlassPressPhysics(
                                            pressed = emoteBtnPressed,
                                            shape = CircleShape,
                                            expandScaleX = 1.12f,
                                            expandScaleY = 1.12f
                                        )
                                        .clip(CircleShape)
                                        .background(emoteBg)
                                        .subtleWhiteEdge(CircleShape)
                                        .clickable(
                                            enabled = !submitting,
                                            interactionSource = emoteBtnInteraction,
                                            indication = null,
                                            role = Role.Button
                                        ) {
                                            AppleHaptics.tick(view)
                                            emotesOpen = !emotesOpen
                                        }
                                        .testTag("comment_emote_toggle"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    InterfaceIcon(
                                        Icons.Rounded.SentimentSatisfiedAlt,
                                        if (emotesOpen) "收起表情" else "展开表情",
                                        Modifier.size(19.dp),
                                        tint = emoteTint
                                    )
                                }

                                val mentionBtnInteraction = remember { MutableInteractionSource() }
                                val mentionBtnPressed by mentionBtnInteraction.collectIsPressedAsState()
                                val mentionActive = activeMention != null
                                val mentionBg by animateColorAsState(
                                    targetValue = if (mentionActive) MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.24f else 0.14f)
                                    else apple.secondarySystemFill,
                                    animationSpec = tween(180),
                                    label = "mention toggle bg"
                                )
                                val mentionTint by animateColorAsState(
                                    targetValue = if (mentionActive) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    animationSpec = tween(180),
                                    label = "mention toggle tint"
                                )
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .liquidGlassPressPhysics(
                                            pressed = mentionBtnPressed,
                                            shape = CircleShape,
                                            expandScaleX = 1.12f,
                                            expandScaleY = 1.12f
                                        )
                                        .clip(CircleShape)
                                        .background(mentionBg)
                                        .subtleWhiteEdge(CircleShape)
                                        .clickable(
                                            enabled = !submitting,
                                            interactionSource = mentionBtnInteraction,
                                            indication = null,
                                            role = Role.Button
                                        ) {
                                            AppleHaptics.tick(view)
                                            val selStart = fieldValue.selection.start.coerceIn(0, fieldValue.text.length)
                                            val selEnd = fieldValue.selection.end.coerceIn(selStart, fieldValue.text.length)
                                            val updated = buildString {
                                                append(fieldValue.text.substring(0, selStart))
                                                append("@")
                                                append(fieldValue.text.substring(selEnd))
                                            }.take(1000)
                                            val nextCursor = (selStart + 1).coerceAtMost(updated.length)
                                            fieldValue = TextFieldValue(updated, TextRange(nextCursor))
                                            onTextChange(updated)
                                        }
                                        .testTag("comment_mention_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    InterfaceIcon(
                                        Icons.Rounded.AlternateEmail,
                                        "提及好友",
                                        Modifier.size(18.dp),
                                        tint = mentionTint
                                    )
                                }

                                AnimatedVisibility(
                                    visible = text.isNotEmpty(),
                                    enter = fadeIn(tween(150)) + scaleIn(AppleMotion.snappy(), initialScale = 0.85f),
                                    exit = fadeOut(tween(110)) + scaleOut(tween(110), targetScale = 0.85f)
                                ) {
                                    val countColor = when {
                                        text.length >= 980 -> MaterialTheme.colorScheme.error
                                        text.length >= 850 -> apple.systemOrange
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                    }
                                    Text(
                                        text = "${text.length}/1000",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = countColor
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val collapseInteraction = remember { MutableInteractionSource() }
                                val collapsePressed by collapseInteraction.collectIsPressedAsState()
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .liquidGlassPressPhysics(
                                            pressed = collapsePressed && !submitting,
                                            shape = CircleShape,
                                            expandScaleX = 1.10f,
                                            expandScaleY = 1.10f
                                        )
                                        .clip(CircleShape)
                                        .background(apple.secondarySystemFill)
                                        .subtleWhiteEdge(CircleShape)
                                        .clickable(
                                            enabled = !submitting,
                                            interactionSource = collapseInteraction,
                                            indication = null,
                                            role = Role.Button
                                        ) {
                                            AppleHaptics.tick(view)
                                            onExpandedChange(false)
                                        }
                                        .testTag("comment_collapse_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    InterfaceIcon(
                                        Icons.Rounded.KeyboardArrowDown,
                                        "收起评论输入",
                                        Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                // Morphing Liquid Glass Send Orb -> Luminous Accent Send Capsule
                                val canSend = text.trim().isNotEmpty() && !submitting
                                val sendInteraction = remember { MutableInteractionSource() }
                                val sendPressed by sendInteraction.collectIsPressedAsState()
                                val sendBg by animateColorAsState(
                                    targetValue = when {
                                        submitting || canSend -> MaterialTheme.colorScheme.primary
                                        else -> apple.secondarySystemFill
                                    },
                                    animationSpec = tween(200),
                                    label = "comment send bg"
                                )
                                val sendFg by animateColorAsState(
                                    targetValue = if (submitting || canSend) Color.White
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                    animationSpec = tween(180),
                                    label = "comment send fg"
                                )
                                val sendScale by animateFloatAsState(
                                    targetValue = if (canSend) 1f else 0.96f,
                                    animationSpec = AppleMotion.bouncy(),
                                    label = "comment send pop"
                                )
                                val sendPadH by animateDpAsState(
                                    targetValue = if (canSend) 14.dp else 0.dp,
                                    animationSpec = spring(dampingRatio = 1f, stiffness = 460f),
                                    label = "comment send pad"
                                )
                                Box(
                                    Modifier
                                        .height(36.dp)
                                        .widthIn(min = 36.dp)
                                        .graphicsLayer {
                                            scaleX = sendScale
                                            scaleY = sendScale
                                        }
                                        .liquidGlassPressPhysics(
                                            pressed = sendPressed && canSend,
                                            shape = CircleShape,
                                            expandScaleX = 1.08f,
                                            expandScaleY = 1.12f,
                                            glowStrength = 1.32f
                                        )
                                        .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 440f))
                                        .clip(CircleShape)
                                        .background(sendBg)
                                        .subtleWhiteEdge(CircleShape)
                                        .clickable(
                                            enabled = canSend,
                                            interactionSource = sendInteraction,
                                            indication = null,
                                            role = Role.Button
                                        ) {
                                            AppleHaptics.impact(view)
                                            onSubmit()
                                        }
                                        .padding(horizontal = sendPadH.coerceAtLeast(0.dp))
                                        .testTag("comment_send_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AnimatedContent(
                                        targetState = if (submitting) 2 else if (canSend) 1 else 0,
                                        transitionSpec = {
                                            (fadeIn(tween(150)) + scaleIn(AppleMotion.snappy(), initialScale = 0.78f)) togetherWith
                                                (fadeOut(tween(110)) + scaleOut(tween(110), targetScale = 0.78f))
                                        },
                                        label = "comment send state"
                                    ) { sendMode ->
                                        when (sendMode) {
                                            2 -> CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                color = Color.White,
                                                strokeWidth = 2.dp
                                            )
                                            1 -> Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                InterfaceIcon(
                                                    Icons.Rounded.ArrowUpward,
                                                    null,
                                                    Modifier.size(16.dp),
                                                    tint = sendFg
                                                )
                                                Text(
                                                    text = if (replyTarget != null) "回复" else "发送",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = sendFg
                                                )
                                            }
                                            else -> InterfaceIcon(
                                                Icons.Rounded.ArrowUpward,
                                                "发送评论",
                                                Modifier.size(18.dp),
                                                tint = sendFg
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            )
        }
    }
}

/**
 * Custom layout that continuously interpolates container height between the collapsed floating pill
 * and the expanded composer card while measuring [backdrop] at the exact interpolated bounds.
 * This ensures Haze backdrop blur and AGSL optical edge refraction remain pixel-locked (1:1)
 * throughout the entire iOS 27 elastic spring morph with zero coordinate drift.
 */
@Composable
private fun MorphingLiquidGlassSurface(
    rawMorph: Float,
    scaleX: () -> Float,
    scaleY: () -> Float,
    containerShape: RoundedCornerShape,
    shadowElevation: androidx.compose.ui.unit.Dp,
    backdrop: @Composable () -> Unit,
    collapsedContent: @Composable () -> Unit,
    expandedContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = rawMorph.coerceIn(0f, 1f)
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Layout(
            content = {
                Box(
                    Modifier.then(
                        if (shadowElevation > 0.dp) {
                            Modifier.shadow(
                                elevation = shadowElevation,
                                shape = containerShape,
                                ambientColor = Color.Black.copy(alpha = 0.20f),
                                spotColor = Color.Black.copy(alpha = 0.24f),
                                clip = false
                            )
                        } else Modifier
                    )
                ) {
                    backdrop()
                }
                Box(Modifier.clip(containerShape)) {
                    Layout(
                        content = {
                            Box(
                                Modifier.graphicsLayer {
                                    val sx = scaleX().coerceIn(0.25f, 1.5f)
                                    val sy = scaleY().coerceIn(0.25f, 1.5f)
                                    this.scaleX = sx
                                    this.scaleY = sy
                                }
                            ) {
                                collapsedContent()
                            }
                            expandedContent()
                        }
                    ) { innerMeasurables, innerConstraints ->
                        val loose = innerConstraints.copy(minWidth = 0, minHeight = 0)
                        val collapsed = innerMeasurables[0].measure(loose)
                        val expanded = innerMeasurables[1].measure(loose)
                        val interpolatedH = (collapsed.height + (expanded.height - collapsed.height) * rawMorph)
                            .roundToInt()
                            .coerceAtLeast(collapsed.height)
                        val maxAllowed = if (innerConstraints.hasBoundedHeight) innerConstraints.maxHeight else Int.MAX_VALUE
                        val finalHeight = interpolatedH.coerceAtMost(maxAllowed.coerceAtLeast(1))
                        layout(innerConstraints.maxWidth, finalHeight) {
                            if (p < 0.65f) {
                                collapsed.placeRelative(0, finalHeight - collapsed.height)
                            }
                            if (p > 0.05f) {
                                expanded.placeRelative(0, finalHeight - expanded.height)
                            }
                        }
                    }
                }
            }
        ) { measurables, constraints ->
            val foreground = measurables[1].measure(constraints.copy(minWidth = 0, minHeight = 0))
            val bg = measurables[0].measure(Constraints.fixed(foreground.width.coerceAtLeast(1), foreground.height.coerceAtLeast(1)))
            layout(foreground.width, foreground.height) {
                bg.placeRelative(0, 0)
                foreground.placeRelative(0, 0)
            }
        }
    }
}
