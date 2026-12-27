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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.aurora.launcher.data.IconLoader
import app.aurora.launcher.data.MotionLevel
import app.aurora.launcher.data.Settings
import app.aurora.launcher.data.ThemeMode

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
fun AuroraTheme(mode: ThemeMode, motion: Motion, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    MaterialExpressiveTheme(
        colorScheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context),
        motionScheme = if (motion.expressive) MotionScheme.expressive() else MotionScheme.standard(),
        shapes = Shapes(
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(36.dp),
        ),
        content = content,
    )
}
