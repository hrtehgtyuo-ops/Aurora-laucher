package app.aurora.launcher.ui

import android.accessibilityservice.AccessibilityService
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aurora.launcher.MainActivity
import app.aurora.launcher.MainViewModel
import app.aurora.launcher.data.FOLDER_PAGE
import app.aurora.launcher.data.Gesture
import app.aurora.launcher.data.GestureService
import app.aurora.launcher.data.MotionLevel
import kotlinx.coroutines.launch

enum class Overlay { NONE, SEARCH, SETTINGS }

data class OpenFolder(val id: Long, val origin: Rect)

@Composable
fun LauncherRoot(vm: MainViewModel) {
    val stored by vm.settings.collectAsStateWithLifecycle()
    val animators by vm.animatorsEnabled.collectAsStateWithLifecycle()
    val settings = stored ?: return
    val motion = remember(settings.motion, animators) { Motion(if (animators) settings.motion else MotionLevel.OFF) }
    AuroraTheme(settings, motion) {
        CompositionLocalProvider(
            LocalMotion provides motion,
            LocalSettings provides settings,
            LocalIcons provides vm.icons,
        ) {
            if (settings.onboarded) Launcher(vm) else Onboarding(vm)
        }
    }
}

@Composable
private fun Launcher(vm: MainViewModel) {
    val settings = LocalSettings.current
    val motion = LocalMotion.current
    val activity = LocalActivity.current as MainActivity
    val apps by vm.apps.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val byKey = remember(apps) { apps.associateBy { it.key } }
    val visible = remember(apps, settings.hidden) { apps.filter { it.key !in settings.hidden } }

    var overlay by rememberSaveable { mutableStateOf(Overlay.NONE) }
    var edit by rememberSaveable { mutableStateOf(false) }
    var folder by remember { mutableStateOf<OpenFolder?>(null) }
    var side by remember { mutableStateOf(false) }

    val homePages = (items.filter { it.page != FOLDER_PAGE }.maxOfOrNull { it.page } ?: 0).coerceAtLeast(0) + 1
    // Page 0 is the feed; edit mode adds one empty page at the end.
    val pageCount by rememberUpdatedState(1 + homePages + if (edit) 1 else 0)
    val pager = rememberPagerState(initialPage = 1) { pageCount }
    val drawer = remember { Animatable(0f, Float.VectorConverter) }
    val scope = rememberCoroutineScope()
    val currentMotion by rememberUpdatedState(motion)

    LaunchedEffect(Unit) {
        vm.homePressed.collect {
            val idle = overlay == Overlay.NONE && folder == null && !side && !edit && drawer.value == 0f
            overlay = Overlay.NONE
            folder = null
            side = false
            edit = false
            if (idle) pager.animateScrollToPage(1) else scope.launch { drawer.animateTo(0f, currentMotion.spec(0.001f)) }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = constraints.maxHeight.toFloat()
        val pullThreshold = with(LocalDensity.current) { 80.dp.toPx() }

        fun drag(dy: Float) {
            scope.launch { drawer.snapTo((drawer.value - dy / height).coerceIn(0f, 1f)) }
        }

        fun settle(velocity: Float) {
            val target = when {
                velocity < -800f -> 1f
                velocity > 800f -> 0f
                drawer.value > 0.4f -> 1f
                else -> 0f
            }
            scope.launch { drawer.animateTo(target, currentMotion.spec(0.001f), initialVelocity = -velocity / height) }
        }

        fun run(gesture: Gesture) {
            when (gesture) {
                Gesture.NONE -> Unit
                Gesture.NOTIFICATIONS ->
                    GestureService.perform(activity, AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
                Gesture.LOCK ->
                    GestureService.perform(activity, AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
                Gesture.SEARCH -> overlay = Overlay.SEARCH
                Gesture.SETTINGS -> overlay = Overlay.SETTINGS
                Gesture.DRAWER -> scope.launch { drawer.animateTo(1f, currentMotion.spec(0.001f)) }
            }
        }

        val pull = remember { floatArrayOf(0f) }
        val homeDrag = rememberDraggableState { dy ->
            if (drawer.value == 0f && (dy > 0 || pull[0] > 0)) pull[0] += dy else drag(dy)
        }

        Box(
            Modifier
                .fillMaxSize()
                .draggable(
                    state = homeDrag,
                    orientation = Orientation.Vertical,
                    enabled = !edit,
                    onDragStopped = { velocity ->
                        if (pull[0] > pullThreshold) run(settings.swipeDown) else settle(velocity)
                        pull[0] = 0f
                    },
                )
                .graphicsLayer {
                    val p = drawer.value.coerceIn(0f, 1f)
                    alpha = 1f - p
                    val scale = 1f - 0.08f * p
                    scaleX = scale
                    scaleY = scale
                    renderEffect = if (motion.expressive && p > 0.02f && p < 0.98f) {
                        BlurEffect(30f * p, 30f * p, TileMode.Decal)
                    } else null
                },
        ) {
            HomeScreen(
                vm = vm,
                pager = pager,
                apps = byKey,
                items = items,
                edit = edit,
                onEdit = { edit = it },
                onFolder = { id, origin -> folder = OpenFolder(id, origin) },
                onSettings = { edit = false; overlay = Overlay.SETTINGS },
                onDoubleTap = { run(settings.doubleTap) },
            )
        }

        val drawerShown by remember { derivedStateOf { drawer.value > 0f || drawer.targetValue > 0f } }
        if (drawerShown) {
            val connection = remember(height) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (source != NestedScrollSource.UserInput || available.y >= 0 || drawer.value >= 1f) return Offset.Zero
                        drag(available.y)
                        return Offset(0f, available.y)
                    }

                    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                        if (source != NestedScrollSource.UserInput || available.y <= 0) return Offset.Zero
                        drag(available.y)
                        return Offset(0f, available.y)
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity {
                        if (drawer.value >= 1f) return Velocity.Zero
                        settle(available.y)
                        return available
                    }
                }
            }
            val headerDrag = rememberDraggableState { drag(it) }
            Drawer(
                vm = vm,
                apps = visible,
                nestedScroll = connection,
                modifier = Modifier
                    .graphicsLayer { translationY = (1f - drawer.value) * height }
                    .draggable(headerDrag, Orientation.Vertical, onDragStopped = { settle(it) }),
                onSearch = { overlay = Overlay.SEARCH },
                onClose = { scope.launch { drawer.animateTo(0f, currentMotion.spec(0.001f)) } },
            )
        }

        val sideAllowed by remember { derivedStateOf { drawer.value == 0f } }
        if (settings.sidePanel && sideAllowed && !edit && overlay == Overlay.NONE && folder == null) {
            SidePanel(vm, byKey, side) { side = it }
        }

        folder?.let { opened ->
            FolderOverlay(vm, opened, byKey, items, page = (pager.currentPage - 1).coerceAtLeast(0)) { folder = null }
        }

        AnimatedVisibility(
            visible = overlay == Overlay.SEARCH,
            enter = fadeIn(motion.spec()) + slideInVertically(motion.spec()) { -it / 8 },
            exit = fadeOut(motion.spec()) + slideOutVertically(motion.spec()) { -it / 8 },
        ) { SearchScreen(vm, visible) { overlay = Overlay.NONE } }

        AnimatedVisibility(
            visible = overlay == Overlay.SETTINGS,
            enter = fadeIn(motion.spec()) + slideInVertically(motion.spec()) { it / 6 },
            exit = fadeOut(motion.spec()) + slideOutVertically(motion.spec()) { it / 6 },
        ) { SettingsScreen(vm, apps) { overlay = Overlay.NONE } }

        // A launcher must not finish on Back; this also closes whatever is on top.
        BackHandler {
            when {
                folder != null -> folder = null
                overlay != Overlay.NONE -> overlay = Overlay.NONE
                drawerShown -> scope.launch { drawer.animateTo(0f, currentMotion.spec(0.001f)) }
                edit -> edit = false
                else -> Unit
            }
        }
    }
}
