package com.retniw.launcher.widgets

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.util.SizeF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import kotlin.math.abs
import kotlin.math.ceil

/** Host view that adds launcher-style long-press detection on top of any widget. */
class LauncherWidgetView(context: Context) : AppWidgetHostView(context) {
    var onLongPress: (() -> Unit)? = null

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var longPressed = false
    private var cancelSent = false

    private val longPressRunnable = Runnable {
        longPressed = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onLongPress?.invoke()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                longPressed = false
                cancelSent = false
                downX = ev.x
                downY = ev.y
                postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE ->
                if (abs(ev.x - downX) > slop || abs(ev.y - downY) > slop) removeCallbacks(longPressRunnable)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN ->
                removeCallbacks(longPressRunnable)
        }
        if (longPressed) {
            // The widget must not also receive a click after the long-press menu opened.
            if (!cancelSent) {
                cancelSent = true
                val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                super.dispatchTouchEvent(cancel)
                cancel.recycle()
            }
            return true
        }
        val handled = super.dispatchTouchEvent(ev)
        // Claim the gesture even on non-interactive widget areas so we keep seeing it.
        return handled || ev.actionMasked == MotionEvent.ACTION_DOWN
    }

    private var lastWidthDp = 0f
    private var lastHeightDp = 0f

    /** Tells the widget its size; skipped when unchanged (each call wakes the widget's app). */
    fun updateSizeDp(widthDp: Float, heightDp: Float) {
        if (widthDp <= 0f || heightDp <= 0f) return
        if (widthDp == lastWidthDp && heightDp == lastHeightDp) return
        lastWidthDp = widthDp
        lastHeightDp = heightDp
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            updateAppWidgetSize(Bundle(), listOf(SizeF(widthDp, heightDp)))
        } else {
            val w = widthDp.toInt()
            val h = heightDp.toInt()
            @Suppress("DEPRECATION")
            updateAppWidgetSize(null, w, h, w, h)
        }
    }
}

private class LauncherWidgetHost(context: Context) : AppWidgetHost(context, HOST_ID) {
    override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?): AppWidgetHostView =
        LauncherWidgetView(context)

    companion object {
        const val HOST_ID = 0x4C41 // "LA"
    }
}

/**
 * Owns the AppWidgetHost and runs the add-widget flow:
 * allocate id → bind (asks the user once per provider) → configure (if the widget has a setup screen).
 */
class WidgetController(
    private val activity: Activity,
    private val onAdded: (widgetId: Int, info: AppWidgetProviderInfo) -> Unit,
) {
    private val host = LauncherWidgetHost(activity.applicationContext)
    val manager: AppWidgetManager = AppWidgetManager.getInstance(activity)
    private val views = HashMap<Int, LauncherWidgetView>()

    private var pendingId = -1
    private var pendingInfo: AppWidgetProviderInfo? = null

    fun startListening() = runCatching { host.startListening() }
    fun stopListening() = runCatching { host.stopListening() }

    fun providers(): List<AppWidgetProviderInfo> =
        manager.getInstalledProvidersForProfile(Process.myUserHandle())

    fun begin(info: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId()
        pendingId = id
        pendingInfo = info
        val bound = runCatching { manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null) }
            .getOrDefault(false)
        if (bound) {
            configureOrFinish()
        } else {
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
            try {
                @Suppress("DEPRECATION")
                activity.startActivityForResult(intent, REQ_BIND)
            } catch (e: Exception) {
                cancel()
            }
        }
    }

    /** @return true if the result belonged to the widget flow. */
    fun onActivityResult(requestCode: Int, resultCode: Int): Boolean {
        when (requestCode) {
            REQ_BIND -> if (resultCode == Activity.RESULT_OK) configureOrFinish() else cancel()
            REQ_CONFIGURE -> if (resultCode == Activity.RESULT_OK) finish() else cancel()
            else -> return false
        }
        return true
    }

    private fun configureOrFinish() {
        val info = pendingInfo ?: return cancel()
        if (info.configure != null) {
            try {
                host.startAppWidgetConfigureActivityForResult(activity, pendingId, 0, REQ_CONFIGURE, null)
            } catch (e: Exception) {
                cancel()
            }
        } else {
            finish()
        }
    }

    private fun finish() {
        val info = pendingInfo
        if (pendingId != -1 && info != null) onAdded(pendingId, info)
        pendingId = -1
        pendingInfo = null
    }

    private fun cancel() {
        if (pendingId != -1) runCatching { host.deleteAppWidgetId(pendingId) }
        pendingId = -1
        pendingInfo = null
    }

    /** Returns a detached host view for [widgetId], reused across page changes. */
    fun viewFor(context: Context, widgetId: Int): LauncherWidgetView? {
        views[widgetId]?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            return view
        }
        val info = manager.getAppWidgetInfo(widgetId) ?: return null
        val view = host.createView(context, widgetId, info) as? LauncherWidgetView ?: return null
        views[widgetId] = view
        return view
    }

    fun delete(widgetId: Int) {
        views.remove(widgetId)
        runCatching { host.deleteAppWidgetId(widgetId) }
    }

    companion object {
        private const val REQ_BIND = 4101
        private const val REQ_CONFIGURE = 4102

        /** Rows a new widget should get, from its declared minimum height. */
        fun defaultRows(info: AppWidgetProviderInfo, cellHeightPx: Float): Int =
            ceil(info.minHeight / cellHeightPx).toInt().coerceIn(1, 4)
    }
}
