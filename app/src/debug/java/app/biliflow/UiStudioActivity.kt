@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)
package app.biliflow

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Debug-only Dual-Viewport UI Studio for tuning Phone + Tablet layouts & glass parameters
 * side-by-side on a computer (Android Emulator, Resizable Emulator, or Interactive Preview).
 */
class UiStudioActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UiStudioScreen()
        }
    }
}

enum class StudioScene(val title: String) {
    HomeFeed("推荐首页"),
    PlayerAdaptive("播放详情"),
    DynamicLive("动态/直播"),
    ComponentsLab("控件/玻璃")
}

enum class StudioViewMode(val title: String) {
    Dual("双端同屏"),
    PhoneOnly("仅手机"),
    TabletOnly("仅平板")
}

@Stable
class UiStudioState {
    var scene by mutableStateOf(StudioScene.HomeFeed)
    var viewMode by mutableStateOf(StudioViewMode.Dual)
    var tabletLandscape by mutableStateOf(true)
    var inspectorExpanded by mutableStateOf(true)

    var uiStyle by mutableStateOf(UiStyle.Liquid)
    var darkMode by mutableStateOf(false)
    var accent by mutableStateOf(AppleAccent.Blue)

    var transparency by mutableFloatStateOf(0.56f)
    var blurDp by mutableFloatStateOf(2f)
    var refraction by mutableFloatStateOf(0.82f)
    var pillWidthScale by mutableFloatStateOf(0.86f)
    var blurType by mutableStateOf(GlassBlurType.Gaussian)
    var opticalColor by mutableStateOf(true)

    var topEdgeBlur by mutableStateOf(true)
    var uiEdgeHighlight by mutableStateOf(true)
    var glassRimHighlight by mutableStateOf(true)

    var doubleColumnPhone by mutableStateOf(false)
    var fontScale by mutableFloatStateOf(1f)
    var gridGapDp by mutableFloatStateOf(12f)
    var sideInsetDp by mutableFloatStateOf(14f)

    fun toGlassConfig(): GlassConfig = GlassConfig(
        transparency = transparency,
        blurDp = blurDp,
        refraction = refraction,
        opticalColor = opticalColor,
        blurType = blurType,
        pillWidthScale = pillWidthScale
    )

    fun reset() {
        uiStyle = UiStyle.Liquid
        darkMode = false
        accent = AppleAccent.Blue
        transparency = 0.56f
        blurDp = 2f
        refraction = 0.82f
        pillWidthScale = 0.86f
        blurType = GlassBlurType.Gaussian
        opticalColor = true
        topEdgeBlur = true
        uiEdgeHighlight = true
        glassRimHighlight = true
        doubleColumnPhone = false
        fontScale = 1f
        gridGapDp = 12f
        sideInsetDp = 14f
    }

    fun exportKotlinSnippet(): String = buildString {
        appendLine("// UiStudio Tuned Config")
        appendLine("val uiStyle = UiStyle.${uiStyle.name}")
        appendLine("val darkMode = $darkMode")
        appendLine("val accent = AppleAccent.${accent.name}")
        appendLine("val glassConfig = GlassConfig(")
        appendLine("    transparency = ${String.format(Locale.US, "%.2f", transparency)}f,")
        appendLine("    blurDp = ${String.format(Locale.US, "%.1f", blurDp)}f,")
        appendLine("    refraction = ${String.format(Locale.US, "%.2f", refraction)}f,")
        appendLine("    opticalColor = $opticalColor,")
        appendLine("    blurType = GlassBlurType.${blurType.name},")
        appendLine("    pillWidthScale = ${String.format(Locale.US, "%.2f", pillWidthScale)}f")
        appendLine(")")
        appendLine("val edgeHighlight = EdgeHighlightConfig(uiEdge = $uiEdgeHighlight, glassRim = $glassRimHighlight)")
        appendLine("val topEdgeBlur = $topEdgeBlur")
        appendLine("// Layout tokens: doubleColumnPhone=$doubleColumnPhone, fontScale=${String.format(Locale.US, "%.2f", fontScale)}f, gridGap=${gridGapDp.roundToInt()}.dp, sideInset=${sideInsetDp.roundToInt()}.dp")
    }
}

@Composable
fun UiStudioScreen(state: UiStudioState = remember { UiStudioState() }) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val studioBg = Color(0xFF0E1015)
    val studioPanel = Color(0xFF171A22)
    val studioCard = Color(0xFF212632)

    Surface(Modifier.fillMaxSize(), color = studioBg, contentColor = Color(0xFFECEFF4)) {
        Box(Modifier.fillMaxSize().systemBarsPadding()) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wideHost = maxWidth >= 820.dp
                Column(Modifier.fillMaxSize()) {
                    StudioToolbar(
                        state = state,
                        panelColor = studioPanel,
                        onCopy = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("UiStudioConfig", state.exportKotlinSnippet()))
                            scope.launch { snackbar.showSnackbar("已复制当前 UI 配置代码到剪贴板") }
                        }
                    )

                    if (wideHost) {
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            StudioViewportStage(
                                state = state,
                                modifier = Modifier.weight(1f).fillMaxHeight().padding(14.dp)
                            )
                            if (state.inspectorExpanded) {
                                StudioInspectorPanel(
                                    state = state,
                                    panelColor = studioPanel,
                                    cardColor = studioCard,
                                    modifier = Modifier
                                        .width(320.dp)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    } else {
                        Column(Modifier.weight(1f).fillMaxWidth()) {
                            StudioViewportStage(
                                state = state,
                                modifier = Modifier
                                    .weight(if (state.inspectorExpanded) 0.56f else 1f)
                                    .fillMaxWidth()
                                    .padding(10.dp)
                            )
                            if (state.inspectorExpanded) {
                                StudioInspectorPanel(
                                    state = state,
                                    panelColor = studioPanel,
                                    cardColor = studioCard,
                                    modifier = Modifier
                                        .weight(0.44f)
                                        .fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }
}

@Composable
private fun StudioToolbar(
    state: UiStudioState,
    panelColor: Color,
    onCopy: () -> Unit
) {
    Surface(color = panelColor, tonalElevation = 0.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Devices, null, tint = Color(0xFF58A6FF), modifier = Modifier.size(20.dp))
            Text("UI Studio", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
            Spacer(Modifier.width(4.dp))

            StudioScene.entries.forEach { scene ->
                val selected = state.scene == scene
                StudioChip(
                    label = scene.title,
                    selected = selected,
                    onClick = { state.scene = scene }
                )
            }

            VerticalDivider(Modifier.height(22.dp).padding(horizontal = 4.dp), color = Color.White.copy(alpha = 0.12f))

            StudioViewMode.entries.forEach { mode ->
                StudioChip(
                    label = mode.title,
                    selected = state.viewMode == mode,
                    accent = Color(0xFF34C759),
                    onClick = { state.viewMode = mode }
                )
            }

            if (state.viewMode != StudioViewMode.PhoneOnly) {
                StudioChip(
                    label = if (state.tabletLandscape) "平板横屏 1280×800" else "平板竖屏 800×1280",
                    selected = true,
                    accent = Color(0xFFAF52DE),
                    onClick = { state.tabletLandscape = !state.tabletLandscape }
                )
            }

            Spacer(Modifier.width(6.dp))
            StudioChip(
                label = "复制参数",
                selected = false,
                accent = Color(0xFF0A84FF),
                onClick = onCopy
            )
            StudioChip(
                label = if (state.inspectorExpanded) "收起面板" else "展开面板",
                selected = state.inspectorExpanded,
                onClick = { state.inspectorExpanded = !state.inspectorExpanded }
            )
        }
    }
}

@Composable
private fun StudioChip(
    label: String,
    selected: Boolean,
    accent: Color = Color(0xFF0A84FF),
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        if (selected) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
        label = "studio chip bg"
    )
    val border = if (selected) accent.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.12f)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            label,
            color = if (selected) Color.White else Color(0xFFB5BDC9),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun StudioViewportStage(
    state: UiStudioState,
    modifier: Modifier = Modifier
) {
    val tabletWidth = if (state.tabletLandscape) 1280 else 800
    val tabletHeight = if (state.tabletLandscape) 800 else 1280
    val phoneCols = feedColumns(393, state.doubleColumnPhone)
    val tabletCols = feedColumns(tabletWidth, true)
    val sideBySide = useSideBySidePlayer(tabletWidth, tabletHeight)

    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "手机: 393×852dp (${phoneCols}列)  |  平板: ${tabletWidth}×${tabletHeight}dp (${tabletCols}列, 并排播放=${if (sideBySide) "开" else "关"})",
                color = Color(0xFF9AA4B2),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            when (state.viewMode) {
                StudioViewMode.PhoneOnly -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        DeviceViewport(
                            label = "手机 393×852dp",
                            targetWidthDp = 393,
                            targetHeightDp = 852,
                            cornerDp = 28.dp,
                            state = state,
                            modifier = Modifier.fillMaxSize()
                        ) { StudioSceneContent(state) }
                    }
                }
                StudioViewMode.TabletOnly -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        DeviceViewport(
                            label = "平板 ${tabletWidth}×${tabletHeight}dp",
                            targetWidthDp = tabletWidth,
                            targetHeightDp = tabletHeight,
                            cornerDp = 22.dp,
                            state = state,
                            modifier = Modifier.fillMaxSize()
                        ) { StudioSceneContent(state) }
                    }
                }
                StudioViewMode.Dual -> {
                    val stackVertically = maxWidth < 680.dp
                    if (stackVertically) {
                        Column(
                            Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            DeviceViewport(
                                label = "手机 393×852dp",
                                targetWidthDp = 393,
                                targetHeightDp = 852,
                                cornerDp = 28.dp,
                                state = state,
                                modifier = Modifier.weight(0.46f).fillMaxWidth()
                            ) { StudioSceneContent(state) }
                            DeviceViewport(
                                label = "平板 ${tabletWidth}×${tabletHeight}dp",
                                targetWidthDp = tabletWidth,
                                targetHeightDp = tabletHeight,
                                cornerDp = 22.dp,
                                state = state,
                                modifier = Modifier.weight(0.54f).fillMaxWidth()
                            ) { StudioSceneContent(state) }
                        }
                    } else {
                        Row(
                            Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DeviceViewport(
                                label = "手机 393×852dp",
                                targetWidthDp = 393,
                                targetHeightDp = 852,
                                cornerDp = 28.dp,
                                state = state,
                                modifier = Modifier.weight(0.32f).fillMaxHeight()
                            ) { StudioSceneContent(state) }
                            DeviceViewport(
                                label = "平板 ${tabletWidth}×${tabletHeight}dp",
                                targetWidthDp = tabletWidth,
                                targetHeightDp = tabletHeight,
                                cornerDp = 22.dp,
                                state = state,
                                modifier = Modifier.weight(0.68f).fillMaxHeight()
                            ) { StudioSceneContent(state) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Renders [content] inside an isolated virtual device viewport with scaled [LocalDensity] and
 * overridden [LocalConfiguration], so both Phone and Tablet adaptive layouts run live side-by-side.
 */
@Composable
fun DeviceViewport(
    label: String,
    targetWidthDp: Int,
    targetHeightDp: Int,
    cornerDp: Dp,
    state: UiStudioState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            label,
            color = Color(0xFFD0D7E2),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val scale = minOf(
                maxWidth.value / targetWidthDp.toFloat(),
                maxHeight.value / targetHeightDp.toFloat()
            ).coerceIn(0.15f, 1.4f)
            val scaledW = (targetWidthDp * scale).dp
            val scaledH = (targetHeightDp * scale).dp
            val frameCorner = cornerDp * scale
            val baseDensity = LocalDensity.current
            val baseConfig = LocalConfiguration.current
            val virtualDensity = remember(baseDensity, scale, state.fontScale) {
                Density(
                    density = baseDensity.density * scale,
                    fontScale = state.fontScale
                )
            }
            val virtualConfig = remember(baseConfig, targetWidthDp, targetHeightDp, state.fontScale) {
                Configuration(baseConfig).apply {
                    screenWidthDp = targetWidthDp
                    screenHeightDp = targetHeightDp
                    smallestScreenWidthDp = minOf(targetWidthDp, targetHeightDp)
                    fontScale = state.fontScale
                }
            }
            val shape = RoundedCornerShape(frameCorner)
            Box(
                Modifier
                    .size(scaledW, scaledH)
                    .clip(shape)
                    .border(1.5.dp, Color.White.copy(alpha = 0.22f), shape)
            ) {
                CompositionLocalProvider(
                    LocalDensity provides virtualDensity,
                    LocalConfiguration provides virtualConfig
                ) {
                    BiliTheme(
                        mode = if (state.darkMode) "dark" else "white",
                        uiStyle = state.uiStyle,
                        accent = state.accent
                    ) {
                        CompositionLocalProvider(
                            LocalUiStyle provides state.uiStyle,
                            LocalGlassConfig provides state.toGlassConfig(),
                            LocalTopEdgeBlur provides state.topEdgeBlur,
                            LocalEdgeHighlightConfig provides EdgeHighlightConfig(
                                uiEdge = state.uiEdgeHighlight,
                                glassRim = state.glassRimHighlight
                            )
                        ) {
                            Surface(
                                Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.background
                            ) {
                                content()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioInspectorPanel(
    state: UiStudioState,
    panelColor: Color,
    cardColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(color = panelColor) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("实时参数调节", fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = state::reset) { Text("恢复默认", fontSize = 12.sp) }
            }

            InspectorCard(cardColor, "风格与主题") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    UiStyle.entries.forEach { style ->
                        val short = when (style) {
                            UiStyle.Liquid -> "Liquid"
                            UiStyle.Refined -> "Apple"
                            UiStyle.Classic -> "Classic"
                        }
                        StudioChip(short, state.uiStyle == style, onClick = { state.uiStyle = style })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("深色模式", fontSize = 13.sp)
                    Switch(checked = state.darkMode, onCheckedChange = { state.darkMode = it })
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppleAccent.entries.forEach { acc ->
                        StudioChip(acc.title, state.accent == acc, accent = acc.light, onClick = { state.accent = acc })
                    }
                }
            }

            InspectorCard(cardColor, "液态玻璃光学") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioChip("Oolong", false, onClick = { state.transparency = 0.86f; state.blurDp = 8f })
                    StudioChip("清透", false, onClick = { state.transparency = 0.76f; state.blurDp = 14f })
                    StudioChip("柔雾", false, onClick = { state.transparency = 0.56f; state.blurDp = 24f })
                }
                Spacer(Modifier.height(8.dp))
                StudioSlider("透明度", state.transparency, 0.20f..0.95f, { "${(it * 100).roundToInt()}%" }) { state.transparency = it }
                StudioSlider("模糊半径", state.blurDp, 0f..32f, { "${String.format(Locale.US, "%.1f", it)}dp" }) { state.blurDp = it }
                StudioSlider("边缘折射", state.refraction, 0f..1.5f, { String.format(Locale.US, "%.2f", it) }) { state.refraction = it }
                StudioSlider("胶囊宽度", state.pillWidthScale, 0.74f..1.05f, { "${(it * 100).roundToInt()}%" }) { state.pillWidthScale = it }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassBlurType.entries.forEach { t ->
                        StudioChip(t.title, state.blurType == t, onClick = { state.blurType = t })
                    }
                }
                Spacer(Modifier.height(6.dp))
                InspectorToggle("光学色散", state.opticalColor) { state.opticalColor = it }
                InspectorToggle("顶栏渐进模糊", state.topEdgeBlur) { state.topEdgeBlur = it }
                InspectorToggle("组件白边高光", state.uiEdgeHighlight) { state.uiEdgeHighlight = it }
                InspectorToggle("玻璃边缘高光", state.glassRimHighlight) { state.glassRimHighlight = it }
            }

            InspectorCard(cardColor, "双端布局与排版") {
                InspectorToggle("手机首页双列模式", state.doubleColumnPhone) { state.doubleColumnPhone = it }
                StudioSlider("字体缩放", state.fontScale, 0.85f..1.30f, { "${String.format(Locale.US, "%.2f", it)}x" }) { state.fontScale = it }
                StudioSlider("卡片间距", state.gridGapDp, 4f..24f, { "${it.roundToInt()}dp" }) { state.gridGapDp = it }
                StudioSlider("左右边距", state.sideInsetDp, 0f..28f, { "${it.roundToInt()}dp" }) { state.sideInsetDp = it }
            }
        }
    }
}

@Composable
private fun InspectorCard(
    cardColor: Color,
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(color = cardColor, shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF8AB4F8))
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun StudioSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: (Float) -> String,
    onValueChange: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 12.sp, color = Color(0xFFD0D7E2))
            Text(format(value), fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = Color(0xFF8AB4F8))
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

@Composable
private fun InspectorToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.5.sp, color = Color(0xFFD0D7E2))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun StudioSceneContent(state: UiStudioState) {
    when (state.scene) {
        StudioScene.HomeFeed -> StudioHomeFeedScene(state)
        StudioScene.PlayerAdaptive -> StudioPlayerAdaptiveScene(state)
        StudioScene.DynamicLive -> StudioDynamicLiveScene(state)
        StudioScene.ComponentsLab -> StudioComponentsLabScene(state)
    }
}

@Composable
internal fun StudioHomeFeedScene(state: UiStudioState) {
    val haze = remember { HazeState() }
    val gridState = rememberLazyStaggeredGridState()
    var selectedTab by remember { mutableIntStateOf(1) }
    val liquid = isLiquidStyle()
    val refined = LocalUiStyle.current == UiStyle.Refined
    val videos = remember { sampleVideos() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewportWidth = maxWidth
        val columns = feedColumns(viewportWidth.value.toInt(), state.doubleColumnPhone)
        val compact = columns > 1
        val sideInset = if (!compact && !state.doubleColumnPhone && viewportWidth < 600.dp) 0.dp else state.sideInsetDp.dp
        val gap = state.gridGapDp.dp
        val topPadding = if (refined) 72.dp else 64.dp

        Box(Modifier.fillMaxSize().hazeSource(haze)) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(columns),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = sideInset, end = sideInset, top = topPadding + 10.dp, bottom = 96.dp),
                verticalItemSpacing = if (compact) gap else 4.dp,
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                if (viewportWidth >= 600.dp) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("平板多列布局 · $columns 列", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("宽度 ${viewportWidth.value.toInt()}dp", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                items(videos.size, key = { videos[it].id }) { index ->
                    VideoCard(video = videos[index], onClick = {}, compact = compact)
                }
            }
        }

        if (state.topEdgeBlur) {
            if (liquid) {
                LiquidTopBarGlass(haze, 96.dp, { 160f }, { 1f }, Modifier.align(Alignment.TopCenter))
            } else {
                TopBarGlass(haze, 72.dp, { 140f }, { 1f }, Modifier.align(Alignment.TopCenter))
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .height(topPadding)
                .padding(horizontal = 16.dp)
        ) {
            if (refined) {
                Text(
                    "视频",
                    style = MaterialTheme.typography.headlineMedium,
                    color = LocalAppleColors.current.label,
                    modifier = Modifier.align(Alignment.CenterStart)
                )
            } else {
                OolongTopGlassTitlePill(
                    title = "为你推荐",
                    haze = haze,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            LiquidGlassCircleButton(
                onClick = {},
                haze = haze,
                size = 42.dp,
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                InterfaceIcon(Icons.Rounded.Search, "搜索", Modifier.size(19.dp))
            }
        }

        val navModifier = Modifier.align(Alignment.BottomCenter)
        if (refined) {
            AppleFloatingTabBar(
                selected = selectedTab,
                onSelect = { selectedTab = it },
                onSearch = {},
                searchOpen = false,
                haze = haze,
                compact = false,
                modifier = navModifier
            )
        } else {
            FloatingBottomBar(
                selected = selectedTab,
                onSelect = { selectedTab = it },
                haze = haze,
                modifier = navModifier
            )
        }
    }
}

@Composable
internal fun StudioPlayerAdaptiveScene(state: UiStudioState) {
    val detailHaze = remember { HazeState() }
    val pages = rememberPagerState(pageCount = { 2 })
    val overview = rememberLazyListState()
    val comments = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val sample = remember { sampleVideos().first() }
    val sampleThread = remember(scope) {
        val posts = List(12) { idx ->
            Comment(idx + 1L, "用户 ${idx + 1}", "", "这是第 ${idx + 1} 条示例评论，用于在电脑上预览手机竖屏和宽屏平板并排模式下的排版密度与留白。", 42L + idx * 9, 1_750_000_000L, if (idx == 0) 2 else 0)
        }
        CommentsState(scope, CommentsSnapshot(items = posts, page = 1, count = posts.size, more = false)) {
            CommentPage(posts, false, posts.size)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = useSideBySidePlayer(maxWidth.value.toInt(), maxHeight.value.toInt())
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(0.62f).fillMaxHeight().padding(16.dp)) {
                    MockPlayerSurface(sample, detailHaze, Modifier.fillMaxSize())
                }
                Box(Modifier.weight(0.38f).fillMaxHeight()) {
                    PlayerDetailsPane(pages, overview, comments, sample, sampleThread, detailHaze)
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                MockPlayerSurface(
                    sample,
                    detailHaze,
                    Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    PlayerDetailsPane(pages, overview, comments, sample, sampleThread, detailHaze)
                }
            }
        }
    }
}

@Composable
private fun MockPlayerSurface(video: Video, haze: HazeState, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF14284B), Color(0xFF3E1F47), Color(0xFF8C3B2B))
                )
            )
    ) {
        Column(
            Modifier.align(Alignment.TopStart).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(video.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${video.author} · ${video.duration}", color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp)
        }
        Row(
            Modifier.align(Alignment.TopEnd).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LiquidGlassCircleButton(onClick = {}, haze = haze, size = 38.dp) {
                InterfaceIcon(Icons.AutoMirrored.Rounded.ArrowBack, null, Modifier.size(18.dp), tint = Color.White)
            }
            LiquidGlassCircleButton(onClick = {}, haze = haze, size = 38.dp) {
                InterfaceIcon(Icons.Rounded.Fullscreen, null, Modifier.size(18.dp), tint = Color.White)
            }
        }
        var expanded by remember { mutableStateOf(false) }
        var quality by remember { mutableIntStateOf(80) }
        Box(Modifier.align(Alignment.BottomEnd).padding(12.dp)) {
            ExpandableGlassSelector(
                label = if (quality == 80) "1080P" else "4K",
                options = listOf(Quality(80, "1080P"), Quality(120, "4K")),
                selected = quality,
                expanded = expanded,
                onExpandedChange = { expanded = it },
                onSelect = { quality = it; expanded = false },
                inPlayer = true
            )
        }
    }
}

@Composable
private fun PlayerDetailsPane(
    pages: androidx.compose.foundation.pager.PagerState,
    overview: androidx.compose.foundation.lazy.LazyListState,
    comments: androidx.compose.foundation.lazy.LazyListState,
    sample: Video,
    thread: CommentsState,
    haze: HazeState
) {
    VideoDetailsTabs(
        pages = pages,
        enabled = true,
        commentCount = thread.items.size,
        haze = haze,
        atTop = { page -> !(if (page == 0) overview else comments).canScrollBackward },
        modifier = Modifier.fillMaxSize()
    ) { page, scroll, contentTop ->
        LazyColumn(
            Modifier.fillMaxSize().then(scroll),
            state = if (page == 0) overview else comments,
            contentPadding = PaddingValues(top = contentTop, bottom = 24.dp, start = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (page == 0) {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
                        Text(sample.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text("${sample.author} · ${count(sample.views)} 次观看", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(4) { idx ->
                    VideoCard(sampleVideos()[(idx + 1) % 6], onClick = {}, compact = true)
                }
            } else {
                commentItems(thread)
            }
        }
    }
}

@Composable
internal fun StudioDynamicLiveScene(state: UiStudioState) {
    val rooms = remember { sampleLiveRooms() }
    val gap = state.gridGapDp.dp
    val side = state.sideInsetDp.dp
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val liveCols = liveColumns(maxWidth.value.toInt())
        val dynCols = dynamicColumns(maxWidth.value.toInt())
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = side.coerceAtLeast(12.dp), vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text("直播自适应 ($liveCols 列) · 动态自适应 ($dynCols 列)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            val chunked = rooms.chunked(liveCols)
            items(chunked.size) { rowIdx ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    chunked[rowIdx].forEach { room ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = if (isLiquidStyle()) liquidCardBorder() else null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column {
                                Box(
                                    Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(
                                        Brush.linearGradient(listOf(Color(0xFF203A43), Color(0xFF2C5364)))
                                    )
                                ) {
                                    Text(
                                        "● ${count(room.online)} 人气",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Column(Modifier.padding(10.dp)) {
                                    Text(room.author, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                                    Text(room.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    repeat(liveCols - chunked[rowIdx].size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
internal fun StudioComponentsLabScene(state: UiStudioState) {
    val haze = remember { HazeState() }
    var switchOn by remember { mutableStateOf(true) }
    var segIndex by remember { mutableIntStateOf(0) }
    var capsuleIndex by remember { mutableIntStateOf(0) }
    val apple = LocalAppleColors.current

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(22.dp))
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .hazeSource(haze)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiary,
                                Color(0xFFE06C75)
                            )
                        )
                    )
            ) {
                Row(
                    Modifier.fillMaxSize().padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(54.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.7f)))
                    Box(Modifier.size(84.dp, 46.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.45f)))
                    Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFCC00).copy(alpha = 0.85f)))
                }
            }
            OolongTopGlassSegmentedCapsule(
                options = listOf("推荐", "热门", "关注"),
                selectedIndex = capsuleIndex,
                onSelect = { capsuleIndex = it },
                haze = haze,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        AppleGroupedSection(header = "Apple 组件与控件") {
            AppleListRow(
                title = "液态玻璃开关",
                subtitle = "点击测试弹性缩放与高光",
                leading = { AppleIconBadge(Icons.Rounded.AutoAwesome, apple.systemBlue) },
                trailing = { AppleSwitch(checked = switchOn, onCheckedChange = { switchOn = it }) }
            )
            AppleInsetDivider()
            Column(Modifier.padding(16.dp)) {
                Text("分段控制器", style = MaterialTheme.typography.bodyMedium, color = apple.label)
                Spacer(Modifier.height(8.dp))
                AppleSegmentedControl(
                    options = listOf("标准", "舒适", "紧凑"),
                    selectedIndex = segIndex,
                    onSelect = { segIndex = it }
                )
            }
        }
    }
}

internal fun sampleVideos(): List<Video> = listOf(
    Video("BV1xx411c7mD", "【4K HDR】夜幕下的城市光影延时摄影与调色全流程解析", "file:///android_asset/comment-static.png", "光影实验室", 482_000, "12:34"),
    Video("BV1yy411c7mE", "为什么 Compose 自适应布局在平板上这么丝滑？", "", "客户端架构师", 128_500, "08:19"),
    Video("BV1zz411c7mF", "极简桌面搭建指南：双屏联动调 UI 的效率秘密", "file:///android_asset/comment-static.png", "效率工具控", 96_300, "15:02"),
    Video("BV1aa411c7mG", "液态玻璃光学折射 Shader 原理拆解与实战调优", "", "图形学小站", 315_000, "18:45"),
    Video("BV1bb411c7mH", "2026 平板生产力体验：横屏分栏与手势交互细节", "", "数码评测室", 214_800, "10:27"),
    Video("BV1cc411c7mI", "10 分钟看懂移动端字体排版与间距黄金比例", "file:///android_asset/comment-static.png", "设计系统课", 73_400, "09:51")
)

internal fun sampleLiveRooms(): List<LiveRoom> = listOf(
    LiveRoom(1001L, "深夜编码 · Compose 动画与着色器调优", "", "开发者电台", 14_200),
    LiveRoom(1002L, "4K 城市漫步 · 霓虹雨夜慢直播", "", "城市观察员", 28_600),
    LiveRoom(1003L, "设计系统走查 · 手机与平板多端适配", "", "像素工坊", 9_400),
    LiveRoom(1004L, "轻音乐自习室 · 沉浸工作流", "", "白噪音频道", 41_800)
)
