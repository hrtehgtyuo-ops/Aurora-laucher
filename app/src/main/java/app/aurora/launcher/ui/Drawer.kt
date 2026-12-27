package app.aurora.launcher.ui

import android.content.pm.ApplicationInfo
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aurora.launcher.MainActivity
import app.aurora.launcher.MainViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aurora.launcher.data.AppEntry
import app.aurora.launcher.data.DrawerSort
import app.aurora.launcher.data.UiStyle
import kotlinx.coroutines.launch

private enum class Category(val title: String) {
    ALL("Все"), GAMES("Игры"), SOCIAL("Общение"), MEDIA("Медиа"), WORK("Работа"), MAPS("Карты"), OTHER("Прочее");

    fun matches(app: AppEntry) = this == ALL || this == of(app.category)

    companion object {
        fun of(category: Int) = when (category) {
            ApplicationInfo.CATEGORY_GAME -> GAMES
            ApplicationInfo.CATEGORY_SOCIAL -> SOCIAL
            ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_IMAGE -> MEDIA
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> WORK
            ApplicationInfo.CATEGORY_MAPS -> MAPS
            else -> OTHER
        }
    }
}

private fun letter(app: AppEntry) = app.label.firstOrNull()?.takeIf { it.isLetter() }?.uppercaseChar() ?: '#'

@Composable
fun Drawer(
    vm: MainViewModel,
    apps: List<AppEntry>,
    nestedScroll: NestedScrollConnection,
    modifier: Modifier,
    onSearch: () -> Unit,
    onClose: () -> Unit,
) {
    val settings = LocalSettings.current
    var category by remember { mutableStateOf(Category.ALL) }
    val categories = remember(apps) { Category.entries.filter { c -> apps.any { c.matches(it) } } }
    val stats by vm.stats.collectAsStateWithLifecycle()
    val shown = remember(apps, category, settings.sort, stats) {
        val filtered = apps.filter { category.matches(it) }
        when (settings.sort) {
            DrawerSort.NAME -> filtered
            DrawerSort.INSTALLED -> filtered.sortedByDescending { it.installed }
            DrawerSort.USAGE -> {
                val counts = stats.associate { it.appKey to it.count }
                filtered.sortedByDescending { counts[it.key] ?: 0 }
            }
        }
    }
    val letters = remember(shown) { shown.map(::letter).distinct() }
    val grid = rememberLazyGridState()
    val dark = settings.style == UiStyle.DOTS || settings.style == UiStyle.GLASS
    val drawerColor = if (dark) Color.Black.copy(alpha = if (settings.style == UiStyle.DOTS) 0.97f else 0.72f)
    else MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
    val drawerContent = if (dark) Color.White else MaterialTheme.colorScheme.onSurface
    val scope = rememberCoroutineScope()

    Surface(modifier.fillMaxSize(), color = drawerColor, contentColor = drawerContent) {
        Column(Modifier.statusBarsPadding()) {
            Surface(
                onClick = onSearch,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                Row(Modifier.padding(16.dp)) {
                    Icon(Icons.Default.Search, null)
                    Text("  Поиск")
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                categories.forEach {
                    FilterChip(selected = it == category, onClick = { category = it }, label = { Text(it.title) })
                }
            }
            Row(Modifier.weight(1f)) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(settings.cols),
                    state = grid,
                    modifier = Modifier.weight(1f).fillMaxHeight().nestedScroll(nestedScroll),
                ) {
                    items(shown, key = { it.key }) { app ->
                        DrawerApp(vm, app, drawerContent, Modifier.animateItem().padding(vertical = 10.dp), onClose)
                    }
                }
                if (settings.sort == DrawerSort.NAME) AlphabetBar(letters) { picked ->
                    val index = shown.indexOfFirst { letter(it) == picked }
                    if (index >= 0) scope.launch { grid.scrollToItem(index) }
                }
            }
        }
    }
}

@Composable
private fun DrawerApp(vm: MainViewModel, app: AppEntry, labelColor: Color, modifier: Modifier, onClose: () -> Unit) {
    val activity = LocalActivity.current as MainActivity
    val motion = LocalMotion.current
    var menu by remember { mutableStateOf(false) }
    val shortcuts = remember(menu) { if (menu) vm.appActions.shortcuts(app) else emptyList() }
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        AppTile(
            app,
            Modifier.fillMaxWidth(),
            labelColor = labelColor,
            onLongPress = { menu = true },
        ) { activity.launch(app, it, motion.level) }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            fun done() { menu = false }
            shortcuts.forEach { shortcut ->
                DropdownMenuItem(
                    text = { Text(shortcut.shortLabel?.toString().orEmpty()) },
                    onClick = { done(); vm.appActions.startShortcut(shortcut) },
                )
            }
            if (shortcuts.isNotEmpty()) HorizontalDivider()
            DropdownMenuItem(text = { Text("На главный экран") }, onClick = { done(); vm.addApp(app.key, 0); onClose() })
            DropdownMenuItem(text = { Text("Скрыть") }, onClick = { done(); vm.update { it.copy(hidden = it.hidden + app.key) } })
            DropdownMenuItem(text = { Text("О приложении") }, onClick = { done(); vm.appActions.details(app) })
            DropdownMenuItem(text = { Text("Удалить") }, onClick = { done(); vm.appActions.uninstall(app) })
        }
    }
}

/** Touch or slide along the letters to jump through the list. */
@Composable
private fun AlphabetBar(letters: List<Char>, onPick: (Char) -> Unit) {
    val pick by rememberUpdatedState(onPick)
    var active by remember { mutableStateOf<Char?>(null) }
    Column(
        Modifier
            .fillMaxHeight()
            .width(28.dp)
            .pointerInput(letters) {
                awaitEachGesture {
                    var change = awaitFirstDown()
                    while (change.pressed) {
                        if (letters.isNotEmpty()) {
                            val index = (change.position.y / size.height * letters.size).toInt().coerceIn(0, letters.lastIndex)
                            if (active != letters[index]) {
                                active = letters[index]
                                pick(letters[index])
                            }
                        }
                        change.consume()
                        change = awaitPointerEvent().changes.firstOrNull { it.id == change.id } ?: break
                    }
                    active = null
                }
            },
    ) {
        letters.forEach {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    it.toString(),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (it == active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
