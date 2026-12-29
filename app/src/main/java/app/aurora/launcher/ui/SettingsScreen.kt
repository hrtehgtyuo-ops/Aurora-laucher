package app.aurora.launcher.ui

import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.aurora.launcher.MainActivity
import app.aurora.launcher.MainViewModel
import app.aurora.launcher.data.AppEntry
import app.aurora.launcher.data.ClockStyle
import app.aurora.launcher.data.UiStyle
import app.aurora.launcher.data.DotsService
import app.aurora.launcher.data.DrawerSort
import app.aurora.launcher.data.Gesture
import app.aurora.launcher.data.IconShape
import app.aurora.launcher.data.MotionLevel
import app.aurora.launcher.data.ThemeMode
import kotlin.math.roundToInt

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 24.dp, bottom = 4.dp),
    )
}

@Composable
fun <T> Choice(title: String, options: List<T>, selected: T, name: (T) -> String, onPick: (T) -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach {
                FilterChip(selected = it == selected, onClick = { onPick(it) }, label = { Text(name(it)) })
            }
        }
    }
}

/** Commits on release, so a grid reflow does not run for every intermediate value. */
@Composable
fun IntSlider(title: String, value: Int, range: IntRange, step: Int, onChange: (Int) -> Unit) {
    var position by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column {
        Text("$title: ${position.roundToInt()}")
        Slider(
            value = position,
            onValueChange = { position = it },
            onValueChangeFinished = { onChange(position.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first) / step - 1,
        )
    }
}

@Composable
private fun Toggle(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel, apps: List<AppEntry>, onClose: () -> Unit) {
    val s = LocalSettings.current
    val activity = LocalActivity.current as MainActivity
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        if (it != null) vm.backup(it)
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) vm.restore(it)
    }
    val hidden = apps.filter { it.key in s.hidden }
    val packs = remember { vm.icons.packs.installed() }
    val theme = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) vm.loadTheme(it)
    }
    val live = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) vm.liveWallpaper(it)
    }
    var sub by remember { mutableStateOf("") }
    if (sub.isNotEmpty()) {
        BackHandler {
            sub = when (sub) {
                "about" -> ""
                "game" -> "space"
                else -> "about"
            }
        }
        when (sub) {
            "about" -> AboutScreen(onStudio = { sub = "studio" }, onSpace = { sub = "space" }, onRain = { sub = "rain" }, onClose = { sub = "" })
            "studio" -> StudioScreen(vm) { sub = "about" }
            "rain" -> RainScreen { sub = "about" }
            "game" -> GameScreen { sub = "space" }
            else -> SpaceScreen(onGame = { sub = "game" }) { sub = "about" }
        }
        return
    }

    Surface(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.systemBarsPadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Настройки", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Закрыть") }
                }
            }
            item { Button(onClick = { activity.requestDefaultLauncher() }) { Text("Лаунчер по умолчанию") } }
            item { Choice("Тема", ThemeMode.entries, s.theme, { it.title }) { v -> vm.update { it.copy(theme = v) } } }

            item { Section("Оформление") }
            item { Choice("Стиль", UiStyle.entries, s.style, { it.title }) { v -> vm.update { it.copy(style = v) } } }
            item { Choice("Часы", ClockStyle.entries, s.clock, { it.title }) { v -> vm.update { it.copy(clock = v) } } }
            item { Button(onClick = { theme.launch(arrayOf("*/*")) }) { Text("Загрузить тему (.mtz, .zth, zip)") } }
            item { Button(onClick = { live.launch(arrayOf("image/gif", "video/*")) }) { Text("Обои из GIF или видео") } }
            item {
                val options = listOf("" to "Системные") + packs
                Choice("Набор значков", options, options.firstOrNull { it.first == s.iconPack } ?: options[0], { it.second }) { v ->
                    vm.update { it.copy(iconPack = v.first) }
                }
            }
            if (s.themeStamp != 0L) item {
                OutlinedButton(onClick = { vm.update { it.copy(themeStamp = 0) } }) { Text("Убрать значки темы") }
            }

            item { Section("Сетка") }
            item { IntSlider("Столбцы", s.cols, 3..6, 1) { vm.setGrid(it, s.rows) } }
            item { IntSlider("Строки", s.rows, 4..8, 1) { vm.setGrid(s.cols, it) } }

            item { Toggle("Заблокировать раскладку", s.lockLayout) { v -> vm.update { it.copy(lockLayout = v) } } }
            item { Choice("Сортировка меню приложений", DrawerSort.entries, s.sort, { it.title }) { v -> vm.update { it.copy(sort = v) } } }

            item { Section("Уведомления") }
            item { Toggle("Точки на значках", s.dots) { v -> vm.update { it.copy(dots = v) } } }
            item {
                if (s.dots && !DotsService.enabled(activity)) {
                    OutlinedButton(onClick = {
                        runCatching { activity.startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                    }) { Text("Дать доступ к уведомлениям") }
                }
            }

            item { Toggle("Боковая умная панель", s.sidePanel) { v -> vm.update { it.copy(sidePanel = v) } } }

            item {
                OutlinedButton(onClick = { vm.addAllToHome(apps.filter { it.key !in s.hidden }.map { it.key }) }) {
                    Text("Разложить все приложения по экранам")
                }
            }

            item { Section("Значки") }
            item { IntSlider("Размер", s.iconSize, 40..72, 4) { v -> vm.update { it.copy(iconSize = v) } } }
            item { Choice("Форма", IconShape.entries, s.shape, { it.title }) { v -> vm.update { it.copy(shape = v) } } }
            item { Toggle("Тематические значки (Android 13+)", s.themedIcons) { v -> vm.update { it.copy(themedIcons = v) } } }
            item { Toggle("Подписи", s.labels) { v -> vm.update { it.copy(labels = v) } } }

            item { Section("Жесты") }
            item { Choice("Свайп вниз", Gesture.entries, s.swipeDown, { it.title }) { v -> vm.update { it.copy(swipeDown = v) } } }
            item { Choice("Двойное касание", Gesture.entries, s.doubleTap, { it.title }) { v -> vm.update { it.copy(doubleTap = v) } } }

            item { Section("Анимации") }
            item { Choice("Уровень", MotionLevel.entries, s.motion, { it.title }) { v -> vm.update { it.copy(motion = v) } } }
            item {
                Text(
                    "Если анимации отключены в системе, они выключены и здесь.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            item { Section("Скрытые приложения") }
            if (hidden.isEmpty()) item { Text("Скрытых нет. Скрыть можно долгим нажатием в меню приложений.") }
            items(hidden, key = { it.key }) { app ->
                ListItem(
                    leadingContent = { AppIcon(app, 40.dp) },
                    headlineContent = { Text(app.label) },
                    trailingContent = {
                        OutlinedButton(onClick = { vm.update { it.copy(hidden = it.hidden - app.key) } }) { Text("Вернуть") }
                    },
                )
            }

            item { OutlinedButton(onClick = { sub = "about" }) { Text("О приложении") } }

            item { Section("Резервная копия") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { export.launch("aurora-backup.json") }) { Text("Сохранить") }
                    OutlinedButton(onClick = { import.launch(arrayOf("application/json", "application/octet-stream")) }) {
                        Text("Восстановить")
                    }
                }
            }
            item {
                Text(
                    "Заметки сохраняются открытым текстом. Виджеты в копию не входят.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 32.dp),
                )
            }
        }
    }
}
