package com.retniw.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.retniw.launcher.LauncherViewModel.Companion.CELL_HEIGHT_DP
import com.retniw.launcher.LauncherViewModel.Companion.COLUMNS
import com.retniw.launcher.UiState
import com.retniw.launcher.data.AppEntry
import com.retniw.launcher.data.IconLoader
import com.retniw.launcher.data.LauncherPrefs
import com.retniw.launcher.data.Page
import com.retniw.launcher.data.PageRow
import com.retniw.launcher.data.WidgetItem
import com.retniw.launcher.data.layoutPage
import com.retniw.launcher.widgets.LauncherWidgetView
import com.retniw.launcher.widgets.WidgetController

private val DockShape = RoundedCornerShape(30.dp)
private val WidgetShape = RoundedCornerShape(22.dp)
private val HintStyle = TextStyle(color = Color(0xCCFFFFFF), fontSize = 13.sp, textAlign = TextAlign.Center, shadow = TextShadow)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    state: UiState,
    prefs: LauncherPrefs,
    icons: IconLoader,
    widgets: WidgetController,
    pagerState: PagerState,
    onLaunch: (AppEntry) -> Unit,
    appMenu: (AppEntry) -> List<MenuAction>,
    dockMenu: (AppEntry) -> List<MenuAction>,
    widgetMenu: (WidgetItem) -> List<MenuAction>,
    onPageRows: (Int) -> Unit,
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
    val tint = LocalGlassTint.current
    val cellHeight = CELL_HEIGHT_DP.dp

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
        ClockCard(prefs.nowPlaying, Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp))
        Spacer(Modifier.height(16.dp))

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val rowsFit = (maxHeight / cellHeight).toInt()
            LaunchedEffect(rowsFit) { onPageRows(rowsFit) }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                key = { it },
            ) { index ->
                PageContent(
                    page = state.pages.getOrElse(index) { emptyList() },
                    state = state,
                    icons = icons,
                    widgets = widgets,
                    cellHeight = cellHeight,
                    onLaunch = onLaunch,
                    appMenu = appMenu,
                    widgetMenu = widgetMenu,
                )
            }

            if (state.loaded && state.pages.size == 1 && state.pages[0].isEmpty()) {
                Text(
                    "Swipe up for all apps — long-press one → Add to home.\nLong-press empty space to add widgets.",
                    style = HintStyle,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
            }
        }

        PageDots(count = state.pages.size, current = pagerState.currentPage)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 12.dp)
                .glass(DockShape, tint)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.loaded && state.dockApps.isEmpty()) {
                Text("Dock is empty — long-press an app → Add to dock", style = HintStyle, modifier = Modifier.padding(14.dp))
            }
            for (app in state.dockApps) {
                key(app.key) {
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
}

@Composable
private fun PageContent(
    page: Page,
    state: UiState,
    icons: IconLoader,
    widgets: WidgetController,
    cellHeight: Dp,
    onLaunch: (AppEntry) -> Unit,
    appMenu: (AppEntry) -> List<MenuAction>,
    widgetMenu: (WidgetItem) -> List<MenuAction>,
) {
    val rows = remember(page, state.appsByKey) { layoutPage(page, state.appsByKey, COLUMNS) }
    Column(Modifier.fillMaxSize()) {
        for (row in rows) {
            key(row.key) {
                when (row) {
                    is PageRow.Apps -> Row(Modifier.fillMaxWidth().height(cellHeight)) {
                        for (app in row.apps) {
                            AppCell(
                                app = app,
                                icons = icons,
                                onClick = { onLaunch(app) },
                                menu = { appMenu(app) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(COLUMNS - row.apps.size) { Spacer(Modifier.weight(1f)) }
                    }
                    is PageRow.Widget -> WidgetCell(row.item, widgets, cellHeight) { widgetMenu(row.item) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WidgetCell(item: WidgetItem, widgets: WidgetController, cellHeight: Dp, menu: () -> List<MenuAction>) {
    var expanded by remember { mutableStateOf(false) }
    val available = remember(item.widgetId) { widgets.manager.getAppWidgetInfo(item.widgetId) != null }

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(cellHeight * item.rows)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        val widthDp = maxWidth.value
        val heightDp = maxHeight.value
        if (available) {
            AndroidView(
                factory = { ctx ->
                    widgets.viewFor(ctx, item.widgetId) ?: android.widget.FrameLayout(ctx)
                },
                update = { view ->
                    if (view is LauncherWidgetView) {
                        view.onLongPress = { expanded = true }
                        view.updateSizeDp(widthDp, heightDp)
                    }
                },
                modifier = Modifier.fillMaxSize().clip(WidgetShape),
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .glass(WidgetShape, LocalGlassTint.current)
                    .combinedClickable(onClick = {}, onLongClick = { expanded = true }),
                contentAlignment = Alignment.Center,
            ) {
                Text("Widget unavailable — long-press to remove", style = HintStyle)
            }
        }

        if (expanded) {
            DropdownMenu(expanded = true, onDismissRequest = { expanded = false }) {
                for (action in menu()) {
                    DropdownMenuItem(
                        text = { Text(action.label) },
                        onClick = {
                            expanded = false
                            action.action()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PageDots(count: Int, current: Int) {
    Row(
        Modifier.fillMaxWidth().height(16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (count > 1) {
            repeat(count) { i ->
                Box(
                    Modifier
                        .padding(horizontal = 3.dp)
                        .size(if (i == current) 8.dp else 6.dp)
                        .clip(CircleShape)
                        .background(if (i == current) Color.White else Color(0x80FFFFFF)),
                )
            }
        }
    }
}
