package app.biliflow

import android.content.Context
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Accent Tint Options:
 * - Dynamic phone-theme-derived palettes (live Material You / Monet harmonies on Android 12+)
 * - Curated Apple HIG / editorial system tints
 */
enum class AppleAccent(
    val preference: String,
    val title: String,
    val light: Color,
    val dark: Color,
    val lightContainer: Color,
    val darkContainer: Color,
    val isDynamic: Boolean = false
) {
    DynamicPrimary(
        preference = "dynamic_primary",
        title = "主题原色",
        light = Color(0xFF007AFF),
        dark = Color(0xFF58A6FF),
        lightContainer = Color(0xFFE5F1FF),
        darkContainer = Color(0xFF132C4A),
        isDynamic = true
    ),
    DynamicVibrant(
        preference = "dynamic_vibrant",
        title = "主题鲜彩",
        light = Color(0xFF0066FF),
        dark = Color(0xFF409CFF),
        lightContainer = Color(0xFFE0EEFF),
        darkContainer = Color(0xFF0E2A52),
        isDynamic = true
    ),
    DynamicSoft(
        preference = "dynamic_soft",
        title = "主题柔雾",
        light = Color(0xFF53708C),
        dark = Color(0xFFA8C5E2),
        lightContainer = Color(0xFFECF1F6),
        darkContainer = Color(0xFF212D3A),
        isDynamic = true
    ),
    DynamicTertiary(
        preference = "dynamic_tertiary",
        title = "主题撞色",
        light = Color(0xFF7B52AB),
        dark = Color(0xFFD2A8FF),
        lightContainer = Color(0xFFF2E8FF),
        darkContainer = Color(0xFF2E1E42),
        isDynamic = true
    ),
    DynamicWarm(
        preference = "dynamic_warm",
        title = "主题暖调",
        light = Color(0xFF3A5CCC),
        dark = Color(0xFF8AA8FF),
        lightContainer = Color(0xFFE9EEFF),
        darkContainer = Color(0xFF1A2547),
        isDynamic = true
    ),
    DynamicCool(
        preference = "dynamic_cool",
        title = "主题冷调",
        light = Color(0xFF007E8F),
        dark = Color(0xFF56D4E3),
        lightContainer = Color(0xFFE0F5F8),
        darkContainer = Color(0xFF103238),
        isDynamic = true
    ),
    DynamicDeep(
        preference = "dynamic_deep",
        title = "主题深邃",
        light = Color(0xFF1E4C8A),
        dark = Color(0xFF6BA0E8),
        lightContainer = Color(0xFFE4ECF7),
        darkContainer = Color(0xFF142640),
        isDynamic = true
    ),
    Blue(
        preference = "blue",
        title = "系统蓝",
        light = Color(0xFF007AFF),
        dark = Color(0xFF0A84FF),
        lightContainer = Color(0xFFE5F1FF),
        darkContainer = Color(0xFF102A4A)
    ),
    Rose(
        preference = "rose",
        title = "绯红",
        light = Color(0xFFFA2D48),
        dark = Color(0xFFFF375F),
        lightContainer = Color(0xFFFFE6EA),
        darkContainer = Color(0xFF47121E)
    ),
    Teal(
        preference = "teal",
        title = "青碧",
        light = Color(0xFF007C84),
        dark = Color(0xFF32D2DB),
        lightContainer = Color(0xFFE0F4F5),
        darkContainer = Color(0xFF0F3538)
    ),
    Indigo(
        preference = "indigo",
        title = "靛蓝",
        light = Color(0xFF5856D6),
        dark = Color(0xFF5E5CE6),
        lightContainer = Color(0xFFECECFF),
        darkContainer = Color(0xFF1F1E4A)
    ),
    Amber(
        preference = "amber",
        title = "琥珀",
        light = Color(0xFFD97706),
        dark = Color(0xFFFFB340),
        lightContainer = Color(0xFFFFF3E0),
        darkContainer = Color(0xFF422A0A)
    ),
    Emerald(
        preference = "emerald",
        title = "翡翠",
        light = Color(0xFF1E9E5A),
        dark = Color(0xFF34D37B),
        lightContainer = Color(0xFFE3F7EC),
        darkContainer = Color(0xFF0F3822)
    ),
    Lavender(
        preference = "lavender",
        title = "薰衣草",
        light = Color(0xFF9347C7),
        dark = Color(0xFFCF85FF),
        lightContainer = Color(0xFFF5E8FF),
        darkContainer = Color(0xFF35194A)
    );

    fun color(dark: Boolean): Color = if (dark) this.dark else this.light
    fun container(dark: Boolean): Color = if (dark) this.darkContainer else this.lightContainer

    companion object {
        val dynamicEntries: List<AppleAccent> = entries.filter { it.isDynamic }
        val curatedEntries: List<AppleAccent> = entries.filterNot { it.isDynamic }

        fun parse(value: String?): AppleAccent =
            entries.firstOrNull { it.preference == value } ?: Blue
    }
}

@Immutable
data class ResolvedAccent(
    val accent: Color,
    val onAccent: Color,
    val container: Color,
    val onContainer: Color,
    val inverseAccent: Color
)

private fun rgbToHsl(color: Color): FloatArray {
    val r = color.red.coerceIn(0f, 1f)
    val g = color.green.coerceIn(0f, 1f)
    val b = color.blue.coerceIn(0f, 1f)
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val l = (max + min) * 0.5f
    val d = max - min
    if (d < 1e-5f) return floatArrayOf(0f, 0f, l)
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h = when (max) {
        r -> ((g - b) / d + (if (g < b) 6f else 0f)) * 60f
        g -> ((b - r) / d + 2f) * 60f
        else -> ((r - g) / d + 4f) * 60f
    }
    return floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
}

private fun hslToColor(hDeg: Float, s: Float, l: Float): Color {
    val h = ((hDeg % 360f) + 360f) % 360f
    val sat = s.coerceIn(0f, 1f)
    val light = l.coerceIn(0f, 1f)
    val c = (1f - abs(2f * light - 1f)) * sat
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = light - c * 0.5f
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f
    )
}

private fun readableOnColor(bg: Color): Color {
    val luma = bg.red * 0.299f + bg.green * 0.587f + bg.blue * 0.114f
    return if (luma > 0.62f) Color(0xFF141619) else Color.White
}

private fun buildTonalResolvedAccent(
    hue: Float,
    satLight: Float,
    lightLight: Float,
    satDark: Float,
    lightDark: Float,
    dark: Boolean
): ResolvedAccent {
    val lightAccent = hslToColor(hue, satLight, lightLight)
    val darkAccent = hslToColor(hue, satDark, lightDark)
    val main = if (dark) darkAccent else lightAccent
    val container = if (dark) {
        hslToColor(hue, (satDark * 0.55f).coerceIn(0.18f, 0.52f), 0.19f)
    } else {
        hslToColor(hue, (satLight * 0.65f).coerceIn(0.24f, 0.68f), 0.92f)
    }
    val onContainer = if (dark) {
        hslToColor(hue, (satDark * 0.90f).coerceIn(0.35f, 0.92f), 0.84f)
    } else {
        hslToColor(hue, (satLight * 0.95f).coerceIn(0.35f, 0.92f), 0.28f)
    }
    return ResolvedAccent(
        accent = main,
        onAccent = readableOnColor(main),
        container = container,
        onContainer = onContainer,
        inverseAccent = if (dark) lightAccent else darkAccent
    )
}

/**
 * Resolves an [AppleAccent] into live light/dark tokens.
 * For `Dynamic*` accents on Android 12+ (API 31+), derives harmonious palettes directly from the
 * device's Material You / Monet wallpaper theme colors.
 */
fun resolveAccent(context: Context?, dark: Boolean, accent: AppleAccent): ResolvedAccent {
    if (!accent.isDynamic || context == null || Build.VERSION.SDK_INT < 31) {
        val main = accent.color(dark)
        val container = accent.container(dark)
        val onContainer = if (dark) {
            val hsl = rgbToHsl(main)
            hslToColor(hsl[0], (hsl[1] * 0.85f).coerceIn(0.3f, 0.92f), 0.84f)
        } else {
            val hsl = rgbToHsl(main)
            hslToColor(hsl[0], (hsl[1] * 0.92f).coerceIn(0.3f, 0.92f), 0.28f)
        }
        return ResolvedAccent(
            accent = main,
            onAccent = readableOnColor(main),
            container = container,
            onContainer = onContainer,
            inverseAccent = accent.color(!dark)
        )
    }
    val dynLight = dynamicLightColorScheme(context)
    val dynDark = dynamicDarkColorScheme(context)
    val pHsl = rgbToHsl(dynLight.primary)
    val sHsl = rgbToHsl(dynLight.secondary)
    val tHsl = rgbToHsl(dynLight.tertiary)
    val baseSat = pHsl[1].coerceAtLeast(0.28f)
    return when (accent) {
        AppleAccent.DynamicPrimary -> {
            val main = if (dark) dynDark.primary else dynLight.primary
            val container = if (dark) dynDark.primaryContainer else dynLight.primaryContainer
            val onContainer = if (dark) dynDark.onPrimaryContainer else dynLight.onPrimaryContainer
            ResolvedAccent(
                accent = main,
                onAccent = readableOnColor(main),
                container = container,
                onContainer = onContainer,
                inverseAccent = if (dark) dynLight.primary else dynDark.primary
            )
        }
        AppleAccent.DynamicVibrant -> buildTonalResolvedAccent(
            hue = pHsl[0],
            satLight = (baseSat * 1.45f).coerceIn(0.68f, 0.94f),
            lightLight = 0.46f,
            satDark = (baseSat * 1.38f).coerceIn(0.72f, 0.96f),
            lightDark = 0.64f,
            dark = dark
        )
        AppleAccent.DynamicSoft -> buildTonalResolvedAccent(
            hue = sHsl[0],
            satLight = (sHsl[1].coerceAtLeast(0.18f) * 0.95f).coerceIn(0.24f, 0.48f),
            lightLight = 0.44f,
            satDark = (sHsl[1].coerceAtLeast(0.22f) * 1.05f).coerceIn(0.30f, 0.56f),
            lightDark = 0.72f,
            dark = dark
        )
        AppleAccent.DynamicTertiary -> buildTonalResolvedAccent(
            hue = tHsl[0],
            satLight = (tHsl[1].coerceAtLeast(0.32f) * 1.25f).coerceIn(0.46f, 0.84f),
            lightLight = 0.46f,
            satDark = (tHsl[1].coerceAtLeast(0.36f) * 1.22f).coerceIn(0.52f, 0.88f),
            lightDark = 0.68f,
            dark = dark
        )
        AppleAccent.DynamicWarm -> buildTonalResolvedAccent(
            hue = pHsl[0] + 28f,
            satLight = (baseSat * 1.25f).coerceIn(0.54f, 0.86f),
            lightLight = 0.46f,
            satDark = (baseSat * 1.22f).coerceIn(0.58f, 0.90f),
            lightDark = 0.66f,
            dark = dark
        )
        AppleAccent.DynamicCool -> buildTonalResolvedAccent(
            hue = pHsl[0] - 28f,
            satLight = (baseSat * 1.25f).coerceIn(0.54f, 0.86f),
            lightLight = 0.44f,
            satDark = (baseSat * 1.22f).coerceIn(0.58f, 0.90f),
            lightDark = 0.66f,
            dark = dark
        )
        AppleAccent.DynamicDeep -> buildTonalResolvedAccent(
            hue = pHsl[0],
            satLight = (baseSat * 1.15f).coerceIn(0.48f, 0.80f),
            lightLight = 0.34f,
            satDark = (baseSat * 1.10f).coerceIn(0.48f, 0.78f),
            lightDark = 0.58f,
            dark = dark
        )
        else -> resolveAccent(null, dark, accent)
    }
}

/**
 * Semantic iOS / Apple HIG System Color Tokens.
 */
@Immutable
data class AppleColors(
    val isDark: Boolean,
    val accent: Color,
    val accentContainer: Color,
    val systemBackground: Color,
    val secondarySystemBackground: Color,
    val tertiarySystemBackground: Color,
    val systemGroupedBackground: Color,
    val secondarySystemGroupedBackground: Color,
    val tertiarySystemGroupedBackground: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val separator: Color,
    val opaqueSeparator: Color,
    val systemFill: Color,
    val secondarySystemFill: Color,
    val tertiarySystemFill: Color,
    val systemGreen: Color,
    val systemRed: Color,
    val systemOrange: Color,
    val systemYellow: Color,
    val systemBlue: Color,
    val systemPurple: Color,
    val systemPink: Color,
    val systemTeal: Color,
    val systemIndigo: Color,
    val thumbnailBorder: Color
)

fun appleColors(dark: Boolean, accent: AppleAccent = AppleAccent.Blue, context: Context? = null): AppleColors {
    val resolved = resolveAccent(context, dark, accent)
    return if (dark) {
        AppleColors(
            isDark = true,
            accent = resolved.accent,
            accentContainer = resolved.container,
            systemBackground = Color(0xFF000000),
            secondarySystemBackground = Color(0xFF1C1C1E),
            tertiarySystemBackground = Color(0xFF2C2C2E),
            systemGroupedBackground = Color(0xFF000000),
            secondarySystemGroupedBackground = Color(0xFF1C1C1E),
            tertiarySystemGroupedBackground = Color(0xFF2C2C2E),
            label = Color(0xFFFFFFFF),
            secondaryLabel = Color(0x99EBEBF5),
            tertiaryLabel = Color(0x4DEBEBF5),
            separator = Color(0x59545458),
            opaqueSeparator = Color(0xFF38383A),
            systemFill = Color(0x5C787880),
            secondarySystemFill = Color(0x52787880),
            tertiarySystemFill = Color(0x3D767680),
            systemGreen = Color(0xFF30D158),
            systemRed = Color(0xFFFF453A),
            systemOrange = Color(0xFFFF9F0A),
            systemYellow = Color(0xFFFFD60A),
            systemBlue = Color(0xFF0A84FF),
            systemPurple = Color(0xFFBF5AF2),
            systemPink = Color(0xFFFF375F),
            systemTeal = Color(0xFF40C8E0),
            systemIndigo = Color(0xFF5E5CE6),
            thumbnailBorder = Color(0x1AFFFFFF)
        )
    } else {
        AppleColors(
            isDark = false,
            accent = resolved.accent,
            accentContainer = resolved.container,
            systemBackground = Color(0xFFFFFFFF),
            secondarySystemBackground = Color(0xFFF2F2F7),
            tertiarySystemBackground = Color(0xFFFFFFFF),
            systemGroupedBackground = Color(0xFFF2F2F7),
            secondarySystemGroupedBackground = Color(0xFFFFFFFF),
            tertiarySystemGroupedBackground = Color(0xFFF2F2F7),
            label = Color(0xFF000000),
            secondaryLabel = Color(0x993C3C43),
            tertiaryLabel = Color(0x4D3C3C43),
            separator = Color(0x2E3C3C43),
            opaqueSeparator = Color(0xFFC6C6C8),
            systemFill = Color(0x33787880),
            secondarySystemFill = Color(0x29787880),
            tertiarySystemFill = Color(0x1F767680),
            systemGreen = Color(0xFF34C759),
            systemRed = Color(0xFFFF3B30),
            systemOrange = Color(0xFFFF9500),
            systemYellow = Color(0xFFFFCC00),
            systemBlue = Color(0xFF007AFF),
            systemPurple = Color(0xFFAF52DE),
            systemPink = Color(0xFFFF2D55),
            systemTeal = Color(0xFF30B0C7),
            systemIndigo = Color(0xFF5856D6),
            thumbnailBorder = Color(0x14000000)
        )
    }
}

val LocalAppleColors = staticCompositionLocalOf { appleColors(dark = false) }

@Immutable
data class EdgeHighlightConfig(
    val uiEdge: Boolean = true,
    val glassRim: Boolean = false
)

val LocalEdgeHighlightConfig = staticCompositionLocalOf { EdgeHighlightConfig() }

fun appleColorScheme(dark: Boolean, accent: AppleAccent = AppleAccent.Blue, context: Context? = null): ColorScheme {
    val c = appleColors(dark, accent, context)
    val resolved = resolveAccent(context, dark, accent)
    return if (dark) {
        darkColorScheme(
            primary = resolved.accent,
            onPrimary = resolved.onAccent,
            primaryContainer = resolved.container,
            onPrimaryContainer = resolved.onContainer,
            secondary = c.systemTeal,
            onSecondary = Color.Black,
            secondaryContainer = Color(0xFF2C2C2E),
            onSecondaryContainer = c.label,
            tertiary = c.systemPurple,
            background = c.systemBackground,
            onBackground = c.label,
            surface = c.systemBackground,
            onSurface = c.label,
            surfaceVariant = c.tertiarySystemBackground,
            onSurfaceVariant = c.secondaryLabel,
            surfaceContainerLowest = c.systemBackground,
            surfaceContainerLow = c.secondarySystemBackground,
            surfaceContainer = c.secondarySystemBackground,
            surfaceContainerHigh = c.tertiarySystemBackground,
            surfaceContainerHighest = Color(0xFF3A3A3C),
            outline = c.opaqueSeparator,
            outlineVariant = c.separator,
            error = c.systemRed,
            onError = Color.White,
            inverseSurface = Color(0xFFF2F2F7),
            inverseOnSurface = Color(0xFF1C1C1E),
            inversePrimary = resolved.inverseAccent
        )
    } else {
        lightColorScheme(
            primary = resolved.accent,
            onPrimary = resolved.onAccent,
            primaryContainer = resolved.container,
            onPrimaryContainer = resolved.onContainer,
            secondary = c.systemTeal,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE9E9EE),
            onSecondaryContainer = c.label,
            tertiary = c.systemPurple,
            background = c.systemBackground,
            onBackground = c.label,
            surface = c.systemBackground,
            onSurface = c.label,
            surfaceVariant = c.secondarySystemBackground,
            onSurfaceVariant = c.secondaryLabel,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = c.secondarySystemBackground,
            surfaceContainer = c.secondarySystemBackground,
            surfaceContainerHigh = Color(0xFFE5E5EA),
            surfaceContainerHighest = Color(0xFFD1D1D6),
            outline = c.opaqueSeparator,
            outlineVariant = c.separator,
            error = c.systemRed,
            onError = Color.White,
            inverseSurface = Color(0xFF1C1C1E),
            inverseOnSurface = Color(0xFFF2F2F7),
            inversePrimary = resolved.inverseAccent
        )
    }
}

/**
 * Apple HIG / SF Pro-calibrated Typography Scale.
 */
val appleTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.35).sp
    ),
    headlineLarge = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.25).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 21.sp,
        lineHeight = 27.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontSize = 19.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.15).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.5.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.15).sp
    ),
    titleSmall = TextStyle(
        fontSize = 14.5.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.5.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.05).sp
    ),
    bodySmall = TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 17.5.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.05).sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.1.sp
    )
)

val appleShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

/**
 * User-tunable Apple-style spring physics presets & jelly UI deformation configuration.
 */
enum class MotionPreset(
    val preference: String,
    val title: String,
    val subtitle: String,
    val bounce: Float,
    val speed: Float,
    val deform: Float
) {
    Jelly("jelly", "苹果果冻", "富有弹性与Q弹回弹感的液态果冻物理", bounce = 0.72f, speed = 0.96f, deform = 1.25f),
    Spring("spring", "灵动弹簧", "iOS 经典的自然阻尼与轻快回弹", bounce = 0.48f, speed = 1.05f, deform = 1.00f),
    Smooth("smooth", "柔顺阻尼", "温润克制、无多余晃动的丝滑过渡", bounce = 0.14f, speed = 0.95f, deform = 0.72f),
    Crisp("crisp", "利落干脆", "快速精准响应、几乎无回弹", bounce = 0.05f, speed = 1.30f, deform = 0.45f);

    companion object {
        fun parse(value: String?): MotionPreset = entries.firstOrNull { it.preference == value } ?: Jelly
    }
}

@Immutable
data class MotionConfig(
    val bounce: Float = 0.0f,
    val speed: Float = 0.96f,
    val deform: Float = 1.25f
) {
    /** Maps bounce (0..1) to dampingRatio: 1.0 (no bounce) down to 0.36 (strong jelly wobble). */
    fun dampingRatio(baseDamping: Float = 0.54f): Float {
        val b = bounce.coerceIn(0f, 1f)
        val target = 1.0f - b * (1.0f - 0.36f)
        return (target * 0.85f + baseDamping * 0.15f * (1f - (1f - b) * (1f - b))).coerceIn(0.36f, 1.0f)
    }

    /** Maps speed (0.6..1.5) to spring stiffness around baseStiffness. */
    fun stiffness(baseStiffness: Float): Float {
        val s = speed.coerceIn(0.6f, 1.5f)
        return (baseStiffness * s * s).coerceIn(140f, 1600f)
    }

    /** Apple fluid interactive spring (tabs, pills, switches, selectors). */
    fun <T> interactiveSpring(baseStiffness: Float = 420f): SpringSpec<T> =
        spring(dampingRatio = dampingRatio(0.56f), stiffness = stiffness(baseStiffness))

    /** Extra bouncy jelly spring (press swell, droplet pop, icons, thumbs, dialogs). */
    fun <T> jellySpring(baseStiffness: Float = 380f): SpringSpec<T> {
        val b = bounce.coerceIn(0f, 1f)
        val maxDamp = if (b > 0.05f) 0.94f else 1.0f
        return spring(dampingRatio = dampingRatio(0.46f).coerceAtMost(maxDamp), stiffness = stiffness(baseStiffness))
    }

    /** Calm damped spring (full-screen pages, overlays, modals, search bar, chrome compaction). */
    fun <T> smoothSpring(baseStiffness: Float = 340f): SpringSpec<T> {
        val b = bounce.coerceIn(0f, 1f)
        val dr = (1.0f - b * 0.34f).coerceIn(0.66f, 1.0f)
        return spring(dampingRatio = dr, stiffness = stiffness(baseStiffness))
    }

    /** Snappy spring (toggles, release rebound, micro-feedback). */
    fun <T> snappySpring(baseStiffness: Float = 520f): SpringSpec<T> =
        spring(dampingRatio = dampingRatio(0.62f), stiffness = stiffness(baseStiffness))

    /** Scaled animation duration for color/alpha fades. */
    fun durationMs(baseMs: Int): Int = (baseMs / speed.coerceIn(0.6f, 1.5f)).roundToInt().coerceIn(80, 700)

    /** Scales deformation delta `(target - 1f)` cleanly by `deform`. */
    fun deformScale(baseTarget: Float): Float =
        (1f + (baseTarget - 1f) * deform.coerceIn(0f, 2f)).coerceIn(0.70f, 1.55f)

    /** Detects closest matching preset name for UI display. */
    fun matchingPreset(): MotionPreset? = MotionPreset.entries.firstOrNull {
        kotlin.math.abs(it.bounce - bounce) < 0.04f &&
            kotlin.math.abs(it.speed - speed) < 0.05f &&
            kotlin.math.abs(it.deform - deform) < 0.06f
    }
}

val LocalMotionConfig = staticCompositionLocalOf { MotionConfig() }

/**
 * Apple SwiftUI-equivalent spring dynamics (defaults to live jelly MotionConfig).
 */
object AppleMotion {
    fun <T> snappy(config: MotionConfig = MotionConfig()): SpringSpec<T> = config.snappySpring()
    fun <T> smooth(config: MotionConfig = MotionConfig()): SpringSpec<T> = config.smoothSpring()
    fun <T> interactive(config: MotionConfig = MotionConfig()): SpringSpec<T> = config.interactiveSpring()
    fun <T> bouncy(config: MotionConfig = MotionConfig()): SpringSpec<T> = config.jellySpring()
}

/**
 * Nuanced Apple-style haptic feedback helper mapped to modern Android View HapticFeedbackConstants.
 */
object AppleHaptics {
    /** Crisp subtle tick for tab switches, segmented slides, menu/quality hover, and toggle taps. */
    fun tick(view: View) {
        val code = if (Build.VERSION.SDK_INT >= 34) {
            HapticFeedbackConstants.SEGMENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(code)
    }

    /** Tactile confirmation pulse for Like/Coin/Favorite, Follow, Comment toggle, and action confirm. */
    fun impact(view: View) {
        val code = if (Build.VERSION.SDK_INT >= 30) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        view.performHapticFeedback(code)
    }

    /** Firm pop for long-press menu activation and hold-to-expand gestures. */
    fun heavy(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
}
