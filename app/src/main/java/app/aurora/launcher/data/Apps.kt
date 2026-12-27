package app.aurora.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.Collator

data class AppEntry(
    val key: String,
    val component: ComponentName,
    val user: UserHandle,
    val label: String,
    val category: Int,
    val installed: Long,
) {
    /** Matches the keys reported by the notification listener. */
    val packageKey get() = "${component.packageName}#${key.substringAfterLast('#')}"
}

class AppRepository(private val context: Context, scope: CoroutineScope) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps = _apps.asStateFlow()
    private val _removed = MutableSharedFlow<String>(extraBufferCapacity = 16)

    /** Package names that were uninstalled. */
    val removed = _removed.asSharedFlow()
    private val reload = Channel<Unit>(Channel.CONFLATED)

    init {
        launcherApps.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) {
                _removed.tryEmit(packageName); refresh()
            }
            override fun onPackageAdded(packageName: String, user: UserHandle) = refresh()
            override fun onPackageChanged(packageName: String, user: UserHandle) = refresh()
            override fun onPackagesAvailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = refresh()
            override fun onPackagesUnavailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = refresh()
        }, Handler(Looper.getMainLooper()))
        scope.launch(Dispatchers.IO) { for (signal in reload) _apps.value = load() }
        refresh()
    }

    /** Also called on resume, so that labels follow a locale change. */
    fun refresh() { reload.trySend(Unit) }

    private fun load(): List<AppEntry> {
        val collator = Collator.getInstance()
        return launcherApps.profiles.flatMap { user ->
            val serial = userManager.getSerialNumberForUser(user)
            launcherApps.getActivityList(null, user)
                .filter { it.componentName.packageName != context.packageName }
                .map {
                    AppEntry(
                        key = "${it.componentName.flattenToString()}#$serial",
                        component = it.componentName,
                        user = user,
                        label = it.label.toString(),
                        category = it.applicationInfo.category,
                        installed = it.firstInstallTime,
                    )
                }
        }.sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    fun launch(app: AppEntry, bounds: Rect?, options: Bundle?) {
        runCatching { launcherApps.startMainActivity(app.component, app.user, bounds, options) }
    }

    /** Only the default launcher may read shortcuts. */
    fun shortcuts(app: AppEntry): List<ShortcutInfo> = runCatching {
        if (!launcherApps.hasShortcutHostPermission()) return@runCatching emptyList<ShortcutInfo>()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(app.component.packageName)
            .setActivity(app.component)
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
            )
        launcherApps.getShortcuts(query, app.user).orEmpty().filter { it.isEnabled }.sortedBy { it.rank }.take(4)
    }.getOrDefault(emptyList())

    fun startShortcut(shortcut: ShortcutInfo) {
        runCatching { launcherApps.startShortcut(shortcut, null, null) }
    }

    fun details(app: AppEntry) {
        runCatching { launcherApps.startAppDetailsActivity(app.component, app.user, null, null) }
    }

    fun uninstall(app: AppEntry) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.component.packageName, null))
            .putExtra(Intent.EXTRA_USER, app.user)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
