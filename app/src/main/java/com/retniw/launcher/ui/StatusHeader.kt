package com.retniw.launcher.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import com.retniw.launcher.SystemActions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
data class BatteryInfo(val percent: Int, val charging: Boolean)

private val ClockStyle = TextStyle(
    color = Color.White,
    fontSize = 64.sp,
    fontWeight = FontWeight.Light,
    letterSpacing = (-1).sp,
    shadow = TextShadow,
)
private val SubStyle = TextStyle(color = Color.White, fontSize = 16.sp, shadow = TextShadow)

/**
 * Clock, date and battery. Updates are pushed by system broadcasts (one per minute for the
 * clock, on change for battery) and only while the home screen is visible — no polling loops.
 */
@Composable
fun StatusHeader(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val now by rememberMinuteClock()
    val battery by rememberBattery()

    val is24h = DateFormat.is24HourFormat(context)
    val timeFormat = remember(is24h) { SimpleDateFormat(if (is24h) "HH:mm" else "h:mm", Locale.getDefault()) }
    val dateFormat = remember {
        SimpleDateFormat(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMMd"), Locale.getDefault())
    }
    val time = remember(now, timeFormat) { timeFormat.format(Date(now)) }
    val date = remember(now) { dateFormat.format(Date(now)) }

    Column(modifier) {
        Text(time, style = ClockStyle, modifier = Modifier.clickable { SystemActions.openClock(context) })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(date, style = SubStyle, modifier = Modifier.clickable { SystemActions.openCalendar(context) })
            battery?.let { b ->
                Spacer(Modifier.width(12.dp))
                Text(
                    text = (if (b.charging) "⚡" else "") + "${b.percent}%",
                    style = SubStyle.copy(color = if (b.percent <= 15 && !b.charging) Color(0xFFFF8A80) else Color.White),
                    modifier = Modifier.clickable { SystemActions.openBatterySettings(context) },
                )
            }
        }
    }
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
