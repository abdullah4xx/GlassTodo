package com.abdullah.glasstodo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * مراجعة الأسبوع: شاشة واحدة يوم الجمعة، فيها تلات حاجات وبس:
 * كام مهمة خلصت الأسبوع ده، إيه اللي اتأجل تلات مرات أو أكتر، وإيه اللي خد أطول وقت.
 *
 * الأرقام كلها من المهام نفسها: وقت الخلاص بيتسجّل مع المهمة لما تتعلّم خلصت،
 * وعدّاد التأجيل بيزيد لما تاريخها بيتحرك لقدام. مفيش أي خدمة جديدة.
 */
object Weekly {
    fun weekStart(today: LocalDate): LocalDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    fun weekEnd(today: LocalDate): LocalDate = weekStart(today).plusDays(6)

    fun finishedThisWeek(items: List<Todo>, today: LocalDate): List<Todo> {
        val from = weekStart(today).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        return items.filter { !it.deleted && it.doneAt >= from && it.doneAt <= System.currentTimeMillis() }
    }

    fun postponed(items: List<Todo>): List<Todo> =
        items.filter { !it.deleted && !it.done && it.postponed >= 3 }
            .sortedByDescending { it.postponed }

    fun longest(items: List<Todo>, today: LocalDate): Todo? =
        finishedThisWeek(items, today).filter { (it.durationMin ?: 0) > 0 }.maxByOrNull { it.durationMin ?: 0 }
}

/** زرار مراجعة الأسبوع: بيظهر يوم الجمعة بس، لأنه يوم المراجعة. */
@Composable
fun WeeklyReviewButton(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val label = stringResource(R.string.review_title)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceContainerLow)
            .tapScale(onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TText(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
        TText(stringResource(R.string.review_open), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
fun WeeklyReviewScreen(items: List<Todo>, today: LocalDate, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val finished = Weekly.finishedThisWeek(items, today)
    val postponed = Weekly.postponed(items)
    val longest = Weekly.longest(items, today)

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TText(
                        Weekly.weekStart(today).pretty() + " — " + Weekly.weekEnd(today).pretty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.outline,
                        maxLines = 1,
                    )
                    TText(
                        stringResource(R.string.review_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 26.sp, fontWeight = FontWeight.Light),
                        color = scheme.onSurface,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.focus_close), Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
                }
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(18.dp), contentPadding = PaddingValues(bottom = 32.dp)) {
                // ١. كام مهمة خلصت
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TText(
                            stringResource(R.string.review_finished, finished.size),
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 34.sp, fontWeight = FontWeight.Light),
                            color = scheme.onSurface,
                        )
                        TText(
                            if (finished.isEmpty()) stringResource(R.string.review_finished_none) else finished.take(3).joinToString(" · ") { it.text },
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.outline,
                            maxLines = 2,
                        )
                    }
                }

                // ٢. اللي اتأجل تلات مرات أو أكتر
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TText(stringResource(R.string.review_postponed), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        if (postponed.isEmpty()) {
                            TText(stringResource(R.string.review_none), style = MaterialTheme.typography.labelSmall, color = scheme.outline)
                        }
                    }
                }
                items(postponed, key = { "p-" + it.id }) { t ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(scheme.surfaceContainerLow)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TText(t.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 2)
                        TText(
                            stringResource(R.string.review_times, t.postponed),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }

                // ٣. اللي خد أطول وقت
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TText(stringResource(R.string.review_longest), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        val l = longest
                        if (l == null) {
                            TText(stringResource(R.string.review_none), style = MaterialTheme.typography.labelSmall, color = scheme.outline)
                        } else {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(scheme.surfaceContainerLow)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                TText(l.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 2)
                                TText(durationLabel(l.durationMin), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
