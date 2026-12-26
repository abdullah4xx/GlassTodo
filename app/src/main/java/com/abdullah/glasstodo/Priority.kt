package com.abdullah.glasstodo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * الأولوية: رقم واحد مع المهمة، وبيقابل نفس عمود priority في الـ API.
 * 0 = في أي وقت (الافتراضي، من غير شيبس خالص)، 1 = النهاردة، 2 = بكرة.
 * مفيش لون زيادة: أبيض وأسود ورصاصي بس، والفرق بين النهاردة وبكرة في وزن الخط
 * مش في لون.
 */
object Priority {
    const val ANYTIME = 0
    const val TODAY = 1
    const val TOMORROW = 2

    fun clean(v: Int?): Int = when (v) {
        1 -> TODAY
        2 -> TOMORROW
        else -> ANYTIME
    }

    fun label(v: Int): String = when (clean(v)) {
        TODAY -> Str.of(R.string.priority_today)
        TOMORROW -> Str.of(R.string.priority_tomorrow)
        else -> Str.of(R.string.priority_anytime)
    }

    val all = listOf(ANYTIME, TODAY, TOMORROW)
}

/** الشيبس الصغير اللي بيقعد على سطر المهمة، واحد بس، وبيختفي لو المهمة في أي وقت. */
@Composable
fun PriorityChip(p: Int, modifier: Modifier = Modifier) {
    val v = Priority.clean(p)
    if (v == Priority.ANYTIME) return
    val scheme = MaterialTheme.colorScheme
    val label = stringResource(if (v == Priority.TODAY) R.string.priority_today else R.string.priority_tomorrow)
    Text(
        label,
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (v == Priority.TODAY) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall.forText(label),
        color = if (v == Priority.TODAY) scheme.onSurface else scheme.onSurfaceVariant,
        maxLines = 1,
    )
}

/** اختيار الأولوية في شيت التعديل: تلات كبسولات، واحدة بس شغالة. */
@Composable
fun PriorityPicker(p: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Priority.all.forEach { v ->
            val on = Priority.clean(p) == v
            val label = stringResource(
                when (v) {
                    Priority.TODAY -> R.string.priority_today
                    Priority.TOMORROW -> R.string.priority_tomorrow
                    else -> R.string.priority_anytime
                }
            )
            Text(
                label,
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (on) scheme.surfaceContainerHigh else Color.Transparent)
                    .tapScale { onChange(v) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelMedium.forText(label),
                color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
