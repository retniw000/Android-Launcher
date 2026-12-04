package com.retniw.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext

/**
 * Decodes each app icon exactly once, at the exact pixel size it is drawn at, and keeps it in a
 * byte-bounded LRU. Work runs on a small dedicated dispatcher so it never touches the UI thread.
 */
class IconLoader(context: Context, private val sizePx: Int) {
    private val densityDpi = context.resources.displayMetrics.densityDpi

    private val cache = object : LruCache<String, ImageBitmap>(maxBytes()) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val decodeDispatcher = Dispatchers.IO.limitedParallelism(2)

    fun cached(key: String): ImageBitmap? = cache.get(key)

    suspend fun load(app: AppEntry): ImageBitmap? {
        cache.get(app.key)?.let { return it }
        return withContext(decodeDispatcher) {
            cache.get(app.key) ?: runCatching {
                app.info.getIcon(densityDpi)
                    .toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                    .apply { prepareToDraw() }
                    .asImageBitmap()
            }.getOrNull()?.also { cache.put(app.key, it) }
        }
    }

    /** Warm the cache in the background so the drawer opens with every icon already decoded. */
    suspend fun prefetch(apps: List<AppEntry>) {
        for (app in apps) load(app)
    }

    fun invalidate(packageName: String) {
        cache.snapshot().keys
            .filter { it.startsWith("$packageName/") }
            .forEach { cache.remove(it) }
    }

    private companion object {
        // 1/8 of the heap, capped at 24 MB: ~250 icons at xxhdpi.
        fun maxBytes(): Int =
            (Runtime.getRuntime().maxMemory() / 8).coerceAtMost(24L * 1024 * 1024).toInt()
    }
}
