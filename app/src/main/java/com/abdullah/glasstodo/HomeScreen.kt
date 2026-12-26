package com.abdullah.glasstodo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay


/* ================= HOME ================= */

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable

fun HomeTab(
    items: List<Todo>,
    name: String,
    today: LocalDate,
    sync: SyncStatus,
    now: Long,
    composing: Boolean,
    prefill: String? = null,
    onComposingClose: () -> Unit,
    onCreate: (text: String, emoji: String, tag: String, schedule: Schedule) -> Unit,
    onRetry: () -> Unit,
    onSetup: () -> Unit,
    onSignInAgain: () -> Unit = {},
    onRefresh: (done: () -> Unit) -> Unit,
    onToggle: (Todo) -> Unit,
    onDelete: (Todo) -> Unit,
    onOpen: (Todo) -> Unit,
    onViewAll: () -> Unit,
    openReview: Boolean = false,
    onReviewOpened: () -> Unit = {},
    openStartDay: Boolean = false,
    onStartDayOpened: () -> Unit = {},
    onGear: () -> Unit = {},
    onGearBounds: (IntOffset) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    var selected by remember(today) { mutableStateOf(today) }
    var tag by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var showDone by remember { mutableStateOf(false) }
    var dissolving by remember { mutableStateOf(setOf<String>()) }
    // الخانة بتفضل مركّبة لحد ما أنيميشن القفل يخلص، وبعدها بتتشال من القايمة
    var composerMounted by remember { mutableStateOf(composing) }

    val listState = rememberLazyListState()

    LaunchedEffect(composing) {
        if (composing) {
            composerMounted = true
            listState.animateScrollToItem(0)
        } else {
            delay(220)
            composerMounted = false
        }
    }

    var startDay by remember { mutableStateOf(false) }
    var review by remember { mutableStateOf(false) }
    LaunchedEffect(openReview) { if (openReview) { review = true; onReviewOpened() } }
    LaunchedEffect(openStartDay) { if (openStartDay) { startDay = true; onStartDayOpened() } }

    // مراجعة الأسبوع: يوم الجمعة بس، وبتتفتح فوق الرئيسية
    if (review) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { review = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            WeeklyReviewScreen(items = items, today = today, onClose = { review = false })
        }
    }

    // شاشة ابدأ يومي: بتتفتح فوق الرئيسية، ومش بتغيّر مكانه فيها
    if (startDay) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { startDay = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            StartMyDayScreen(
                items = items,
                today = today,
                onClose = { startDay = false },
                onToggle = onToggle,
                onOpen = { startDay = false; onOpen(it) },
            )
        }
    }

    val hour = java.time.LocalTime.now().hour
    // الجملة كلها واحدة في الـ resources: الاسم جوه الجملة، مش حتة جنبها،
    // وعلامة التعجب اتشالت لأن العربي مش محتاجها وبتتلخبط في الـ bidi
    val greet = when (hour) {
        in 0..11 -> stringResource(R.string.greet_morning_fmt, name)
        in 12..16 -> stringResource(R.string.greet_afternoon_fmt, name)
        else -> stringResource(R.string.greet_evening_fmt, name)
    }
    val dayAll = items.filter { it.occursOn(selected, today) && (tag.isEmpty() || it.tag == tag) }
        .filter { query.isBlank() || it.text.contains(query, ignoreCase = true) }
    val dayItems = dayAll.filter { !it.done }
    val doneItems = dayAll.filter { it.done }

    RefreshBox(onRefresh) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = Space.bottomClear),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(name, 40.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    TText(greet, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1)
                    TText(stringResource(R.string.greet_sub), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
                IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                    Icon(Icons.Outlined.Search, "Search", tint = scheme.onSurface)
                }
                // الترس: منه بتطلع قائمة الإعدادات زي ما الزرار بيطلّع قائمته
                IconButton(
                    onClick = onGear,
                    modifier = Modifier.onGloballyPositioned { c ->
                        val p = c.positionInRoot()
                        onGearBounds(IntOffset(p.x.toInt(), p.y.toInt()))
                    },
                ) {
                    Icon(
                        Icons.Outlined.Settings,
                        stringResource(R.string.gear_open),
                        tint = scheme.onSurface,
                    )
                }
            }
        }
        if (composerMounted) {
            item(key = "add-field") {
                InlineAddField(
                    visible = composing,
                    initialDate = selected,
                    initialTag = tag,
                    initialText = prefill.orEmpty(),
                    onClose = onComposingClose,
                    onCreate = onCreate,
                )
            }
        }
        item { SyncBar(sync, now, onRetry, onSetup, onSignInAgain) }
        if (searching) {
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { TText(stringResource(R.string.home_search), color = scheme.outline) },
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            // سطر واحد صغير: المهام تبقى أول حاجة العين تشوفها، مش الشعار
            Text(
                stringResource(R.string.home_hero),
                Modifier.padding(top = 8.dp, bottom = 4.dp),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 24.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = (-0.2).sp,
                ),
                color = scheme.onSurface,
            )
        }
        item { WeekStrip(today, selected) { selected = it } }
        item { StartDayButton { startDay = true } }
        // تقويم جوجل للقراءة بس: أحداث اليوم المختار، تحت الأسبوع على طول
        item { CalendarStrip(date = selected) }
        if (today.dayOfWeek == java.time.DayOfWeek.FRIDAY) item { WeeklyReviewButton { review = true } }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.home_my_task), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp), color = scheme.onSurface)
                Text(stringResource(R.string.home_view_all), Modifier.tapScale(onViewAll), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
        }
        item { TagChips(tag, { tag = it }) }
        itemsIndexed(dayItems, key = { _, t -> t.id }) { i, t ->
                // يمين = خلصت (الكارت بيدوب)، شمال = اتمسحت (مع تراجع)
                val st = rememberSwipeToDismissBoxState(
                    confirmValueChange = { v ->
                        when (v) {
                            SwipeToDismissBoxValue.StartToEnd -> { dissolving = dissolving + t.id; false }
                            SwipeToDismissBoxValue.EndToStart -> { onDelete(t); false }
                            else -> false
                        }
                    }
                )
                SwipeToDismissBox(
                    state = st,
                    backgroundContent = {
                        val dir = st.dismissDirection
                        val bg = when (dir) {
                            SwipeToDismissBoxValue.StartToEnd -> GtColors.swipeDone
                            SwipeToDismissBoxValue.EndToStart -> GtColors.swipeDelete
                            else -> Color.Transparent
                        }
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(bg).padding(horizontal = 22.dp)) {
                            if (dir == SwipeToDismissBoxValue.StartToEnd)
                                Icon(Icons.Outlined.Check, "Complete", Modifier.align(Alignment.CenterStart), tint = Color.White)
                            if (dir == SwipeToDismissBoxValue.EndToStart)
                                Icon(Icons.Outlined.Delete, "Delete", Modifier.align(Alignment.CenterEnd), tint = Color.White)
                        }
                    },
                    modifier = Modifier.animateItem().staggerIn(t.id, i),
                ) {
                    TaskCard(
                        t,
                        onClick = { onOpen(t) },
                        dissolving = t.id in dissolving,
                        onDissolveDone = { dissolving = dissolving - t.id; onToggle(t) },
                        onCheck = { dissolving = dissolving + t.id },
                    )
                }
        }
        if (doneItems.isNotEmpty()) {
            item(key = "done-header") {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.home_done_count, doneItems.size),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurfaceVariant,
                    )
                    Text(
                        if (showDone) stringResource(R.string.home_hide) else stringResource(R.string.home_show),
                        Modifier.tapScale { showDone = !showDone },
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            if (showDone) {
                items(doneItems, key = { "done-" + it.id }) { t ->
                    TaskCard(t, onClick = { onOpen(t) }, onCheck = { onToggle(t) })
                }
            }
        }
    }
    }
}

/**
 * شريط "معادها جه": بيطلع من فوق بأنيميشن لما وقت المهمة يوصل، وفيه تعليم خلصت
 * أو قفل الشريط أو فتح المهمة نفسها.
 */
@Composable
fun DueBanner(
    t: Todo?,
    onDone: (Todo) -> Unit,
    onDismiss: (Todo) -> Unit,
    onOpen: (Todo) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var shown by remember { mutableStateOf<Todo?>(null) }
    LaunchedEffect(t) { if (t != null) shown = t }
    AnimatedVisibility(
        visible = t != null,
        enter = fadeIn(tween(180)) + slideInVertically(tween(240)) { -it },
        exit = fadeOut(tween(140)) + slideOutVertically(tween(200)) { -it },
    ) {
        val task = shown ?: return@AnimatedVisibility
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.surfaceContainerHigh)
                .tapScale { onOpen(task) }
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.NotificationsActive, null, Modifier.size(20.dp), tint = GtColors.overdue)
            Column(Modifier.weight(1f)) {
                TText(stringResource(R.string.home_due_now), style = MaterialTheme.typography.labelSmall, color = GtColors.overdue)
                TText(task.text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1)
            }
            Text(
                stringResource(R.string.home_done_btn),
                Modifier.clip(RoundedCornerShape(50)).background(scheme.secondaryContainer)
                    .tapScale { onDone(task) }.padding(horizontal = 12.dp, vertical = 7.dp),
                style = MaterialTheme.typography.labelLarge.forText("Done"),
                color = scheme.onSecondaryContainer,
            )
            IconButton(onClick = { onDismiss(task) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.Close, stringResource(R.string.home_dismiss), Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
            }
        }
    }
}


/**
 * حالة الفراغ. حالتين مختلفتين: مفيش مهام خالص، أو فيه مهام بس مفيش حاجة مطابقة
 * للفلتر اللي هو مختاره — والتانية ليها كلام مختلف، لأن "ضيف مهمة" مش رد عليها.
 */
@Composable
fun EmptyState(nothingAtAll: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).border(1.dp, scheme.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.outlineVariant))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(if (nothingAtAll) R.string.empty_title else R.string.empty_filter_title),
            style = MaterialTheme.typography.titleSmall,
            color = scheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(if (nothingAtAll) R.string.empty_body else R.string.empty_filter_body),
            style = MaterialTheme.typography.labelSmall,
            color = scheme.outline,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            lineHeight = 18.sp,
        )
    }
}


@Composable
fun Avatar(name: String, size: androidx.compose.ui.unit.Dp, version: Int = 0) {
    val scheme = MaterialTheme.colorScheme
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // الصورة لو موجودة، وإلا الحرف الأول زي الأول
    val photo = remember(version) { AvatarSync.path(ctx)?.let { android.graphics.BitmapFactory.decodeFile(it)?.asImageBitmap() } }
    Box(Modifier.size(size).clip(CircleShape).background(scheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        if (photo != null) {
            androidx.compose.foundation.Image(
                bitmap = photo,
                contentDescription = "Profile photo",
                modifier = Modifier.size(size).clip(CircleShape),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        } else {
            val l = name.trim().take(1).uppercase().ifEmpty { "A" }
            Text(l, style = MaterialTheme.typography.titleMedium.forText(l).copy(fontSize = (size.value * 0.4f).sp), color = scheme.onSurface)
        }
    }
}

/* ================= ALL LISTS ================= */


@Composable
fun SyncBar(st: SyncStatus, now: Long, onRetry: () -> Unit, onSetup: () -> Unit, onSignInAgain: () -> Unit = {}) {
    val scheme = MaterialTheme.colorScheme
    val warn = GtColors.overdue
    when {
        !st.configured -> Row(
            Modifier.fillMaxWidth().tapScale(onSetup).padding(horizontal = 2.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.home_sync_off), style = MaterialTheme.typography.labelSmall, color = scheme.outline)
            Text("·", style = MaterialTheme.typography.labelSmall, color = scheme.outline)
            Text(stringResource(R.string.home_sync_set_up), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
        // خطأ توكن مش "المزامنة فشلت": دي حالة دخول، وبتتقال بهدوء مش بشريط أحمر
        st.error != null && st.errorKind == "auth" -> Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(scheme.surfaceContainerLow).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(R.string.sync_err_auth),
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
            // بنعرض الفعل بس: هو اللي يدوس، إحنا مش بنمسح جلسته ولا بنعمله خروج من نفسنا
            Text(
                stringResource(R.string.sync_signin_again),
                Modifier.clip(RoundedCornerShape(50)).background(scheme.secondaryContainer)
                    .tapScale(onSignInAgain).padding(horizontal = 14.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSecondaryContainer,
            )
        }
        st.error != null -> Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(scheme.surfaceContainerHigh).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_sync_failed), style = MaterialTheme.typography.titleSmall, color = warn)
                // السبب نفسه على سطر لوحده، وبعده آخر نجاح لو فيه
                Text(syncErrorText(st), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                if (st.lastOk > 0) Text(
                    stringResource(R.string.home_last_synced, ago(st.lastOk, now)),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.outline,
                )
            }
            Text(stringResource(R.string.home_sync_retry), Modifier.clip(RoundedCornerShape(50)).background(scheme.secondaryContainer).tapScale(onRetry).padding(horizontal = 14.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge, color = scheme.onSecondaryContainer)
        }
        else -> Column(Modifier.padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (st.syncing) syncPhaseText(st) else if (st.lastOk > 0) stringResource(R.string.home_sync_ago, ago(st.lastOk, now)) else stringResource(R.string.home_sync_never),
                style = MaterialTheme.typography.labelSmall, color = scheme.outline,
            )
            // موجة بتتحرك بعدد الخطوات الحقيقية، وموجة رفيعة ماشية لما النسبة مش معروفة
            if (st.syncing) {
                WavyLine(
                    progress = st.fraction,
                    modifier = Modifier.fillMaxWidth(0.42f),
                    color = scheme.onSurfaceVariant,
                    track = scheme.surfaceContainerHigh,
                )
            }
        }
    }
}


/** نص الخطأ بلغة الواجهة، من الرمز مش من نص جاهز. */
@Composable
private fun syncErrorText(st: SyncStatus): String = when (st.errorKind) {
    "offline" -> stringResource(R.string.sync_err_offline)
    "timeout" -> stringResource(R.string.sync_err_timeout)
    "server" -> stringResource(R.string.sync_err_server)
    "url" -> stringResource(R.string.sync_err_url)
    "auth" -> stringResource(R.string.sync_err_auth)
    else -> st.error ?: stringResource(R.string.sync_err_other)
}

/** نص خطوة المزامنة الحقيقية: بيقرأ، بيرفع كام من كام، أو بيخلّص. */
@Composable
private fun syncPhaseText(st: SyncStatus): String = when (st.phase) {
    SyncStatus.Phase.Reading -> stringResource(R.string.sync_reading)
    SyncStatus.Phase.Uploading -> if (st.total > 0) stringResource(R.string.sync_uploading, st.done, st.total) else stringResource(R.string.home_sync_syncing)
    SyncStatus.Phase.Finishing -> stringResource(R.string.sync_finishing)
    SyncStatus.Phase.Idle -> stringResource(R.string.home_sync_syncing)
}

@Composable
fun ago(t: Long, now: Long): String {
    val m = ((now - t) / 60_000).coerceAtLeast(0)
    return when {
        m < 1 -> stringResource(R.string.sync_ago_now)
        m < 60 -> stringResource(R.string.sync_ago_min, m)
        else -> Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
    }
}
