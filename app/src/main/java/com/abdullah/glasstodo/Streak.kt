package com.abdullah.glasstodo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/**
 * سلسلة المهمة المتكررة: نقطة لكل مرة المفروض المهمة تحصل فيها، ونور لما تخلص.
 * الأيام اللي خلّصها بتتحفظ مع المهمة نفسها (doneOn) في نفس المخزن اللي فيه
 * المهام، فمفيش أي خدمة جديدة ومفيش أي شبكة.
 *
 * "فات مرة" = السلسلة بتبدأ من جديد: العدّاد بيعدّ المرات المتتالية من آخر مرة
 * لورا، وأول يوم ما اتعملش فيه بيوقف العد.
 */
object Streak {
    fun dates(t: Todo): Set<String> =
        t.doneOn.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    /** آخر [n] يوم المفروض المهمة تحصل فيهم، من الأقدم للأحدث. */
    fun occurrences(t: Todo, today: LocalDate, n: Int): List<LocalDate> {
        if (t.repeat.isNullOrBlank()) return emptyList()
        val start = t.startDate(today)
        val out = ArrayList<LocalDate>()
        var d = today
        var guard = 0
        while (out.size < n && guard < 500) {
            if (!d.isBefore(start) && t.occursOn(d, today)) out.add(d)
            d = d.minusDays(1)
            guard++
        }
        return out.reversed()
    }

    /** كام مرة ورا بعض خلّصها. النهاردة لو لسه ما خلصهاش مش كسر للسلسلة. */
    fun current(t: Todo, today: LocalDate): Int {
        val done = dates(t)
        var n = 0
        for (d in occurrences(t, today, 60).asReversed()) {
            when {
                d.toString() in done -> n++
                d == today -> continue
                else -> break
            }
        }
        return n
    }

    /** اتعلّمت خلصت أو اتشالت: بنضيف أو بنشيل تاريخ النهاردة من أيام اللي خلّصها. */
    fun afterToggle(t: Todo, today: LocalDate): String {
        if (t.repeat.isNullOrBlank()) return t.doneOn
        val set = dates(t).toMutableSet()
        val key = today.toString()
        if (!t.done) set.add(key) else set.remove(key)
        return set.sorted().joinToString(",")
    }
}

/** شبكة النقط: نفس شكل الودجت، نقطة لكل مرة، ونور على اللي خلص. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StreakGrid(
    t: Todo,
    today: LocalDate,
    count: Int = 14,
    columns: Int = 7,
    dot: Dp = 9.dp,
    gap: Dp = 6.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val done = Streak.dates(t)
    val days = Streak.occurrences(t, today, count)
    if (days.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
        maxItemsInEachRow = columns,
    ) {
        // كل نقطة معاها يومها: صف نقط من غير تاريخ مش بيقول له حاجة
        days.forEach { d ->
            val lit = d.toString() in done
            Column(
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier
                        .size(dot)
                        .clip(CircleShape)
                        .then(
                            if (lit) Modifier.background(scheme.secondary)
                            else Modifier.border(1.dp, scheme.outlineVariant, CircleShape)
                        )
                )
                androidx.compose.material3.Text(
                    d.dayOfMonth.toString(),
                    style = MaterialTheme.typography.labelSmall
                        .copy(fontSize = 9.sp, lineHeight = 10.sp)
                        .tabular(),
                    color = if (lit) scheme.onSurfaceVariant else scheme.outline,
                    maxLines = 1,
                )
            }
        }
    }
}
