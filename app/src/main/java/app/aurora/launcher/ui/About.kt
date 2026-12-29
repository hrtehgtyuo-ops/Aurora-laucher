package app.aurora.launcher.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.aurora.launcher.R
import androidx.compose.ui.unit.dp

@Composable
fun AboutScreen(onStudio: () -> Unit, onEgg: () -> Unit, onClose: () -> Unit) {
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
                modifier = Modifier.clickable {
                    taps++
                    if (taps >= 3) {
                        taps = 0
                        onEgg()
                    }
                },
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
