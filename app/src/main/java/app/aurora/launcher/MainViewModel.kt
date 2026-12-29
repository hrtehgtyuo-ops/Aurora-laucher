package app.aurora.launcher

import android.animation.ValueAnimator
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.aurora.launcher.data.AppEntry
import app.aurora.launcher.data.Item
import app.aurora.launcher.data.Note
import app.aurora.launcher.data.Settings
import app.aurora.launcher.data.Weather
import app.aurora.launcher.data.importTheme
import app.aurora.launcher.data.setLiveWallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as LauncherApp
    private val dao = app.db.dao()

    private fun <T> kotlinx.coroutines.flow.Flow<T>.state(initial: T) =
        stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    /** Null until DataStore has been read, to avoid flashing onboarding. */
    val settings = app.settings.settings.state<Settings?>(null)
    val apps = app.apps.apps
    val items = app.layout.items.state(emptyList())
    val notes = dao.observeNotes().state(emptyList())
    val top = dao.observeTop().state(emptyList())
    val stats = dao.observeStats().state(emptyList())
    val icons = app.icons

    private val _weather = MutableStateFlow<Weather?>(null)
    val weather = _weather.asStateFlow()
    private var weatherTime = 0L

    private val _animators = MutableStateFlow(ValueAnimator.areAnimatorsEnabled())
    val animatorsEnabled = _animators.asStateFlow()

    private val _home = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val homePressed = _home.asSharedFlow()
    fun onHomePressed() { _home.tryEmit(Unit) }

    private val cols get() = settings.value?.cols ?: 4
    private val rows get() = settings.value?.rows ?: 6

    init {
        viewModelScope.launch { app.apps.removed.collect { app.layout.removePackage(it) } }
        viewModelScope.launch {
            val list = app.apps.apps.first { it.isNotEmpty() }
            val cols = app.settings.settings.first().cols
            app.layout.seed(cols, defaultDock(list))
        }
    }

    private fun defaultDock(list: List<AppEntry>): List<String> = listOf(
        Intent(Intent.ACTION_DIAL),
        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
        Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
    ).mapNotNull { intent ->
        val pkg = app.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
        list.firstOrNull { it.component.packageName == pkg }?.key
    }.distinct()

    fun onResume() {
        _animators.value = ValueAnimator.areAnimatorsEnabled()
        app.apps.refresh()
        refreshWeather(force = false)
    }

    fun refreshWeather(force: Boolean) {
        if (!force && System.currentTimeMillis() - weatherTime < 30 * 60_000) return
        viewModelScope.launch {
            app.weather.load()?.let {
                _weather.value = it
                weatherTime = System.currentTimeMillis()
            }
        }
    }

    fun update(change: (Settings) -> Settings) = viewModelScope.launch { app.settings.update(change) }

    fun setGrid(newCols: Int, newRows: Int) = viewModelScope.launch {
        app.settings.update { it.copy(cols = newCols, rows = newRows) }
        app.layout.reflow(newCols, newRows)
    }

    fun launched(key: String) = viewModelScope.launch { dao.countLaunch(key) }
    val appActions = app.apps

    fun addApp(key: String, page: Int) = viewModelScope.launch { app.layout.addApp(key, cols, rows, page) }
    fun addAllToHome(keys: List<String>) = viewModelScope.launch { app.layout.addAll(keys, cols, rows) }
    fun addWidget(id: Int, w: Int, h: Int, page: Int) =
        viewModelScope.launch { app.layout.addWidget(id, w, h, cols, rows, page) }
    fun drop(id: Long, page: Int, x: Int, y: Int, merge: Boolean) =
        viewModelScope.launch { app.layout.drop(id, page, x, y, merge, cols, rows) }
    fun moveToPage(item: Item, page: Int) = viewModelScope.launch { app.layout.moveToPage(item, cols, rows, page) }
    fun resize(item: Item, horizontal: Boolean) =
        viewModelScope.launch { app.layout.resize(item, horizontal, cols, rows) }
    fun shiftInFolder(child: Item, delta: Int) = viewModelScope.launch { app.layout.shiftInFolder(child, delta) }
    fun remove(item: Item) = viewModelScope.launch { app.layout.remove(item) }
    fun removeFromFolder(child: Item, page: Int) =
        viewModelScope.launch { app.layout.removeFromFolder(child, cols, rows, page) }
    fun rename(folder: Item, title: String) = viewModelScope.launch { app.layout.rename(folder, title) }

    fun addNote(text: String) = viewModelScope.launch { dao.insert(Note(text = text)) }
    fun deleteNote(note: Note) = viewModelScope.launch { dao.delete(note) }

    fun loadTheme(uri: Uri) = viewModelScope.launch {
        val result = runCatching { withContext(Dispatchers.IO) { importTheme(app, uri) } }
        if (result.isSuccess) {
            app.icons.clear()
            app.settings.update { it.copy(themeStamp = System.currentTimeMillis(), iconPack = "") }
        }
        report(result, "Тема применена, значков: ${result.getOrNull()}", "Этот файл темы не распознан")
    }

    fun liveWallpaper(uri: Uri) = viewModelScope.launch {
        val result = runCatching { withContext(Dispatchers.IO) { setLiveWallpaper(app, uri) } }
        report(result, "Подтвердите обои на следующем экране", "Не удалось открыть файл")
    }

    fun backup(uri: Uri) = viewModelScope.launch {
        val current = settings.value ?: return@launch
        report(runCatching { app.backup.export(uri, current) }, "Копия сохранена", "Не удалось сохранить копию")
    }

    fun restore(uri: Uri) = viewModelScope.launch {
        report(runCatching { app.backup.restore(uri) }, "Копия восстановлена", "Файл копии не подходит")
    }

    private fun report(result: Result<*>, ok: String, fail: String) {
        Toast.makeText(app, if (result.isSuccess) ok else fail, Toast.LENGTH_SHORT).show()
    }
}
