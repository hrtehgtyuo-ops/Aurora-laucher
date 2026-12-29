package app.aurora.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aurora.launcher.R
import app.aurora.launcher.data.MotionLevel
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class Firework(val id: Int, val x: Float, val y: Float, val hue: Float)

/** The easter egg of this version: New Year fireworks. A tap launches one more. */
@Composable
fun FireworksScreen(onClose: () -> Unit) {
    val moving = LocalMotion.current.level != MotionLevel.OFF
    val fireworks = remember { mutableStateListOf<Firework>() }
    val counter = remember { intArrayOf(0) }

    fun launch(x: Float, y: Float) {
        if (fireworks.size >= 12) fireworks.removeAt(0)
        fireworks.add(Firework(counter[0]++, x, y, Random.nextFloat() * 360f))
    }

    LaunchedEffect(moving) {
        while (moving) {
            launch(0.15f + Random.nextFloat() * 0.7f, 0.15f + Random.nextFloat() * 0.5f)
            delay(700)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF070620))
            .pointerInput(Unit) { detectTapGestures { launch(it.x / size.width, it.y / size.height) } },
        contentAlignment = Alignment.Center,
    ) {
        fireworks.forEach { firework -> key(firework.id) { Burst(firework, moving) } }
        Text(
            "С Новым годом!\n«${stringResource(R.string.slogan)}»",
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onClose, modifier = Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(24.dp)) {
            Text("Назад", color = Color.White)
        }
    }
}

@Composable
private fun Burst(firework: Firework, moving: Boolean) {
    val progress = remember { Animatable(if (moving) 0f else 0.6f) }
    LaunchedEffect(Unit) {
        if (moving) progress.animateTo(1f, tween(1500, easing = LinearOutSlowInEasing))
    }
    Canvas(Modifier.fillMaxSize()) {
        val p = progress.value
        if (p >= 1f) return@Canvas
        val origin = Offset(firework.x * size.width, firework.y * size.height)
        repeat(36) { i ->
            val angle = i / 36f * 6.2831855f
            val reach = (if (i % 2 == 0) 130 else 80).dp.toPx() * p
            val fall = Offset(0f, 60.dp.toPx() * p * p)
            val color = Color.hsv(firework.hue, 0.7f, 1f, 1f - p)
            drawCircle(color, 3.dp.toPx(), origin + Offset(cos(angle), sin(angle)) * reach + fall)
        }
    }
}
