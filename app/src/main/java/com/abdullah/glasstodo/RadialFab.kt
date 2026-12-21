package com.abdullah.glasstodo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/**
 * القائمة الدائرية اللي حوالين زرار الإضافة: خمسة عناصر على مسافات متساوية (٧٢ درجة)
 * بنفس ترتيب اللي طلبه، وحركة سبرينج زي الكليب اللي اختاره.
 *
 * العناصر بتبعد عن الزرار بنفس المسافة، وكل واحد بيطلع بعد اللي قبله بشوية صغيرة،
 * فالمجموعة بتفتح كموجة مش كخمس نقط بتظهر مع بعض.
 *
 * الترتيب من فوق وبعدين مع عقارب الساعة:
 *   فوق شمال = العدد، فوق = إضافة، فوق يمين = التنبيهات، تحت يمين = البروفايل، تحت شمال = الرئيسية
 */
private data class RadialAction(
    val icon: ImageVector,
    val label: String,
    val angle: Float,   // 0 = فوق، والموجب مع عقارب الساعة
    val badge: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
fun RadialFab(
    tab: Int,
    openCount: Int,
    open: Boolean,
    onToggle: (Boolean) -> Unit,
    onTab: (Int) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val expanded = open
    val actions = listOf(
        RadialAction(Icons.AutoMirrored.Outlined.List, "All lists", -72f, badge = true) { onTab(1) },
        RadialAction(Icons.Outlined.Add, "New task", 0f) { onAdd() },
        RadialAction(Icons.Outlined.Notifications, "Alerts", 72f) { onTab(2) },
        RadialAction(Icons.Outlined.Person, "Profile", 144f) { onTab(3) },
        RadialAction(Icons.Outlined.Home, "Home", -144f) { onTab(0) },
    )
    val progress = remember { List(actions.size) { Animatable(0f) } }
    LaunchedEffect(expanded) {
        // كل العناصر بتتحرك في نفس الوقت، وكل واحد متأخر عن اللي قبله شوية.
        // (لو استنينا واحد ورا التاني، آخر عنصر بيوصل بعد ما القائمة تكون اتقفلت.)
        coroutineScope {
            actions.indices.forEach { i ->
                launch {
                    if (expanded) {
                        delay(i * 22L)
                        progress[i].animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow))
                    } else {
                        delay(i * 12L)
                        progress[i].animateTo(0f, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium))
                    }
                }
            }
        }
    }

    val reach: Dp = 96.dp
    val itemSize: Dp = 48.dp

    // الحاوية بمقاس الزرار بالظبط: العناصر والزرار كلهم متوسّطين فيها، فالمسافة من
    // مركز الزرار لمركز أي عنصر بتبقى reach بالظبط. (المحاذاة لتحت كانت بتخلّي
    // العنصر الأصغر أقرب بـ ٨ نقط، فالدايرة كانت بتطلع مش مستوية.)
    Box(modifier.size(64.dp), contentAlignment = Alignment.Center) {
        actions.forEachIndexed { i, action ->
            val p = progress[i].value
            if (p > 0.01f) {
                val rad = Math.toRadians(action.angle.toDouble())
                val dx = sin(rad) * reach.value * p
                val dy = -cos(rad) * reach.value * p
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .offset(x = dx.dp, y = dy.dp)
                        .size(itemSize)
                        .alpha(p.coerceIn(0f, 1f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(scheme.surfaceContainerHigh)
                            .tapScale {
                                onToggle(false)
                                action.onClick()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(action.icon, action.label, Modifier.size(20.dp), tint = scheme.onSurface)
                    }
                    if (action.badge && openCount > 0) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 10.dp, y = (-10).dp)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(scheme.outline)
                                .border(1.5.dp, scheme.surfaceContainerHigh, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (openCount > 99) "99+" else openCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.surface,
                            )
                        }
                    }
                }
            }
        }

        // الزرار نفسه: لما يفتح بيبقى علامة قفل، وبيعمل ربع لفة في الطريق
        val turn by animateFloatAsState(if (expanded) 45f else 0f, label = "fTurn")
        Box(
            Modifier
                .align(Alignment.Center)
                .size(64.dp)
                .rotate(turn)
                .clip(CircleShape)
                .background(scheme.secondaryContainer)
                .tapScale { onToggle(!expanded) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (expanded) Icons.Outlined.Close else Icons.Outlined.Add,
                if (expanded) "Close menu" else "Open menu",
                Modifier.size(26.dp),
                tint = scheme.onSecondaryContainer,
            )
        }
    }
}
