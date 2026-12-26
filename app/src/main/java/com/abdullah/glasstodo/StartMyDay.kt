package com.abdullah.glasstodo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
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
import java.time.LocalDate

/**
 * ابدأ يومي: شاشة واحدة فيها مهام النهاردة بس، مرتّبة بمعادها.
 * مش فيها تصنيفات ولا فلاتر ولا عدّادات ولا أي حاجة تانية: هو بيفتحها علشان
 * يبدأ، مش علشان يتصفح.
 */
@Composable
fun StartDayButton(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val label = stringResource(R.string.start_day)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceContainerLow)
            .tapScale(onClick)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TText(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
    }
}

@Composable
fun StartMyDayScreen(
    items: List<Todo>,
    today: LocalDate,
    onClose: () -> Unit,
    onToggle: (Todo) -> Unit,
    onOpen: (Todo) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // النهاردة بس، اللي لسه معمولش، وبمعادها: اللي من غير معاد بيمشي في الآخر
    val list = items
        .filter { !it.done && it.occursOn(today, today) }
        .sortedWith(compareBy({ timeMinutes(it.time) ?: Int.MAX_VALUE }, { it.text }))
    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TText(today.pretty(), style = MaterialTheme.typography.labelMedium, color = scheme.outline)
                    TText(
                        stringResource(R.string.start_day),
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 26.sp, fontWeight = FontWeight.Light),
                        color = scheme.onSurface,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.start_day_close), Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
                }
            }
            if (list.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                    TText(stringResource(R.string.start_day_empty), style = MaterialTheme.typography.titleSmall, color = scheme.outline)
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    items(list, key = { it.id }) { t -> StartDayRow(t, onToggle, onOpen) }
                }
            }
        }
    }
}

@Composable
private fun StartDayRow(t: Todo, onToggle: (Todo) -> Unit, onOpen: (Todo) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceContainerLow)
            .tapScale { onOpen(t) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TText(
            prettyTime(t.time).orEmpty(),
            Modifier.width(62.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (t.time == null) scheme.outlineVariant else scheme.onSurfaceVariant,
            maxLines = 1,
        )
        TText(t.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 2)
        CheckRing(false) { onToggle(t) }
    }
}

/** دقايق اليوم للمقارنة والترتيب؛ من غير معاد = null. */
fun timeMinutes(t: String?): Int? = t?.let {
    runCatching {
        val p = asciiDigits(it).split(":")
        p[0].trim().toInt() * 60 + p[1].trim().toInt()
    }.getOrNull()
}
