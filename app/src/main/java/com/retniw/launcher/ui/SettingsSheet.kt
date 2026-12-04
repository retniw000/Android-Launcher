package com.retniw.launcher.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.retniw.launcher.BuildConfig
import com.retniw.launcher.LauncherViewModel
import com.retniw.launcher.LockService
import com.retniw.launcher.SystemActions
import com.retniw.launcher.UiState
import com.retniw.launcher.data.IconPacks
import com.retniw.launcher.data.LauncherPrefs
import com.retniw.launcher.media.hasNotificationAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    state: UiState,
    prefs: LauncherPrefs,
    vm: LauncherViewModel,
    onAddWidget: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val iconPacks by produceState<List<IconPacks.Info>>(initialValue = emptyList()) {
        value = withContext(Dispatchers.IO) { IconPacks.installed(context) }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
        ) {
            Text("Launcher settings", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))

            ActionRow("Add widget") { onAddWidget() }
            ActionRow("Change wallpaper") { SystemActions.pickWallpaper(context) }
            ActionRow("Set as default home app") { SystemActions.openHomeSettings(context) }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Home card", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            val mediaGranted = hasNotificationAccess(context)
            ToggleRow(
                "Show now playing",
                if (prefs.nowPlaying && !mediaGranted) "Needs notification access — tap to grant" else "Song, artist and controls on the clock card",
                prefs.nowPlaying,
            ) { on ->
                vm.updatePrefs { it.copy(nowPlaying = on) }
                if (on && !mediaGranted) SystemActions.openNotificationAccessSettings(context)
            }
            if (prefs.nowPlaying && !mediaGranted) {
                ActionRow("Grant notification access") { SystemActions.openNotificationAccessSettings(context) }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Icon pack", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            RadioRow("System icons", prefs.iconPack.isEmpty()) { vm.setIconPack("") }
            for (pack in iconPacks) {
                RadioRow(pack.label, prefs.iconPack == pack.packageName) { vm.setIconPack(pack.packageName) }
            }
            if (iconPacks.isEmpty()) {
                Text(
                    "No icon packs installed. Any pack made for Nova, Lawnchair or ADW works.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Gestures", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

            val lockSubtitle = when {
                !LockService.isSupported -> "Needs Android 9 or newer"
                prefs.doubleTapLock && !LockService.isRunning -> "Turn on \"Launcher\" in Accessibility to finish setup"
                else -> "Uses the accessibility service only to lock — fingerprint unlock keeps working"
            }
            ToggleRow("Double-tap to lock", lockSubtitle, prefs.doubleTapLock) { on ->
                vm.updatePrefs { it.copy(doubleTapLock = on) }
                if (on && LockService.isSupported && !LockService.isRunning) {
                    SystemActions.openAccessibilitySettings(context)
                }
            }
            ToggleRow("Swipe down for notifications", null, prefs.swipeDownNotifications) { on ->
                vm.updatePrefs { it.copy(swipeDownNotifications = on) }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("App drawer", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            ToggleRow("Open keyboard with the drawer", "Start typing right after swiping up", prefs.autoKeyboard) { on ->
                vm.updatePrefs { it.copy(autoKeyboard = on) }
            }
            ToggleRow("Auto-open single match", "Launch the app as soon as the search narrows to one", prefs.autoLaunch) { on ->
                vm.updatePrefs { it.copy(autoLaunch = on) }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(
                "Hidden apps (${state.hiddenApps.size})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            if (state.hiddenApps.isEmpty()) {
                Text(
                    "None. Long-press an app in the drawer → Hide.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            for (app in state.hiddenApps) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIconImage(app, vm.icons, size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(app.label, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.unhide(app.key) }) { Text("Unhide") }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "Launcher ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ActionRow(title: String, onClick: () -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
    )
}

@Composable
private fun RadioRow(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
