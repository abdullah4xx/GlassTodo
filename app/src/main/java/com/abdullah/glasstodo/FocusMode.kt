package com.abdullah.glasstodo

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * وضع التركيز: مهمة واحدة على الشاشة، وعدّاد بيجري جنبها طول ما هو شغال.
 * مفيش قايمة ولا تصنيفات ولا تنبيهات: الشاشة دي بتتقفل على حاجة واحدة بس.
 *
 * العدّاد بيبدأ أول ما الشاشة تتفتح وبيتحفظ في التخزين المحلي، فلو خرج منها
 * (أو التطبيق اتقفل) ورجع لنفس المهمة بيكمّل من نفس اللحظة، مش من الصفر.
 * ولما يخلّص، العدّاد بيتشال.
 */
object FocusClock {
    private const val PREFS = "focus_prefs"

    fun start(c: Context, id: String): Long {
        val p = c.getSharedPreferences(PREFS, 0)
        val key = "start_" + id
        val saved = p.getLong(key, 0L)
        if (saved > 0L) return saved
        val now = System.currentTimeMillis()
        p.edit().putLong(key, now).apply()
        return now
    }

    fun clear(c: Context, id: String) {
        c.getSharedPreferences(PREFS, 0).edit().remove("start_" + id).apply()
    }
}

/** عدّاد بصيغة ساعات:دقايق:ثواني، بأرقام لاتينية ثابتة العرض. */
fun clockText(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    // أرقام لاتينية مش عربية-هندية: الأرقام العربية مع النقطتين بتتقري مقلوبة
    // جوه سطر عربي (٠٧:٠٠:٠٠ بدل ٠٠:٠٠:٠٧)، والعزل لوحده مش كفاية معاها
    return String.format(java.util.Locale.US, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
}

@Composable
fun FocusScreen(
    t: Todo,
    onClose: () -> Unit,
    onDone: (Todo) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val start = remember(t.id) { FocusClock.start(ctx, t.id) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(t.id) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val elapsed = ((now - start) / 1000).coerceAtLeast(0)

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopStart)) {
                Icon(Icons.Outlined.Close, stringResource(R.string.focus_close), Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
            }
            TText(
                stringResource(R.string.focus_title),
                Modifier.align(Alignment.TopCenter).padding(top = 14.dp),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.outline,
            )

            // الرقم هو البطل: العدّاد لوحده في النص وكبير، والمهمة تحته مش جنبه.
            // الترتيب: رقم ضخم، اسم المهمة، وبعدين حالة صغيرة. تلات مستويات ومش أكتر.
            Column(
                Modifier.align(Alignment.Center).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TText(
                    // من غير العزل ده، الأرقام والنقطتين بيتقلبوا في السطر العربي
                    isolate(clockText(elapsed)),
                    style = MaterialTheme.typography.displayMedium
                        .copy(fontSize = 60.sp, lineHeight = 64.sp, fontWeight = FontWeight.Light)
                        .tabular(),
                    color = scheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.height(20.dp))
                TText(
                    t.text,
                    Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 22.sp, lineHeight = 30.sp),
                    color = scheme.onSurface,
                    maxLines = 3,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                TText(
                    stringResource(R.string.focus_running),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.outline,
                    maxLines = 1,
                )
            }

            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(scheme.surfaceContainerHigh)
                        .tapScale { onDone(t) }.padding(horizontal = 22.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(scheme.secondary))
                    TText(stringResource(R.string.focus_done), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
                }
            }
        }
    }
}
