package com.abdullah.glasstodo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * لوحة التابلت: البانل اليمين لما مفيش مهمة مفتوحة.
 *
 * قبل كده كان تاريخ وثلاث أرقام وسطر "دوس على مهمة"، والباقي أسود فاضي — يعني نص
 * الشاشة بيبان مبني ونصها لأ. دلوقتي البانل بيشتغل لوحده: النهاردة كاملة (الوقت،
 * المتأخر، الأسبوع)، فالمستخدم يقدر يقرا يومه من غير ما يفتح حاجة، والفراغ اللي
 * كان تحت اتملى بحاجة ليها معنى بدل ما يتكرر نفس عمود القايمة.
 */
@Composable
fun TodayCanvas(
    items: List<Todo>,
    today: LocalDate,
    onOpen: (Todo) -> Unit,
    onToggle: (Todo) -> Unit,
) {
    // أشكال المعاينة للبانل: بيتقرا من الجهاز، وافتراضيًا صفر = البانل الحالي
    val paneStyle = remember { PanePref.style(LocalContext.current) }
    if (paneStyle == 1) { TapePane(items, today, onOpen, onToggle); return }
    if (paneStyle == 2) { NowPane(items, today, onOpen, onToggle); return }
    if (paneStyle == 3) { ColumnsPane(items, today, onOpen, onToggle); return }
    val scheme = MaterialTheme.colorScheme
    val todayTasks = items.filter { !it.done && it.day(today) == today }
    val overdue = items.filter { !it.done && it.day(today) < today }.sortedBy { it.day(today) }
    val doneToday = items.filter { it.done && it.day(today) == today }
    // المهام اللي ليها وقت بتتقري بالترتيب الزمني؛ اللي من غير وقت بتقعد تحتهم
    val timed = todayTasks.filter { !it.allDay && !it.time.isNullOrBlank() }
        .sortedWith(compareBy({ asciiDigits(it.time.orEmpty()) }, { it.text }))
    val untimed = todayTasks.filter { t -> timed.none { it.id == t.id } }
    val next = items.filter { !it.done && it.day(today) > today }.minByOrNull { it.day(today) }
    val total = todayTasks.size + doneToday.size
    val progress = if (total == 0) 0f else doneToday.size.toFloat() / total

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 880.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 36.dp, vertical = 30.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            // ---- اليوم نفسه، وكام منه خلص ----
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TText(
                        today.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault())).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.outline,
                    )
                    TText(
                        today.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())),
                        style = MaterialTheme.typography.headlineMedium,
                        color = scheme.onSurface,
                    )
                }
                Donut(progress, dia = 84.dp)
            }

            // ---- الأرقام التلاتة ----
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                stat(
                    stringResource(R.string.canvas_today), todayTasks.size, scheme.onSurface, scheme,
                    Modifier.weight(1f),
                )
                stat(
                    stringResource(R.string.canvas_overdue), overdue.size,
                    if (overdue.isEmpty()) scheme.onSurface else scheme.error, scheme,
                    Modifier.weight(1f),
                )
                stat(
                    stringResource(R.string.canvas_done), doneToday.size, scheme.onSurface, scheme,
                    Modifier.weight(1f),
                )
            }

            // ---- أجندة النهاردة ----
            CanvasSectionLabel(stringResource(R.string.canvas_agenda))
            if (todayTasks.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(scheme.surfaceContainerLow).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TText(
                        stringResource(R.string.canvas_clear),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                    )
                    TText(
                        stringResource(R.string.canvas_clear_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.outline,
                    )
                }
            } else {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    timed.forEach { t -> AgendaRow(t, today, true, scheme, { onOpen(t) }, { onToggle(t) }) }
                    untimed.forEach { t -> AgendaRow(t, today, false, scheme, { onOpen(t) }, { onToggle(t) }) }
                }
            }

            // ---- المتأخر ----
            if (overdue.isNotEmpty()) {
                CanvasSectionLabel(stringResource(R.string.canvas_overdue))
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    overdue.take(6).forEach { t ->
                        AgendaRow(t, today, false, scheme, { onOpen(t) }, { onToggle(t) }, showDate = true)
                    }
                }
            }

            // ---- الأسبوع: كل يوم وكام مهمة خلصت فيه ----
            CanvasSectionLabel(stringResource(R.string.canvas_week))
            WeekBars(items, today, scheme)

            // لو فيه حاجة بعد النهاردة، بتقعد هنا: البانل الطويل كان بيسيب فراغ تحت
            next?.let { t ->
                CanvasSectionLabel(stringResource(R.string.canvas_next))
                AgendaRow(t, today, false, scheme, { onOpen(t) }, { onToggle(t) }, showDate = true)
            }

            TText(
                stringResource(R.string.canvas_pick),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.outline,
            )
        }
    }
}

/** صف في الأجندة: الوقت في عمود لوحده على الشمال، والمهمة جنبه. */
@Composable
private fun AgendaRow(
    t: Todo,
    today: LocalDate,
    showTime: Boolean,
    scheme: ColorScheme,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    showDate: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // عمود الوقت ثابت العرض، فالعناوين بتتصف تحت بعضها مهما اختلف طول الوقت
        Box(Modifier.width(56.dp), contentAlignment = Alignment.CenterEnd) {
            val stamp = prettyTime(t.time)
            if (showTime && stamp != null) {
                TText(
                    stamp,
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainerLow)
                .tapScale(onOpen).padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                TText(t.text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1)
                val meta = buildList {
                    // الوقت مش بيتكرر: هو أصلاً في العمود اللي على الشمال
                    if (showDate) add(t.day(today).pretty())
                    if (!showTime) prettyTime(t.time)?.let { add(it) }
                    t.durationMin?.takeIf { it > 0 }?.let { add(stringResource(R.string.duration_min_short, it)) }
                    Tags.label(t.tag).takeIf { it.isNotBlank() }?.let { add(it) }
                }.joinToString("  ·  ")
                if (meta.isNotBlank()) {
                    TText(meta, style = MaterialTheme.typography.labelSmall, color = scheme.outline, maxLines = 1)
                }
            }
            Box(
                Modifier.size(24.dp).clip(CircleShape).background(scheme.surfaceContainerHigh)
                    .tapScale(onToggle),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Check, null, Modifier.size(13.dp), tint = scheme.outline) }
        }
    }
}

/** أعمدة الأسبوع: عمود لكل يوم، وطوله على قد اللي خلص فيه. */
@Composable
private fun WeekBars(items: List<Todo>, today: LocalDate, scheme: ColorScheme) {
    val days = weekOf(today)
    val counts = remember(items, today) {
        val map = HashMap<LocalDate, Int>()
        items.forEach { t ->
            if (!t.done) return@forEach
            if (!t.repeat.isNullOrBlank()) {
                // المتكررة بتسجّل كل يوم خلصت فيه، مش تاريخ واحد
                Streak.dates(t).forEach { s ->
                    runCatching { LocalDate.parse(s) }.getOrNull()?.let { d ->
                        map[d] = (map[d] ?: 0) + 1
                    }
                }
            } else {
                val d = t.day(today)
                map[d] = (map[d] ?: 0) + 1
            }
        }
        map
    }
    val peak = (days.maxOfOrNull { counts[it] ?: 0 } ?: 0).coerceAtLeast(1)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(scheme.surfaceContainerLow)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        days.forEach { d ->
            val n = counts[d] ?: 0
            val on = d == today
            Column(
                Modifier.weight(1f).height(100.dp),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TText(
                    if (n > 0) n.toString() else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (on) scheme.onSurface else scheme.outline,
                    maxLines = 1,
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.width(26.dp).height((6f + 44f * (n.toFloat() / peak)).dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (on) scheme.secondary else scheme.surfaceContainerHigh),
                )
                Spacer(Modifier.height(8.dp))
                TText(
                    d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (on) scheme.onSurface else scheme.outline,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CanvasSectionLabel(text: String) {
    TText(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun stat(label: String, value: Int, color: Color, scheme: ColorScheme, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainerLow)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        TText(value.toString(), style = MaterialTheme.typography.headlineSmall, color = color)
        TText(label, style = MaterialTheme.typography.labelSmall, color = scheme.outline)
    }
}
