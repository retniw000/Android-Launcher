package com.retniw.launcher

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.retniw.launcher.LauncherViewModel.Companion.CELL_HEIGHT_DP
import com.retniw.launcher.ui.LauncherRoot
import com.retniw.launcher.ui.LauncherTheme
import com.retniw.launcher.widgets.WidgetController
import java.util.function.Consumer
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val vm: LauncherViewModel by viewModels()
    private val drawerOpen = mutableStateOf(false)
    private val currentPage = mutableIntStateOf(0)
    private val jumpToPage = mutableStateOf<Int?>(null)
    private val blurSupported = mutableStateOf(false)
    private var lastBlurRadius = -1

    private lateinit var widgets: WidgetController

    private val blurListener = Consumer<Boolean> { enabled ->
        blurSupported.value = enabled
        if (!enabled) applyBlurRadius(0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        widgets = WidgetController(this) { widgetId, info ->
            val rows = WidgetController.defaultRows(info, CELL_HEIGHT_DP * resources.displayMetrics.density)
            jumpToPage.value = vm.addWidget(widgetId, rows, currentPage.intValue)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blurSupported.value = windowManager.isCrossWindowBlurEnabled
        }

        setContent {
            LauncherTheme {
                LauncherRoot(
                    vm = vm,
                    widgets = widgets,
                    drawerOpen = drawerOpen,
                    currentPage = currentPage,
                    jumpToPage = jumpToPage,
                    blurSupported = blurSupported.value,
                    setBlur = ::setBlur,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        widgets.startListening()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            windowManager.addCrossWindowBlurEnabledListener(mainExecutor, blurListener)
        }
    }

    /** Coming back from an app always lands on a clean home screen. */
    override fun onStop() {
        super.onStop()
        widgets.stopListening()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            windowManager.removeCrossWindowBlurEnabledListener(blurListener)
        }
        drawerOpen.value = false
    }

    /** Pressing Home while already on the launcher closes the drawer. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            drawerOpen.value = false
        }
    }

    @Deprecated("Widget bind/configure flows still use request codes")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (!widgets.onActivityResult(requestCode, resultCode)) {
            super.onActivityResult(requestCode, resultCode, data)
        }
    }

    /** Blurs the wallpaper behind the whole window; [progress] 0..1. */
    private fun setBlur(progress: Float) {
        val radius = if (blurSupported.value) (progress * MAX_BLUR_PX).roundToInt() else 0
        applyBlurRadius(radius)
    }

    private fun applyBlurRadius(radius: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || radius == lastBlurRadius) return
        lastBlurRadius = radius
        window.setBackgroundBlurRadius(radius)
    }

    private companion object {
        const val MAX_BLUR_PX = 90
    }
}
