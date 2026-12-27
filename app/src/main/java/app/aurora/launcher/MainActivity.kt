package app.aurora.launcher

import android.app.ActivityOptions
import android.app.role.RoleManager
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.ui.geometry.Rect
import app.aurora.launcher.data.AppEntry
import app.aurora.launcher.data.MotionLevel
import app.aurora.launcher.ui.LauncherRoot

private const val REQUEST_CONFIGURE = 41
private const val PENDING = "pendingWidget"

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val host get() = (application as LauncherApp).widgetHost
    private val widgets by lazy { AppWidgetManager.getInstance(this) }

    /** Widget id and target page while the system bind/configure screens are open. */
    private var pending: IntArray? = null

    private val bind = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val id = pending?.get(0) ?: return@registerForActivityResult
        if (it.resultCode == RESULT_OK) configure(id) else cancelWidget(id)
    }
    private val role = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pending = savedInstanceState?.getIntArray(PENDING)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        preferHighRefreshRate()
        setContent { LauncherRoot(vm) }
    }

    /** A hint only: the system (or a battery saver) may still cap the rate. */
    private fun preferHighRefreshRate() {
        val display = display ?: return
        val current = display.mode
        val best = display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
    }

    override fun onStart() { super.onStart(); host.startListening() }
    override fun onStop() { super.onStop(); host.stopListening() }
    override fun onResume() { super.onResume(); vm.onResume() }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) vm.onHomePressed()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putIntArray(PENDING, pending)
    }

    fun launch(app: AppEntry, bounds: Rect?, motion: MotionLevel) {
        val source = bounds?.let {
            android.graphics.Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt())
        }
        val view = window.decorView
        val options = when {
            motion == MotionLevel.OFF -> ActivityOptions.makeCustomAnimation(this, 0, 0)
            source == null -> null
            motion == MotionLevel.EXPRESSIVE ->
                ActivityOptions.makeClipRevealAnimation(view, source.left, source.top, source.width(), source.height())
            else -> ActivityOptions.makeScaleUpAnimation(view, source.left, source.top, source.width(), source.height())
        }
        vm.launched(app.key)
        vm.appActions.launch(app, source, options?.toBundle())
    }

    val isDefaultLauncher: Boolean
        get() = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)

    fun requestDefaultLauncher() {
        val roles = getSystemService(RoleManager::class.java)
        if (roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
            role.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
        } else {
            runCatching { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        }
    }

    fun widgetView(id: Int): AppWidgetHostView? {
        val info = widgets.getAppWidgetInfo(id) ?: return null
        return host.createView(this, id, info)
    }

    fun deleteWidget(id: Int) = host.deleteAppWidgetId(id)

    fun addWidget(info: AppWidgetProviderInfo, page: Int) {
        val id = host.allocateAppWidgetId()
        pending = intArrayOf(id, page)
        if (widgets.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) {
            configure(id)
        } else {
            bind.launch(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
            )
        }
    }

    private fun configure(id: Int) {
        val info = widgets.getAppWidgetInfo(id) ?: return cancelWidget(id)
        val optional = info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (info.configure == null || optional) return placeWidget(id)
        // Only the host may start a configuration activity that is not exported.
        runCatching { host.startAppWidgetConfigureActivityForResult(this, id, 0, REQUEST_CONFIGURE, null) }
            .onFailure { cancelWidget(id) }
    }

    @Deprecated("Required by AppWidgetHost.startAppWidgetConfigureActivityForResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_CONFIGURE) return
        val id = pending?.get(0) ?: return
        if (resultCode == RESULT_OK) placeWidget(id) else cancelWidget(id)
    }

    private fun placeWidget(id: Int) {
        val page = pending?.get(1) ?: 0
        val info = widgets.getAppWidgetInfo(id) ?: return cancelWidget(id)
        val w = info.targetCellWidth.takeIf { it > 0 } ?: 2
        val h = info.targetCellHeight.takeIf { it > 0 } ?: 2
        vm.addWidget(id, w, h, page)
        pending = null
    }

    private fun cancelWidget(id: Int) {
        host.deleteAppWidgetId(id)
        pending = null
    }
}
