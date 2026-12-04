package com.retniw.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retniw.launcher.LauncherViewModel
import com.retniw.launcher.LauncherViewModel.Companion.MAX_DOCK
import com.retniw.launcher.LockService
import com.retniw.launcher.SystemActions
import com.retniw.launcher.data.AppEntry
import com.retniw.launcher.data.AppItem
import com.retniw.launcher.data.WidgetItem
import com.retniw.launcher.widgets.WidgetController

@Composable
fun LauncherRoot(
    vm: LauncherViewModel,
    widgets: WidgetController,
    drawerOpen: MutableState<Boolean>,
    currentPage: MutableIntState,
    jumpToPage: MutableState<Int?>,
    blurSupported: Boolean,
    setBlur: (Float) -> Unit,
) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val tint by rememberWallpaperTint()

    val pagerState = rememberPagerState { state.pages.size.coerceAtLeast(1) }
    // Track the page without recomposing the root on every swipe.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { currentPage.intValue = it }
    }
    LaunchedEffect(jumpToPage.value) {
        jumpToPage.value?.let {
            pagerState.animateScrollToPage(it)
            jumpToPage.value = null
        }
    }

    // Real wallpaper blur (Android 12+) whenever an overlay is up. Animated outside of
    // composition, so it costs no recompositions.
    val blurTarget = if (drawerOpen.value || settingsOpen || pickerOpen) 1f else 0f
    val blur = remember { Animatable(0f) }
    val currentSetBlur by rememberUpdatedState(setBlur)
    LaunchedEffect(blurTarget) {
        blur.animateTo(blurTarget, tween(260)) { currentSetBlur(value) }
    }

    val launch: (AppEntry) -> Unit = { SystemActions.launch(context, it) }
    fun toast(msg: String) = SystemActions.toast(context, msg)

    fun homeMenu(app: AppEntry): List<MenuAction> {
        val id = AppItem(app.key).id
        return listOf(
            MenuAction("Move left") { vm.moveInPage(id, -1) },
            MenuAction("Move right") { vm.moveInPage(id, 1) },
            MenuAction("Move to previous page") { if (!vm.moveToPage(id, -1)) toast("No room on that page") },
            MenuAction("Move to next page") { if (!vm.moveToPage(id, 1)) toast("No room on that page") },
            MenuAction("Move to dock") { if (!vm.addToDock(app.key)) toast("Dock is full ($MAX_DOCK apps)") },
            MenuAction("Remove from home") { vm.removeFromHome(app.key) },
            MenuAction("App info") { SystemActions.appInfo(context, app) },
        )
    }

    fun dockMenu(app: AppEntry) = listOf(
        MenuAction("Move left") { vm.moveInDock(app.key, -1) },
        MenuAction("Move right") { vm.moveInDock(app.key, 1) },
        MenuAction("Move to home") {
            vm.removeFromDock(app.key)
            jumpToPage.value = vm.addToHome(app.key, currentPage.intValue)
        },
        MenuAction("Remove from dock") { vm.removeFromDock(app.key) },
        MenuAction("App info") { SystemActions.appInfo(context, app) },
    )

    fun widgetMenu(item: WidgetItem) = listOf(
        MenuAction("Taller") { if (!vm.resizeWidget(item.widgetId, 1)) toast("No room to grow on this page") },
        MenuAction("Shorter") { vm.resizeWidget(item.widgetId, -1) },
        MenuAction("Move up") { vm.moveInPage(item.id, -1) },
        MenuAction("Move down") { vm.moveInPage(item.id, 1) },
        MenuAction("Move to previous page") { if (!vm.moveToPage(item.id, -1)) toast("No room on that page") },
        MenuAction("Move to next page") { if (!vm.moveToPage(item.id, 1)) toast("No room on that page") },
        MenuAction("Remove widget") {
            vm.removeItem(item.id)
            widgets.delete(item.widgetId)
        },
    )

    fun drawerMenu(app: AppEntry) = buildList {
        if (app.key in state.homeKeys) {
            add(MenuAction("Remove from home") { vm.removeFromHome(app.key) })
        } else {
            add(MenuAction("Add to home") {
                val page = vm.addToHome(app.key, currentPage.intValue)
                toast("Added to home page ${page + 1}")
            })
        }
        if (app.key in state.dockKeys) {
            add(MenuAction("Remove from dock") { vm.removeFromDock(app.key) })
        } else {
            add(MenuAction("Add to dock") { if (!vm.addToDock(app.key)) toast("Dock is full ($MAX_DOCK apps)") })
        }
        add(MenuAction("Hide") {
            vm.hide(app.key)
            toast("${app.label} hidden — unhide it in launcher settings")
        })
        add(MenuAction("App info") { SystemActions.appInfo(context, app) })
        add(MenuAction("Uninstall") { SystemActions.uninstall(context, app) })
    }

    // A home screen never closes on Back; Back only closes the drawer.
    BackHandler(enabled = true) {
        if (drawerOpen.value) drawerOpen.value = false
    }

    CompositionLocalProvider(LocalGlassTint provides tint) {
        Box(Modifier.fillMaxSize()) {
            HomeScreen(
                state = state,
                prefs = prefs,
                icons = vm.icons,
                widgets = widgets,
                pagerState = pagerState,
                onLaunch = launch,
                appMenu = ::homeMenu,
                dockMenu = ::dockMenu,
                widgetMenu = ::widgetMenu,
                onPageRows = vm::setPageRows,
                onSwipeUp = { drawerOpen.value = true },
                onSwipeDown = { if (prefs.swipeDownNotifications) SystemActions.expandNotifications(context) },
                onDoubleTap = {
                    when {
                        !prefs.doubleTapLock -> Unit
                        !LockService.isSupported -> toast("Double-tap to lock needs Android 9+")
                        !LockService.lockScreen() -> {
                            toast("Turn on \"Launcher\" in Accessibility to lock with double-tap")
                            SystemActions.openAccessibilitySettings(context)
                        }
                    }
                },
                onLongPress = { settingsOpen = true },
            )

            AnimatedVisibility(
                visible = drawerOpen.value,
                enter = slideInVertically(tween(240)) { it / 4 } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(200)) { it / 4 } + fadeOut(tween(160)),
            ) {
                AppDrawer(
                    state = state,
                    prefs = prefs,
                    icons = vm.icons,
                    blurActive = blurSupported,
                    onLaunch = launch,
                    menu = ::drawerMenu,
                    onOpenSettings = { settingsOpen = true },
                    onClose = { drawerOpen.value = false },
                )
            }

            if (settingsOpen) {
                SettingsSheet(
                    state = state,
                    prefs = prefs,
                    vm = vm,
                    onAddWidget = {
                        settingsOpen = false
                        drawerOpen.value = false
                        pickerOpen = true
                    },
                    onDismiss = { settingsOpen = false },
                )
            }

            if (pickerOpen) {
                WidgetPicker(
                    widgets = widgets,
                    onPick = { info ->
                        pickerOpen = false
                        widgets.begin(info)
                    },
                    onDismiss = { pickerOpen = false },
                )
            }
        }
    }
}
