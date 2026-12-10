package com.abdullah.glasstodo

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * جدولة المهمة في مكان واحد: يوم واحد، كل يوم، عدد أيام محدد، أو أيام محددة من الأسبوع،
 * ومعاها الوقت والمدة. الشيت الكامل والزر السريع فوق الشاشة بيستخدموا نفس القطع دي.
 */
data class Schedule(
    val date: LocalDate = LocalDate.now(),
    val time: String? = null,
    val durationMin: Int? = null,
    val repeat: String? = null,
)

fun Todo.toSchedule(today: LocalDate = LocalDate.now()) =
    Schedule(date = startDate(today), time = time, durationMin = durationMin, repeat = repeat)

fun Todo.withSchedule(s: Schedule) = copy(
    dueDate = s.date.toString(),
    time = s.time,
    durationMin = s.durationMin,
    repeat = s.repeat?.ifBlank { null },
)

private const val MODE_ONCE = 0
private const val MODE_ALL = 1
private const val MODE_COUNT = 2
private const val MODE_DAYS = 3

fun modeOf(rule: String?): Int = when {
    rule.isNullOrBlank() -> MODE_ONCE
    rule == Repeat.ALL -> MODE_ALL
    Repeat.countOf(rule) != null -> MODE_COUNT
    Repeat.daysOf(rule).isNotEmpty() -> MODE_DAYS
    else -> MODE_ONCE
}

/* ---------- قطع صغيرة ---------- */

@Composable
fun SectionLabel(text: String) =
    TText(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun PickChip(label: String, on: Boolean, click: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Text(
        label,
        Modifier.clip(RoundedCornerShape(50))
            .background(if (on) scheme.surfaceContainerHigh else Color.Transparent)
            .tapScale(click)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelLarge.forText(label),
        color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
        maxLines = 1,
    )
}

@Composable
fun IconChip(icon: ImageVector, label: String, click: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(scheme.surfaceContainerHigh)
            .tapScale(click).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, Modifier.size(14.dp), tint = scheme.onSurfaceVariant)
        TText(label, style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, maxLines = 1)
    }
}

@Composable
private fun StepButton(icon: ImageVector, click: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(scheme.surfaceContainerHigh).tapScale(click),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(16.dp), tint = scheme.onSurface) }
}

/* ---------- التكرار ---------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepeatEditor(
    repeat: String?,
    date: LocalDate,
    onRepeat: (String?) -> Unit,
    onDate: (LocalDate) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val today = LocalDate.now()
    val mode = modeOf(repeat)
    var showPicker by remember { mutableStateOf(false) }
    val picked = date != today && date != today.plusDays(1)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("Repeat")
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PickChip("One day", mode == MODE_ONCE) { onRepeat(null) }
            PickChip("Every day", mode == MODE_ALL) { onRepeat(Repeat.ALL) }
            PickChip("N days", mode == MODE_COUNT) { onRepeat(Repeat.count(Repeat.countOf(repeat) ?: 7)) }
            PickChip("Chosen days", mode == MODE_DAYS) {
                onRepeat(Repeat.days(Repeat.daysOf(repeat).ifEmpty { setOf(today.dayOfWeek.value) }))
            }
        }

        if (mode == MODE_COUNT) {
            val n = Repeat.countOf(repeat) ?: 7
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StepButton(Icons.Outlined.Remove) { onRepeat(Repeat.count(n - 1)) }
                TText("$n days", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                StepButton(Icons.Outlined.Add) { onRepeat(Repeat.count(n + 1)) }
            }
        }

        if (mode == MODE_DAYS) {
            val dows = Repeat.daysOf(repeat)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..7).forEach { d ->
                    val on = d in dows
                    Box(
                        Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (on) scheme.surfaceContainerHigh else scheme.surfaceContainerLow)
                            .tapScale { onRepeat(Repeat.days(if (on) dows - d else dows + d)) },
                        contentAlignment = Alignment.Center,
                    ) {
                        TText(
                            Repeat.shortDay(d).take(2),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        SectionLabel(if (mode == MODE_ONCE) "Due date" else "Starts")
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            PickChip("Today", date == today) { onDate(today) }
            PickChip("Tomorrow", date == today.plusDays(1)) { onDate(today.plusDays(1)) }
            PickChip(if (picked) date.pretty() else "Pick date", picked) { showPicker = true }
        }
    }

    if (showPicker) DayPickerDialog(date, { showPicker = false }) { onDate(it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPickerDialog(date: LocalDate, onDismiss: () -> Unit, onSet: (LocalDate) -> Unit) {
    val st = rememberDatePickerState(
        initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                st.selectedDateMillis?.let { onSet(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state = st) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initial: String?, onDismiss: () -> Unit, onSet: (String) -> Unit) {
    val h0 = initial?.substringBefore(":")?.toIntOrNull()?.coerceIn(0, 23) ?: 9
    val m0 = initial?.substringAfter(":")?.take(2)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    val st = rememberTimePickerState(initialHour = h0, initialMinute = m0, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("Time") },
        text = { TimePicker(st) },
        confirmButton = {
            TextButton(onClick = { onSet("%02d:%02d".format(st.hour, st.minute)); onDismiss() }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun RepeatDialog(
    repeat: String?,
    date: LocalDate,
    onDismiss: () -> Unit,
    onRepeat: (String?) -> Unit,
    onDate: (LocalDate) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("Repeat") },
        text = { RepeatEditor(repeat, date, onRepeat, onDate) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/* ---------- الوقت والمدة ---------- */

@Composable
fun TimeEditor(
    time: String?,
    durationMin: Int?,
    onTime: (String?) -> Unit,
    onDuration: (Int?) -> Unit,
) {
    var showTime by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("Time")
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            PickChip("No time", time == null) { onTime(null) }
            PickChip(time ?: "Set time", time != null) { showTime = true }
        }
        SectionLabel("Duration")
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PickChip("None", durationMin == null) { onDuration(null) }
            listOf(15, 30, 45, 60, 90, 120).forEach { m ->
                PickChip(durationLabel(m), durationMin == m) { onDuration(m) }
            }
        }
    }
    if (showTime) TimeDialog(time, { showTime = false }) { onTime(it) }
}

/* ---------- الجدولة كاملة ---------- */

@Composable
fun ScheduleEditor(s: Schedule, on: (Schedule) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RepeatEditor(s.repeat, s.date, onRepeat = { on(s.copy(repeat = it)) }, onDate = { on(s.copy(date = it)) })
        TimeEditor(s.time, s.durationMin, onTime = { on(s.copy(time = it)) }, onDuration = { on(s.copy(durationMin = it)) })
    }
}

/** الشكل المضغوط اللي بيظهر تحت خانة الإضافة السريعة: 3 أزرار بس. */
@Composable
fun ScheduleChips(s: Schedule, on: (Schedule) -> Unit) {
    val today = LocalDate.now()
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var pickRepeat by remember { mutableStateOf(false) }
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconChip(
            Icons.Outlined.CalendarMonth,
            when {
                s.date == today -> "Today"
                s.date == today.plusDays(1) -> "Tomorrow"
                else -> s.date.pretty()
            },
        ) { pickDate = true }
        IconChip(Icons.Outlined.Schedule, s.time ?: "Time") { pickTime = true }
        IconChip(Icons.Outlined.Repeat, Repeat.label(s.repeat)) { pickRepeat = true }
    }
    if (pickDate) DayPickerDialog(s.date, { pickDate = false }) { on(s.copy(date = it)) }
    if (pickTime) TimeDialog(s.time, { pickTime = false }) { on(s.copy(time = it)) }
    if (pickRepeat) RepeatDialog(s.repeat, s.date, { pickRepeat = false }, { on(s.copy(repeat = it)) }) { on(s.copy(date = it)) }
}
