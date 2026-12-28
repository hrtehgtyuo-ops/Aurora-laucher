package app.aurora.launcher.ui

import android.Manifest
import android.appwidget.AppWidgetHostView
import android.content.Intent
import android.os.Bundle
import android.provider.AlarmClock
import android.text.format.DateFormat
import android.util.SizeF
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aurora.launcher.MainActivity
import app.aurora.launcher.MainViewModel
import app.aurora.launcher.core.GridMath
import app.aurora.launcher.data.AppEntry
import app.aurora.launcher.data.ClockStyle
import app.aurora.launcher.data.DOCK_PAGE
import app.aurora.launcher.data.Item
import app.aurora.launcher.data.ItemType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** The item under the finger. Offset is read only in layout, so dragging does not recompose. */
private class DragState {
    var item by mutableStateOf<Item?>(null)
    var start = Offset.Zero
    var size = IntSize.Zero
    var offset by mutableStateOf(Offset.Zero)

    fun clear() {
        item = null
        offset = Offset.Zero
    }
}

private class HomeContext(
    val vm: MainViewModel,
    val apps: Map<String, AppEntry>,
    val items: List<Item>,
    val edit: Boolean,
    val drag: DragState,
    val onEdit: (Boolean) -> Unit,
    val onFolder: (Long, Rect) -> Unit,
    val onDrop: () -> Unit,
)

@Composable
fun HomeScreen(
    vm: MainViewModel,
    pager: PagerState,
    apps: Map<String, AppEntry>,
    items: List<Item>,
    edit: Boolean,
    onEdit: (Boolean) -> Unit,
    onFolder: (Long, Rect) -> Unit,
    onSettings: () -> Unit,
    onDoubleTap: () -> Unit,
) {
    val settings = LocalSettings.current
    val motion = LocalMotion.current
    val activity = LocalActivity.current as MainActivity
    val drag = remember { DragState() }
    val root = remember { CoordsRef() }
    val dock = remember { CoordsRef() }
    val trash = remember { CoordsRef() }
    val grids = remember { HashMap<Int, CoordsRef>() }
    var picker by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val edge = with(LocalDensity.current) { 24.dp.toPx() }

    val drop = drop@{
        val item = drag.item ?: return@drop
        val topLeft = drag.start + drag.offset
        val center = topLeft + Offset(drag.size.width / 2f, drag.size.height / 2f)
        val page = pager.currentPage - 1
        val width = root.bounds.width
        val grid = grids[page]?.bounds
        val dockArea = dock.bounds
        when {
            trash.bounds.contains(center) -> {
                if (item.type == ItemType.WIDGET) activity.deleteWidget(item.widgetId)
                vm.remove(item)
            }
            dockArea.contains(center) -> {
                val cx = (center.x - dockArea.left) / (dockArea.width / settings.cols)
                vm.drop(item.id, DOCK_PAGE, cx.toInt(), 0, GridMath.isCenter(cx, 0.5f))
            }
            // Releasing at a screen edge moves the item to the neighbouring page.
            center.x < edge && page > 0 -> {
                vm.moveToPage(item, page - 1)
                scope.launch { pager.animateScrollToPage(page) }
            }
            center.x > width - edge && page >= 0 -> {
                vm.moveToPage(item, page + 1)
                scope.launch { pager.animateScrollToPage(page + 2) }
            }
            grid != null && grid.contains(center) -> {
                val cellW = grid.width / settings.cols
                val cellH = grid.height / settings.rows
                if (item.spanX == 1 && item.spanY == 1) {
                    val cx = (center.x - grid.left) / cellW
                    val cy = (center.y - grid.top) / cellH
                    vm.drop(item.id, page, cx.toInt(), cy.toInt(), GridMath.isCenter(cx, cy))
                } else {
                    val x = ((topLeft.x - grid.left) / cellW).roundToInt()
                    val y = ((topLeft.y - grid.top) / cellH).roundToInt()
                    vm.drop(item.id, page, x, y, false)
                }
            }
        }
        drag.clear()
    }
    val currentDrop by rememberUpdatedState(drop)
    val home = HomeContext(vm, apps, items, edit, drag, onEdit, onFolder, { currentDrop() })

    val editing by rememberUpdatedState(edit)
    val setEdit by rememberUpdatedState(onEdit)
    val doubleTap by rememberUpdatedState(onDoubleTap)

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { root.value = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { if (editing) setEdit(false) },
                    onDoubleTap = { doubleTap() },
                    onLongPress = { setEdit(true) },
                )
            }
    ) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            // Fixed height, so entering edit mode never shifts the grid under the finger.
            Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
                androidx.compose.animation.AnimatedVisibility(edit, enter = fadeIn(motion.spec()), exit = fadeOut(motion.spec())) {
                    if (drag.item != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = CircleShape,
                            modifier = Modifier.onGloballyPositioned { trash.value = it },
                        ) {
                            Row(Modifier.padding(horizontal = 40.dp, vertical = 14.dp)) {
                                Icon(Icons.Default.Delete, null)
                                Text("  Убрать с экрана")
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { picker = true }) { Text("Виджеты") }
                            FilledTonalButton(onClick = onSettings) { Text("Настройки") }
                            FilledTonalButton(onClick = { onEdit(false) }) { Text("Готово") }
                        }
                    }
                }
            }

            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f),
                userScrollEnabled = drag.item == null,
                beyondViewportPageCount = 1,
            ) { index ->
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        if (!motion.expressive) return@graphicsLayer
                        val distance = (pager.currentPage - index) + pager.currentPageOffsetFraction
                        val amount = abs(distance).coerceAtMost(1f)
                        scaleX = 1f - 0.1f * amount
                        scaleY = 1f - 0.1f * amount
                        alpha = 1f - 0.5f * amount
                        rotationY = distance.coerceIn(-1f, 1f) * 10f
                    }
                ) {
                    if (index == 0) Feed(vm, apps)
                    else PageGrid(home, index - 1, grids.getOrPut(index - 1) { CoordsRef() })
                }
            }

            Row(Modifier.align(Alignment.CenterHorizontally).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(pager.pageCount) { i ->
                    val selected = i == pager.currentPage
                    val alpha by animateFloatAsState(if (selected) 1f else 0.4f, motion.spec(), label = "dot")
                    Box(Modifier.size(7.dp).graphicsLayer { this.alpha = alpha }.background(Color.White, CircleShape))
                }
            }

            Surface(
                color = panelColor(),
                border = panelBorder(),
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.fillMaxWidth().padding(8.dp).height((settings.iconSize + 24).dp),
            ) {
                BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { dock.value = it }) {
                    val slot = maxWidth / settings.cols
                    items.filter { it.page == DOCK_PAGE }.forEach { item ->
                        key(item.id) {
                            GridItem(home, item, Modifier.offset(x = slot * item.x).size(slot, maxHeight), label = false)
                        }
                    }
                }
            }
        }

        // Drag ghost, drawn above pager and dock.
        drag.item?.let { item ->
            val density = LocalDensity.current
            val width = with(density) { drag.size.width.toDp() }
            val height = with(density) { drag.size.height.toDp() }
            Box(
                Modifier
                    .offset { (drag.start + drag.offset - (root.value?.positionInRoot() ?: Offset.Zero)).round() }
                    .size(width, height)
                    .graphicsLayer { scaleX = 1.12f; scaleY = 1.12f; alpha = 0.92f },
                contentAlignment = Alignment.Center,
            ) { ItemContent(home, item, Modifier, label = false, preview = true) }
        }
    }

    if (picker) {
        WidgetPicker(onDismiss = { picker = false }) { info ->
            picker = false
            activity.addWidget(info, (pager.currentPage - 1).coerceAtLeast(0))
        }
    }
}

@Composable
private fun PageGrid(home: HomeContext, page: Int, coords: CoordsRef) {
    val settings = LocalSettings.current
    val motion = LocalMotion.current
    BoxWithConstraints(
        Modifier.fillMaxSize().padding(horizontal = 8.dp).onGloballyPositioned { coords.value = it }
    ) {
        val cellW = maxWidth / settings.cols
        val cellH = maxHeight / settings.rows
        val cellWpx = constraints.maxWidth / settings.cols
        val cellHpx = constraints.maxHeight / settings.rows
        home.items.filter { it.page == page }.forEach { item ->
            key(item.id) {
                val position by animateIntOffsetAsState(
                    IntOffset(item.x * cellWpx, item.y * cellHpx),
                    motion.spec(IntOffset(1, 1)),
                    label = "cell",
                )
                GridItem(home, item, Modifier.offset { position }.size(cellW * item.spanX, cellH * item.spanY))
            }
        }
    }
}

@Composable
private fun GridItem(home: HomeContext, item: Item, modifier: Modifier, label: Boolean = LocalSettings.current.labels) {
    val motion = LocalMotion.current
    val coords = remember { CoordsRef() }
    val context by rememberUpdatedState(home)
    val scale by animateFloatAsState(if (home.edit) 0.9f else 1f, motion.spec(), label = "edit")
    val dragged = home.drag.item?.id == item.id

    val locked = LocalSettings.current.lockLayout
    val gesture = if (locked) Modifier else Modifier.pointerInput(item) {
        detectDragGesturesAfterLongPress(
            onDragStart = {
                val layout = coords.value ?: return@detectDragGesturesAfterLongPress
                context.drag.start = layout.positionInRoot()
                context.drag.size = layout.size
                context.drag.offset = Offset.Zero
                context.drag.item = item
                context.onEdit(true)
            },
            onDrag = { change, amount -> change.consume(); context.drag.offset += amount },
            onDragEnd = { context.onDrop() },
            onDragCancel = { context.drag.clear() },
        )
    }

    Box(
        modifier
            .onGloballyPositioned { coords.value = it }
            .graphicsLayer {
                alpha = if (dragged) 0f else 1f
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center,
    ) {
        ItemContent(home, item, gesture, label, preview = false)
        if (home.edit && !locked) {
            RemoveBadge(home, item)
            if (item.type != ItemType.APP && item.page != DOCK_PAGE) {
                Row(Modifier.align(Alignment.BottomCenter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ResizeButton("↔") { home.vm.resize(item, true) }
                    ResizeButton("↕") { home.vm.resize(item, false) }
                }
            }
        }
    }
}

@Composable
private fun ResizeButton(symbol: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
        Text(symbol, Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
    }
}

@Composable
private fun BoxScope.RemoveBadge(home: HomeContext, item: Item) {
    val activity = LocalActivity.current as MainActivity
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .size(26.dp)
            .background(MaterialTheme.colorScheme.errorContainer, CircleShape)
            .clickable {
                if (item.type == ItemType.WIDGET) activity.deleteWidget(item.widgetId)
                home.vm.remove(item)
            },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Default.Close, "Убрать", Modifier.size(16.dp), MaterialTheme.colorScheme.onErrorContainer) }
}

@Composable
private fun ItemContent(home: HomeContext, item: Item, gesture: Modifier, label: Boolean, preview: Boolean) {
    val motion = LocalMotion.current
    val activity = LocalActivity.current as MainActivity
    when (item.type) {
        ItemType.APP -> {
            val app = home.apps[item.appKey] ?: return
            AppTile(app, Modifier.fillMaxSize(), gesture, label) { bounds ->
                if (!home.edit) activity.launch(app, bounds, motion.level)
            }
        }
        ItemType.FOLDER -> {
            val children = home.items.filter { it.folderId == item.id }.sortedBy { it.x }.mapNotNull { home.apps[it.appKey] }
            val size = LocalSettings.current.iconSize.dp
            if (item.spanX > 1 || item.spanY > 1) {
                LargeFolder(home, item, children, gesture, label)
                return
            }
            PressableTile(Modifier.fillMaxSize(), gesture, onClick = { home.onFolder(item.id, it) }) {
                Column(
                    Modifier
                        .size(size)
                        .background(panelColor(), RoundedCornerShape(size * 0.3f))
                        .padding(size * 0.1f),
                    verticalArrangement = Arrangement.spacedBy(size * 0.06f),
                ) {
                    children.take(4).chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(size * 0.06f)) {
                            row.forEach { AppIcon(it, size * 0.37f) }
                        }
                    }
                }
                if (label) TileLabel(item.title, Color.White)
            }
        }
        ItemType.CLOCK -> ClockWidget(home.vm, Modifier.fillMaxSize().padding(6.dp), gesture)
        ItemType.WIDGET -> {
            if (preview) {
                Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxSize()) {
                    Box(contentAlignment = Alignment.Center) { Text("Виджет") }
                }
            } else {
                SystemWidget(item.widgetId, Modifier.fillMaxSize().padding(6.dp))
                // In edit mode an overlay takes the touches away from the widget.
                if (home.edit) Box(Modifier.fillMaxSize().then(gesture))
            }
        }
    }
}

@Composable
private fun LargeFolder(home: HomeContext, item: Item, children: List<AppEntry>, gesture: Modifier, label: Boolean) {
    val motion = LocalMotion.current
    val activity = LocalActivity.current as MainActivity
    PressableTile(Modifier.fillMaxSize().padding(6.dp), gesture, onClick = { home.onFolder(item.id, it) }) {
        Surface(
            color = panelColor(),
            border = panelBorder(),
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.fillMaxWidth().fillMaxHeight(if (label) 0.84f else 1f),
        ) {
            BoxWithConstraints(Modifier.padding(8.dp), contentAlignment = Alignment.Center) {
                val perRow = if (item.spanX > 2) 4 else 3
                val side = minOf(maxWidth / perRow, maxHeight / 3) * 0.86f
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    children.take(perRow * 3).chunked(perRow).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEach { app ->
                                val open = if (home.edit) Modifier
                                else Modifier.clickable { activity.launch(app, null, motion.level) }
                                AppIcon(app, side, open)
                            }
                        }
                    }
                }
            }
        }
        if (label) TileLabel(item.title, Color.White)
    }
}

@Composable
private fun SystemWidget(id: Int, modifier: Modifier) {
    val activity = LocalActivity.current as MainActivity
    BoxWithConstraints(modifier) {
        val size = SizeF(maxWidth.value, maxHeight.value)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { activity.widgetView(id) ?: android.view.View(it) },
            update = { (it as? AppWidgetHostView)?.updateAppWidgetSize(Bundle(), listOf(size)) },
        )
    }
}

@Composable
private fun ClockWidget(vm: MainViewModel, modifier: Modifier, gesture: Modifier) {
    val context = LocalContext.current
    val weather by vm.weather.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val analog = LocalSettings.current.clock == ClockStyle.ANALOG
    LaunchedEffect(analog) {
        while (true) {
            now = System.currentTimeMillis()
            delay(if (analog) 1000 - now % 1000 else 60_000 - now % 60_000)
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) vm.refreshWeather(force = true)
    }
    Column(
        modifier.clickable { runCatching { context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS)) } }.then(gesture),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ClockFace(now)
        Text(
            DateFormat.format("EEEE, d MMMM", now).toString(),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
        )
        nextAlarm(now)?.let { Text("Будильник: $it", style = MaterialTheme.typography.bodySmall, color = Color.White) }
        val current = weather
        Text(
            if (current != null) "${current.temperature}° · ${current.description}" else "Погода: нажмите, чтобы включить",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            modifier = Modifier
                .clickable {
                    if (current == null) permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    else vm.refreshWeather(force = true)
                }
                .padding(4.dp),
        )
    }
}
