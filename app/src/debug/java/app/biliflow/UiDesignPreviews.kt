package app.biliflow

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview

/**
 * MultiPreview annotation that renders any composable simultaneously across:
 * - Phone (393x852dp, Light & Dark)
 * - Tablet Landscape (1280x800dp)
 * - Tablet Portrait (800x1280dp)
 * inside Android Studio's Split / Preview pane.
 */
@Preview(
    name = "1 · Phone Light (393x852)",
    group = "Phone & Tablet",
    widthDp = 393,
    heightDp = 852,
    showBackground = true
)
@Preview(
    name = "2 · Phone Dark (393x852)",
    group = "Phone & Tablet",
    widthDp = 393,
    heightDp = 852,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true
)
@Preview(
    name = "3 · Tablet Landscape (1280x800)",
    group = "Phone & Tablet",
    widthDp = 1280,
    heightDp = 800,
    showBackground = true
)
@Preview(
    name = "4 · Tablet Portrait (800x1280)",
    group = "Phone & Tablet",
    widthDp = 800,
    heightDp = 1280,
    showBackground = true
)
annotation class PhoneTabletPreviews

@Composable
private fun PreviewThemeShell(
    dark: Boolean,
    uiStyle: UiStyle = UiStyle.Liquid,
    accent: AppleAccent = AppleAccent.Blue,
    content: @Composable (UiStudioState) -> Unit
) {
    val state = remember(dark, uiStyle, accent) {
        UiStudioState().apply {
            this.darkMode = dark
            this.uiStyle = uiStyle
            this.accent = accent
        }
    }
    BiliTheme(mode = if (dark) "dark" else "white", uiStyle = uiStyle, accent = accent) {
        CompositionLocalProvider(
            LocalUiStyle provides uiStyle,
            LocalGlassConfig provides state.toGlassConfig(),
            LocalTopEdgeBlur provides state.topEdgeBlur,
            LocalEdgeHighlightConfig provides EdgeHighlightConfig(state.uiEdgeHighlight, state.glassRimHighlight)
        ) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                content(state)
            }
        }
    }
}

@PhoneTabletPreviews
@Composable
private fun HomeFeedPhoneAndTabletPreview() {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    PreviewThemeShell(dark = dark) { state ->
        StudioHomeFeedScene(state)
    }
}

@PhoneTabletPreviews
@Composable
private fun PlayerAdaptivePhoneAndTabletPreview() {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    PreviewThemeShell(dark = dark) { state ->
        StudioPlayerAdaptiveScene(state)
    }
}

@PhoneTabletPreviews
@Composable
private fun DynamicLivePhoneAndTabletPreview() {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    PreviewThemeShell(dark = dark) { state ->
        StudioDynamicLiveScene(state)
    }
}

@PhoneTabletPreviews
@Composable
private fun ComponentsLabPhoneAndTabletPreview() {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    PreviewThemeShell(dark = dark, uiStyle = UiStyle.Refined) { state ->
        StudioComponentsLabScene(state)
    }
}

/**
 * Open this preview in Android Studio's "Interactive Mode" to drag sliders on desktop
 * and watch Phone + Tablet update together in a single desktop-sized canvas.
 */
@Preview(
    name = "UI Studio Interactive Workbench (1440x900)",
    group = "Interactive Studio",
    widthDp = 1440,
    heightDp = 900,
    showBackground = true
)
@Composable
private fun UiStudioWorkbenchPreview() {
    UiStudioScreen()
}
