package com.abdullah.glasstodo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * كانفاس التابلت لما مفيش مهمة مفتوحة.
 *
 * قبل كده كان "Nothing selected" في نص شاشة فاضية، وده بيبان كأن التطبيق نصّه
 * مبني. دلوقتي بيعرض نظرة اليوم: التاريخ، ثلاث أرقام (النهاردة، متأخر، خلص)،
 * والمتأخر نفسه لو فيه — والدوس على أي واحدة بيفتحها في المحرر على نفس الشاشة.
 * مهام النهاردة مش بتتعرض هنا لأنها في عمود القايمة على الشمال، وكانت بتظهر مرتين.
 */
@Composable
fun TodayCanvas(
    items: List<Todo>,
    today: LocalDate,
    onOpen: (Todo) -> Unit,
    onToggle: (Todo) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val todayTasks = items.filter { !it.done && it.day(today) == today }
    val overdue = items.filter { !it.done && it.day(today) < today }.sortedBy { it.day(today) }
    val doneToday = items.filter { it.done }
    // أقرب مهمة بعد النهاردة: بتدي الكانفاس حاجة مفيدة بدل ما يبقى فاضي
    val next = items.filter { !it.done && it.day(today) > today }.minByOrNull { it.day(today) }

    // فوق مش في النص: على تابلت عالي كان المحتوى بيطفو في نص الشاشة وبيسيب فراغ كبير فوقه
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
        Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 40.dp, vertical = 36.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TText(
                today.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault())).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.outline,
            )
            TText(
                today.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())),
                style = MaterialTheme.typography.headlineSmall,
                color = scheme.onSurface,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            stat(stringResource(R.string.canvas_today), todayTasks.size, scheme.onSurface, scheme)
            stat(stringResource(R.string.canvas_overdue), overdue.size, if (overdue.isEmpty()) scheme.onSurface else scheme.error, scheme)
            stat(stringResource(R.string.canvas_done), doneToday.size, scheme.onSurface, scheme)
        }

        // مهام النهاردة معروضة في عمود القايمة على الشمال، فمش بنكرّرها هنا.
        // اللي بيضيفه الكانفاس هو المتأخر (مش باين في القايمة)، أو اللي جاي بعد النهاردة.
        if (overdue.isEmpty() && todayTasks.isNotEmpty() && next != null) {
            TText(stringResource(R.string.canvas_next), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(scheme.surfaceContainerLow)
                    .tapScale { onOpen(next) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    TText(next.text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1)
                    val meta = buildList {
                        add(next.day(today).pretty())
                        prettyTime(next.time)?.let { add(it) }
                    }.joinToString("  ·  ")
                    TText(meta, style = MaterialTheme.typography.labelSmall, color = scheme.outline, maxLines = 1)
                }
            }
        } else if (overdue.isEmpty() && todayTasks.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(scheme.surfaceContainerLow).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TText(stringResource(R.string.canvas_clear), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                TText(stringResource(R.string.canvas_clear_hint), style = MaterialTheme.typography.bodySmall, color = scheme.outline)
            }
        } else {
            TText(stringResource(R.string.canvas_overdue), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(overdue.take(8), key = { it.id }) { t ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(scheme.surfaceContainerLow)
                            .tapScale { onOpen(t) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier.size(24.dp).clip(CircleShape).background(scheme.surfaceContainerHigh)
                                .tapScale { onToggle(t) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Outlined.Check, null, Modifier.size(13.dp), tint = scheme.outline) }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            TText(t.text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1)
                            val meta = buildList {
                                add(t.day(today).pretty())
                                prettyTime(t.time)?.let { add(it) }
                                val label = Tags.label(t.tag)
                                if (label.isNotBlank()) add(label)
                            }.joinToString("  ·  ")
                            TText(meta, style = MaterialTheme.typography.labelSmall, color = scheme.outline, maxLines = 1)
                        }
                    }
                }
            }
        }
        TText(stringResource(R.string.canvas_pick), style = MaterialTheme.typography.labelMedium, color = scheme.outline)
    }
    }
}

@Composable
private fun stat(label: String, value: Int, color: androidx.compose.ui.graphics.Color, scheme: androidx.compose.material3.ColorScheme) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainerLow)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        TText(value.toString(), style = MaterialTheme.typography.headlineSmall, color = color)
        TText(label, style = MaterialTheme.typography.labelSmall, color = scheme.outline)
    }
}
