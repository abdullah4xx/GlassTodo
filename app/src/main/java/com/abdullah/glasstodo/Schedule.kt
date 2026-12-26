package com.abdullah.glasstodo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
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
    val allDay: Boolean = false,          // المهمة واخدة يومها كله
    val endDate: LocalDate? = null,       // آخر يوم لو المهمة ممتدة من يوم ليوم
    val repeat: String? = null,
)

fun Todo.toSchedule(today: LocalDate = LocalDate.now()) =
    Schedule(
        date = startDate(today),
        time = time,
        durationMin = durationMin,
        allDay = allDay,
        endDate = spanEnd(),
        repeat = repeat,
    )

fun Todo.withSchedule(s: Schedule) = copy(
    dueDate = s.date.toString(),
    time = s.time,
    durationMin = if (s.allDay) null else s.durationMin,
    allDay = s.allDay,
    endDate = s.endDate?.takeIf { it.isAfter(s.date) }?.toString(),
    // المهمة الممتدة ملهاش تكرار: لو فيه آخر يوم، التكرار بيتشال
    repeat = if (s.endDate != null && s.endDate.isAfter(s.date)) null else s.repeat?.ifBlank { null },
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

@Composable
internal fun dateChipLabel(date: LocalDate, today: LocalDate) = when {
    date == today -> stringResource(R.string.sched_today)
    date == today.plusDays(1) -> stringResource(R.string.sched_tomorrow)
    else -> date.pretty()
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
            .tapScale(click).padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, Modifier.size(13.dp), tint = scheme.onSurfaceVariant)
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

/* ---------- الفترة: يوم واحد ولا من يوم ليوم ---------- */

/**
 * خيارات طول المهمة: يوم واحد بس، أو ممتدة من أول يوم لآخر يوم محدد.
 * أول يوم هو نفس تاريخ المهمة، فالسؤال هنا عن آخر يوم.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RangeChips(date: LocalDate, endDate: LocalDate?, onEnd: (LocalDate?) -> Unit) {
    var pick by remember { mutableStateOf(false) }
    val span = endDate != null && endDate.isAfter(date)
    // بتلف بدل ما تخرج من الشاشة في صمت: صف بيتقصّ من غير علامة = خيار مش موجود
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PickChip(stringResource(R.string.sched_one_day), !span) { onEnd(null) }
        PickChip(stringResource(R.string.sched_3_days), span && endDate == date.plusDays(2)) { onEnd(date.plusDays(2)) }
        PickChip(stringResource(R.string.sched_a_week), span && endDate == date.plusDays(6)) { onEnd(date.plusDays(6)) }
        PickChip(if (span) endDate!!.pretty() else stringResource(R.string.sched_last_day), span) { pick = true }
    }
    if (pick) DayPickerDialog(endDate ?: date.plusDays(1), { pick = false }) { d ->
        onEnd(if (d.isAfter(date)) d else null)
    }
}

/* ---------- التكرار ---------- */

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RepeatEditor(
    repeat: String?,
    date: LocalDate,
    endDate: LocalDate?,
    onRepeat: (String?) -> Unit,
    onDate: (LocalDate) -> Unit,
    onEnd: (LocalDate?) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val today = LocalDate.now()
    val mode = modeOf(repeat)
    val span = endDate != null && endDate.isAfter(date)
    var showPicker by remember { mutableStateOf(false) }
    val picked = date != today && date != today.plusDays(1)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // المهمة الممتدة بتحضر كل يوم بين أول يوم وآخر يوم، فالتكرار مش منطقي معاها
        if (!span) {
            SectionLabel(stringResource(R.string.sched_repeat))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PickChip(stringResource(R.string.sched_one_day), mode == MODE_ONCE) { onRepeat(null) }
                PickChip(stringResource(R.string.sched_every_day), mode == MODE_ALL) { onRepeat(Repeat.ALL) }
                PickChip(stringResource(R.string.sched_n_days), mode == MODE_COUNT) { onRepeat(Repeat.count(Repeat.countOf(repeat) ?: 7)) }
                PickChip(stringResource(R.string.sched_chosen_days), mode == MODE_DAYS) {
                    onRepeat(Repeat.days(Repeat.daysOf(repeat).ifEmpty { setOf(today.dayOfWeek.value) }))
                }
            }

            if (mode == MODE_COUNT) {
                val n = Repeat.countOf(repeat) ?: 7
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StepButton(Icons.Outlined.Remove) { onRepeat(Repeat.count(n - 1)) }
                    TText(stringResource(R.string.sched_n_days_fmt, n), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                    StepButton(Icons.Outlined.Add) { onRepeat(Repeat.count(n + 1)) }
                }
            }

            if (mode == MODE_DAYS) {
                val dows = Repeat.daysOf(repeat)
                // الاسم كامل والكبسولة بتاخد عرض نصها، والأيام بتنزل سطر تاني لو ما فيش
                // مساحة: قبل كده كان كل يوم واخد سُبع الشاشة والاسم متقصوص على "ال"
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (1..7).forEach { d ->
                        val on = d in dows
                        val label = Repeat.fullDay(d)
                        Box(
                            Modifier.height(38.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (on) scheme.surfaceContainerHigh else scheme.surfaceContainerLow)
                                .tapScale { onRepeat(Repeat.days(if (on) dows - d else dows + d)) }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TText(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        SectionLabel(if (span) stringResource(R.string.sched_from) else if (mode == MODE_ONCE) stringResource(R.string.sched_due_date) else stringResource(R.string.sched_starts))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            PickChip(stringResource(R.string.sched_today), date == today) { onDate(today) }
            PickChip(stringResource(R.string.sched_tomorrow), date == today.plusDays(1)) { onDate(today.plusDays(1)) }
            PickChip(if (picked) date.pretty() else stringResource(R.string.sched_pick_date), picked) { showPicker = true }
        }

        SectionLabel(stringResource(R.string.sched_lasts))
        RangeChips(date, endDate, onEnd)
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
            }) { Text(stringResource(R.string.common_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    ) { DatePicker(state = st) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initial: String?, onDismiss: () -> Unit, onSet: (String) -> Unit) {
    // مهمة قديمة مخزّنة بأرقام عربية-هندية: بنصلّحها قبل ما نفتح بيها المنتقي
    val shown = initial?.let { asciiDigits(it) }
    val h0 = shown?.substringBefore(":")?.toIntOrNull()?.coerceIn(0, 23) ?: 9
    val m0 = shown?.substringAfter(":")?.take(2)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    val st = rememberTimePickerState(initialHour = h0, initialMinute = m0, is24Hour = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text(stringResource(R.string.sched_time)) },
        text = { TimePicker(st) },
        confirmButton = {
            TextButton(onClick = { onSet("%02d:%02d".format(java.util.Locale.US, st.hour, st.minute)); onDismiss() }) { Text(stringResource(R.string.common_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
fun RepeatDialog(
    repeat: String?,
    date: LocalDate,
    endDate: LocalDate?,
    onDismiss: () -> Unit,
    onRepeat: (String?) -> Unit,
    onDate: (LocalDate) -> Unit,
    onEnd: (LocalDate?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text(stringResource(R.string.sched_repeat)) },
        text = { RepeatEditor(repeat, date, endDate, onRepeat, onDate, onEnd) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.sched_done)) } },
    )
}

/* ---------- الوقت والمدة ---------- */

/** المدة: اليوم كله، أو عدد دقايق، أو مفيش. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DurationChips(
    durationMin: Int?,
    allDay: Boolean,
    onDuration: (Int?) -> Unit,
    onAllDay: (Boolean) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PickChip(stringResource(R.string.sched_none), durationMin == null && !allDay) { onAllDay(false); onDuration(null) }
        PickChip(stringResource(R.string.sched_all_day), allDay) {
            if (allDay) onAllDay(false) else { onAllDay(true); onDuration(null) }
        }
        listOf(15, 30, 45, 60, 90, 120).forEach { m ->
            PickChip(durationLabel(m), !allDay && durationMin == m) { onAllDay(false); onDuration(m) }
        }
    }
}

@Composable
fun DurationDialog(
    durationMin: Int?,
    allDay: Boolean,
    onDismiss: () -> Unit,
    onDuration: (Int?) -> Unit,
    onAllDay: (Boolean) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text(stringResource(R.string.sched_duration)) },
        text = { DurationChips(durationMin, allDay, onDuration, onAllDay) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.sched_done)) } },
    )
}

@Composable
fun TimeEditor(
    time: String?,
    durationMin: Int?,
    allDay: Boolean,
    onTime: (String?) -> Unit,
    onDuration: (Int?) -> Unit,
    onAllDay: (Boolean) -> Unit,
) {
    var showTime by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(stringResource(R.string.sched_time))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            PickChip(stringResource(R.string.sched_no_time), time == null) { onTime(null) }
            PickChip(time ?: stringResource(R.string.sched_set_time), time != null) { showTime = true }
        }
        SectionLabel(stringResource(R.string.sched_duration))
        DurationChips(durationMin, allDay, onDuration, onAllDay)
    }
    if (showTime) TimeDialog(time, { showTime = false }) { onTime(it) }
}

/* ---------- الجدولة كاملة ---------- */

@Composable
fun ScheduleEditor(s: Schedule, on: (Schedule) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        RepeatEditor(
            repeat = s.repeat,
            date = s.date,
            endDate = s.endDate,
            onRepeat = { on(s.copy(repeat = it)) },
            onDate = { d -> on(s.copy(date = d, endDate = s.endDate?.takeIf { it.isAfter(d) })) },
            onEnd = { e -> on(s.copy(endDate = e, repeat = if (e == null) s.repeat else null)) },
        )
        TimeEditor(
            time = s.time,
            durationMin = s.durationMin,
            allDay = s.allDay,
            onTime = { on(s.copy(time = it)) },
            onDuration = { on(s.copy(durationMin = it)) },
            onAllDay = { on(s.copy(allDay = it)) },
        )
    }
}

/** الشكل المضغوط اللي بيظهر تحت خانة الإضافة السريعة: أزرار صغيرة بدل الشيت الكامل. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleChips(s: Schedule, on: (Schedule) -> Unit) {
    val today = LocalDate.now()
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var pickRepeat by remember { mutableStateOf(false) }
    var pickRange by remember { mutableStateOf(false) }
    var pickDuration by remember { mutableStateOf(false) }
    val span = s.endDate != null && s.endDate.isAfter(s.date)
    // صف الشيبس بيلفّ على سطر تاني بدل ما يتزحلق: على ٣٦٠dp الأربعة بيدخلوا،
    // ولو اللغة أطول بيروحوا سطر تحت بدل ما أول شيب يتقص من برّه الكارت
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        IconChip(Icons.Outlined.CalendarMonth, dateChipLabel(s.date, today)) { pickDate = true }
        IconChip(
            Icons.Outlined.DateRange,
            if (span) "→ " + s.endDate!!.pretty() else stringResource(R.string.sched_one_day),
        ) { pickRange = true }
        IconChip(Icons.Outlined.Schedule, prettyTime(s.time) ?: stringResource(R.string.sched_time)) { pickTime = true }
        IconChip(
            Icons.Outlined.Timer,
            when {
                s.allDay -> stringResource(R.string.sched_all_day)
                s.durationMin != null -> durationLabel(s.durationMin)
                else -> stringResource(R.string.sched_duration)
            },
        ) { pickDuration = true }
        if (!span) IconChip(Icons.Outlined.Repeat, Repeat.label(LocalContext.current, s.repeat)) { pickRepeat = true }
    }
    if (pickDate) DayPickerDialog(s.date, { pickDate = false }) { d ->
        on(s.copy(date = d, endDate = s.endDate?.takeIf { it.isAfter(d) }))
    }
    if (pickTime) TimeDialog(s.time, { pickTime = false }) { on(s.copy(time = it)) }
    if (pickRange) RangeDialog(s.date, s.endDate, { pickRange = false }) { e ->
        on(s.copy(endDate = e, repeat = if (e == null) s.repeat else null))
    }
    if (pickDuration) DurationDialog(s.durationMin, s.allDay, { pickDuration = false },
        { on(s.copy(durationMin = it)) }, { on(s.copy(allDay = it)) })
    if (pickRepeat) RepeatDialog(s.repeat, s.date, s.endDate, { pickRepeat = false }, { on(s.copy(repeat = it)) },
        { d -> on(s.copy(date = d, endDate = s.endDate?.takeIf { it.isAfter(d) })) },
        { e -> on(s.copy(endDate = e, repeat = if (e == null) s.repeat else null)) })
}

/** الفترة كـdialog من الشريط السريع: نفس خيارات الشيت الكامل. */
@Composable
fun RangeDialog(date: LocalDate, endDate: LocalDate?, onDismiss: () -> Unit, onEnd: (LocalDate?) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text(stringResource(R.string.sched_how_long)) },
        text = { RangeChips(date, endDate, onEnd) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.sched_done)) } },
    )
}
