package app.aurora.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.aurora.launcher.data.MotionLevel
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.random.Random

/** Seconds since start, updated every frame. Stays at zero when animations are off. */
@Composable
private fun frameSeconds(): () -> Float {
    var time by remember { mutableFloatStateOf(0f) }
    val enabled = LocalMotion.current.level != MotionLevel.OFF
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1_000_000_000f }
    }
    return { time }
}

/** Falls over the hidden screens from 20 December to 10 January. */
@Composable
fun Snow() {
    val season = remember {
        val today = Calendar.getInstance()
        val month = today.get(Calendar.MONTH)
        val day = today.get(Calendar.DAY_OF_MONTH)
        (month == Calendar.DECEMBER && day >= 20) || (month == Calendar.JANUARY && day <= 10)
    }
    if (!season) return
    val flakes = remember { val r = Random(12); List(90) { Triple(r.nextFloat(), r.nextFloat(), 0.4f + r.nextFloat()) } }
    val time = frameSeconds()
    Canvas(Modifier.fillMaxSize()) {
        flakes.forEach { (x, y, speed) ->
            val fall = (y + time() * speed * 0.08f) % 1f
            drawCircle(Color.White.copy(alpha = 0.8f), speed * 2.5.dp.toPx(), Offset(x * size.width, fall * size.height))
        }
    }
}

/** Long press on the version: a rain of dots. */
@Composable
fun RainScreen(onClose: () -> Unit) {
    val drops = remember { val r = Random(3); List(28) { r.nextFloat() to 0.3f + r.nextFloat() } }
    val time = frameSeconds()
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val step = size.width / drops.size
            drops.forEachIndexed { column, (start, speed) ->
                val head = (start + time() * speed * 0.25f) % 1.4f * size.height
                repeat(14) { tail ->
                    val color = if (tail == 0) Color.White else Color(0xFF45E38A).copy(alpha = 1f - tail / 14f)
                    drawCircle(color, step * 0.22f, Offset((column + 0.5f) * step, head - tail * step))
                }
            }
        }
        Text("AURORA", style = MaterialTheme.typography.displayMedium, color = Color.White)
    }
}

/** Tap the satellite as many times as possible in 20 seconds. */
@Composable
fun GameScreen(onClose: () -> Unit) {
    var round by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(0) }
    var left by remember { mutableIntStateOf(20) }
    var jumps by remember { mutableIntStateOf(0) }
    var x by remember { mutableFloatStateOf(0.5f) }
    var y by remember { mutableFloatStateOf(0.5f) }

    fun jump() {
        x = Random.nextFloat()
        y = Random.nextFloat()
        jumps++
    }

    LaunchedEffect(round) {
        score = 0
        left = 20
        while (left > 0) {
            delay(1000)
            left--
        }
        best = maxOf(best, score)
    }
    // A new timer after every jump, so a caught satellite is not moved again at once.
    LaunchedEffect(jumps, left > 0) {
        if (left > 0) {
            delay((1100 - score * 30L).coerceAtLeast(450))
            jump()
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF05041A)).systemBarsPadding()) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(top = 80.dp, bottom = 100.dp)) {
            if (left > 0) {
                Box(
                    Modifier
                        .offset(x = (maxWidth - 72.dp) * x, y = (maxHeight - 72.dp) * y)
                        .size(72.dp)
                        .background(Color(0xFFE6E6F0), CircleShape)
                        .clickable {
                            score++
                            jump()
                        },
                )
            }
        }
        Text(
            if (left > 0) "Поймано: $score · $left с" else "Итог: $score · рекорд: $best",
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            modifier = Modifier.align(Alignment.TopCenter).padding(24.dp),
        )
        Button(
            onClick = { if (left > 0) onClose() else round++ },
            modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp),
        ) { Text(if (left > 0) "Выйти" else "Ещё раз") }
    }
}
