package app.aurora.launcher

import android.app.Application
import android.appwidget.AppWidgetHost
import androidx.room.Room
import app.aurora.launcher.data.AppRepository
import app.aurora.launcher.data.Backup
import app.aurora.launcher.data.IconLoader
import app.aurora.launcher.data.LauncherDb
import app.aurora.launcher.data.LayoutRepository
import app.aurora.launcher.data.SettingsRepository
import app.aurora.launcher.data.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Small manual DI container. */
class LauncherApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val db by lazy { Room.databaseBuilder(this, LauncherDb::class.java, "launcher.db").build() }
    val settings by lazy { SettingsRepository(this) }
    val apps by lazy { AppRepository(this, scope) }
    val icons by lazy { IconLoader(this) }
    val layout by lazy { LayoutRepository(db.dao()) }
    val weather by lazy { WeatherRepository(this) }
    val backup by lazy { Backup(this, db, settings) }
    val widgetHost by lazy { AppWidgetHost(this, 1024) }
}
