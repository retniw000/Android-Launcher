package com.retniw.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import com.retniw.launcher.ui.LauncherRoot
import com.retniw.launcher.ui.LauncherTheme

class MainActivity : ComponentActivity() {

    private val vm: LauncherViewModel by viewModels()
    private val drawerOpen = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            LauncherTheme {
                LauncherRoot(vm, drawerOpen)
            }
        }
    }

    /** Pressing Home while already on the launcher closes the drawer. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            drawerOpen.value = false
        }
    }

    /** Coming back from an app always lands on a clean home screen. */
    override fun onStop() {
        super.onStop()
        drawerOpen.value = false
    }
}
