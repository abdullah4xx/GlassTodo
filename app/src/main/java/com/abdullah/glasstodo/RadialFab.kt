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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.absoluteOffset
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
import androidx.compose.ui.res.stringResource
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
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

/**
 * الركن اليمين تحت الفعلي، مش "End" — لأن End في لغة عربية (RTL) بيتقلب على الشمال،
 * فالزرار كان بيقف شمال واللي هو شايفه غير اللي إحنا شايفينه.
 */
val BottomRightFixed: Alignment = object : Alignment {
    override fun align(size: androidx.compose.ui.unit.IntSize, space: androidx.compose.ui.unit.IntSize, layoutDirection: androidx.compose.ui.unit.LayoutDirection) =
        androidx.compose.ui.unit.IntOffset(space.width - size.width, space.height - size.height)
}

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
    val allLists = stringResource(R.string.fab_lists)
    val newTask = stringResource(R.string.fab_new_task)
    val alerts = stringResource(R.string.fab_alerts)
    val profile = stringResource(R.string.fab_profile)
    val home = stringResource(R.string.fab_home)
    val openLabel = stringResource(R.string.fab_open)
    val closeLabel = stringResource(R.string.fab_close)
    // قوس واحد من فوق لشمال: 0 = فوق، والسالب بيلف ناحية الشمال.
    // العناصر بتطلع من الزرار اللي في الركن، مش حواليه في دايرة كاملة.
    val actions = listOf(
        RadialAction(Icons.Outlined.Add, newTask, 0f) { onAdd() },
        RadialAction(Icons.Outlined.Notifications, alerts, -22.5f) { onTab(2) },
        RadialAction(Icons.AutoMirrored.Outlined.List, allLists, -45f, badge = true) { onTab(1) },
        RadialAction(Icons.Outlined.Person, profile, -67.5f) { onTab(3) },
        RadialAction(Icons.Outlined.Home, home, -90f) { onTab(0) },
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

    // المقاسات من مرجع JellyFab v2.0.0 نفسه (اللي اختاره):
    //   jellyfab/src/commonMain/.../JellyFab.kt: fabSize = 72.dp, miniFabSize = 48.dp,
    //   والزرار قاعد في Box فيها padding(24.dp) ومحاذاة BottomEnd.
    //   JellyArcLayout.kt: evenArcAngles(startDeg = 270.0, endDeg = 180.0) — ربع دايرة من
    //   فوق لفوق-شمال، والزوايا متساوية.
    //   JellyFabConfig.kt: layerDistance = 80.dp (نصف قطر القوس).
    // مسافة القوس هنا أكبر من 80dp لأن عناصرنا حبّة أيقونة + اسم، مش دايرة 48dp،
    // والقوس بـ80dp بزوايا متساوية بيخلّي خمس حبّات عريضة تلمس بعضها.
    val reach: Dp = 144.dp

    // القوس لوحده مش كفاية: عند قمته المسافة بين عنصرين بتبقى أفقية تقريبًا،
    // فالحبّة العريضة (أيقونة + اسم) بتلمس اللي جنبها. بنحسب القوس زي ما هو،
    // وبعدين بنباعد اللي فوق رأسيًا لحد ما يبقى بين كل حبّتين مسافة كاملة.
    val spots = remember(reach) {
        val r = reach.value
        val pts = actions.map { a ->
            val rad = Math.toRadians(a.angle.toDouble())
            Pair((sin(rad) * r).toFloat(), (-cos(rad) * r).toFloat())
        }.toMutableList()
        val gap = 50f
        for (i in pts.indices.reversed().drop(1)) {
            if (pts[i].second > pts[i + 1].second - gap) {
                pts[i] = Pair(pts[i].first, pts[i + 1].second - gap)
            }
        }
        pts
    }

    // الحاوية بمقاس الزرار بالظبط: العناصر والزرار كلهم متوسّطين فيها، فالمسافة من
    // مركز الزرار لمركز أي عنصر بتبقى reach بالظبط. (المحاذاة لتحت كانت بتخلّي
    // العنصر الأصغر أقرب بـ ٨ نقط، فالدايرة كانت بتطلع مش مستوية.)
    Box(modifier.size(72.dp), contentAlignment = Alignment.Center) {
        actions.forEachIndexed { i, action ->
            val p = progress[i].value
            if (p > 0.01f) {
                val spot: Pair<Float, Float> = spots.getOrElse(i) { Pair(0f, 0f) }
                val dx = spot.first * p
                val dy = spot.second * p
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .absoluteOffset(x = dx.dp, y = dy.dp)
                        .alpha(p.coerceIn(0f, 1f)),
                ) {
                    Row(
                        Modifier
                            // من غير القيد ده الحبّة بتتقاس بعرض الزرار، فالكلمة بتتقص لـ "H…"
                            .wrapContentWidth(Alignment.CenterHorizontally, unbounded = true)
                            .clip(RoundedCornerShape(50))
                            .background(scheme.surfaceContainerHigh)
                            // عقدة إتاحة حقيقية: من غيرها قارئ الشاشة مش شايف العنصر
                            .semantics {
                                contentDescription = action.label
                                role = Role.Button
                                onClick(action.label) {
                                    onToggle(false)
                                    action.onClick()
                                    true
                                }
                            }
                            .tapScale {
                                onToggle(false)
                                action.onClick()
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(action.icon, null, Modifier.size(18.dp), tint = scheme.onSurface)
                        TText(action.label, style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, maxLines = 1)
                    }
                    if (action.badge && openCount > 0) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 2.dp, y = (-2).dp)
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

        // الزرار نفسه: + وهو مقفول، وعلامة قفل وهو مفتوح. مفيش لف، لأن لف علامة
        // القفل ٤٥ درجة بيرجّعها + تاني.
        Box(
            Modifier
                .align(Alignment.Center)
                .size(72.dp)
                .clip(CircleShape)
                .background(scheme.secondaryContainer)
                .tapScale { onToggle(!expanded) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (expanded) Icons.Outlined.Close else Icons.Outlined.Add,
                if (expanded) closeLabel else openLabel,
                Modifier.size(26.dp),
                tint = scheme.onSecondaryContainer,
            )
        }
    }
}
