package app.biliflow

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/** Deterministic input for temporal blur QA; contains no account or network content. */
class GlassFixtureActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge()
        if (intent.getBooleanExtra("details", false)) {
            val uiStyle = when {
                intent.getBooleanExtra("refined", false) -> UiStyle.Refined
                intent.getBooleanExtra("classic", false) -> UiStyle.Classic
                else -> UiStyle.Liquid
            }
            setContent {
                BiliTheme("white", uiStyle) {
                    CompositionLocalProvider(LocalUiStyle provides uiStyle) { DetailsFixture(uiStyle == UiStyle.Refined) }
                }
            }
            return
        }
        setContent { BiliTheme("white") {
            MaterialTheme(colorScheme = if (intent.getBooleanExtra("dark", false)) darkColorScheme() else MaterialTheme.colorScheme) {
            val haze = remember { HazeState() }
            var hidden by remember { mutableStateOf(false) }
            var phase by remember { mutableIntStateOf(0) }
            val solid = intent.getBooleanExtra("solid", false)
            var selectionCalls by remember { mutableIntStateOf(0) }
            val progress by animateFloatAsState(if (hidden) 1f else 0f, tween(220), label = "fixture glass visibility")
            val heightPx = with(LocalDensity.current) { 128.dp.toPx() }
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().hazeSource(haze).background(Color(0xFF183957))) {
                    Canvas(Modifier.fillMaxSize()) {
                        val band = 64.dp.toPx()
                        for (i in 0..(size.width / band).toInt()) {
                            drawRect(if (solid || (i + phase) % 2 == 0) Color(0xFF224A88) else Color(0xFFB45124),
                                Offset(i * band, 0f), Size(band, size.height))
                        }
                    }
                }
                TopBarGlass(haze, 224.dp, { heightPx * (1f - progress) }, { 1f - progress })
                if (intent.getBooleanExtra("liquid", false)) {
                    var selected by remember { mutableIntStateOf(0) }
                    CompositionLocalProvider(LocalGlassConfig provides GlassConfig(
                        refraction = intent.getFloatExtra("refraction", 0.82f)
                    )) {
                        OolongTopGlassSegmentedCapsule(
                            options = listOf("左", "右"), selectedIndex = selected,
                            onSelect = { selected = it; selectionCalls++ }, haze = haze,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp)) {
                    Button(onClick = { hidden = !hidden }) { Text(if (hidden) "显示顶栏" else "隐藏顶栏") }
                    Button(onClick = { phase++ }) { Text("切换底图") }
                    if (intent.getBooleanExtra("liquid", false)) Text("选择次数：$selectionCalls")
                    if (intent.getBooleanExtra("selector", false)) {
                        var expanded by remember { mutableStateOf(false) }
                        var quality by remember { mutableIntStateOf(0) }
                        ExpandableGlassSelector(
                            label = "当前画质 ${qualityLabel(quality)}",
                            options = listOf(Quality(0, "自动"), Quality(80, "1080P"), Quality(120, "4K", false)),
                            selected = quality, expanded = expanded,
                            onExpandedChange = { expanded = it }, onSelect = { quality = it }, inPlayer = true
                        )
                    }
                }
            }
            }
        } }
    }
}


@Composable
private fun DetailsFixture(threaded: Boolean) {
    val scope = rememberCoroutineScope()
    val thread = remember(scope) {
        val posts = List(28) { index ->
            Comment(index + 1L, "评论作者", "", "评论内容 ${index + 1}", 0L, 1_750_000_000L, if (index == 0) 1 else 0)
        }
        CommentsState(scope, CommentsSnapshot(items = posts, page = 1, count = posts.size, more = false)) {
            CommentPage(posts, false, posts.size)
        }
    }
    val inlineReplies = remember(scope) {
        InlineRepliesStore(scope) { root, _ ->
            CommentPage(listOf(Comment(100L, "回复作者", "", "这条回复在评论下方展开", 0L, 1_750_000_010L, 0,
                parent = root, root = root)), false, 1)
        }
    }
    val pages = rememberPagerState(pageCount = { 2 })
    val overview = rememberLazyListState()
    val comments = rememberLazyListState()
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().semantics { testTagsAsResourceId = true }) {
        VideoDetailsTabs(
            pages = pages,
            enabled = true,
            commentCount = 28,
            atTop = { page -> !(if (page == 0) overview else comments).canScrollBackward },
            modifier = Modifier.weight(1f)
        ) { page, scroll, contentTop ->
            LazyColumn(
                Modifier.fillMaxSize().then(scroll),
                state = if (page == 0) overview else comments,
                contentPadding = PaddingValues(top = contentTop, bottom = 24.dp)
            ) {
                if (page == 0) {
                    item { VideoCard(Video("BV-Fixture", "可滚动的视频详情", "", "测试作者", 128, "1:20"), {}) }
                }
                if (page == 1 && threaded) {
                    commentItems(thread, inlineReplies = inlineReplies)
                } else items(28) { index ->
                    val label = if (page == 0) "推荐视频" else "评论内容"
                    Text(
                        "$label ${index + 1}",
                        Modifier.fillMaxWidth().height(72.dp).padding(20.dp),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    }
}
