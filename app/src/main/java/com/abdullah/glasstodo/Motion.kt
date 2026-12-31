package com.abdullah.glasstodo

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** كل الحركة هنا: سريعة ومحسوبة، ومفيش حاجة بتبطّأ المستخدم. */

/** true لما السبلاش يخلص أو يبدأ يختفي، الكروت بتبدأ تدخل ساعتها. */
val LocalContentReady = compositionLocalOf { true }

private val seen = HashSet<Any>()

/** دخول متدرّج للكارت: fade + طلوع 18dp، بتأخير 40ms لكل عنصر (حد أقصى 8). بيتعمل مرة واحدة لكل عنصر. */
fun Modifier.staggerIn(key: Any, index: Int): Modifier = composed {
    val ready = LocalContentReady.current
    val first = remember(key) { !seen.contains(key) }
    val p = remember(key) { Animatable(if (first) 0f else 1f) }
    LaunchedEffect(ready) {
        if (first && ready) {
            delay(index.coerceAtMost(8) * 40L)
            seen.add(key)
            p.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        }
    }
    graphicsLayer {
        alpha = p.value
        translationY = (1f - p.value) * 18.dp.toPx()
    }
}

/** ضغطة خفيفة: الكارت/الزرار بيصغر لـ 0.96 بسبرينج سريع وبيرجع. */
fun Modifier.tapScale(onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (pressed) 0.96f else 1f,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "tap",
    )
    this.graphicsLayer { scaleX = s; scaleY = s }
        .clickable(interactionSource = src, indication = null, onClick = onClick)
}

object Haptics {
    fun tick(v: View) { v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    fun confirm(v: View) {
        v.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.KEYBOARD_TAP)
    }
    fun reject(v: View) {
        v.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)
    }
}

/** Pull-to-refresh بسيط (material3 1.2 مفيهوش PullToRefreshBox). onRefresh لازم تنادي done لما المزامنة تخلص. */
@Composable
fun RefreshBox(onRefresh: (done: () -> Unit) -> Unit, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val thr = with(LocalDensity.current) { 72.dp.toPx() }
    var pull by remember { mutableFloatStateOf(0f) }
    var refreshing by remember { mutableStateOf(false) }
    val conn = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pull > 0f && available.y < 0f) {
                    val d = maxOf(available.y, -pull)
                    pull += d
                    return Offset(0f, d)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.Drag && available.y > 0f && !refreshing) {
                    pull = (pull + available.y * 0.5f).coerceAtMost(thr * 1.6f)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull >= thr && !refreshing) {
                    refreshing = true
                    onRefresh { refreshing = false }
                }
                pull = 0f
                return Velocity.Zero
            }
        }
    }
    val shown by animateFloatAsState(if (refreshing) thr * 0.9f else pull, spring(stiffness = Spring.StiffnessMedium), label = "pull")
    Box(Modifier.fillMaxSize().nestedScroll(conn)) {
        content()
        if (shown > 2f || refreshing) {
            Box(
                Modifier.align(Alignment.TopCenter).graphicsLayer { translationY = shown - 44.dp.toPx(); alpha = (shown / thr).coerceIn(0f, 1f) }
                    .size(36.dp).clip(CircleShape).background(scheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                // نفس الموجة بتاعة باقي التحميل: نسبة حقيقية وإنت بتسحب، وموجة ماشية وانت مستني
                WavyRing(
                    progress = if (refreshing) null else (pull / thr).coerceIn(0f, 1f),
                    modifier = Modifier.size(24.dp),
                    color = scheme.onSurface,
                    stroke = 2.dp,
                )
            }
        }
    }
}

/**
 * سبلاش الافتتاح: العلامة بتتجمّع قدامك. التلات مستويات بتيجي واحدة ورا التانية، بتهبط وبتستقر
 * في مكانها (بتعدي شوية وبعدين ترجع)، وبعدها لحظة سكون كاملة عشان العلامة تتحرأ، وبعدين الاسم
 * بيطلع والأوفرلاي بيتلاشى على الهوم من غير قفزة.
 *
 * كله ماشي على ساعة واحدة (clock) بدل مؤقتات منفصلة، فالحركة كلها بتتظبط مع بعض ومفيش سباق
 * بين الـ effects. onReveal بتتنادى مع بداية التلاشي علشان الكروت تبدأ تدخل.
 */
private const val SplashMs = 2000

/** منحنى الهبوط: يبدأ سريع، يبطّأ، يعدي الهدف بحوالي ٢٪، وبعدين يستقر. */
private val MarkLand = CubicBezierEasing(0.22f, 0.68f, 0.24f, 1.14f)

/** تقدم مستوى واحد في التجميع عند لحظة c من الساعة (٠ لـ ١). */
private fun splashPlane(c: Float, i: Int): Float {
    val u = ((c - (0.03f + 0.055f * i)) / 0.30f).coerceIn(0f, 1f)
    return MarkLand.transform(u)
}

@Composable
fun SplashOverlay(onReveal: () -> Unit, onDone: () -> Unit) {
    val clock = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        clock.animateTo(1f, tween(SplashMs, easing = LinearEasing))
        onDone()
    }
    LaunchedEffect(Unit) {
        delay(1720)
        onReveal()
    }
    val c = clock.value
    val planes = listOf(splashPlane(c, 0), splashPlane(c, 1), splashPlane(c, 2))
    val nameA = ((c - 0.45f) / 0.15f).coerceIn(0f, 1f)
    val overlayA = 1f - ((c - 0.86f) / 0.14f).coerceIn(0f, 1f)
    // بيلقط اللمس كله طول ما هو ظاهر، فمفيش دوسة بتوصل للشاشة اللي تحته
    val swallow = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxSize().alpha(overlayA).background(Color.Black)
            .clickable(interactionSource = swallow, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GtMarkAssemble(96.dp, planes)
            Spacer(Modifier.height(22.dp))
            Text(
                "Tend",
                Modifier.alpha(nameA),
                style = MaterialTheme.typography.titleLarge,
                color = MarkTone.mid,
            )
        }
    }
}
