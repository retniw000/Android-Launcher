package com.retniw.launcher.ui

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Dominant wallpaper color, used to tint glass surfaces so they match the wallpaper. */
val LocalGlassTint = compositionLocalOf { Color(0xFF8899AA) }

private val GlassHighlight = Brush.verticalGradient(listOf(Color(0x38FFFFFF), Color(0x14FFFFFF)))
private val GlassEdge = Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x14FFFFFF)))

/**
 * Frosted-glass surface: a wallpaper-tinted translucent fill, a top-lit sheen and a hairline
 * edge. All flat draws (no offscreen layers), so it costs nothing per frame.
 */
fun Modifier.glass(shape: Shape, tint: Color, strength: Float = 1f): Modifier = this
    .clip(shape)
    .background(tint.copy(alpha = 0.22f * strength).compositeOver(Color(0x33101418)))
    .background(GlassHighlight)
    .border(1.dp, GlassEdge, shape)

@Composable
fun rememberWallpaperTint(): State<Color> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(Color(0xFF8899AA)) }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return state

    fun update(colors: WallpaperColors?) {
        colors?.primaryColor?.toArgb()?.let { state.value = Color(it) }
    }

    LaunchedEffect(Unit) {
        val colors = withContext(Dispatchers.IO) {
            runCatching { WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull()
        }
        update(colors)
    }
    DisposableEffect(Unit) {
        val wm = WallpaperManager.getInstance(context)
        val listener = WallpaperManager.OnColorsChangedListener { colors, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) update(colors)
        }
        wm.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
        onDispose { wm.removeOnColorsChangedListener(listener) }
    }
    return state
}

/** Small media icons drawn inline (avoids pulling in the 30 MB extended icon library). */
object MediaIcons {
    val Pause: ImageVector = materialIcon(name = "Launcher.Pause") {
        materialPath {
            moveTo(6f, 19f); lineTo(10f, 19f); lineTo(10f, 5f); lineTo(6f, 5f); close()
            moveTo(14f, 5f); lineTo(14f, 19f); lineTo(18f, 19f); lineTo(18f, 5f); close()
        }
    }
    val Play: ImageVector = materialIcon(name = "Launcher.Play") {
        materialPath { moveTo(8f, 5f); lineTo(8f, 19f); lineTo(19f, 12f); close() }
    }
    val Next: ImageVector = materialIcon(name = "Launcher.Next") {
        materialPath {
            moveTo(6f, 18f); lineTo(14.5f, 12f); lineTo(6f, 6f); close()
            moveTo(16f, 6f); lineTo(16f, 18f); lineTo(18f, 18f); lineTo(18f, 6f); close()
        }
    }
    val Previous: ImageVector = materialIcon(name = "Launcher.Previous") {
        materialPath {
            moveTo(6f, 6f); lineTo(8f, 6f); lineTo(8f, 18f); lineTo(6f, 18f); close()
            moveTo(9.5f, 12f); lineTo(18f, 18f); lineTo(18f, 6f); close()
        }
    }
    val Widgets: ImageVector = materialIcon(name = "Launcher.Widgets") {
        materialPath {
            moveTo(4f, 4f); lineTo(11f, 4f); lineTo(11f, 11f); lineTo(4f, 11f); close()
            moveTo(13f, 4f); lineTo(20f, 4f); lineTo(20f, 11f); lineTo(13f, 11f); close()
            moveTo(4f, 13f); lineTo(11f, 13f); lineTo(11f, 20f); lineTo(4f, 20f); close()
            moveTo(13f, 13f); lineTo(20f, 13f); lineTo(20f, 20f); lineTo(13f, 20f); close()
        }
    }
}
