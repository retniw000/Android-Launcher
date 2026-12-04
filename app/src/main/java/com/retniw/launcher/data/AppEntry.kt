package com.retniw.launcher.data

import android.content.ComponentName
import android.content.pm.LauncherActivityInfo
import android.os.UserHandle
import androidx.compose.runtime.Immutable

/**
 * One launchable activity. Search keys are computed once here so typing in the drawer
 * does no string allocation per app per keystroke.
 */
@Immutable
class AppEntry(
    val info: LauncherActivityInfo,
    val label: String,
) {
    val component: ComponentName = info.componentName
    val user: UserHandle = info.user
    val packageName: String = component.packageName

    /** Stable id used for prefs and list keys. */
    val key: String = component.flattenToString()

    internal val lowerLabel: String = label.lowercase()
    internal val words: List<String> = lowerLabel.split(' ', '-', '_', '.', ':').filter { it.isNotEmpty() }
    internal val initials: String = words.joinToString("") { it.first().toString() }

    override fun equals(other: Any?): Boolean =
        other is AppEntry && other.key == key && other.label == label

    override fun hashCode(): Int = key.hashCode() * 31 + label.hashCode()
}

/** Ranks: prefix > word prefix > substring > initials ("gm" -> Google Maps). Stable within a rank. */
fun searchApps(apps: List<AppEntry>, query: String): List<AppEntry> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return apps
    val buckets = Array(4) { ArrayList<AppEntry>() }
    for (app in apps) {
        val rank = when {
            app.lowerLabel.startsWith(q) -> 0
            app.words.any { it.startsWith(q) } -> 1
            app.lowerLabel.contains(q) -> 2
            q.length > 1 && app.initials.startsWith(q) -> 3
            else -> -1
        }
        if (rank >= 0) buckets[rank].add(app)
    }
    val out = ArrayList<AppEntry>(buckets.sumOf { it.size })
    buckets.forEach { out.addAll(it) }
    return out
}
