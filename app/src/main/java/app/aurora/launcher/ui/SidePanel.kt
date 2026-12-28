package app.aurora.launcher.ui

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aurora.launcher.MainActivity
import app.aurora.launcher.MainViewModel
import app.aurora.launcher.data.AppEntry

/** Follows the real torch state, including changes made from the system shade. */
@Composable
private fun TorchButton() {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(Context.CAMERA_SERVICE) as CameraManager }
    val camera = remember {
        runCatching {
            manager.cameraIdList.firstOrNull {
                manager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    } ?: return
    var on by remember { mutableStateOf(false) }
    DisposableEffect(camera) {
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == camera) on = enabled
            }
        }
        manager.registerTorchCallback(callback, null)
        onDispose { manager.unregisterTorchCallback(callback) }
    }
    FilledTonalButton(onClick = { runCatching { manager.setTorchMode(camera, !on) } }) {
        Text(if (on) "Фонарик: вкл" else "Фонарик")
    }
}

/**
 * A handle on the right edge. It opens on tap, because swipes from the edge belong to the
 * system Back gesture.
 */
@Composable
fun SidePanel(vm: MainViewModel, apps: Map<String, AppEntry>, open: Boolean, onOpen: (Boolean) -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current as MainActivity
    val motion = LocalMotion.current
    val hidden = LocalSettings.current.hidden
    val top by vm.top.collectAsStateWithLifecycle()

    fun start(intent: Intent) {
        onOpen(false)
        runCatching { context.startActivity(intent) }
    }

    Box(Modifier.fillMaxSize()) {
        if (!open) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .size(width = 14.dp, height = 72.dp)
                    .clickable { onOpen(true) },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(Modifier.width(4.dp).height(56.dp).background(Color.White.copy(alpha = 0.6f), RoundedCornerShape(2.dp)))
            }
        } else {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onOpen(false) } })
            BackHandler { onOpen(false) }
        }
        AnimatedVisibility(
            visible = open,
            enter = slideInHorizontally(motion.spec()) { it },
            exit = slideOutHorizontally(motion.spec()) { it },
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Surface(
                color = panelColor(),
                contentColor = panelContentColor(),
                border = panelBorder(),
                shape = RoundedCornerShape(topStart = 32.dp, bottomStart = 32.dp),
                modifier = Modifier.width(188.dp).pointerInput(Unit) { detectTapGestures { } },
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TorchButton()
                    FilledTonalButton(onClick = { start(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)) }) { Text("Интернет") }
                    FilledTonalButton(onClick = { start(Intent(Settings.Panel.ACTION_VOLUME)) }) { Text("Громкость") }
                    FilledTonalButton(onClick = {
                        start(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))
                    }) { Text("Калькулятор") }
                    top.filter { it.appKey !in hidden }.mapNotNull { apps[it.appKey] }.take(4).forEach { app ->
                        AppTile(app, labelColor = panelContentColor()) {
                            onOpen(false)
                            activity.launch(app, it, motion.level)
                        }
                    }
                }
            }
        }
    }
}
