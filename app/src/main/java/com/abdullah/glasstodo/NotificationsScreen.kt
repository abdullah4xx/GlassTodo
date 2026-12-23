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
import androidx.compose.material.icons.outlined.Schedule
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

private data class Note(val icon: androidx.compose.ui.graphics.vector.ImageVector, val title: String, val sub: String, val time: String, val unread: Boolean, val week: Boolean)

@Composable
fun NotificationsTab(items: List<Todo>, today: LocalDate, onRefresh: (done: () -> Unit) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var seg by remember { mutableIntStateOf(0) }
    val res = androidx.compose.ui.platform.LocalContext.current.resources
    val zone = ZoneId.systemDefault()
    val hm = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    val dow = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())

    val notes = buildList {
        items.forEach { t ->
            val d = t.day(today)
            val sub = Tags.label(t.tag).ifEmpty { t.text }
            when {
                t.done -> {
                    val at = Instant.ofEpochMilli(t.updatedAt).atZone(zone)
                    if (at.toLocalDate() == today) add(Note(Icons.Outlined.Check, res.getString(R.string.notif_completed, t.text), sub, at.format(hm), false, false))
                }
                d < today -> add(Note(Icons.Outlined.Schedule, res.getString(R.string.notif_missed), t.text, d.format(dow), true, true))
                d == today && t.dueDate != null -> add(Note(Icons.Outlined.Notifications, res.getString(R.string.notif_due_today, t.text), sub, res.getString(R.string.lists_today), true, false))
                d > today && d <= today.plusDays(7) -> add(Note(Icons.Outlined.Schedule, res.getString(R.string.notif_coming_up, t.text), sub, d.format(dow), true, true))
                else -> {}
            }
        }
    }.filter { seg == 0 || it.unread }

    RefreshBox(onRefresh) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = Space.bottomClear),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Text(stringResource(R.string.notif_title), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface) }
        item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Segmented(listOf(stringResource(R.string.notif_all), stringResource(R.string.notif_unread)), seg) { seg = it } } }
        if (notes.isEmpty()) {
            item { Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.Notifications, null, Modifier.size(40.dp), tint = scheme.outline)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.notif_caught_up), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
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
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(scheme.surfaceContainerLow), contentAlignment = Alignment.Center) {
                        Icon(n.icon, null, Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
                    }
                    Column(Modifier.weight(1f)) {
                        TText(n.title, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1)
                        TText(n.sub, style = MaterialTheme.typography.labelSmall, color = scheme.outline, maxLines = 1)
                    }
                    val shown = prettyTime(n.time) ?: n.time
                    Text(shown, style = MaterialTheme.typography.labelSmall.forText(shown), color = scheme.outline)
                }
            }
        }
        group(res.getString(R.string.lists_today), notes.filter { !it.week })
        group(res.getString(R.string.lists_this_week), notes.filter { it.week })
    }
    }
}

/* ================= PROFILE ================= */

