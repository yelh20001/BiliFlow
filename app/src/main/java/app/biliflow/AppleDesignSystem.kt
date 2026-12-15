package app.biliflow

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
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Apple First-Party Accent Tint Options (HIG System Tints).
 */
enum class AppleAccent(
    val preference: String,
    val title: String,
    val light: Color,
    val dark: Color,
    val lightContainer: Color,
    val darkContainer: Color
) {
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
    );

    fun color(dark: Boolean): Color = if (dark) this.dark else this.light
    fun container(dark: Boolean): Color = if (dark) this.darkContainer else this.lightContainer

    companion object {
        fun parse(value: String?): AppleAccent =
            entries.firstOrNull { it.preference == value } ?: Blue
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

fun appleColors(dark: Boolean, accent: AppleAccent = AppleAccent.Blue): AppleColors = if (dark) {
    AppleColors(
        isDark = true,
        accent = accent.dark,
        accentContainer = accent.darkContainer,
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
        accent = accent.light,
        accentContainer = accent.lightContainer,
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

val LocalAppleColors = staticCompositionLocalOf { appleColors(dark = false) }

@Immutable
data class EdgeHighlightConfig(
    val uiEdge: Boolean = true,
    val glassRim: Boolean = true
)

val LocalEdgeHighlightConfig = staticCompositionLocalOf { EdgeHighlightConfig() }

fun appleColorScheme(dark: Boolean, accent: AppleAccent = AppleAccent.Blue): ColorScheme {
    val c = appleColors(dark, accent)
    return if (dark) {
        darkColorScheme(
            primary = c.accent,
            onPrimary = Color.White,
            primaryContainer = c.accentContainer,
            onPrimaryContainer = c.accent,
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
            inversePrimary = accent.light
        )
    } else {
        lightColorScheme(
            primary = c.accent,
            onPrimary = Color.White,
            primaryContainer = c.accentContainer,
            onPrimaryContainer = c.accent,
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
            inversePrimary = accent.dark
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
 * Apple SwiftUI-equivalent spring dynamics.
 */
object AppleMotion {
    fun <T> snappy(): SpringSpec<T> = spring(dampingRatio = 0.86f, stiffness = 520f)
    fun <T> smooth(): SpringSpec<T> = spring(dampingRatio = 1.0f, stiffness = 380f)
    fun <T> interactive(): SpringSpec<T> = spring(dampingRatio = 0.78f, stiffness = 440f)
    fun <T> bouncy(): SpringSpec<T> = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 460f)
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
