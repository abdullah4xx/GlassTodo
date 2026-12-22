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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt


/* ================= HOME ================= */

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
    val res = androidx.compose.ui.platform.LocalContext.current.resources
    val scheme = MaterialTheme.colorScheme
    var seg by remember { mutableIntStateOf(0) }
    var tag by remember { mutableStateOf("") }
    val shown = items.filter { (if (seg == 0) !it.done else it.done) && (tag.isEmpty() || it.tag == tag) }
    val todayList = shown.filter { it.startDate(today) <= today }
    val weekList = shown.filter { it.startDate(today) > today && it.startDate(today) <= today.plusDays(7) }
    val later = shown.filter { it.startDate(today) > today.plusDays(7) }
    var dissolving by remember { mutableStateOf(setOf<String>()) }

    RefreshBox(onRefresh) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = Space.bottomClear),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Text(stringResource(R.string.lists_title), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface) }
        item { Segmented(listOf(stringResource(R.string.lists_ongoing), stringResource(R.string.lists_completed)), seg) { seg = it } }
        item { TagChips(tag, { tag = it }) }
        // الفلتر ممكن يكون هو اللي مفرّغ الشاشة، والكلام بيختلف وقتها
        if (shown.isEmpty()) item { EmptyState(nothingAtAll = items.isEmpty()) }

        fun section(title: String, list: List<Todo>) {
            if (list.isEmpty()) return
            item(key = "h-$title") { Text(title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface) }
            itemsIndexed(list, key = { _, t -> t.id }) { idx, t ->
                val state = rememberSwipeToDismissBoxState(
                    confirmValueChange = { v ->
                        when (v) {
                            SwipeToDismissBoxValue.StartToEnd -> { dissolving = dissolving + t.id; false }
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
                            SwipeToDismissBoxValue.StartToEnd -> GtColors.swipeDone
                            SwipeToDismissBoxValue.EndToStart -> GtColors.swipeDelete
                            else -> Color.Transparent
                        }
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(bg).padding(horizontal = 22.dp)) {
                            if (dir == SwipeToDismissBoxValue.StartToEnd)
                                Icon(Icons.Outlined.Check, stringResource(R.string.lists_complete), Modifier.align(Alignment.CenterStart), tint = Color.White)
                            if (dir == SwipeToDismissBoxValue.EndToStart)
                                Icon(Icons.Outlined.Delete, stringResource(R.string.lists_delete), Modifier.align(Alignment.CenterEnd), tint = Color.White)
                        }
                    },
                    modifier = Modifier.animateItem().staggerIn(t.id, idx),
                ) {
                    TaskCard(
                        t,
                        onClick = { onOpen(t) },
                        showEdit = true,
                        dissolving = t.id in dissolving,
                        onDissolveDone = { dissolving = dissolving - t.id; onToggle(t) },
                        onCheck = { dissolving = dissolving + t.id },
                    )
                }
            }
        }
        section(res.getString(R.string.lists_today), todayList)
        section(res.getString(R.string.lists_this_week), weekList)
        section(res.getString(R.string.lists_later), later)
    }
    }
}

/* ================= NOTIFICATIONS (derived feed, no push reminders) ================= */


