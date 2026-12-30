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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    onGear: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val expanded = open
    val allLists = stringResource(R.string.fab_lists)
    val newTask = stringResource(R.string.fab_new_task)
    val alerts = stringResource(R.string.fab_alerts)
    val gear = stringResource(R.string.gear_open)
    val home = stringResource(R.string.fab_home)
    val openLabel = stringResource(R.string.fab_open)
    val closeLabel = stringResource(R.string.fab_close)
    // قوس واحد من فوق لشمال: 0 = فوق، والسالب بيلف ناحية الشمال.
    // العناصر بتطلع من الزرار اللي في الركن، مش حواليه في دايرة كاملة.
    val actions = listOf(
        RadialAction(Icons.Outlined.Add, newTask, 0f) { onAdd() },
        RadialAction(Icons.Outlined.Notifications, alerts, 45f) { onTab(2) },
        RadialAction(Icons.AutoMirrored.Outlined.List, allLists, 90f, badge = true) { onTab(1) },
        // مكان البروفايل بقى للترس: من هنا بتطلع خيارات الإعدادات في عمود لفوق
        RadialAction(Icons.Outlined.Settings, gear, 135f) { onGear() },
        RadialAction(Icons.Outlined.Home, home, 180f) { onTab(0) },
    )
    // اسم قصير جنب كل أيقونة، في شيب لازق فيها زي مرجع السرعة اللي اختاره.
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium)
    val dens = LocalDensity.current
    val chipW = actions.map { a ->
        with(dens) { measurer.measure(a.label, labelStyle).size.width.toDp() } + 18.dp
    }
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
    val reach: Dp = 80.dp

    // مش قوس خالص: ده عنقود متدرّج ملزوق في الزرار زي المرجع.
    // المقاسات من المرجع (شاشة 600dp في الـGIF): الزرار 72dp، العنصر 48dp،
    // والفراغ بين أي عنصرين 8dp، فالمراكز بتتباعد 56dp على الأقل.
    // العناصر بتقعد في صفوف فوق بعض، وكل صف مزحوط نص خطوة، فالكتلة بتميل لفوق-شمال.
    val gap = 8f
    val item = 48f
    val trig = 72f
    val u = item + gap                 // 56dp بين المراكز
    val first = trig / 2f + gap + item / 2f   // 68dp من مركز الزرار لأول عنصر
    // عمود واحد فوق الزرار: العناصر على محوره الرأسي، كل واحد فوق اللي تحته.
    // العنقود المتدرّج كان بيحطّ عنصرين في نفس الصف، والشيب على شمال الأيقونة كان
    // بيقع تحت الأيقونة اللي جنبه (الاسم كان بيختفي وراها). في العمود كل صف لعنصر
    // واحد، والشيب بياخد مساحته على شماله من غير ما يغطي حاجة.
    val offsets = List(actions.size) { i -> Pair(0f, -(first + i * u)) }
    // الصندوق بياخد العنقود كله، مش الزرار بس: الصف اللي برّه حدود الأب بيتشاف
    // لكن مش بيتلمس (اللمس بيتقص عند حدود الأب)، وده اللي كان بيخلي الترس وكل
    // عناصر القائمة مش بتستجيب للدوس.
    Box(modifier.size(FAB_CLUSTER_W.dp, FAB_CLUSTER_H.dp)) {
        actions.forEachIndexed { i, action ->
            val p = progress[i].value
            if (p > 0.01f) {
                val spot: Pair<Float, Float> = offsets.getOrElse(i) { Pair(0f, 0f) }
                val dx = spot.first * p
                val dy = spot.second * p
                // المكان بـplace() المطلق مش بـoffset: في العربي العنصر جوه الصندوق
                // بيتحاذى يمين الأول وبعدها الـoffset بيضاف، فبيطلع مزحزح لعرض الصندوق.
                AbsoluteAt(
                    xDp = FAB_TRIGGER_X + dx - item / 2f,
                    yDp = FAB_TRIGGER_Y + dy - item / 2f,
                ) {
                Box(
                    Modifier
                        .alpha(p.coerceIn(0f, 1f))
                        .onGloballyPositioned { c ->
                            android.util.Log.i("GearFan", "item $i pos=${c.positionInWindow()} size=${c.size} p=$p")
                        },
                ) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(scheme.surfaceContainerHigh)
                            // الاسم لسه موجود لقارئ الشاشة، حتى بعد ما الكلام اتشال من الشكل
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
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(action.icon, null, Modifier.size(22.dp).opticalLift(), tint = scheme.onSurface)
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

                // الشيب شمال الأيقونة ولازق فيها، والنص جواه في النص.
                // جوه العنصر نفسه لأ: AbsoluteAt جوه AbsoluteAt بياخد مقاس الأب غير
                // المحدود (Infinity)، والـalpha بيعمل طبقة بالمقاس ده → كراش أول ما
                // القائمة تفتح. فالشيب أخ تاني في العنقود، والأتنين بيتحسبوا من نفس المركز.
                AbsoluteAt(
                    xDp = FAB_TRIGGER_X + dx - item / 2f - 6f - chipW[i].value,
                    yDp = FAB_TRIGGER_Y + dy - 13f,
                ) {
                    Box(
                        Modifier
                            .requiredSize(chipW[i], 26.dp)
                            .alpha(p.coerceIn(0f, 1f))
                            .clip(RoundedCornerShape(13.dp))
                            .background(scheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            action.label,
                            style = labelStyle,
                            color = scheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }

        // الزرار نفسه: + وهو مقفول، وعلامة قفل وهو مفتوح. مفيش لف، لأن لف علامة
        // القفل ٤٥ درجة بيرجّعها + تاني.
        AbsoluteAt(
            xDp = FAB_TRIGGER_X - Dims.fab.value / 2f,
            yDp = FAB_TRIGGER_Y - Dims.fab.value / 2f,
        ) {
        Box(
            Modifier
                .size(Dims.fab)
                .clip(CircleShape)
                .background(scheme.secondaryContainer)
                .onGloballyPositioned { c ->
                    android.util.Log.i("GearFan", "trigger pos=${c.positionInWindow()} size=${c.size}")
                }
                .tapScale { onToggle(!expanded) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (expanded) Icons.Outlined.Close else Icons.Outlined.Add,
                if (expanded) closeLabel else openLabel,
                // + بيقعد واطي شوية في نص الدايرة زي أي حرف، فبنرفعه نص dp
                Modifier.size(26.dp).opticalLift(),
                tint = scheme.onSecondaryContainer,
            )
        }
        }
    }
}

// حدود عنقود الزرار: أبعد صف شماله = first + نص عنصر، وفوقه = 2u + نص عنصر،
// وزيادة بسيطة للبادج. الزرار نفسه عند (FAB_TRIGGER_X, FAB_TRIGGER_Y) جوه الصندوق،
// والمسافة من حرفه اليمين/تحت هي [FAB_ANCHOR_PAD] اللي شاشة الهوم بتستخدمها
// عشان الزرار يفضل في نفس مكانه القديم على الشاشة.
const val FAB_CLUSTER_W = 124f
// الطول بيغطي العمود كله فوق الزرار: أول عنصر 68dp فوق مركزه، وخمس عناصر بتباعد
// 56dp، ونص عنصر فوقهم. الزرار بيقعد 32dp فوق حرف الصندوق تحت زي ما كان.
const val FAB_CLUSTER_H = 362f
const val FAB_TRIGGER_X = 92f
const val FAB_TRIGGER_Y = 330f
const val FAB_ANCHOR_PAD = 28f
