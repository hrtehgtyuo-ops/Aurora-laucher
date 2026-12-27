package app.aurora.launcher.ui

import android.Manifest
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.aurora.launcher.MainActivity
import app.aurora.launcher.MainViewModel
import app.aurora.launcher.data.AppEntry
import app.aurora.launcher.data.Contact
import app.aurora.launcher.data.findContacts
import app.aurora.launcher.data.granted

private val systemSettings = listOf(
    "Wi-Fi" to Settings.ACTION_WIFI_SETTINGS,
    "Bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS,
    "Экран и яркость" to Settings.ACTION_DISPLAY_SETTINGS,
    "Звук" to Settings.ACTION_SOUND_SETTINGS,
    "Батарея: энергосбережение" to Settings.ACTION_BATTERY_SAVER_SETTINGS,
    "Память" to Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
    "Приложения" to Settings.ACTION_APPLICATION_SETTINGS,
    "Местоположение" to Settings.ACTION_LOCATION_SOURCE_SETTINGS,
    "Дата и время" to Settings.ACTION_DATE_SETTINGS,
    "Язык" to Settings.ACTION_LOCALE_SETTINGS,
    "Спец. возможности" to Settings.ACTION_ACCESSIBILITY_SETTINGS,
    "Все настройки" to Settings.ACTION_SETTINGS,
)

private fun webSearch(context: Context, query: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)) }
}

@Composable
fun SearchScreen(vm: MainViewModel, apps: List<AppEntry>, onClose: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current as MainActivity
    val motion = LocalMotion.current
    var query by remember { mutableStateOf("") }
    var allowed by remember { mutableStateOf(context.granted(Manifest.permission.READ_CONTACTS)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    val text = query.trim()
    val foundApps = remember(text, apps) {
        if (text.isEmpty()) emptyList() else apps.filter { it.label.contains(text, ignoreCase = true) }.take(6)
    }
    val foundSettings = remember(text) {
        if (text.isEmpty()) emptyList() else systemSettings.filter { it.first.contains(text, ignoreCase = true) }
    }
    val contacts by produceState(emptyList<Contact>(), text, allowed) { value = findContacts(context, text) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.statusBarsPadding().imePadding()) {
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Приложения, контакты, настройки, веб") },
                singleLine = true,
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Закрыть") } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    val first = foundApps.firstOrNull()
                    if (first != null) activity.launch(first, null, motion.level) else if (text.isNotEmpty()) webSearch(context, text)
                    onClose()
                }),
                modifier = Modifier.fillMaxWidth().padding(16.dp).focusRequester(focus),
            )
            LazyColumn {
                items(foundApps, key = { it.key }) { app ->
                    ListItem(
                        leadingContent = { AppIcon(app, 40.dp) },
                        headlineContent = { Text(app.label) },
                        modifier = Modifier.animateItem().clickable { activity.launch(app, null, motion.level); onClose() },
                    )
                }
                items(contacts) { contact ->
                    ListItem(
                        leadingContent = { Icon(Icons.Default.Person, null) },
                        headlineContent = { Text(contact.name) },
                        modifier = Modifier.clickable {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, contact.uri)) }
                        },
                    )
                }
                items(foundSettings) { (title, action) ->
                    ListItem(
                        leadingContent = { Icon(Icons.Default.SettingsIcon, null) },
                        headlineContent = { Text(title) },
                        modifier = Modifier.clickable { runCatching { context.startActivity(Intent(action)) } },
                    )
                }
                if (text.isNotEmpty()) item {
                    ListItem(
                        leadingContent = { Icon(Icons.Default.Search, null) },
                        headlineContent = { Text("Искать «$text» в интернете") },
                        modifier = Modifier.clickable { webSearch(context, text) },
                    )
                }
                if (!allowed) item {
                    TextButton(onClick = { permission.launch(Manifest.permission.READ_CONTACTS) }) {
                        Text("Разрешить поиск по контактам")
                    }
                }
            }
        }
    }
}
