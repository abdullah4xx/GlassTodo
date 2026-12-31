package com.abdullah.glasstodo

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.ShoppingBasket
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/* ---------- helpers ---------- */

object Tags {
    /** التصنيفات الحالية: اللي جاية من صفحته على الويب، ومفيش أي احتياطي. */
    fun current(): List<Category> = Categories.items

    /** اسم التصنيف لو موجود عنده؛ المهمة من غير تصنيف مالهاش شيبس خالص. */
    fun label(tag: String): String =
        Categories.items.firstOrNull { it.id == tag }?.name ?: ""

    /**
     * الأيقونة بقت مفتاح من الويب مش إيموجي: briefcase, cart, person, book, home,
     * heart, star, flag. أي مفتاح تاني بيرجع للسلة، زي الويب بالظبط.
     */
    fun icon(tag: String): ImageVector? {
        // مهمة من غير تصنيف مالهاش أيقونة خالص: نقطة هادية، مش سلة
        if (tag.isBlank()) return null
        val cat = Categories.items.firstOrNull { it.id == tag } ?: return null
        val key = cat.icon.lowercase().trim()
        return when (key) {
            "briefcase", "work" -> Icons.Outlined.Work
            "cart" -> Icons.Outlined.ShoppingCart
            "person" -> Icons.Outlined.Person
            "book" -> Icons.Outlined.MenuBook
            "home" -> Icons.Outlined.Home
            "heart" -> Icons.Outlined.FavoriteBorder
            "star" -> Icons.Outlined.StarBorder
            "flag" -> Icons.Outlined.Flag
            "bag", "shopping" -> Icons.Outlined.ShoppingBag
            "basket", "groceries" -> Icons.Outlined.ShoppingBasket
            else -> Icons.Outlined.ShoppingBasket
        }
    }
}

private val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

fun parseDate(s: String?): LocalDate? = s?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

/** المهمة من غير تاريخ بتظهر في يوم النهاردة. */
fun Todo.day(today: LocalDate = LocalDate.now()): LocalDate = parseDate(dueDate) ?: today

fun LocalDate.pretty(): String = format(dateFmt)

fun weekOf(today: LocalDate): List<LocalDate> {
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return List(7) { monday.plusDays(it.toLong()) }
}

@Composable
fun TText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
) = Text(
    text = text,
    modifier = modifier,
    color = color,
    style = style.forText(text),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    textDecoration = textDecoration,
    textAlign = textAlign,
)

/* ---------- GlassTodo mark ---------- */

/**
 * العلامة اللي اتوافق عليها: تلات مستويات مقصوصة في مربع ١٠٠x١٠٠.
 * الأرقام متولّدة من صورة العلامة، فمتحرّكهاش بإيدك.
 * الترتيب في الرسم: الأغمق الأول وبعده الأفتح، عشان أي تراكب بينهم ميبانش كخط أسود.
 */
internal object GtMarkPaths {
    val light: List<FloatArray> = listOf(
        floatArrayOf(
            77.4f, 53.3f, 93.5f, 63.5f, 95.3f, 63.7f, 95.7f, 64.8f, 63.3f, 99.3f, 61.5f, 100f, 60.3f, 98.2f,
            48f, 89.4f, 38.5f, 82.7f, 37.1f, 82.6f, 3.9f, 99.5f, 25.7f, 67.3f, 28f, 67.7f, 42.3f, 63.2f,
            56.1f, 73.1f, 77.4f, 53.3f,
        ),
        floatArrayOf(
            95.2f, -0.1f, 96f, 0.5f, 96f, 35.2f, 89.2f, 41.9f, 76.2f, 21.1f, 95.2f, -0.1f,
        ),
    )
    val mid: List<FloatArray> = listOf(
        floatArrayOf(
            71.6f, 17.5f, 71.4f, 20.2f, 62.8f, 37.1f, 32.4f, 41.5f, 30.3f, 40.7f, 71.6f, 17.5f,
        ),
        floatArrayOf(
            76f, 21.1f, 89.3f, 41.9f, 86.7f, 44.6f, 75.5f, 22.9f, 76f, 21.1f,
        ),
        floatArrayOf(
            33.9f, 57.1f, 42.3f, 63.2f, 26.4f, 67.7f, 25.9f, 67.3f, 33.9f, 57.1f,
        ),
        floatArrayOf(
            37.6f, 82.4f, 39.3f, 83.8f, 46.5f, 99.8f, 4.3f, 99.6f, 37.6f, 82.4f,
        ),
    )
    val dark: List<FloatArray> = listOf(
        floatArrayOf(
            72.3f, 17f, 75.8f, 21.4f, 75.7f, 22.9f, 95.4f, 63.7f, 93.5f, 63.6f, 77.8f, 53.5f, 74.8f, 53.5f,
            46.8f, 58.2f, 41f, 61.8f, 33.9f, 57.3f, 25.5f, 67.4f, 27.9f, 42f, 30.3f, 40.6f, 32.4f, 41.4f,
            62.8f, 37f, 72.3f, 17f,
        ),
        floatArrayOf(
            39.3f, 83.8f, 59f, 97.1f, 61.4f, 99.8f, 46.8f, 100f, 39.3f, 85.4f, 39.3f, 83.8f,
        ),
    )
}

private val MarkWhite = Color(0xFFFFFFFF)
private val MarkGrey = Color(0xFFCACACA)
private val MarkSlate = Color(0xFF8A8A8A)

private fun DrawScope.markLayer(
    polys: List<FloatArray>,
    tone: Color,
    k: Float,
    dx: Float,
    dy: Float,
    alpha: Float,
) {
    if (alpha <= 0.004f) return
    val path = Path()
    for (p in polys) {
        path.moveTo(p[0] * k + dx, p[1] * k + dy)
        var i = 2
        while (i + 1 < p.size) {
            path.lineTo(p[i] * k + dx, p[i + 1] * k + dy)
            i += 2
        }
        path.close()
    }
    drawPath(path, tone, alpha = alpha)
}

@Composable
fun GtMark(s: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(s)) {
        val k = size.width / 100f
        markLayer(GtMarkPaths.dark, MarkSlate, k, 0f, 0f, 1f)
        markLayer(GtMarkPaths.mid, MarkGrey, k, 0f, 0f, 1f)
        markLayer(GtMarkPaths.light, MarkWhite, k, 0f, 0f, 1f)
    }
}

/**
 * نفس العلامة بس بتتجمّع: كل مستوى بيوصل من ناحية لوحده ويهبط في مكانه.
 * p = تقدم كل مستوى (٠ لسه برّه، ١ مستقر). السبرينج بيعدي ١ شوية،
 * فالمستوى بيستقر في مكانه بدل ما ينط ويقف.
 */
private val MarkEntry = listOf(
    floatArrayOf(0.26f, 0.02f),    // dark
    floatArrayOf(-0.24f, -0.18f),  // mid
    floatArrayOf(0.12f, 0.22f),    // light
)

@Composable
fun GtMarkAssemble(s: Dp, p: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier.size(s)) {
        val w = size.width
        val k = w / 100f
        val tones = listOf(MarkSlate, MarkGrey, MarkWhite)
        val layers = listOf(GtMarkPaths.dark, GtMarkPaths.mid, GtMarkPaths.light)
        for (i in 0..2) {
            val t = p.getOrElse(i) { 1f }
            val out = 1f - t
            markLayer(
                layers[i], tones[i], k,
                MarkEntry[i][0] * w * out, MarkEntry[i][1] * w * out,
                (t * 4f).coerceIn(0f, 1f),
            )
        }
    }
}

/* ---------- donut ---------- */

@Composable
fun Donut(p: Float, dia: Dp = 72.dp) {
    val scheme = MaterialTheme.colorScheme
    // الرينج بيتحرك لرقمه الجديد بسبرينج ناعم بدل ما ينط
    val a by animateFloatAsState(
        p.coerceIn(0f, 1f),
        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "ring",
    )
    Box(Modifier.size(dia), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 6.dp.toPx()
            val d = Size(size.width - sw, size.height - sw)
            val tl = Offset(sw / 2, sw / 2)
            drawArc(scheme.surfaceContainerHigh, 0f, 360f, false, tl, d, style = Stroke(sw))
            if (a > 0f) drawArc(scheme.secondary, -90f, 360f * a, false, tl, d, style = Stroke(sw, cap = StrokeCap.Round))
        }
        Text("${(a * 100).toInt()}%", style = MaterialTheme.typography.labelLarge.forText("0"), color = scheme.onSurface)
    }
}

/* ---------- week strip ---------- */

@Composable
fun WeekStrip(today: LocalDate, selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        weekOf(today).forEach { d ->
            val on = d == selected
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (on) scheme.surfaceContainerHigh else Color.Transparent)
                    .tapScale { onSelect(d) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall.forText("a"),
                    color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
                )
                Text(
                    "%02d".format(d.dayOfMonth),
                    style = MaterialTheme.typography.titleLarge.forText("0").copy(
                        fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Light,
                        fontSize = 22.sp,
                    ),
                    color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/* ---------- category chips ---------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagChips(selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    // التصنيفات المتزامنة من صفحة الويب؛ ولو زادت عن سطرها بتنزل سطر تاني
    // بدل ما تتقطع من الطرف
    val cats = run {
        val live = Tags.current()
        if (live.isEmpty()) Categories.load(ctx) else live
    }
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        cats.forEach { c ->
            val tag = c.id
            val label = c.name
            val on = tag == selected
            // الاختيار بييجي بسبرينج خفيف: الخلفية بتدخل والكبسولة بتكبر شوية وترجع
            val bg by animateColorAsState(if (on) scheme.surfaceContainerHigh else Color.Transparent, tween(160), label = "chipbg")
            val pop by animateFloatAsState(if (on) 1.05f else 1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium), label = "chippop")
            Row(
                Modifier
                    .graphicsLayer { scaleX = pop; scaleY = pop }
                    .clip(RoundedCornerShape(50))
                    .background(bg)
                    .tapScale { onSelect(if (on) "" else tag) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Tags.icon(tag)?.let { Icon(it, null, Modifier.size(15.dp), tint = if (on) scheme.onSurface else scheme.onSurfaceVariant) }
                Text(label, style = MaterialTheme.typography.labelMedium.forText(label), color = if (on) scheme.onSurface else scheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/* ---------- task card ---------- */

@Composable
fun TaskCard(
    t: Todo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showEdit: Boolean = false,
    dissolving: Boolean = false,
    onDissolveDone: () -> Unit = {},
    onCheck: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val seed = remember(t.id) { t.id.hashCode() }
    val dustP = rememberDustProgress(dissolving, onDissolveDone)
    val cell = with(LocalDensity.current) { 2.2.dp.toPx() }
    Box(
        modifier
            .fillMaxWidth()
            .height(84.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceContainerLow)
            .dust(dustP, seed, scheme.onSurfaceVariant, cell)
            .tapScale(onClick)
            .padding(12.dp)
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(13.dp)).background(scheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                val ic = Tags.icon(t.tag)
                if (ic != null) Icon(ic, null, Modifier.size(22.dp), tint = scheme.onSurfaceVariant)
                else Box(Modifier.size(10.dp).clip(CircleShape).background(scheme.outline))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                TText(
                    t.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = animateColorAsState(if (t.done) scheme.outline else scheme.onSurface, tween(220), label = "c").value,
                    maxLines = 1,
                    textDecoration = if (t.done) TextDecoration.LineThrough else null,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // كل جزء في Text لوحده بدل سطر واحد مخلوط: العربي والإنجليزي
                    // والأرقام مبيتخانقوش على الترتيب، والـ Row بيتقلب لوحده في RTL
                    val meta = buildList {
                        add(t.day().pretty())
                        t.spanEnd()?.let { add("→ " + it.pretty()) }
                        prettyTime(t.time)?.let { add(it) }
                        t.durationText()?.let { add(it) }
                        if (!t.repeat.isNullOrBlank()) add(Repeat.label(LocalContext.current, t.repeat))
                    }.joinToString("  ·  ")
                    TText(meta, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = scheme.outline, maxLines = 1)
                    PriorityChip(t.priority)
                    val target = t.dueMillis()
                    if (target != null) {
                        val now = LocalNow.current
                        val late = isOverdue(target, now)
                        Text(
                            countdownText(target, now),
                            style = MaterialTheme.typography.labelSmall.forText("0").tabular(),
                            color = if (late) GtColors.overdue else scheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (onCheck != null) CheckRing(t.done, onCheck)
            else if (showEdit) {
                Text("Edit", style = MaterialTheme.typography.labelMedium.forText("a"), color = scheme.outline)
            }
        }
    }
}

/** دايرة صغيرة على يمين الكارت: دوسة واحدة بتعلّم المهمة خلصت، والكارت بيتحوّل لغبار. */
@Composable
fun CheckRing(done: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        // الدايرة بتتكبّر ٢٪: دايرة بنفس قُطر مربع بتتقري أصغر، والتصحيح ده بيرجّعها
        Modifier.size(Dims.checkRing * Optics.ROUND_VS_SQUARE).clip(CircleShape)
            .border(1.5.dp, if (done) scheme.secondary else scheme.outline, CircleShape)
            .tapScale(onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (done) Icon(Icons.Outlined.Check, "Done", Modifier.size(16.dp).opticalLift(), tint = scheme.secondary)
    }
}

/* ---------- segmented toggle ---------- */

@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.clip(RoundedCornerShape(50)).background(scheme.surfaceContainerLow).padding(3.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Text(
                o,
                Modifier.clip(RoundedCornerShape(50)).background(if (on) scheme.surfaceContainerHigh else Color.Transparent)
                    .tapScale { onSelect(i) }.padding(horizontal = 18.dp, vertical = 7.dp),
                style = MaterialTheme.typography.labelMedium.forText(o),
                color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
            )
        }
    }
}

/* ---------- bottom bar with centre FAB ---------- */

@Composable
fun TactoBottomBar(tab: Int, onTab: (Int) -> Unit, onAdd: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxWidth().height(111.dp + nav)) {
        Surface(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(86.dp + nav),
            color = scheme.surfaceContainer,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        ) {
            // مؤشر بيتزحلق بين التابات بدل ما ينور ويطفي
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val fr = when (tab) { 0 -> 0.5f; 1 -> 1.5f; 2 -> 2.65f; else -> 3.8f } / 4.3f
            val ind by animateFloatAsState(if (rtl) 1f - fr else fr, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), label = "navind")
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val w = maxWidth
                Box(
                    Modifier
                        .offset(x = w * ind - 9.dp, y = 0.dp)
                        .padding(top = 40.dp)
                        .size(width = 18.dp, height = 3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(scheme.onSurface.copy(alpha = 0.85f)),
                )
            }
            Row(Modifier.padding(top = 14.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.Top) {
                @Composable
                fun RowScope.slot(i: Int, icon: ImageVector, label: String) {
                    val on = tab == i
                    Column(
                        Modifier.weight(1f).tapScale { onTab(i) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(icon, null, Modifier.size(24.dp), tint = if (on) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.45f))
                        Spacer(Modifier.height(4.dp))
                        Text(label, style = MaterialTheme.typography.labelSmall.forText("a"), maxLines = 1, softWrap = false,
                            color = if (on) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.45f))
                    }
                }
                slot(0, Icons.Outlined.Home, "Home")
                slot(1, Icons.AutoMirrored.Outlined.List, "All lists")
                Spacer(Modifier.weight(1.3f))
                slot(2, Icons.Outlined.Notifications, "Notification")
                slot(3, Icons.Outlined.Person, "Profile")
            }
        }
        Box(
            Modifier.align(Alignment.TopCenter).size(72.dp).background(scheme.background, CircleShape).padding(7.dp)
                .clip(CircleShape).background(scheme.secondaryContainer).tapScale(onAdd),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Add, stringResource(R.string.fab_new_task), Modifier.size(26.dp), tint = scheme.onSecondaryContainer) }
    }
}

/* ---------- navigation rail for tablets and landscape ---------- */

/**
 * على التابلت والوضع الأفقي الريل بيبقى هو العمود الفقري للواجهة:
 * علامة التطبيق فوق، زرار الإضافة الكبير، وبعده الأربع أبواب بأسمائها.
 * مش الـ NavigationRail الجاهز: ده بياخد ٧٢dp وأيقونات صغيرة وخط ١٢،
 * وبيبان كأنه سكافولد، والتابلت محتاج عمود ليه شخصية ومساحة تنفّس.
 */
@Composable
fun TactoNavRail(tab: Int, onTab: (Int) -> Unit, onAdd: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.width(108.dp).fillMaxHeight()
            .background(scheme.surfaceContainerLow)
            .padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // علامة التطبيق: نفس علامة شاشة الترحيب
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(scheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Check, null, Modifier.size(20.dp), tint = scheme.onSurface) }

        Spacer(Modifier.height(22.dp))

        // زرار الإضافة: أهم فعل في التطبيق، فبياخد أوضح لون
        Box(
            Modifier.size(58.dp).clip(RoundedCornerShape(19.dp)).background(scheme.primary).tapScale(onAdd),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Add, stringResource(R.string.fab_new_task), Modifier.size(26.dp), tint = scheme.onPrimary) }

        Spacer(Modifier.height(26.dp))

        @Composable
        fun item(i: Int, icon: ImageVector, label: String) {
            val on = tab == i
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (on) scheme.secondaryContainer else Color.Transparent)
                    .tapScale { onTab(i) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(icon, null, Modifier.size(22.dp), tint = if (on) scheme.onSecondaryContainer else scheme.onSurfaceVariant)
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall.forText("a"),
                    color = if (on) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }

        item(0, Icons.Outlined.Home, stringResource(R.string.fab_home))
        item(1, Icons.AutoMirrored.Outlined.List, stringResource(R.string.fab_lists))
        item(2, Icons.Outlined.Notifications, stringResource(R.string.fab_alerts))
        item(3, Icons.Outlined.Person, stringResource(R.string.fab_profile))
    }
}
