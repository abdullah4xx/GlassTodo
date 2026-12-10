package com.abdullah.glasstodo

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val BottomClear = 150.dp // الشريط السفلي + الـ FAB، علشان آخر عنصر يظهر كامل

/* ================= HOME ================= */

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeTab(
    items: List<Todo>,
    name: String,
    today: LocalDate,
    sync: SyncStatus,
    now: Long,
    onRetry: () -> Unit,
    onSetup: () -> Unit,
    onRefresh: (done: () -> Unit) -> Unit,
    onToggle: (Todo) -> Unit,
    onDelete: (Todo) -> Unit,
    onOpen: (Todo) -> Unit,
    onViewAll: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var selected by remember(today) { mutableStateOf(today) }
    var tag by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val collapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 1) 1f
            else (listState.firstVisibleItemScrollOffset / 200f).coerceIn(0f, 1f)
        }
    }

    val hour = java.time.LocalTime.now().hour
    val greet = when { hour < 12 -> "Good Morning"; hour < 17 -> "Good Afternoon"; else -> "Good Evening" }
    val dayItems = items.filter { it.day(today) == selected && (tag.isEmpty() || it.tag == tag) }
        .filter { query.isBlank() || it.text.contains(query, ignoreCase = true) }
    val total = items.count { it.day(today) == selected }
    val done = items.count { it.day(today) == selected && it.done }

    RefreshBox(onRefresh) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = BottomClear),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(name, 40.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    TText("$greet $name!", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1)
                    TText("Let's plan your day", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
                IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                    Icon(Icons.Outlined.Search, "Search", tint = scheme.onSurface)
                }
            }
        }
        item { SyncBar(sync, now, onRetry, onSetup) }
        if (searching) {
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { TText("Search tasks", color = scheme.outline) },
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            // العنوان بيكبر ويصغر مع السكرول، فالمساحة بتفضل للمهام
            val size = (40f - 16f * collapse).sp
            Text(
                "Simplify\nYour Task ✏️",
                Modifier.padding(top = (16f - 10f * collapse).dp, bottom = (12f - 6f * collapse).dp),
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = size,
                    lineHeight = (size.value * 1.15f).sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = (-0.2f + 0.1f * collapse).sp,
                ),
                color = scheme.onSurface.copy(alpha = 1f - 0.25f * collapse),
            )
        }
        item { WeekStrip(today, selected) { selected = it } }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("My Task", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp), color = scheme.onSurface)
                Text("View all", Modifier.tapScale(onViewAll), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
        }
        item { TagChips(tag, { tag = it }) }
        if (dayItems.isEmpty()) {
            item { EmptyState() }
        } else {
            itemsIndexed(dayItems, key = { _, t -> t.id }) { i, t ->
                // يمين = خلصت، شمال = اتمسحت (مع تراجع)
                val st = rememberSwipeToDismissBoxState(
                    confirmValueChange = { v ->
                        when (v) {
                            SwipeToDismissBoxValue.StartToEnd -> { onToggle(t); false }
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
                            SwipeToDismissBoxValue.StartToEnd -> Color(0xFF2E7D32)
                            SwipeToDismissBoxValue.EndToStart -> Color(0xFFC62828)
                            else -> Color.Transparent
                        }
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(bg).padding(horizontal = 22.dp)) {
                            if (dir == SwipeToDismissBoxValue.StartToEnd)
                                Icon(Icons.Outlined.Check, "Complete", Modifier.align(Alignment.CenterStart), tint = Color.White)
                            if (dir == SwipeToDismissBoxValue.EndToStart)
                                Icon(Icons.Outlined.Delete, "Delete", Modifier.align(Alignment.CenterEnd), tint = Color.White)
                        }
                    },
                    modifier = Modifier.animateItemPlacement().staggerIn(t.id, i),
                ) { TaskCard(t, onClick = { onOpen(t) }) }
            }
        }
        item {
            Text("Progress", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp), color = scheme.onSurface)
        }
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainerLow).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Donut(if (total == 0) 0f else done.toFloat() / total)
                Column {
                    Text("$done of $total tasks done", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                    val left = total - done
                    Text(
                        if (total == 0) "Nothing planned for this day" else if (left == 0) "All done, nice work" else "Keep going, $left left",
                        style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    }
}

@Composable
fun EmptyState() {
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
        Text("Nothing here yet", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        Spacer(Modifier.height(6.dp))
        Text(
            "Add a task and it shows up here\nand on your widget.",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.outline,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            lineHeight = 18.sp,
        )
    }
}

@Composable
fun Avatar(name: String, size: androidx.compose.ui.unit.Dp) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(size).clip(CircleShape).background(scheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        val l = name.trim().take(1).uppercase().ifEmpty { "A" }
        Text(l, style = MaterialTheme.typography.titleMedium.forText(l).copy(fontSize = (size.value * 0.4f).sp), color = scheme.onSurface)
    }
}

/* ================= ALL LISTS ================= */

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AllListsTab(
    items: List<Todo>,
    today: LocalDate,
    onRefresh: (done: () -> Unit) -> Unit,
    onOpen: (Todo) -> Unit,
    onToggle: (Todo) -> Unit,
    onDelete: (Todo) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var seg by remember { mutableIntStateOf(0) }
    var tag by remember { mutableStateOf("") }
    val shown = items.filter { (if (seg == 0) !it.done else it.done) && (tag.isEmpty() || it.tag == tag) }
    val todayList = shown.filter { it.day(today) <= today }
    val weekList = shown.filter { it.day(today) > today && it.day(today) <= today.plusDays(7) }
    val later = shown.filter { it.day(today) > today.plusDays(7) }

    RefreshBox(onRefresh) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = BottomClear),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Text("All Lists", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface) }
        item { Segmented(listOf("Ongoing", "Completed"), seg) { seg = it } }
        item { TagChips(tag, { tag = it }) }
        if (shown.isEmpty()) item { EmptyState() }

        fun section(title: String, list: List<Todo>) {
            if (list.isEmpty()) return
            item(key = "h-$title") { Text(title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface) }
            itemsIndexed(list, key = { _, t -> t.id }) { idx, t ->
                val state = rememberSwipeToDismissBoxState(
                    confirmValueChange = { v ->
                        when (v) {
                            SwipeToDismissBoxValue.StartToEnd -> { onToggle(t); false }
                            SwipeToDismissBoxValue.EndToStart -> { onDelete(t); true }
                            else -> false
                        }
                    }
                )
                SwipeToDismissBox(
                    state = state,
                    backgroundContent = {
                        val dir = state.dismissDirection
                        val bg = when (dir) {
                            SwipeToDismissBoxValue.StartToEnd -> Color(0xFF2E7D32)
                            SwipeToDismissBoxValue.EndToStart -> Color(0xFFC62828)
                            else -> Color.Transparent
                        }
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(bg).padding(horizontal = 22.dp)) {
                            if (dir == SwipeToDismissBoxValue.StartToEnd)
                                Icon(Icons.Outlined.Check, "Complete", Modifier.align(Alignment.CenterStart), tint = Color.White)
                            if (dir == SwipeToDismissBoxValue.EndToStart)
                                Icon(Icons.Outlined.Delete, "Delete", Modifier.align(Alignment.CenterEnd), tint = Color.White)
                        }
                    },
                    modifier = Modifier.animateItemPlacement().staggerIn(t.id, idx),
                ) { TaskCard(t, onClick = { onOpen(t) }, showEdit = true) }
            }
        }
        section("Today", todayList)
        section("This Week", weekList)
        section("Later", later)
    }
    }
}

/* ================= NOTIFICATIONS (derived feed, no push reminders) ================= */

private data class Note(val emoji: String, val title: String, val sub: String, val time: String, val unread: Boolean, val week: Boolean)

@Composable
fun NotificationsTab(items: List<Todo>, today: LocalDate, onRefresh: (done: () -> Unit) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var seg by remember { mutableIntStateOf(0) }
    val zone = ZoneId.systemDefault()
    val hm = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    val dow = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

    val notes = buildList {
        items.forEach { t ->
            val d = t.day(today)
            val sub = Tags.label(t.tag).ifEmpty { t.text }
            when {
                t.done -> {
                    val at = Instant.ofEpochMilli(t.updatedAt).atZone(zone)
                    if (at.toLocalDate() == today) add(Note("✅", "Completed: ${t.text}", sub, at.format(hm), false, false))
                }
                d < today -> add(Note("🙁", "Oops! You missed your due date", t.text, d.format(dow), true, true))
                d == today && t.dueDate != null -> add(Note("🔔", "Due today: ${t.text}", sub, "Today", true, false))
                d > today && d <= today.plusDays(7) -> add(Note("🕐", "Coming up: ${t.text}", sub, d.format(dow), true, true))
                else -> {}
            }
        }
    }.filter { seg == 0 || it.unread }

    RefreshBox(onRefresh) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = BottomClear),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Text("Notifications", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface) }
        item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Segmented(listOf("All", "Unread"), seg) { seg = it } } }
        if (notes.isEmpty()) {
            item { Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.Notifications, null, Modifier.size(40.dp), tint = scheme.outline)
                Spacer(Modifier.height(8.dp))
                Text("You're all caught up", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            } }
        }
        fun group(title: String, list: List<Note>) {
            if (list.isEmpty()) return
            item(key = "n-$title") { Text(title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface) }
            items(list) { n ->
                Row(
                    Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (n.unread) scheme.surfaceContainerHigh else scheme.surfaceContainerLow).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(n.emoji, fontSize = 26.sp)
                    Column(Modifier.weight(1f)) {
                        TText(n.title, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1)
                        TText(n.sub, style = MaterialTheme.typography.labelSmall, color = scheme.outline, maxLines = 1)
                    }
                    Text(n.time, style = MaterialTheme.typography.labelSmall.forText("0"), color = scheme.outline)
                }
            }
        }
        group("Today", notes.filter { !it.week })
        group("This Week", notes.filter { it.week })
    }
    }
}

/* ================= PROFILE ================= */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileTab(
    name: String,
    onName: (String) -> Unit,
    theme: ThemeType,
    onTheme: (ThemeType) -> Unit,
    icon: IconStyle,
    onIcon: (IconStyle) -> Unit,
    opacity: Int?,
    onOpacity: (Int?) -> Unit,
    onOpacityFinished: () -> Unit,
    onSynced: () -> Unit,
    onNotesIcon: () -> Unit,
    initialOpen: Int = -1,
) {
    val scheme = MaterialTheme.colorScheme
    var open by remember(initialOpen) { mutableIntStateOf(initialOpen) }
    var editName by remember { mutableStateOf(false) }

    @Composable
    fun Panel(idx: Int, icon: ImageVector, title: String, body: @Composable ColumnScope.() -> Unit) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainerLow)) {
            Row(
                Modifier.fillMaxWidth().tapScale { open = if (open == idx) -1 else idx }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(icon, null, tint = scheme.onSurfaceVariant)
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
                Icon(Icons.Outlined.ChevronRight, null, tint = scheme.outline)
            }
            if (open == idx) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = body)
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = BottomClear),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Profile", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface) }
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(name, 96.dp)
                Spacer(Modifier.height(12.dp))
                TText(name, style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp), color = scheme.onSurface)
                Text("@abdullah4xx", style = MaterialTheme.typography.labelSmall, color = scheme.outline)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Edit Profile",
                    Modifier.clip(RoundedCornerShape(50)).border(1.dp, scheme.outline, RoundedCornerShape(50)).tapScale { editName = true }.padding(horizontal = 18.dp, vertical = 7.dp),
                    style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                )
            }
        }
        item { Text("Customize", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface) }
        item {
            Panel(0, Icons.Outlined.Brush, "Appearance") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeType.entries.forEach { t ->
                        val on = t == theme
                        Text(
                            t.label,
                            Modifier.clip(RoundedCornerShape(50)).background(if (on) scheme.surfaceContainerHigh else Color.Transparent)
                                .border(1.dp, if (on) Color.Transparent else scheme.outlineVariant, RoundedCornerShape(50))
                                .tapScale { onTheme(t) }.semantics { selected = on }.padding(horizontal = 14.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelLarge, color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        item { Panel(1, Icons.Outlined.Sync, "Sync & Account") { SyncSettings(onSynced = onSynced) } }
        item {
            Panel(2, Icons.Outlined.Notifications, "Widget & App Icon") {
                Text("App icon", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconStyle.entries.forEach { st ->
                        val on = st == icon
                        Box(
                            Modifier.size(68.dp).clip(RoundedCornerShape(18.dp))
                                .border(2.dp, if (on) scheme.onSurface else scheme.outlineVariant, RoundedCornerShape(18.dp))
                                .tapScale { onIcon(st) }.semantics { contentDescription = st.label; selected = on },
                            contentAlignment = Alignment.Center,
                        ) { Image(painterResource(st.preview), null, Modifier.size(50.dp)) }
                    }
                }
                val eff = opacity ?: paletteOf(theme).widgetOpacityPct()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Widget transparency ${100 - eff}%", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                    if (opacity != null) TextButton(onClick = { onOpacity(null); onOpacityFinished() }) { Text("Reset") }
                }
                Slider(
                    value = (100 - eff) / 100f,
                    onValueChange = { onOpacity(((1f - it) * 100).roundToInt()) },
                    onValueChangeFinished = onOpacityFinished,
                    colors = SliderDefaults.colors(thumbColor = scheme.onSurface, activeTrackColor = scheme.onSurface, inactiveTrackColor = scheme.surfaceContainerHigh),
                    modifier = Modifier.semantics { contentDescription = "Widget transparency" },
                )
                OutlinedButton(onClick = onNotesIcon, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("Use Notes app icon") }
            }
        }
    }

    if (editName) {
        var v by remember { mutableStateOf(name) }
        AlertDialog(
            onDismissRequest = { editName = false },
            title = { Text("Edit Profile") },
            text = { OutlinedTextField(v, { v = it }, singleLine = true, label = { Text("Name") }) },
            confirmButton = { TextButton(onClick = { if (v.isNotBlank()) onName(v.trim()); editName = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editName = false }) { Text("Cancel") } },
        )
    }
}

/* ================= TASK DETAIL ================= */

@Composable
fun TaskDetailDialog(t: Todo, onDismiss: () -> Unit, onSaveText: (String) -> Unit, onToggle: () -> Unit, onDelete: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var text by remember(t.id) { mutableStateOf(t.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = scheme.surfaceContainerLow,
        title = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t.emoji.ifBlank { "📝" }, fontSize = 26.sp); Text("Task")
        } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), textStyle = MaterialTheme.typography.bodyLarge.forText(text))
                val tg = Tags.label(t.tag)
                Text(listOf(t.day().pretty(), tg).filter { it.isNotEmpty() }.joinToString("  ·  "), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { onSaveText(text.trim()); onDismiss() }, enabled = text.isNotBlank() && text.trim() != t.text) { Text("Save") }
                TextButton(onClick = { onToggle(); onDismiss() }) { Text(if (t.done) "Mark undone" else "Mark done") }
            }
        },
        dismissButton = {
            TextButton(onClick = { onDelete(); onDismiss() }) { Text("Delete", color = Color(0xFFEF5350)) }
        },
    )
}


/* ================= SYNC STATUS ================= */

@Composable
fun SyncBar(st: SyncStatus, now: Long, onRetry: () -> Unit, onSetup: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val warn = Color(0xFFEF5350)
    when {
        !st.configured -> Row(
            Modifier.fillMaxWidth().tapScale(onSetup).padding(horizontal = 2.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Sync is off", style = MaterialTheme.typography.labelSmall, color = scheme.outline)
            Text("·", style = MaterialTheme.typography.labelSmall, color = scheme.outline)
            Text("Set up", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
        st.error != null -> Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(scheme.surfaceContainerHigh).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("Sync failed", style = MaterialTheme.typography.titleSmall, color = warn)
                Text(st.error + if (st.lastOk > 0) "  ·  last synced ${ago(st.lastOk, now)}" else "", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
            Text("Retry", Modifier.clip(RoundedCornerShape(50)).background(scheme.secondaryContainer).tapScale(onRetry).padding(horizontal = 14.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge, color = scheme.onSecondaryContainer)
        }
        else -> Text(
            if (st.syncing) "Syncing…" else if (st.lastOk > 0) "Synced ${ago(st.lastOk, now)}" else "Not synced yet",
            Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelSmall, color = scheme.outline,
        )
    }
}

fun ago(t: Long, now: Long): String {
    val m = ((now - t) / 60_000).coerceAtLeast(0)
    return when {
        m < 1 -> "just now"
        m < 60 -> "$m min ago"
        else -> Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
    }
}
