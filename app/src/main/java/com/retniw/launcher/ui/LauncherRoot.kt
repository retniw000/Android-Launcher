package com.retniw.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retniw.launcher.LauncherViewModel
import com.retniw.launcher.LauncherViewModel.Companion.MAX_DOCK
import com.retniw.launcher.LauncherViewModel.Companion.MAX_HOME
import com.retniw.launcher.LockService
import com.retniw.launcher.SystemActions
import com.retniw.launcher.data.AppEntry

@Composable
fun LauncherRoot(vm: LauncherViewModel, drawerOpen: MutableState<Boolean>) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    val launch: (AppEntry) -> Unit = { SystemActions.launch(context, it) }

    fun homeMenu(app: AppEntry) = listOf(
        MenuAction("Move left") { vm.moveOnHome(app.key, -1) },
        MenuAction("Move right") { vm.moveOnHome(app.key, 1) },
        MenuAction("Move to dock") {
            if (!vm.addToDock(app.key)) SystemActions.toast(context, "Dock is full ($MAX_DOCK apps)")
        },
        MenuAction("Remove from home") { vm.removeFromHome(app.key) },
        MenuAction("App info") { SystemActions.appInfo(context, app) },
    )

    fun dockMenu(app: AppEntry) = listOf(
        MenuAction("Move left") { vm.moveInDock(app.key, -1) },
        MenuAction("Move right") { vm.moveInDock(app.key, 1) },
        MenuAction("Move to home") {
            if (!vm.addToHome(app.key)) SystemActions.toast(context, "Home screen is full ($MAX_HOME apps)")
        },
        MenuAction("Remove from dock") { vm.removeFromDock(app.key) },
        MenuAction("App info") { SystemActions.appInfo(context, app) },
    )

    fun drawerMenu(app: AppEntry) = buildList {
        if (app.key in state.homeKeys) {
            add(MenuAction("Remove from home") { vm.removeFromHome(app.key) })
        } else {
            add(MenuAction("Add to home") {
                if (!vm.addToHome(app.key)) SystemActions.toast(context, "Home screen is full ($MAX_HOME apps)")
            })
        }
        if (app.key in state.dockKeys) {
            add(MenuAction("Remove from dock") { vm.removeFromDock(app.key) })
        } else {
            add(MenuAction("Add to dock") {
                if (!vm.addToDock(app.key)) SystemActions.toast(context, "Dock is full ($MAX_DOCK apps)")
            })
        }
        add(MenuAction("Hide") {
            vm.hide(app.key)
            SystemActions.toast(context, "${app.label} hidden — unhide it in launcher settings")
        })
        add(MenuAction("App info") { SystemActions.appInfo(context, app) })
        add(MenuAction("Uninstall") { SystemActions.uninstall(context, app) })
    }

    // A home screen never closes on Back; Back only closes the drawer.
    BackHandler(enabled = true) {
        if (drawerOpen.value) drawerOpen.value = false
    }

    Box(Modifier.fillMaxSize()) {
        HomeScreen(
            state = state,
            icons = vm.icons,
            onLaunch = launch,
            homeMenu = ::homeMenu,
            dockMenu = ::dockMenu,
            onSwipeUp = { drawerOpen.value = true },
            onSwipeDown = { if (prefs.swipeDownNotifications) SystemActions.expandNotifications(context) },
            onDoubleTap = {
                when {
                    !prefs.doubleTapLock -> Unit
                    !LockService.isSupported -> SystemActions.toast(context, "Double-tap to lock needs Android 9+")
                    !LockService.lockScreen() -> {
                        SystemActions.toast(context, "Turn on \"Launcher\" in Accessibility to lock with double-tap")
                        SystemActions.openAccessibilitySettings(context)
                    }
                }
            },
            onLongPress = { settingsOpen = true },
        )

        AnimatedVisibility(
            visible = drawerOpen.value,
            enter = slideInVertically(tween(220)) { it / 3 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(180)) { it / 3 } + fadeOut(tween(150)),
        ) {
            AppDrawer(
                state = state,
                prefs = prefs,
                icons = vm.icons,
                onLaunch = launch,
                menu = ::drawerMenu,
                onOpenSettings = { settingsOpen = true },
                onClose = { drawerOpen.value = false },
            )
        }

        if (settingsOpen) {
            SettingsSheet(state = state, prefs = prefs, vm = vm, onDismiss = { settingsOpen = false })
        }
    }
}
