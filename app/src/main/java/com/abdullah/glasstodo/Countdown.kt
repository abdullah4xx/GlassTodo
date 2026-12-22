package com.abdullah.glasstodo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/**
 * الساعة المشتركة لكل الشاشة: بتتحدث كل ثانية بس طول ما الشاشة قدام المستخدم (RESUMED).
 * لما الشاشة تقفل أو التطبيق يروح للخلفية التكة بتقف، وأول ما يرجع بتتحسب من الوقت الحقيقي
 * مش من عدّاد، فالرقم بيبقى صح على طول.
 */
val LocalNow = compositionLocalOf { 0L }

@Composable
fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1000)
            }
        }
    }
    return now
}

/**
 * نص العد التنازلي:
 * فوق الدقيقة H:MM، تحت الدقيقة M:SS (علشان تشوف الرقم بيتحرك)، وبعد ما الوقت يعدي "متأخر".
 */
fun countdownText(target: Long, now: Long): String {
    val left = target - now
    if (left <= 0) return Str.of(R.string.countdown_overdue)
    val h = left / 3_600_000L
    val m = (left / 60_000L) % 60
    val s = (left / 1000L) % 60
    return if (left >= 60_000L) "$h:${m.toString().padStart(2, '0')}"
    else "$m:${s.toString().padStart(2, '0')}"
}

fun isOverdue(target: Long, now: Long): Boolean = target - now <= 0

val OVERDUE: String get() = Str.of(R.string.countdown_overdue)
