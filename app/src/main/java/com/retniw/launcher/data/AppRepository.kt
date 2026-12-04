package com.retniw.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import java.text.Collator

@Immutable
data class LauncherPrefs(
    val doubleTapLock: Boolean = false,
    val swipeDownNotifications: Boolean = true,
    val autoKeyboard: Boolean = false,
    val autoLaunch: Boolean = true,
    val nowPlaying: Boolean = true,
    val iconPack: String = "",
)

class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    fun loadApps(): List<AppEntry> {
        val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
        return launcherApps.getActivityList(null, Process.myUserHandle())
            .asSequence()
            .filter { it.componentName.packageName != context.packageName }
            .map { info ->
                val label = info.label?.toString()?.trim().orEmpty()
                AppEntry(info, label.ifEmpty { info.componentName.packageName })
            }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
            .toList()
    }

    /** Phone, messages, browser, camera — whichever exist on this device. */
    fun defaultDock(apps: List<AppEntry>): List<String> {
        val pm = context.packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
        return intents.mapNotNull { intent ->
            val pkg = runCatching {
                pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            }.getOrNull()
            apps.firstOrNull { it.packageName == pkg }?.key
        }.distinct()
    }

    /** Home pages. Migrates the single v1 home list into page 1. */
    var pages: List<Page>
        get() = prefs.getString(K_PAGES, null)?.let(::decodePages)
            ?: listOf(getList(K_HOME).map { AppItem(it) })
        set(value) {
            prefs.edit().putString(K_PAGES, encodePages(value)).apply()
        }

    var dock: List<String>
        get() = getList(K_DOCK)
        set(value) = putList(K_DOCK, value)

    var hidden: Set<String>
        get() = getList(K_HIDDEN).toSet()
        set(value) = putList(K_HIDDEN, value.toList())

    val hasSavedDock: Boolean get() = prefs.contains(K_DOCK)

    fun readPrefs() = LauncherPrefs(
        doubleTapLock = prefs.getBoolean(K_LOCK, false),
        swipeDownNotifications = prefs.getBoolean(K_SWIPE_DOWN, true),
        autoKeyboard = prefs.getBoolean(K_AUTO_KB, false),
        autoLaunch = prefs.getBoolean(K_AUTO_LAUNCH, true),
        nowPlaying = prefs.getBoolean(K_NOW_PLAYING, true),
        iconPack = prefs.getString(K_ICON_PACK, "").orEmpty(),
    )

    fun writePrefs(p: LauncherPrefs) {
        prefs.edit()
            .putBoolean(K_LOCK, p.doubleTapLock)
            .putBoolean(K_SWIPE_DOWN, p.swipeDownNotifications)
            .putBoolean(K_AUTO_KB, p.autoKeyboard)
            .putBoolean(K_AUTO_LAUNCH, p.autoLaunch)
            .putBoolean(K_NOW_PLAYING, p.nowPlaying)
            .putString(K_ICON_PACK, p.iconPack)
            .apply()
    }

    private fun getList(key: String): List<String> =
        prefs.getString(key, null)?.split('|')?.filter { it.isNotBlank() } ?: emptyList()

    private fun putList(key: String, value: List<String>) {
        prefs.edit().putString(key, value.joinToString("|")).apply()
    }

    private companion object {
        const val K_HOME = "home"
        const val K_PAGES = "pages_v2"
        const val K_DOCK = "dock"
        const val K_HIDDEN = "hidden"
        const val K_LOCK = "double_tap_lock"
        const val K_SWIPE_DOWN = "swipe_down_notifications"
        const val K_AUTO_KB = "auto_keyboard"
        const val K_AUTO_LAUNCH = "auto_launch"
        const val K_NOW_PLAYING = "now_playing"
        const val K_ICON_PACK = "icon_pack"
    }
}
