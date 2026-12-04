package com.retniw.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retniw.launcher.LauncherViewModel.Companion.COLUMNS
import com.retniw.launcher.UiState
import com.retniw.launcher.data.AppEntry
import com.retniw.launcher.data.IconLoader

private val DockShape = RoundedCornerShape(28.dp)
private val DockColor = Color(0x2EFFFFFF)
private val HintStyle = TextStyle(color = Color(0xB3FFFFFF), fontSize = 13.sp, textAlign = TextAlign.Center, shadow = TextShadow)

@Composable
fun HomeScreen(
    state: UiState,
    icons: IconLoader,
    onLaunch: (AppEntry) -> Unit,
    homeMenu: (AppEntry) -> List<MenuAction>,
    dockMenu: (AppEntry) -> List<MenuAction>,
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit,
    onDoubleTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    // Gesture detectors are installed once; these keep them pointing at the latest callbacks.
    val swipeUp by rememberUpdatedState(onSwipeUp)
    val swipeDown by rememberUpdatedState(onSwipeDown)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    val longPress by rememberUpdatedState(onLongPress)

    Column(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { doubleTap() }, onLongPress = { longPress() })
            }
            .pointerInput(Unit) {
                val threshold = 56.dp.toPx()
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        when {
                            total < -threshold -> swipeUp()
                            total > threshold -> swipeDown()
                        }
                    },
                ) { change, dragAmount ->
                    change.consume()
                    total += dragAmount
                }
            }
            .systemBarsPadding()
            .padding(horizontal = 12.dp),
    ) {
        StatusHeader(Modifier.padding(start = 12.dp, top = 36.dp))
        Spacer(Modifier.height(28.dp))

        if (state.loaded && state.homeApps.isEmpty()) {
            Text(
                "Swipe up for all apps.\nLong-press an app there → Add to home.",
                style = HintStyle,
                modifier = Modifier.fillMaxWidth().padding(24.dp),
            )
        }

        // Fixed, non-scrolling grid: cheaper than a lazy grid for ≤ 20 items and it can't
        // fight the swipe gestures for scroll events.
        for (row in state.homeApps.chunked(COLUMNS)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                for (app in row) {
                    AppCell(
                        app = app,
                        icons = icons,
                        onClick = { onLaunch(app) },
                        menu = { homeMenu(app) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        Spacer(Modifier.weight(1f))

        Icon(
            Icons.Default.KeyboardArrowUp,
            contentDescription = "Swipe up for apps",
            tint = Color(0x99FFFFFF),
            modifier = Modifier.align(Alignment.CenterHorizontally).size(24.dp),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 12.dp)
                .clip(DockShape)
                .background(DockColor)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.loaded && state.dockApps.isEmpty()) {
                Text("Dock is empty — long-press an app → Add to dock", style = HintStyle, modifier = Modifier.padding(12.dp))
            }
            for (app in state.dockApps) {
                AppCell(
                    app = app,
                    icons = icons,
                    onClick = { onLaunch(app) },
                    menu = { dockMenu(app) },
                    showLabel = false,
                    modifier = Modifier.width(64.dp),
                )
            }
        }
    }
}
