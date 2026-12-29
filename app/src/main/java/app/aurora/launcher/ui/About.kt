package app.aurora.launcher.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.aurora.launcher.R
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AboutScreen(onStudio: () -> Unit, onSpace: () -> Unit, onRain: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    var taps by remember { mutableIntStateOf(0) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("О приложении", style = MaterialTheme.typography.headlineMedium)
            Text("Aurora Launcher", style = MaterialTheme.typography.titleLarge)
            Text("«${stringResource(R.string.slogan)}»", color = MaterialTheme.colorScheme.primary)
            ListItem(
                headlineContent = { Text("Версия $version") },
                modifier = Modifier.combinedClickable(
                    onLongClick = onRain,
                    onClick = {
                        taps++
                        if (taps >= 3) {
                            taps = 0
                            onSpace()
                        }
                    },
                ),
            )
            ListItem(
                headlineContent = { Text("спид123") },
                supportingContent = { Text("Автор") },
                modifier = Modifier.clickable(onClick = onStudio),
            )
            ListItem(
                headlineContent = { Text("Phone Studio") },
                supportingContent = { Text("Студия") },
                modifier = Modifier.clickable(onClick = onStudio),
            )
            OutlinedButton(onClick = onClose) { Text("Назад") }
        }
    }
}

private val ACCENTS = listOf(
    "Из обоев" to 0, "Красный" to 0xFFE5332A.toInt(), "Оранжевый" to 0xFFFF8A00.toInt(), "Зелёный" to 0xFF2EB872.toInt(),
    "Голубой" to 0xFF2D9CFF.toInt(), "Фиолетовый" to 0xFF8E5BFF.toInt(), "Розовый" to 0xFFFF4F9A.toInt(),
)

private const val CODE_URL = "https://github.dev/hrtehgtyuo-ops/Aurora-laucher"

/** Look of the launcher in one place. Code is edited in the repository and rebuilt by CI. */
@Composable
fun StudioScreen(vm: app.aurora.launcher.MainViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val s = LocalSettings.current
    Surface(Modifier.fillMaxSize()) {
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.systemBarsPadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text("Phone Studio", style = MaterialTheme.typography.headlineMedium) }
            item { Choice("Стиль", app.aurora.launcher.data.UiStyle.entries, s.style, { it.title }) { v -> vm.update { it.copy(style = v) } } }
            item { Choice("Часы", app.aurora.launcher.data.ClockStyle.entries, s.clock, { it.title }) { v -> vm.update { it.copy(clock = v) } } }
            item { Choice("Акцент", ACCENTS, ACCENTS.firstOrNull { it.second == s.accent } ?: ACCENTS[0], { it.first }) { v -> vm.update { it.copy(accent = v.second) } } }
            item { IntSlider("Скругление", s.corner, 8..48, 4) { v -> vm.update { it.copy(corner = v) } } }
            item { IntSlider("Плотность панелей, %", s.panelAlpha, 10..100, 5) { v -> vm.update { it.copy(panelAlpha = v) } } }
            item {
                Text("Код меняется в репозитории на GitHub. После сохранения новый APK соберётся сам и появится в релизах.")
            }
            item {
                Button(
                    onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CODE_URL))) } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Открыть редактор кода") }
            }
            item { OutlinedButton(onClick = onClose, modifier = Modifier.padding(bottom = 32.dp)) { Text("Назад") } }
        }
    }
}

/** Easter egg: a moon labelled GitHub circles a star labelled Claude. */
@Composable
fun SpaceScreen(onGame: () -> Unit, onClose: () -> Unit) {
    val motion = LocalMotion.current
    var starTaps by remember { mutableIntStateOf(0) }
    var novas by remember { mutableIntStateOf(0) }
    val burst = remember { Animatable(0f) }
    LaunchedEffect(novas) {
        if (novas == 0) return@LaunchedEffect
        burst.snapTo(0f)
        if (motion.level != app.aurora.launcher.data.MotionLevel.OFF) burst.animateTo(1f, tween(1400))
    }
    val transition = rememberInfiniteTransition(label = "space")
    val turn = transition.animateFloat(
        0f, if (motion.level == app.aurora.launcher.data.MotionLevel.OFF) 0f else 6.2831855f,
        infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "orbit",
    )
    val stars = remember { val r = Random(7); List(160) { Offset(r.nextFloat(), r.nextFloat()) to r.nextFloat() } }
    Box(Modifier.fillMaxSize().background(Color(0xFF05041A)).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            stars.forEach { (p, b) ->
                drawCircle(Color.White.copy(alpha = 0.2f + 0.7f * b), 1f + 2f * b, Offset(p.x * size.width, p.y * size.height))
            }
            val rx = 140.dp.toPx()
            val ry = 70.dp.toPx()
            drawOval(Color.White.copy(alpha = 0.2f), center - Offset(rx, ry), Size(rx * 2, ry * 2), style = Stroke(1.dp.toPx()))
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFFFD9B0), Color(0xFFE08050), Color.Transparent), center, 80.dp.toPx()),
                80.dp.toPx(),
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            val p = burst.value
            if (p <= 0f || p >= 1f) return@Canvas
            repeat(60) { i ->
                val angle = i / 60f * 6.2831855f
                val distance = p * (120 + (i * 37) % 220).dp.toPx()
                val color = Color.hsv((i * 47f) % 360f, 0.6f, 1f, 1f - p)
                drawCircle(color, 4.dp.toPx(), center + Offset(cos(angle), sin(angle)) * distance)
            }
        }
        Box(
            Modifier
                .size(120.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .clickable {
                    starTaps++
                    if (starTaps >= 5) {
                        starTaps = 0
                        novas++
                    }
                },
            contentAlignment = Alignment.Center,
        ) { Text("Claude", style = MaterialTheme.typography.titleLarge, color = Color(0xFF2A0F05)) }
        Box(
            Modifier
                .offset { IntOffset((cos(turn.value) * 140.dp.toPx()).roundToInt(), (sin(turn.value) * 70.dp.toPx()).roundToInt()) }
                .background(Color(0xFFE6E6F0), androidx.compose.foundation.shape.CircleShape)
                .clickable(onClick = onGame)
                .padding(horizontal = 14.dp, vertical = 24.dp),
        ) { Text("GitHub", color = Color.Black) }
        Snow()
        Text("Нажмите, чтобы вернуться", color = Color.White, modifier = Modifier.align(Alignment.BottomCenter).padding(48.dp))
    }
}
