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
import com.retniw.launcher.data.AppRepository
import com.retniw.launcher.data.IconLoader
import com.retniw.launcher.data.LauncherPrefs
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
    val homeApps: List<AppEntry> = emptyList(),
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
    private val home = MutableStateFlow(repo.home)
    private val dock = MutableStateFlow(repo.dock)
    private val hidden = MutableStateFlow(repo.hidden)

    private val _prefs = MutableStateFlow(repo.readPrefs())
    val prefs: StateFlow<LauncherPrefs> = _prefs.asStateFlow()

    val state: StateFlow<UiState> = combine(apps, home, dock, hidden) { all, h, d, hid ->
        if (all == null) return@combine UiState()
        val byKey = all.associateBy { it.key }
        UiState(
            loaded = true,
            drawerApps = all.filter { it.key !in hid },
            homeApps = h.mapNotNull { byKey[it] },
            dockApps = d.mapNotNull { byKey[it] },
            hiddenApps = all.filter { it.key in hid },
            homeKeys = h.toSet(),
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
        refresh()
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
            // Decode visible icons first, then everything else, off the main thread.
            val visible = (home.value + dock.value).toSet()
            icons.prefetch(loaded.filter { it.key in visible })
            icons.prefetch(loaded)
        }
    }

    // ---- Home / dock / hidden ----

    /** @return false if the home screen is full. */
    fun addToHome(key: String): Boolean {
        if (key in home.value) return true
        if (home.value.size >= MAX_HOME) return false
        setHome(home.value + key)
        setDock(dock.value - key)
        return true
    }

    fun removeFromHome(key: String) = setHome(home.value - key)

    /** @return false if the dock is full. */
    fun addToDock(key: String): Boolean {
        if (key in dock.value) return true
        if (dock.value.size >= MAX_DOCK) return false
        setDock(dock.value + key)
        setHome(home.value - key)
        return true
    }

    fun removeFromDock(key: String) = setDock(dock.value - key)

    fun moveOnHome(key: String, delta: Int) = setHome(home.value.moved(key, delta))
    fun moveInDock(key: String, delta: Int) = setDock(dock.value.moved(key, delta))

    fun hide(key: String) {
        setHidden(hidden.value + key)
        setHome(home.value - key)
        setDock(dock.value - key)
    }

    fun unhide(key: String) = setHidden(hidden.value - key)

    fun updatePrefs(transform: (LauncherPrefs) -> LauncherPrefs) {
        val next = transform(_prefs.value)
        _prefs.value = next
        repo.writePrefs(next)
    }

    private fun setHome(v: List<String>) { home.value = v; repo.home = v }
    private fun setDock(v: List<String>) { dock.value = v; repo.dock = v }
    private fun setHidden(v: Set<String>) { hidden.value = v; repo.hidden = v }

    private fun List<String>.moved(key: String, delta: Int): List<String> {
        val from = indexOf(key)
        if (from < 0) return this
        val to = (from + delta).coerceIn(0, lastIndex)
        if (to == from) return this
        return toMutableList().apply { add(to, removeAt(from)) }
    }

    override fun onCleared() {
        launcherApps.unregisterCallback(callback)
    }

    companion object {
        const val ICON_SIZE_DP = 52
        const val COLUMNS = 4
        const val MAX_HOME = 20
        const val MAX_DOCK = 5
    }
}
