package com.retniw.launcher

import android.annotation.SuppressLint
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import android.widget.Toast
import com.retniw.launcher.data.AppEntry

object SystemActions {

    fun launch(context: Context, app: AppEntry, bounds: Rect? = null) {
        try {
            context.getSystemService(LauncherApps::class.java)
                .startMainActivity(app.component, app.user, bounds, null)
        } catch (e: Exception) {
            toast(context, "Can't open ${app.label}")
        }
    }

    fun appInfo(context: Context, app: AppEntry) {
        try {
            context.getSystemService(LauncherApps::class.java)
                .startAppDetailsActivity(app.component, app.user, null, null)
        } catch (e: Exception) {
            toast(context, "Can't open app info")
        }
    }

    fun uninstall(context: Context, app: AppEntry) {
        open(context, Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null)))
    }

    fun webSearch(context: Context, query: String) {
        val ok = open(context, Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query))
        if (!ok) open(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))))
    }

    fun openClock(context: Context) = open(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))

    fun openCalendar(context: Context) =
        open(context, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))

    fun openBatterySettings(context: Context) = open(context, Intent(Intent.ACTION_POWER_USAGE_SUMMARY))

    fun openHomeSettings(context: Context) = open(context, Intent(Settings.ACTION_HOME_SETTINGS))

    fun openNotificationAccessSettings(context: Context) =
        open(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

    fun openAccessibilitySettings(context: Context) = open(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    fun pickWallpaper(context: Context) =
        open(context, Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Set wallpaper"))

    /** Pulls down the notification shade. Uses the long-standing StatusBarManager hook. */
    @SuppressLint("WrongConstant")
    fun expandNotifications(context: Context) {
        runCatching {
            val service = context.getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager")
                .getMethod("expandNotificationsPanel")
                .invoke(service)
        }
    }

    fun open(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        false
    }

    fun toast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}
