package app.aurora.launcher.ui

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.aurora.launcher.data.IconLoader
import app.aurora.launcher.data.MotionLevel
import app.aurora.launcher.data.Settings
import app.aurora.launcher.data.ThemeMode
import app.aurora.launcher.data.UiStyle

/** Springs keep velocity when retargeted, so every animation can be interrupted. */
class Motion(val level: MotionLevel) {
    val expressive get() = level == MotionLevel.EXPRESSIVE

    fun <T> spec(threshold: T? = null): FiniteAnimationSpec<T> = when (level) {
        MotionLevel.OFF -> snap()
        MotionLevel.NORMAL -> spring(dampingRatio = 1f, stiffness = 500f, visibilityThreshold = threshold)
        MotionLevel.EXPRESSIVE -> spring(dampingRatio = 0.72f, stiffness = 380f, visibilityThreshold = threshold)
    }
}

val LocalMotion = staticCompositionLocalOf { Motion(MotionLevel.NORMAL) }
val LocalSettings = staticCompositionLocalOf { Settings() }
val LocalIcons = staticCompositionLocalOf<IconLoader> { error("No IconLoader") }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AuroraTheme(settings: Settings, motion: Motion, content: @Composable () -> Unit) {
    val dark = settings.style == UiStyle.DOTS || when (settings.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    var colors = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    if (settings.style == UiStyle.DOTS) {
        colors = colors.copy(
            primary = Color(0xFFE5332A), onPrimary = Color.White, surface = Color.Black,
            primaryContainer = Color(0xFF222222), onPrimaryContainer = Color.White,
            secondaryContainer = Color(0xFF2C2C2C), onSecondaryContainer = Color.White,
        )
    }
    if (settings.accent != 0) colors = colors.copy(primary = Color(settings.accent), tertiary = Color(settings.accent))
    val corner = settings.corner.dp
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = if (motion.expressive) MotionScheme.expressive() else MotionScheme.standard(),
        shapes = Shapes(
            medium = RoundedCornerShape(corner * 0.6f),
            large = RoundedCornerShape(corner * 0.8f),
            extraLarge = RoundedCornerShape(corner),
        ),
        content = content,
    )
}
