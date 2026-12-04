package com.retniw.launcher.ui

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.retniw.launcher.LauncherViewModel.Companion.CELL_HEIGHT_DP
import com.retniw.launcher.widgets.WidgetController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil

@Immutable
private class WidgetOption(
    val info: AppWidgetProviderInfo,
    val appLabel: String,
    val label: String,
    val size: String,
)

private val PreviewShape = RoundedCornerShape(14.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetPicker(widgets: WidgetController, onPick: (AppWidgetProviderInfo) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val options by produceState<List<WidgetOption>?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { loadOptions(context, widgets) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Text(
            "Add a widget",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, bottom = 8.dp),
        )
        val list = options
        when {
            list == null -> Text("Loading…", modifier = Modifier.padding(24.dp))
            list.isEmpty() -> Text("No widgets installed.", modifier = Modifier.padding(24.dp))
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
                var lastApp: String? = null
                list.forEachIndexed { index, option ->
                    if (option.appLabel != lastApp) {
                        lastApp = option.appLabel
                        item(key = "h:$index") {
                            Text(
                                option.appLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp),
                            )
                        }
                    }
                    item(key = "w:$index") {
                        WidgetRow(option) { onPick(option.info) }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetRow(option: WidgetOption, onClick: () -> Unit) {
    val context = LocalContext.current
    // Previews are decoded lazily, only for rows that scroll into view.
    val preview by produceState<ImageBitmap?>(initialValue = null, option.info.provider) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val density = context.resources.displayMetrics.densityDpi
                val drawable = option.info.loadPreviewImage(context, density) ?: option.info.loadIcon(context, density)
                val w = drawable.intrinsicWidth.coerceIn(1, 480)
                val h = drawable.intrinsicHeight.coerceIn(1, 320)
                drawable.toBitmap(w, h).asImageBitmap()
            }.getOrNull()
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(width = 112.dp, height = 72.dp).clip(PreviewShape).background(Color(0x1FFFFFFF)),
            contentAlignment = Alignment.Center,
        ) {
            preview?.let {
                Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.heightIn(max = 64.dp))
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(option.label, style = MaterialTheme.typography.bodyLarge)
            Text(option.size, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun loadOptions(context: Context, widgets: WidgetController): List<WidgetOption> {
    val pm = context.packageManager
    val density = context.resources.displayMetrics.density
    val cellPx = CELL_HEIGHT_DP * density
    val appLabels = HashMap<String, String>()
    return widgets.providers().map { info ->
        val pkg = info.provider.packageName
        val appLabel = appLabels.getOrPut(pkg) {
            runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
        }
        val rows = WidgetController.defaultRows(info, cellPx)
        val cols = ceil(info.minWidth / (context.resources.displayMetrics.widthPixels / 4f)).toInt().coerceIn(1, 4)
        WidgetOption(info, appLabel, info.loadLabel(pm), "$cols × $rows")
    }.sortedWith(compareBy({ it.appLabel.lowercase() }, { it.label.lowercase() }))
}
