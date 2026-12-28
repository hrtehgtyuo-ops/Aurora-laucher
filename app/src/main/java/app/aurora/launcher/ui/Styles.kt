package app.aurora.launcher.ui

import android.app.AlarmManager
import android.text.format.DateFormat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.aurora.launcher.data.ClockStyle
import app.aurora.launcher.data.UiStyle
import java.util.Calendar
import java.util.Date
import kotlin.math.cos
import kotlin.math.sin

/** Background of the dock, folders and cards in the selected style. */
@Composable
fun panelColor(): Color {
    val settings = LocalSettings.current
    val alpha = settings.panelAlpha / 100f
    return when (settings.style) {
        UiStyle.MATERIAL -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = alpha)
        UiStyle.GLASS -> Color.White.copy(alpha = alpha * 0.28f)
        UiStyle.DOTS -> Color.Black.copy(alpha = alpha)
        UiStyle.MIUI -> MaterialTheme.colorScheme.surface.copy(alpha = alpha)
    }
}

@Composable
fun panelBorder(): BorderStroke? = when (LocalSettings.current.style) {
    UiStyle.GLASS -> BorderStroke(
        1.dp,
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.8f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.4f))),
    )
    UiStyle.DOTS -> BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
    else -> null
}

/** Text drawn on a panel. */
@Composable
fun panelContentColor(): Color = when (LocalSettings.current.style) {
    UiStyle.GLASS, UiStyle.DOTS -> Color.White
    else -> MaterialTheme.colorScheme.onSurface
}

// Own 3x5 digits, one bit per dot, row by row.
private val DIGITS = listOf(
    "111101101101111", "010110010010111", "111001111100111", "111001111001111", "101101111001001",
    "111100111001111", "111100111101111", "111001001001001", "111101111101111", "111101111001111",
)

@Composable
private fun DotTime(text: String) {
    Canvas(Modifier.width(230.dp).height(70.dp)) {
        val step = size.height / 5
        val columns = text.sumOf { (if (it == ':') 2 else 4).toInt() } - 1
        var x = (size.width - columns * step) / 2 + step / 2
        text.forEach { char ->
            if (char == ':') {
                drawCircle(Color.Red, step * 0.38f, Offset(x, step * 1.5f))
                drawCircle(Color.Red, step * 0.38f, Offset(x, step * 3.5f))
                x += step * 2
            } else {
                val bits = DIGITS[char.digitToInt()]
                bits.forEachIndexed { i, bit ->
                    val center = Offset(x + (i % 3) * step, (i / 3) * step + step / 2)
                    drawCircle(Color.White.copy(alpha = if (bit == '1') 1f else 0.12f), step * 0.38f, center)
                }
                x += step * 4
            }
        }
    }
}

@Composable
private fun AnalogTime(now: Long) {
    val accent = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(104.dp)) {
        val time = Calendar.getInstance().apply { timeInMillis = now }
        val radius = size.minDimension / 2
        drawCircle(Color.Black.copy(alpha = 0.35f), radius)
        fun hand(turn: Float, length: Float, width: Float, color: Color) {
            val angle = turn * 2 * Math.PI.toFloat() - Math.PI.toFloat() / 2
            drawLine(color, center, center + Offset(cos(angle), sin(angle)) * (radius * length), width, StrokeCap.Round)
        }
        repeat(12) {
            val angle = it / 12f * 2 * Math.PI.toFloat()
            drawCircle(Color.White, 2.dp.toPx(), center + Offset(cos(angle), sin(angle)) * (radius * 0.85f))
        }
        val minute = time.get(Calendar.MINUTE)
        hand((time.get(Calendar.HOUR) + minute / 60f) / 12f, 0.5f, 5.dp.toPx(), Color.White)
        hand(minute / 60f, 0.75f, 3.dp.toPx(), Color.White)
        hand(time.get(Calendar.SECOND) / 60f, 0.82f, 1.5.dp.toPx(), accent)
    }
}

/**
 * A pane of "liquid glass": tinted body, bright rim and a highlight that drifts across.
 * The wallpaper behind it is not refracted: an app cannot read those pixels.
 */
@Composable
private fun GlassTime(text: String) {
    val motion = LocalMotion.current
    val shine = if (motion.expressive) {
        rememberInfiniteTransition(label = "glass").animateFloat(
            -0.5f, 1.5f, infiniteRepeatable(tween(5000, easing = LinearEasing)), label = "shine",
        )
    } else null
    val shape = RoundedCornerShape(36.dp)
    Box(
        Modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))))
            .drawWithContent {
                drawContent()
                // Read in the draw phase only, so the drift never recomposes.
                val x = size.width * (shine?.value ?: 0.3f)
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent),
                        start = Offset(x - size.height, 0f),
                        end = Offset(x + size.height, size.height),
                    )
                )
            }
            .border(
                1.5.dp,
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.9f), Color.White.copy(alpha = 0.1f), Color.White.copy(alpha = 0.5f))),
                shape,
            )
            .padding(horizontal = 24.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.displayLarge.copy(
                brush = Brush.verticalGradient(listOf(Color.White, Color.White.copy(alpha = 0.6f))),
            ),
        )
    }
}

@Composable
fun ClockFace(now: Long) {
    val context = LocalContext.current
    val date = Date(now)
    when (LocalSettings.current.clock) {
        ClockStyle.DIGITAL -> Text(
            DateFormat.getTimeFormat(context).format(date),
            style = MaterialTheme.typography.displayLarge,
            color = Color.White,
        )
        ClockStyle.DOTS -> DotTime(
            DateFormat.format(if (DateFormat.is24HourFormat(context)) "HH:mm" else "hh:mm", date).toString()
        )
        ClockStyle.ANALOG -> AnalogTime(now)
        ClockStyle.GLASS -> GlassTime(DateFormat.getTimeFormat(context).format(date))
    }
}

/** Next alarm set in any clock app, or null. */
@Composable
fun nextAlarm(now: Long): String? {
    val context = LocalContext.current
    return remember(now / 60_000) {
        context.getSystemService(AlarmManager::class.java).nextAlarmClock?.let {
            DateFormat.format("EEE " + if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a", it.triggerTime).toString()
        }
    }
}
