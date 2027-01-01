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
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * تلات أشكال للبانل اليمين على التابلت، بدل عمود الكروت الحالي.
 *
 * دي معاينات بس: الشكل بيتقرا من إعداد [PanePref] اللي بيتكتب في الجهاز وقت
 * التصوير، وافتراضيًا التطبيق بيفضل على البانل القديم (٠). مفيش أي تغيير في
 * التصميم الموجود لحد ما يختار واحد منهم.
 */
object PanePref {
    private const val PREFS = "profile_prefs"
    private const val KEY = "pane_style"

    /** 0 = البانل الحالي، 1 = الشريط، 2 = اللحظة، 3 = الأعمدة */
    fun style(c: Context): Int =
        c.getSharedPreferences(PREFS, 0).getString(KEY, "0")?.toIntOrNull() ?: 0
}

private fun hourOf(t: Todo): Int? {
    val s = asciiDigits(t.time ?: return null)
    val h = s.substringBefore(":").toIntOrNull() ?: return null
    return h.coerceIn(0, 23)
}

/* ------------------------------------------------------------------ */
/* ١) الشريط: يوم كامل على مسطرة ساعات، مفيش كروت خالص                */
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
    val byHour = remember(items, today) {
        live.filter { hourOf(it) != null }.groupBy { hourOf(it)!! }
    }
    val timeless = live.filter { hourOf(it) == null }
    val nowHour = java.time.LocalTime.now().hour

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 820.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 40.dp, vertical = 34.dp),
        ) {
            TText(
                today.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(20.dp))

            // كل ساعة سطر: الرقم، ثم الخط الراسي اللي بيمشي على طول اليوم، وبعده المهام
            for (h in 6..23) {
                val at = byHour[h].orEmpty()
                Row(Modifier.fillMaxWidth().height(if (at.isEmpty()) 30.dp else 30.dp + 26.dp * at.size)) {
                    Box(Modifier.width(64.dp).fillMaxHeight(), contentAlignment = Alignment.TopEnd) {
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
                        Modifier.weight(1f).padding(start = 18.dp, top = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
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
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            if (timeless.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                TText(
                    stringResource(R.string.canvas_no_time),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.outline,
                )
                Spacer(Modifier.height(6.dp))
                timeless.forEach { t ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .tapScale { onOpen(t) }.padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.outline))
                        TText(t.text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1)
                    }
                }
            }

            if (done.isNotEmpty()) {
                Spacer(Modifier.height(22.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant))
                Spacer(Modifier.height(10.dp))
                done.forEach { t ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .tapScale { onToggle(t) }.padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.secondary))
                        TText(
                            t.text,
                            style = MaterialTheme.typography.bodySmall,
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

/* ------------------------------------------------------------------ */
/* ٢) اللحظة: مهمة واحدة كبيرة، والباقي نقط                              */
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
    val next = live.filter { !it.time.isNullOrBlank() }
        .sortedWith(compareBy({ asciiDigits(it.time.orEmpty()) }, { it.text }))
        .firstOrNull() ?: live.firstOrNull()
    val overdue = items.count { !it.done && it.day(today) < today }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        TText(
            today.format(DateTimeFormatter.ofPattern("EEEE · d MMMM", Locale.getDefault())),
            style = MaterialTheme.typography.labelMedium,
            color = scheme.outline,
        )

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (next != null) {
                prettyTime(next.time)?.let {
                    TText(it, style = MaterialTheme.typography.labelMedium, color = scheme.outline)
                }
                TText(
                    next.text,
                    style = MaterialTheme.typography.displaySmall,
                    color = scheme.onSurface,
                    maxLines = 3,
                )
                next.durationMin?.takeIf { it > 0 }?.let {
                    TText(
                        stringResource(R.string.duration_min_short, it),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.outline,
                    )
                }
            } else {
                TText(
                    stringResource(R.string.canvas_clear),
                    style = MaterialTheme.typography.displaySmall,
                    color = scheme.onSurface,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // صف نقط: كل مهمة نقطة، المخلّصة مليانة
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                todays.take(18).forEach { t ->
                    Box(
                        Modifier.size(if (t.done) 8.dp else 6.dp).clip(CircleShape)
                            .background(if (t.done) scheme.secondary else scheme.surfaceContainerHigh)
                            .tapScale { if (t.done) onToggle(t) else onOpen(t) },
                    )
                }
            }
            TText(
                "${live.size}  ·  ${done.size}  ·  $overdue",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.outline,
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* ٣) الأعمدة: اليوم زي إيكولايزر، عمود لكل ساعة                        */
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
    val counts = remember(items, today) {
        IntArray(24).also { arr -> live.forEach { t -> hourOf(t)?.let { arr[it] = arr[it] + 1 } } }
    }
    val peak = (counts.maxOrNull() ?: 0).coerceAtLeast(1)
    val nowHour = java.time.LocalTime.now().hour
    val next = live.filter { !it.time.isNullOrBlank() }
        .sortedWith(compareBy({ asciiDigits(it.time.orEmpty()) }, { it.text }))
        .firstOrNull()

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 900.dp).fillMaxWidth().padding(horizontal = 44.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(Modifier.fillMaxWidth().height(190.dp), verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (h in 0..23) {
                    val n = counts[h]
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.Bottom,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.fillMaxWidth()
                                .height((8f + 150f * (n.toFloat() / peak)).dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    when {
                                        h == nowHour -> scheme.secondary
                                        n > 0 -> scheme.surfaceContainerHigh
                                        else -> scheme.surfaceContainerLow
                                    }
                                ),
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("00", "06", "12", "18", "23").forEach {
                    TText(it, style = MaterialTheme.typography.labelSmall, color = scheme.outline)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant))
            next?.let { t ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .tapScale { onOpen(t) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TText(
                        prettyTime(t.time).orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.outline,
                    )
                    TText(t.text, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 1)
                }
            }
        }
    }
}
