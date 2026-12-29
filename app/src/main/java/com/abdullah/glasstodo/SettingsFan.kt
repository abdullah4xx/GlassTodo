package com.abdullah.glasstodo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * قائمة الإعدادات اللي بتطلع من الترس.
 *
 * نفس حركة قائمة الزرار (+) بالحرف: نفس الشبكة (48dp عنصر، 8dp فراغ)، نفس
 * السبرينج (dampingRatio 0.55f / StiffnessLow وهي بتفتح، و0.9f / StiffnessMedium
 * وهي بتقفل)، ونفس التتابع (22ms بين كل عنصر وهي بتفتح، 12ms وهي بتقفل)، ونفس
 * الأيقونة 22dp. الفرق الوحيد إن العنصر هنا معاه اسم قصير تحته، لأن ده إعدادات
 * مش رموز سريعة.
 *
 * الترس فوق يمين، فالعنقود بيتفتح لتحت وشمال — مرآة عنقود الزرار اللي تحت يمين.
 */
private data class GearAction(
    val icon: ImageVector,
    val label: String,
    val panel: Int,
)

@Composable
fun SettingsFan(
    open: Boolean,
    onToggle: (Boolean) -> Unit,
    onPanel: (Int) -> Unit,
    modifier: Modifier = Modifier,
    triggerVisible: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val actions = listOf(
        GearAction(Icons.Outlined.Brush, stringResource(R.string.profile_appearance), 0),
        GearAction(Icons.Outlined.Sync, stringResource(R.string.gear_sync), 1),
        GearAction(Icons.Outlined.Notifications, stringResource(R.string.gear_reminders), 4),
        GearAction(Icons.Outlined.Widgets, stringResource(R.string.gear_widget), 2),
        GearAction(Icons.Outlined.SystemUpdate, stringResource(R.string.gear_updates), 3),
    )
    val progress = remember { List(actions.size) { Animatable(0f) } }
    // الموجة بتطلع من الترس برّه: أول عنصر هو اللي جنبه، والباقي ورا بعضه
    LaunchedEffect(open) {
        coroutineScope {
            actions.indices.forEach { i ->
                launch {
                    if (open) {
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

    // نفس شبكة الزرار (+) بالحرف، معكوسة رأسياً: العنقود بيتفتح لفوق وشمال، من الترس
    // نفسه. المسافات دي من مركز الترس: أول عنصر جنبه، وبعدها القوس بيلف.
    val gap = 8f
    val item = 48f
    val u = item + gap
    val first = 24f + gap + item / 2f
    // نفس جدول قائمة الزرار (+) بالظبط، إشارة y سالبة = لفوق. القوس في main كان
    // بيتفتح لتحت من نقطة جنب تحت الشاشة، فالعناصر كانت بتطلع برّه الشاشة.
    val slots = listOf(
        Pair(-first, 0f),
        Pair(-first / 2f, -u),
        Pair(-first / 2f - u, -u),
        Pair(-first, -2f * u),
        Pair(0f, -2f * u),
    )

    // مفيش مرايا مع اتجاه اللغة: الترس جزء من قائمة الزرار اللي متثبتة في الركن اليمين
    // تحت بالظبط (BottomRightFixed)، فمش بيتقلب في العربي. لما كان بيتقلب كان القوس
    // بيروح يمين برّه الشاشة في العربي، والودجت كان بيبان فاضي.

    // نقطة الانطلاق: نفس نقطة عنصر الترس في قائمة الزرار بالظبط (slot الترس هو
    // (-first, -2u) من مركز الزرار)، ومركز الزرار نفسه محسوب بنفس اللي RadialFab بيستخدمه.
    // كل حاجة بتتحسب من مقاس الأب الحقيقي (BoxWithConstraints)، فمفيش تخمين ولا صندوق
    // صغير بيقص العناصر: الصندوق هنا بياخد الشاشة كلها، فكل عنصر واسمه بيتلمس ويتقري.
    BoxWithConstraints(modifier.fillMaxSize()) {
        val gearFirst = Dims.fab.value / 2f + 8f + item / 2f
        // نفس حساب قائمة الزرار: من النافذة، مش من الأب، عشان القوس يفضل على الشاشة.
        val cfg = androidx.compose.ui.platform.LocalConfiguration.current
        val winW = minOf(maxWidth.value, cfg.screenWidthDp.toFloat())
        val winH = minOf(maxHeight.value, cfg.screenHeightDp.toFloat())
        val originX = winW - Dims.fabMargin.value - Dims.fab.value / 2f - gearFirst
        val originY = winH - Dims.fabMargin.value - Dims.fab.value / 2f - 2f * u
        androidx.compose.runtime.LaunchedEffect(open, maxWidth, maxHeight) {
            android.util.Log.i("GearFan", "parent=${maxWidth.value}x${maxHeight.value} origin=($originX,$originY)")
        }
        actions.forEachIndexed { i, action ->
            val p = progress[i].value
            if (p > 0.01f) {
                val spot = slots.getOrElse(i) { Pair(0f, 0f) }
                AbsoluteAt(
                    xDp = originX + spot.first * p - item / 2f,
                    yDp = originY + spot.second * p - item / 2f,
                ) {
                Box(Modifier.alpha(p.coerceIn(0f, 1f))) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(scheme.surfaceContainerHigh)
                            .semantics {
                                contentDescription = action.label
                                role = Role.Button
                                onClick(action.label) {
                                    onToggle(false)
                                    onPanel(action.panel)
                                    true
                                }
                            }
                            .tapScale {
                                onToggle(false)
                                onPanel(action.panel)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(action.icon, null, Modifier.size(22.dp).opticalLift(), tint = scheme.onSurface)
                    }
                    // الاسم تحت الدايرة
                    Text(
                        action.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = scheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .absoluteOffset(y = 30.dp)
                            .requiredSize(width = 80.dp, height = 13.dp),
                    )
                }
                }
            }
        }

        // الترس نفسه: بيفتح ويقفل زي زرار الإضافة، من غير لف.
        if (!triggerVisible) return@BoxWithConstraints
        Box(
            Modifier
                .absoluteOffset(x = (originX - item / 2f).dp, y = (originY - item / 2f).dp)
                .size(48.dp)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHigh)
                .tapScale { onToggle(!open) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Settings,
                stringResource(if (open) R.string.fab_close else R.string.gear_open),
                Modifier.size(22.dp),
                tint = scheme.onSurface,
            )
        }
    }
}
