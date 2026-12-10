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
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = Space.bottomClear),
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


@Composable
fun SyncBar(st: SyncStatus, now: Long, onRetry: () -> Unit, onSetup: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val warn = GtColors.overdue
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

