package com.abdullah.glasstodo

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/**
 * بيحط المحتوى في مكانه المطلق من فوق-شمال الأب، من غير محاذاة ولا offset
 * بيتقلبوا مع اتجاه اللغة.
 *
 * ليه: أي محاذاة (TopStart) أو Modifier.offset في العربي بتتحسب من اليمين،
 * فالعنقود كان بيتزحزح بعرض الأب ناقص عرضه وبيطلع برّه الشاشة. place() بتاخد
 * إحداثيات مطلقة ومش بتتقلب، فالمكان اللي بنحسبه هو المكان اللي بيترسم.
 */
@Composable
fun AbsoluteAt(xDp: Float, yDp: Float, content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val placeable = measurables.first().measure(Constraints())
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place(IntOffset(xDp.dp.roundToPx(), yDp.dp.roundToPx()))
        }
    }
}
