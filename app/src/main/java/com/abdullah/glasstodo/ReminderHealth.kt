package com.abdullah.glasstodo

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

/**
 * التلات حاجات اللي من غيرهم التنبيه ممكن ميجيش خالص على أجهزة زي ColorOS،
 * وكل واحدة بحالتها وبزرار يظبطها من جوه التطبيق بدل ما يدوّر في إعدادات النظام.
 *
 *  1. إذن الإشعارات (أندرويد ١٣+)
 *  2. الألارم في المعاد بالظبط — من غيره النظام بيأجّل التنبيه
 *  3. استثناء توفير البطارية — من غيره النظام بيقفل التطبيق في الخلفية
 */
data class ReminderState(val notif: Boolean, val exact: Boolean, val battery: Boolean) {
    val allOk get() = notif && exact && battery
}

fun readReminderState(c: Context): ReminderState {
    val notif = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED
    val am = c.getSystemService(AlarmManager::class.java)
    val exact = Build.VERSION.SDK_INT < 31 || (am?.canScheduleExactAlarms() ?: false)
    val pm = c.getSystemService(PowerManager::class.java)
    val battery = Build.VERSION.SDK_INT < 23 || (pm?.isIgnoringBatteryOptimizations(c.packageName) ?: false)
    return ReminderState(notif, exact, battery)
}

/** بيفتح شاشة النظام اللي تخص الصلاحية دي بالظبط، ولو مش موجودة بيرجع للإعدادات العامة. */
private fun open(c: Context, action: String) {
    val i = Intent(action).setData(Uri.parse("package:${c.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val ok = runCatching { c.startActivity(i) }.isSuccess
    if (!ok) runCatching {
        c.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

@Composable
fun ReminderHealthPanel() {
    val ctx = LocalContext.current
    // بنعيد القراءة كل ثانية، فلو ظبط حاجة ورجع، الحالة بتتحدّث لوحدها
    val state by produceState(initialValue = readReminderState(ctx)) {
        while (true) {
            value = readReminderState(ctx)
            delay(1000)
        }
    }
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.health_body),
            style = MaterialTheme.typography.labelSmall,
            color = scheme.outline,
        )
        HealthRow(stringResource(R.string.health_notif), state.notif) {
            open(ctx, Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        }
        HealthRow(stringResource(R.string.health_exact), state.exact) {
            if (Build.VERSION.SDK_INT >= 31) open(ctx, Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
            else open(ctx, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        }
        HealthRow(stringResource(R.string.health_battery), state.battery) {
            if (Build.VERSION.SDK_INT >= 23) open(ctx, Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            else open(ctx, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        }
        if (state.allOk) {
            Text(stringResource(R.string.health_all_ok), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HealthRow(title: String, ok: Boolean, onFix: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (ok) scheme.surfaceContainerHigh else scheme.surfaceContainerHighest)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .then(if (ok) Modifier else Modifier.tapScale(onFix)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
        Text(
            if (ok) stringResource(R.string.health_on) else stringResource(R.string.health_off),
            style = MaterialTheme.typography.labelMedium,
            color = if (ok) scheme.onSurfaceVariant else GtColors.overdue,
        )
    }
}
