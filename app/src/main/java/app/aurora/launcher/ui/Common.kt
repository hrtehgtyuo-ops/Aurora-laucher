package app.aurora.launcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aurora.launcher.data.AppEntry
import app.aurora.launcher.data.DotsService
import app.aurora.launcher.data.IconStyle
import app.aurora.launcher.data.UiStyle

/** Coordinates holder that does not trigger recomposition. */
class CoordsRef {
    var value: LayoutCoordinates? = null
    val bounds: Rect get() = value?.takeIf { it.isAttached }?.boundsInRoot() ?: Rect.Zero
}

@Composable
fun AppIcon(app: AppEntry, size: Dp, modifier: Modifier = Modifier) {
    val settings = LocalSettings.current
    val loader = LocalIcons.current
    val colors = MaterialTheme.colorScheme
    val style = IconStyle(
        px = with(LocalDensity.current) { size.roundToPx() },
        shape = settings.shape,
        themed = settings.themedIcons,
        fg = colors.onPrimaryContainer.toArgb(),
        bg = colors.primaryContainer.toArgb(),
        pack = settings.iconPack,
        theme = settings.themeStamp,
        gray = settings.style == UiStyle.DOTS,
    )
    val image by produceState<ImageBitmap?>(loader.cached(app, style), app, style) {
        value = loader.load(app, style)
    }
    val dots by DotsService.packages.collectAsStateWithLifecycle()
    Box(modifier.size(size)) {
        image?.let { Image(it, contentDescription = app.label, modifier = Modifier.size(size)) }
            ?: Box(Modifier.size(size).background(colors.surfaceVariant, RoundedCornerShape(size * settings.shape.corner)))
        if (settings.dots && app.packageKey in dots) {
            Box(Modifier.align(Alignment.TopEnd).size(size * 0.2f).background(colors.tertiary, CircleShape))
        }
    }
}

@Composable
fun TileLabel(text: String, color: Color) {
    Text(
        text,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelMedium.copy(
            shadow = if (color == Color.White) Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 1f), 4f) else null,
        ),
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

/**
 * Tap with spring press feedback. [gesture] is chained after the tap detector, so it sees events
 * first and a finished drag is never also counted as a tap.
 */
@Composable
fun PressableTile(
    modifier: Modifier = Modifier,
    gesture: Modifier = Modifier,
    onClick: (Rect) -> Unit,
    onLongPress: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val motion = LocalMotion.current
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, motion.spec(), label = "press")
    val click by rememberUpdatedState(onClick)
    val long by rememberUpdatedState(onLongPress)
    val coords = remember { CoordsRef() }
    val hasLongPress = onLongPress != null
    val longHandler: ((Offset) -> Unit)? = if (hasLongPress) { { long?.invoke() } } else null
    Column(
        modifier
            .onGloballyPositioned { coords.value = it }
            .pointerInput(hasLongPress) {
                detectTapGestures(
                    onPress = { pressed = true; tryAwaitRelease(); pressed = false },
                    onTap = { click(coords.bounds) },
                    onLongPress = longHandler,
                )
            }
            .then(gesture)
            .graphicsLayer { scaleX = scale; scaleY = scale },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) { content() }
}

@Composable
fun AppTile(
    app: AppEntry,
    modifier: Modifier = Modifier,
    gesture: Modifier = Modifier,
    label: Boolean = LocalSettings.current.labels,
    labelColor: Color = Color.White,
    onLongPress: (() -> Unit)? = null,
    onClick: (Rect) -> Unit,
) {
    PressableTile(modifier, gesture, onClick, onLongPress) {
        AppIcon(app, LocalSettings.current.iconSize.dp)
        if (label) TileLabel(app.label, labelColor)
    }
}
