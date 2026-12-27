package app.aurora.launcher.ui

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import android.text.format.DateUtils
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aurora.launcher.MainActivity
import app.aurora.launcher.MainViewModel
import app.aurora.launcher.data.AppEntry
import app.aurora.launcher.data.Battery
import app.aurora.launcher.data.CalendarEvent
import app.aurora.launcher.data.batteryFlow
import app.aurora.launcher.data.granted
import app.aurora.launcher.data.upcomingEvents

@Composable
private fun FeedCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = panelColor(),
        contentColor = panelContentColor(),
        border = panelBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
fun Feed(vm: MainViewModel, apps: Map<String, AppEntry>) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { CalendarCard() }
        item { NotesCard(vm) }
        item { BatteryCard() }
        item { FrequentCard(vm, apps) }
    }
}

@Composable
private fun CalendarCard() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(context.granted(Manifest.permission.READ_CALENDAR)) }
    var version by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { version++ }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    val events by produceState(emptyList<CalendarEvent>(), allowed, version) { value = upcomingEvents(context) }
    FeedCard("Календарь") {
        when {
            !allowed -> TextButton(onClick = { permission.launch(Manifest.permission.READ_CALENDAR) }) { Text("Показать события") }
            events.isEmpty() -> Text("На этой неделе событий нет")
            else -> events.forEach { event ->
                Column(
                    Modifier.fillMaxWidth().clickable {
                        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id)
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    }.padding(vertical = 6.dp)
                ) {
                    Text(event.title)
                    Text(
                        DateUtils.formatDateTime(context, event.begin, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun NotesCard(vm: MainViewModel) {
    val notes by vm.notes.collectAsStateWithLifecycle()
    var draft by remember { mutableStateOf("") }
    FeedCard("Заметки") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextField(draft, { draft = it }, Modifier.weight(1f), placeholder = { Text("Новая заметка") })
            IconButton(onClick = { if (draft.isNotBlank()) { vm.addNote(draft.trim()); draft = "" } }) {
                Icon(Icons.Default.Add, "Добавить")
            }
        }
        notes.forEach { note ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(note.text, Modifier.weight(1f))
                IconButton(onClick = { vm.deleteNote(note) }) { Icon(Icons.Default.Delete, "Удалить") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BatteryCard() {
    val context = LocalContext.current.applicationContext
    val flow = remember { batteryFlow(context) }
    val battery by flow.collectAsStateWithLifecycle(Battery(0, false))
    FeedCard("Батарея") {
        Text("${battery.percent}%" + if (battery.charging) " · заряжается" else "", style = MaterialTheme.typography.headlineMedium)
        LinearWavyProgressIndicator(progress = { battery.percent / 100f }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun FrequentCard(vm: MainViewModel, apps: Map<String, AppEntry>) {
    val activity = LocalActivity.current as MainActivity
    val motion = LocalMotion.current
    val hidden = LocalSettings.current.hidden
    val top by vm.top.collectAsStateWithLifecycle()
    val frequent = top.filter { it.appKey !in hidden }.mapNotNull { apps[it.appKey] }
    FeedCard("Частые приложения") {
        if (frequent.isEmpty()) Text("Появятся после нескольких запусков из лаунчера")
        frequent.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                row.forEach { app ->
                    AppTile(app, Modifier.weight(1f), labelColor = panelContentColor()) {
                        activity.launch(app, it, motion.level)
                    }
                }
                repeat(4 - row.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
