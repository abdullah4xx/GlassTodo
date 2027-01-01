package com.abdullah.glasstodo

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * تلات أشكال للبانل اليمين على التابلت، بديل عمود الكروت الحالي.
 *
 * دي معاينات بس: الشكل بيتقرا من إعداد [PanePref] اللي بيتكتب في الجهاز وقت
 * التصوير، وافتراضيًا التطبيق بيفضل على البانل القديم (٠).
 */
object PanePref {
    private const val PREFS = "profile_prefs"
    private const val KEY = "pane_style"

    /** 0 = البانل الحالي، 1 = المسطرة، 2 = اللحظة، 3 = الساعات */
    fun style(c: Context): Int =
        c.getSharedPreferences(PREFS, 0).getString(KEY, "0")?.toIntOrNull() ?: 0
}

private fun hourOf(t: Todo): Int? {
    val s = asciiDigits(t.time ?: return null)
    val h = s.substringBefore(":").toIntOrNull() ?: return null
    return h.coerceIn(0, 23)
}

/** سطر واحد فوق كل شكل: التاريخ على جنب، وعدد النهاردة على الجنب التاني. */
@Composable
private fun PaneHead(today: LocalDate, live: Int, done: Int, overdue: Int) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TText(
            today.format(DateTimeFormatter.ofPattern("EEEE · d MMMM", Locale.getDefault())),
            style = MaterialTheme.typography.labelMedium,
            color = scheme.outline,
        )
        Spacer(Modifier.weight(1f))
        TText(
            "$live  ·  $done  ·  $overdue",
            style = MaterialTheme.typography.labelMedium,
            color = scheme.outline,
        )
    }
}

/* ------------------------------------------------------------------ */
/* ١) المسطرة: اليوم كله على خط ساعات واحد، مفيش كروت                    */
/* ------------------------------------------------------------------ */

@Composable
fun TapePane(
    items: List<Todo>,
    today: LocalDate,
    onOpen: (Todo) -> Unit,
    onToggle: (Todo) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val todays = items.filter { it.day(today) == today }
    val live = todays.filter { !it.done }
    val done = todays.filter { it.done }
    val overdue = items.count { !it.done && it.day(today) < today }
    val byHour = remember(items, today) {
        live.filter { hourOf(it) != null }.groupBy { hourOf(it)!! }
    }
    val timeless = live.filter { hourOf(it) == null }
    val nowHour = LocalTime.now().hour

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 620.dp).fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            PaneHead(today, live.size, done.size, overdue)
            Column(Modifier.fillMaxWidth()) {
                for (h in 6..23) {
                    val at = byHour[h].orEmpty()
                    Row(Modifier.fillMaxWidth().height(if (at.isEmpty()) 30.dp else 30.dp + 30.dp * at.size)) {
                        Box(Modifier.width(58.dp).fillMaxHeight(), contentAlignment = Alignment.TopEnd) {
                            TText(
                                "%02d".format(h),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (h == nowHour) scheme.onSurface else scheme.outline,
                            )
                        }
                        Box(
                            Modifier.width(if (h == nowHour) 2.dp else 1.dp).fillMaxHeight()
                                .background(if (h == nowHour) scheme.secondary else scheme.outlineVariant),
                        )
                        Column(
                            Modifier.weight(1f).padding(start = 20.dp, top = 1.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            at.forEach { t ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                        .tapScale { onOpen(t) }.padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    TText(
                                        t.text,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (timeless.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TText(
                        stringResource(R.string.canvas_no_time),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.outline,
                    )
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.weight(1f).height(1.dp).background(scheme.outlineVariant))
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    timeless.forEach { t ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .tapScale { onOpen(t) }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.outline))
                            TText(
                                t.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = scheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (done.isNotEmpty()) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    done.forEach { t ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .tapScale { onToggle(t) }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.secondary))
                            TText(
                                t.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.outline,
                                textDecoration = TextDecoration.LineThrough,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* ٢) اللحظة: مهمة واحدة كبيرة في نص البانل، والباقي نقط               */
/* ------------------------------------------------------------------ */

@Composable
fun NowPane(
    items: List<Todo>,
    today: LocalDate,
    onOpen: (Todo) -> Unit,
    onToggle: (Todo) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val todays = items.filter { it.day(today) == today }
    val live = todays.filter { !it.done }
    val done = todays.filter { it.done }
    val overdue = items.count { !it.done && it.day(today) < today }
    val next = live.filter { !it.time.isNullOrBlank() }
        .sortedWith(compareBy({ asciiDigits(it.time.orEmpty()) }, { it.text }))
        .firstOrNull() ?: live.firstOrNull()
    val total = todays.size
    val progress = if (total == 0) 0f else done.size.toFloat() / total

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 700.dp).fillMaxHeight().padding(vertical = 26.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            PaneHead(today, live.size, done.size, overdue)

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (next != null) {
                        prettyTime(next.time)?.let {
                            TText(it, style = MaterialTheme.typography.headlineSmall, color = scheme.outline)
                        }
                        TText(
                            next.text,
                            style = MaterialTheme.typography.displayMedium,
                            color = scheme.onSurface,
                            maxLines = 3,
                        )
                        next.durationMin?.takeIf { it > 0 }?.let {
                            TText(
                                stringResource(R.string.duration_min_short, it),
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.outline,
                            )
                        }
                    } else {
                        TText(
                            stringResource(R.string.canvas_clear),
                            style = MaterialTheme.typography.displayMedium,
                            color = scheme.onSurface,
                        )
                        TText(
                            stringResource(R.string.canvas_clear_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.outline,
                        )
                    }
                }
                Donut(progress, dia = 132.dp)
            }

            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    todays.take(20).forEach { t ->
                        Box(
                            Modifier.size(if (t.done) 10.dp else 7.dp).clip(CircleShape)
                                .background(if (t.done) scheme.secondary else scheme.surfaceContainerHigh)
                                .tapScale { if (t.done) onToggle(t) else onOpen(t) },
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant))
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* ٣) الساعات: اليوم زي إيكولايزر، عمود لكل ساعة                        */
/* ------------------------------------------------------------------ */

@Composable
fun ColumnsPane(
    items: List<Todo>,
    today: LocalDate,
    onOpen: (Todo) -> Unit,
    onToggle: (Todo) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val todays = items.filter { it.day(today) == today }
    val live = todays.filter { !it.done }
    val done = todays.filter { it.done }
    val overdue = items.count { !it.done && it.day(today) < today }
    val counts = remember(items, today) {
        IntArray(24).also { arr -> live.forEach { t -> hourOf(t)?.let { arr[it] = arr[it] + 1 } } }
    }
    val peak = (counts.maxOrNull() ?: 0).coerceAtLeast(1)
    val nowHour = LocalTime.now().hour
    val next = live.filter { !it.time.isNullOrBlank() }
        .sortedWith(compareBy({ asciiDigits(it.time.orEmpty()) }, { it.text }))
        .firstOrNull()

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxHeight().padding(top = 26.dp, bottom = 64.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            PaneHead(today, live.size, done.size, overdue)

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // كل ساعة عمود فيه مربع لكل مهمة: اليوم المزدحم بيبان مكدّس، والهادي بيفضل هادي
                Row(
                    Modifier.fillMaxWidth().height(240.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (h in 0..23) {
                        val n = counts[h]
                        Column(
                            Modifier.weight(1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.Bottom,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            repeat(n) {
                                Box(
                                    Modifier.fillMaxWidth().height(14.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(if (h == nowHour) scheme.secondary else scheme.surfaceContainerHigh),
                                )
                                Spacer(Modifier.height(3.dp))
                            }
                            if (n == 0) {
                                Box(
                                    Modifier.fillMaxWidth().height(3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(if (h == nowHour) scheme.secondary else scheme.surfaceContainerLow),
                                )
                            }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("00", "06", "12", "18", "23").forEach {
                        TText(it, style = MaterialTheme.typography.labelSmall, color = scheme.outline)
                    }
                }
            }

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                next?.let { t ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .tapScale { onOpen(t) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        TText(
                            prettyTime(t.time).orEmpty(),
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.outline,
                        )
                        TText(
                            t.text,
                            style = MaterialTheme.typography.headlineSmall,
                            color = scheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant))
            }
        }
    }
}
