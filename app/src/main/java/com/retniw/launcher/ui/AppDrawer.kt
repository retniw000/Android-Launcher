package com.retniw.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retniw.launcher.LauncherViewModel.Companion.COLUMNS
import com.retniw.launcher.SystemActions
import com.retniw.launcher.UiState
import com.retniw.launcher.data.AppEntry
import com.retniw.launcher.data.IconLoader
import com.retniw.launcher.data.LauncherPrefs
import com.retniw.launcher.data.searchApps
import kotlinx.coroutines.delay

// With real blur behind it the drawer can be far more transparent and still readable.
private val DrawerOverBlur = Color(0x59080B10)
private val DrawerNoBlur = Color(0xE60E1217)
private val FieldShape = RoundedCornerShape(24.dp)
private val FieldColor = Color(0x1FFFFFFF)
private val FieldText = TextStyle(color = Color.White, fontSize = 16.sp)
private val Muted = Color(0x99FFFFFF)

@Composable
fun AppDrawer(
    state: UiState,
    prefs: LauncherPrefs,
    icons: IconLoader,
    blurActive: Boolean,
    onLaunch: (AppEntry) -> Unit,
    menu: (AppEntry) -> List<MenuAction>,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    // Filtering runs only when the query or app list actually changes.
    val results = remember(query, state.drawerApps) { searchApps(state.drawerApps, query) }

    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    val close: () -> Unit = {
        focusManager.clearFocus()
        keyboard?.hide()
        onClose()
    }
    val currentClose by rememberUpdatedState(close)
    val launchApp: (AppEntry) -> Unit = { app ->
        onLaunch(app)
        close()
    }

    LaunchedEffect(Unit) {
        if (prefs.autoKeyboard) {
            delay(150) // let the slide-in start first
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }

    // Typing until one app is left opens it, like Niagara/Olauncher.
    LaunchedEffect(query, results) {
        if (prefs.autoLaunch && query.trim().length >= 2 && results.size == 1) {
            delay(200)
            launchApp(results.first())
        }
    }

    // Drag down past the top of the list to close the drawer.
    val threshold = with(LocalDensity.current) { 96.dp.toPx() }
    val pullToClose = remember(threshold) {
        object : NestedScrollConnection {
            var pulled = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    pulled += available.y
                    if (pulled > threshold) {
                        pulled = 0f
                        currentClose()
                    }
                } else if (consumed.y != 0f) {
                    pulled = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                pulled = 0f
                return Velocity.Zero
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(if (blurActive) DrawerOverBlur else DrawerNoBlur)
            // Swallow taps so they don't reach the home screen underneath.
            .pointerInput(Unit) { detectTapGestures(onTap = { focusManager.clearFocus() }) }
            .systemBarsPadding()
            .imePadding(),
    ) {
        // Grab handle: drag down to close.
        Box(
            Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    var total = 0f
                    detectVerticalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = { if (total > threshold / 2) currentClose() },
                    ) { change, dy ->
                        change.consume()
                        total += dy
                    }
                }
                .padding(top = 12.dp, bottom = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(width = 40.dp, height = 4.dp).clip(CircleShape).background(Color(0x59FFFFFF)))
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .clip(FieldShape)
                    .background(FieldColor)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = Muted)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Search ${state.drawerApps.size} apps", style = FieldText.copy(color = Muted))
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = FieldText,
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = {
                            results.firstOrNull()?.let(launchApp) ?: SystemActions.webSearch(context, query)
                        }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Clear",
                        tint = Muted,
                        modifier = Modifier.clip(CircleShape).clickable { query = "" },
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Default.Settings,
                contentDescription = "Launcher settings",
                tint = Muted,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onOpenSettings).padding(8.dp),
            )
        }

        if (results.isEmpty() && query.isNotBlank()) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No apps match \"$query\"", color = Muted)
                TextButton(onClick = { SystemActions.webSearch(context, query); close() }) {
                    Text("Search the web")
                }
            }
        }

        // A–Z scrubber: only when not searching (search results aren't alphabetical).
        val sections = remember(results, query) { if (query.isBlank()) sectionIndex(results) else emptyList() }
        val gridState = rememberLazyGridState()
        val scope = rememberCoroutineScope()
        val haptics = LocalHapticFeedback.current
        var activeLetter by remember { mutableStateOf<Char?>(null) }

        Box(Modifier.weight(1f)) {
            Row(Modifier.fillMaxSize()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(COLUMNS),
                    state = gridState,
                    modifier = Modifier
                        .weight(1f)
                        .nestedScroll(pullToClose),
                    contentPadding = PaddingValues(start = 8.dp, end = 0.dp, top = 8.dp, bottom = 8.dp),
                ) {
                    items(results, key = { it.key }, contentType = { 0 }) { app ->
                        AppCell(
                            app = app,
                            icons = icons,
                            onClick = { launchApp(app) },
                            menu = { menu(app) },
                        )
                    }
                }
                if (sections.size > 1) {
                    LetterScrubber(
                        letters = sections.map { it.first },
                        active = activeLetter,
                        onActive = { letter ->
                            activeLetter = letter
                            if (letter != null) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val index = sections.first { it.first == letter }.second
                                scope.launch { gridState.scrollToItem(index) }
                            }
                        },
                    )
                }
            }
            activeLetter?.let { letter ->
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(84.dp)
                        .glass(CircleShape, LocalGlassTint.current, strength = 2f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(letter.toString(), style = TextStyle(color = Color.White, fontSize = 40.sp))
                }
            }
        }
    }
}

/** Section letter for an app label: its first letter, or '#' for digits/symbols. */
private fun sectionOf(label: String): Char {
    val c = label.firstOrNull()?.uppercaseChar() ?: return '#'
    return if (c.isLetter()) c else '#'
}

/** (letter, index of first app with that letter), in list order. */
private fun sectionIndex(apps: List<AppEntry>): List<Pair<Char, Int>> {
    val out = ArrayList<Pair<Char, Int>>()
    var last: Char? = null
    apps.forEachIndexed { i, app ->
        val s = sectionOf(app.label)
        if (s != last && out.none { it.first == s }) out.add(s to i)
        last = s
    }
    return out
}

@Composable
private fun LetterScrubber(letters: List<Char>, active: Char?, onActive: (Char?) -> Unit) {
    val currentLetters by rememberUpdatedState(letters)
    val currentOnActive by rememberUpdatedState(onActive)
    Column(
        Modifier
            .width(26.dp)
            .fillMaxHeight()
            .padding(vertical = 8.dp)
            .pointerInput(Unit) {
                var last: Char? = null
                fun pick(y: Float) {
                    val ls = currentLetters
                    if (ls.isEmpty() || size.height == 0) return
                    val i = (y / size.height * ls.size).toInt().coerceIn(0, ls.lastIndex)
                    if (ls[i] != last) {
                        last = ls[i]
                        currentOnActive(ls[i])
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    pick(down.position.y)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        change.consume()
                        pick(change.position.y)
                    }
                    last = null
                    currentOnActive(null)
                }
            },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        for (letter in letters) {
            Text(
                letter.toString(),
                style = TextStyle(
                    color = if (letter == active) Color.White else Muted,
                    fontSize = 11.sp,
                    fontWeight = if (letter == active) FontWeight.Bold else FontWeight.Normal,
                ),
            )
        }
    }
}
