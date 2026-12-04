package com.retniw.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retniw.launcher.LauncherViewModel
import com.retniw.launcher.data.AppEntry
import com.retniw.launcher.data.IconLoader

@Immutable
class MenuAction(val label: String, val action: () -> Unit)

private val LabelStyle = TextStyle(
    color = Color.White,
    fontSize = 12.sp,
    textAlign = TextAlign.Center,
    shadow = TextShadow,
)
private val CellShape = RoundedCornerShape(14.dp)
private val PlaceholderColor = Color(0x26FFFFFF)

@Composable
fun AppIconImage(app: AppEntry, icons: IconLoader, size: Dp = LauncherViewModel.ICON_SIZE_DP.dp) {
    // Cached icons render on the first frame; others are decoded off-thread then swapped in.
    val version = icons.version // changes when the icon pack changes
    val bitmap by produceState(initialValue = icons.cached(app.key), app.key, version) {
        value = icons.cached(app.key) ?: icons.load(app)
    }
    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = null,
            modifier = Modifier.size(size),
            filterQuality = FilterQuality.Low,
        )
    } else {
        Box(Modifier.size(size).clip(CircleShape).background(PlaceholderColor))
    }
}

/** An app icon (+ optional label) that launches on tap and shows a menu on long-press. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppCell(
    app: AppEntry,
    icons: IconLoader,
    onClick: () -> Unit,
    menu: () -> List<MenuAction>,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    Box(modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CellShape)
                .combinedClickable(
                    onClickLabel = app.label,
                    onClick = onClick,
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        expanded = true
                    },
                )
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppIconImage(app, icons)
            if (showLabel) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = app.label,
                    style = LabelStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        if (expanded) {
            DropdownMenu(expanded = true, onDismissRequest = { expanded = false }) {
                Text(
                    text = app.label,
                    style = TextStyle(fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f)),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                for (item in menu()) {
                    DropdownMenuItem(
                        text = { Text(item.label) },
                        onClick = {
                            expanded = false
                            item.action()
                        },
                    )
                }
            }
        }
    }
}
