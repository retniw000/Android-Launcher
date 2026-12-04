package com.retniw.launcher.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import com.retniw.launcher.SystemActions
import com.retniw.launcher.media.rememberNowPlaying
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
data class BatteryInfo(val percent: Int, val charging: Boolean)

private val ClockStyle = TextStyle(
    color = Color.White,
    fontSize = 44.sp,
    fontWeight = FontWeight.Light,
    letterSpacing = (-1).sp,
    shadow = TextShadow,
)
private val SubStyle = TextStyle(color = Color.White, fontSize = 14.sp, shadow = TextShadow)
private val MutedStyle = TextStyle(color = Color(0xB3FFFFFF), fontSize = 13.sp)
private val CardShape = RoundedCornerShape(28.dp)
private val ArtShape = RoundedCornerShape(10.dp)

/**
 * Compact glass card: time, date, battery and (when something is playing) the current track
 * with controls. Every value is pushed by system broadcasts / media callbacks, and only while
 * the home screen is visible — no polling loops.
 */
@Composable
fun ClockCard(nowPlayingEnabled: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val now by rememberMinuteClock()
    val battery by rememberBattery()
    val media by rememberNowPlaying(nowPlayingEnabled)
    val tint = LocalGlassTint.current

    val is24h = DateFormat.is24HourFormat(context)
    val timeFormat = remember(is24h) { SimpleDateFormat(if (is24h) "HH:mm" else "h:mm", Locale.getDefault()) }
    val dateFormat = remember {
        SimpleDateFormat(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEMMMd"), Locale.getDefault())
    }
    val time = remember(now, timeFormat) { timeFormat.format(Date(now)) }
    val date = remember(now) { dateFormat.format(Date(now)) }

    Column(
        modifier
            .fillMaxWidth()
            .glass(CardShape, tint)
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(time, style = ClockStyle, modifier = Modifier.clickable { SystemActions.openClock(context) })
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(date, style = SubStyle, modifier = Modifier.clickable { SystemActions.openCalendar(context) })
                battery?.let { b ->
                    Text(
                        text = (if (b.charging) "⚡ " else "") + "${b.percent}%",
                        style = SubStyle.copy(color = if (b.percent <= 15 && !b.charging) Color(0xFFFF8A80) else Color.White),
                        modifier = Modifier.clickable { SystemActions.openBatterySettings(context) },
                    )
                }
            }
        }

        media?.let { m ->
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x26FFFFFF)))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).clip(ArtShape).clickable { m.openPlayer() },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val art = m.art
                    if (art != null) {
                        Image(art, contentDescription = null, modifier = Modifier.size(44.dp).clip(ArtShape))
                    } else {
                        Box(Modifier.size(44.dp).clip(ArtShape).background(Color(0x26FFFFFF)))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(m.title, style = SubStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (m.artist.isNotEmpty()) {
                            Text(m.artist, style = MutedStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                MediaButton(MediaIcons.Previous, "Previous") { m.previous() }
                MediaButton(if (m.playing) MediaIcons.Pause else MediaIcons.Play, if (m.playing) "Pause" else "Play") { m.playPause() }
                MediaButton(MediaIcons.Next, "Next") { m.next() }
            }
        }
    }
}

@Composable
private fun MediaButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Icon(
        icon,
        contentDescription = description,
        tint = Color.White,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(8.dp)
            .size(24.dp),
    )
}

@Composable
private fun rememberMinuteClock(): androidx.compose.runtime.State<Long> {
    val context = LocalContext.current
    val state = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LifecycleStartEffect(Unit) {
        state.longValue = System.currentTimeMillis()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                state.longValue = System.currentTimeMillis()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }
    return state
}

@Composable
private fun rememberBattery(): androidx.compose.runtime.State<BatteryInfo?> {
    val context = LocalContext.current
    val state = remember { mutableStateOf<BatteryInfo?>(null) }
    LifecycleStartEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                intent?.let { state.value = parseBattery(it) }
            }
        }
        val sticky = ContextCompat.registerReceiver(
            context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        sticky?.let { state.value = parseBattery(it) }
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }
    return state
}

private fun parseBattery(intent: Intent): BatteryInfo? {
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    if (level < 0 || scale <= 0) return null
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    return BatteryInfo(level * 100 / scale, charging)
}
