package com.retniw.launcher

import android.app.Application
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.retniw.launcher.data.AppEntry
import com.retniw.launcher.data.AppItem
import com.retniw.launcher.data.AppRepository
import com.retniw.launcher.data.HomeItem
import com.retniw.launcher.data.IconLoader
import com.retniw.launcher.data.LauncherPrefs
import com.retniw.launcher.data.Page
import com.retniw.launcher.data.WidgetItem
import com.retniw.launcher.data.rowsUsed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Immutable
data class UiState(
    val loaded: Boolean = false,
    val drawerApps: List<AppEntry> = emptyList(),
    val appsByKey: Map<String, AppEntry> = emptyMap(),
    val pages: List<Page> = listOf(emptyList()),
    val dockApps: List<AppEntry> = emptyList(),
    val hiddenApps: List<AppEntry> = emptyList(),
    val homeKeys: Set<String> = emptySet(),
    val dockKeys: Set<String> = emptySet(),
)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = AppRepository(application)
    private val launcherApps = application.getSystemService(LauncherApps::class.java)

    val icons = IconLoader(
        application,
        sizePx = (ICON_SIZE_DP * application.resources.displayMetrics.density).roundToInt(),
    )

    private val apps = MutableStateFlow<List<AppEntry>?>(null)
    private val pages = MutableStateFlow(repo.pages)
    private val dock = MutableStateFlow(repo.dock)
    private val hidden = MutableStateFlow(repo.hidden)

    private val _prefs = MutableStateFlow(repo.readPrefs())
    val prefs: StateFlow<LauncherPrefs> = _prefs.asStateFlow()

    /** How many cell rows fit on a page on this screen; reported by the UI after layout. */
    var pageRows: Int = 5
        private set

    val state: StateFlow<UiState> = combine(apps, pages, dock, hidden) { all, p, d, hid ->
        if (all == null) return@combine UiState()
        val byKey = all.associateBy { it.key }
        UiState(
            loaded = true,
            drawerApps = all.filter { it.key !in hid },
            appsByKey = byKey,
            pages = p,
            dockApps = d.mapNotNull { byKey[it] },
            hiddenApps = all.filter { it.key in hid },
            homeKeys = p.flatten().filterIsInstance<AppItem>().mapTo(HashSet()) { it.key },
            dockKeys = d.toSet(),
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, UiState())

    // Event-driven updates: the system tells us when apps change, so we never poll.
    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) = onPackage(packageName)
        override fun onPackageAdded(packageName: String?, user: UserHandle?) = onPackage(packageName)
        override fun onPackageChanged(packageName: String?, user: UserHandle?) = onPackage(packageName)
        override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
            packageNames?.forEach { icons.invalidate(it) }
            refresh()
        }
        override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
            refresh()
        }
    }

    private var refreshJob: Job? = null

    init {
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        viewModelScope.launch {
            icons.setIconPack(_prefs.value.iconPack)
            refresh()
        }
    }

    private fun onPackage(packageName: String?) {
        packageName?.let { icons.invalidate(it) }
        refresh()
    }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { repo.loadApps() }
            if (!repo.hasSavedDock) {
                setDock(withContext(Dispatchers.IO) { repo.defaultDock(loaded) })
            }
            apps.value = loaded
            // Decode what's on screen first, then everything else, off the main thread.
            val visible = pages.value.flatten().filterIsInstance<AppItem>().mapTo(HashSet()) { it.key } + dock.value
            icons.prefetch(loaded.filter { it.key in visible })
            icons.prefetch(loaded)
        }
    }

    fun setPageRows(rows: Int) {
        pageRows = rows.coerceAtLeast(2)
    }

    // ---- Pages ----

    private fun pageOf(id: String): Int = pages.value.indexOfFirst { page -> page.any { it.id == id } }

    private fun fits(page: Page) = rowsUsed(page, COLUMNS) <= pageRows

    /** Appends [item] to the first page from [startPage] that has room, adding a page if needed. */
    private fun place(item: HomeItem, startPage: Int): Int {
        val current = pages.value.toMutableList()
        val start = startPage.coerceIn(0, current.lastIndex)
        for (i in (start..current.lastIndex) + (0 until start)) {
            val candidate = current[i] + item
            if (fits(candidate)) {
                current[i] = candidate
                setPages(current)
                return i
            }
        }
        current.add(listOf(item))
        setPages(current)
        return current.lastIndex
    }

    /** @return the page the app is on. */
    fun addToHome(key: String, startPage: Int = 0): Int {
        val existing = pageOf(AppItem(key).id)
        if (existing >= 0) return existing
        setDock(dock.value - key)
        return place(AppItem(key), startPage)
    }

    fun removeFromHome(key: String) = removeItem(AppItem(key).id)

    fun addWidget(widgetId: Int, rows: Int, startPage: Int): Int =
        place(WidgetItem(widgetId, rows.coerceIn(1, pageRows)), startPage)

    fun removeItem(id: String) {
        setPages(pages.value.map { page -> page.filterNot { it.id == id } })
    }

    fun moveInPage(id: String, delta: Int) {
        setPages(pages.value.map { page ->
            val from = page.indexOfFirst { it.id == id }
            if (from < 0) page else page.moved(from, delta)
        })
    }

    /** @return false if the target page is full. */
    fun moveToPage(id: String, delta: Int): Boolean {
        val from = pageOf(id)
        if (from < 0) return false
        val target = from + delta
        if (target < 0) return false
        val current = pages.value.toMutableList()
        val item = current[from].first { it.id == id }
        if (target > current.lastIndex) current.add(emptyList())
        val moved = current[target] + item
        if (!fits(moved)) return false
        current[from] = current[from].filterNot { it.id == id }
        current[target] = moved
        setPages(current)
        return true
    }

    /** @return false if there's no room to grow. */
    fun resizeWidget(widgetId: Int, delta: Int): Boolean {
        val id = WidgetItem(widgetId, 0).id
        val p = pageOf(id)
        if (p < 0) return false
        val page = pages.value[p]
        val updated = page.map {
            if (it is WidgetItem && it.widgetId == widgetId) it.copy(rows = (it.rows + delta).coerceIn(1, pageRows)) else it
        }
        if (delta > 0 && !fits(updated)) return false
        setPages(pages.value.toMutableList().also { it[p] = updated })
        return true
    }

    // ---- Dock / hidden ----

    /** @return false if the dock is full. */
    fun addToDock(key: String): Boolean {
        if (key in dock.value) return true
        if (dock.value.size >= MAX_DOCK) return false
        setDock(dock.value + key)
        removeFromHome(key)
        return true
    }

    fun removeFromDock(key: String) = setDock(dock.value - key)

    fun moveInDock(key: String, delta: Int) {
        val from = dock.value.indexOf(key)
        if (from >= 0) setDock(dock.value.moved(from, delta))
    }

    fun hide(key: String) {
        setHidden(hidden.value + key)
        removeFromHome(key)
        setDock(dock.value - key)
    }

    fun unhide(key: String) = setHidden(hidden.value - key)

    fun updatePrefs(transform: (LauncherPrefs) -> LauncherPrefs) {
        val next = transform(_prefs.value)
        _prefs.value = next
        repo.writePrefs(next)
    }

    fun setIconPack(packageName: String) {
        updatePrefs { it.copy(iconPack = packageName) }
        viewModelScope.launch {
            icons.setIconPack(packageName)
            apps.value?.let { icons.prefetch(it) }
        }
    }

    /** Drops empty pages, but always keeps the first one. */
    private fun setPages(v: List<Page>) {
        val cleaned = v.filterIndexed { i, page -> i == 0 || page.isNotEmpty() }
        pages.value = cleaned
        repo.pages = cleaned
    }

    private fun setDock(v: List<String>) { dock.value = v; repo.dock = v }
    private fun setHidden(v: Set<String>) { hidden.value = v; repo.hidden = v }

    private fun <T> List<T>.moved(from: Int, delta: Int): List<T> {
        val to = (from + delta).coerceIn(0, lastIndex)
        if (to == from) return this
        return toMutableList().apply { add(to, removeAt(from)) }
    }

    override fun onCleared() {
        launcherApps.unregisterCallback(callback)
    }

    companion object {
        const val ICON_SIZE_DP = 52
        const val CELL_HEIGHT_DP = 96
        const val COLUMNS = 4
        const val MAX_DOCK = 5
    }
}
