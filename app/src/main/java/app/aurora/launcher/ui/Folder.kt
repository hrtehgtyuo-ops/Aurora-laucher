package app.aurora.launcher.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import app.aurora.launcher.MainActivity
import app.aurora.launcher.MainViewModel
import app.aurora.launcher.data.AppEntry
import app.aurora.launcher.data.Item
import kotlinx.coroutines.launch

/** Grows out of the folder icon and shrinks back into it. */
@Composable
fun FolderOverlay(
    vm: MainViewModel,
    opened: OpenFolder,
    apps: Map<String, AppEntry>,
    items: List<Item>,
    page: Int,
    onClosed: () -> Unit,
) {
    val folder = items.firstOrNull { it.id == opened.id }
    if (folder == null) {
        LaunchedEffect(opened) { onClosed() }
        return
    }
    val motion = LocalMotion.current
    val locked = LocalSettings.current.lockLayout
    val activity = LocalActivity.current as MainActivity
    val progress = remember(opened) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var title by remember(folder.id) { mutableStateOf(folder.title) }
    val card = remember { CoordsRef() }
    LaunchedEffect(opened) { progress.animateTo(1f, motion.spec(0.001f)) }

    fun close() {
        if (title != folder.title) vm.rename(folder, title)
        scope.launch {
            progress.animateTo(0f, motion.spec(0.01f))
            onClosed()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(opened, title) { detectTapGestures { close() } },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = 0.45f))
        )
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .imePadding()
                .padding(32.dp)
                .fillMaxWidth()
                .onGloballyPositioned { card.value = it }
                .pointerInput(Unit) { detectTapGestures { } }
                .graphicsLayer {
                    val p = progress.value
                    val bounds = card.value
                    val from = 0.2f
                    scaleX = from + (1 - from) * p
                    scaleY = from + (1 - from) * p
                    alpha = (p * 3).coerceIn(0f, 1f)
                    if (bounds != null) {
                        // Slide from the icon's centre towards the middle of the screen.
                        val parent = bounds.parentLayoutCoordinates?.size
                        if (parent != null) {
                            translationX = (opened.origin.center.x - parent.width / 2f) * (1 - p)
                            translationY = (opened.origin.center.y - parent.height / 2f) * (1 - p)
                        }
                    }
                },
        ) {
            Column(Modifier.padding(16.dp)) {
                TextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleLarge,
                    colors = TextFieldDefaults.colors(
                        unfocusedContainerColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.padding(top = 8.dp)) {
                    items(items.filter { it.folderId == folder.id }.sortedBy { it.x }, key = { it.id }) { child ->
                        val app = apps[child.appKey] ?: return@items
                        var menu by remember { mutableStateOf(false) }
                        Box(Modifier.animateItem().padding(vertical = 8.dp), contentAlignment = Alignment.TopCenter) {
                            AppTile(
                                app,
                                Modifier.fillMaxWidth(),
                                labelColor = MaterialTheme.colorScheme.onSurface,
                                onLongPress = { if (!locked) menu = true },
                            ) { activity.launch(app, it, motion.level) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Левее") }, onClick = { menu = false; vm.shiftInFolder(child, -1) })
                                DropdownMenuItem(text = { Text("Правее") }, onClick = { menu = false; vm.shiftInFolder(child, 1) })
                                DropdownMenuItem(text = { Text("Вынести из папки") }, onClick = { menu = false; vm.removeFromFolder(child, page) })
                            }
                        }
                    }
                }
                Text(
                    "Удерживайте значок, чтобы переставить или вынести его",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
