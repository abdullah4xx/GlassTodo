package com.abdullah.glasstodo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Note
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TodoScreen() }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun TodoScreen() {
        val ctx = LocalContext.current
        var items by remember { mutableStateOf(TodoStore.load(ctx)) }
        var theme by remember { mutableStateOf(TodoStore.theme(ctx)) }
        var opacity by remember { mutableStateOf(TodoStore.opacity(ctx)) }
        var icon by remember { mutableStateOf(IconSwitcher.current(ctx)) }
        var tab by remember { mutableIntStateOf(0) }
        var filter by remember { mutableIntStateOf(0) }
        var composer by remember { mutableStateOf(false) }
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()

        fun refreshWidget() = TodoWidgetProvider.refresh(ctx.applicationContext)

        fun commit(list: List<Todo>) {
            items = list
            TodoStore.save(ctx, list)
            refreshWidget()
        }

        AppTheme(theme) {
            val scheme = MaterialTheme.colorScheme
            val glass = theme == ThemeType.GLASS
            val today = LocalDate.now().format(DateTimeFormatter.ofPattern("EEE, d MMM"))
            val doneCount = items.count { it.done }
            val remaining = items.size - doneCount
            val visible = when (filter) {
                1 -> items.filter { !it.done }
                2 -> items.filter { it.done }
                else -> items
            }

            @Composable
            fun panel(emphasis: Boolean = false) = CardDefaults.cardColors(
                containerColor = when {
                    glass && emphasis -> scheme.surfaceContainerHigh.copy(alpha = 0.60f)
                    glass -> scheme.surfaceContainerLow.copy(alpha = 0.52f)
                    emphasis -> scheme.surfaceContainerHigh
                    else -> scheme.surfaceContainerLow
                },
            )

            Scaffold(
                modifier = Modifier.fillMaxSize().background(backgroundBrushFor(theme, scheme)),
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbar) },
                floatingActionButton = {
                    ExtendedFloatingActionButton(
                        onClick = { composer = true },
                        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        text = { Text("New task") },
                        containerColor = scheme.primaryContainer,
                        contentColor = scheme.onPrimaryContainer,
                    )
                },
                bottomBar = {
                    NavigationBar(containerColor = scheme.surfaceContainer) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = scheme.onPrimaryContainer,
                            unselectedIconColor = scheme.onSurfaceVariant,
                            selectedTextColor = scheme.onSurface,
                            unselectedTextColor = scheme.onSurfaceVariant,
                            indicatorColor = scheme.primaryContainer,
                        )
                        NavigationBarItem(
                            selected = tab == 0,
                            onClick = { tab = 0 },
                            icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                            label = { Text("Tasks") },
                            colors = navColors,
                        )
                        NavigationBarItem(
                            selected = tab == 1,
                            onClick = { tab = 1 },
                            icon = { Icon(Icons.Filled.Palette, contentDescription = null) },
                            label = { Text("Customize") },
                            colors = navColors,
                        )
                    }
                },
            ) { insets ->
                when (tab) {
                    0 -> LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(insets),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Text("Today", style = MaterialTheme.typography.displaySmall)
                                Text(
                                    "$today  ·  $remaining open",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                )
                                Card(
                                    colors = panel(emphasis = true),
                                    shape = MaterialTheme.shapes.extraLarge,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(24.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                "$remaining",
                                                style = MaterialTheme.typography.displayLarge,
                                                color = scheme.primary,
                                            )
                                            Text(
                                                if (remaining == 1) "task left" else "tasks left",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = scheme.onSurfaceVariant,
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { if (items.isEmpty()) 0f else doneCount.toFloat() / items.size },
                                            modifier = Modifier
                                                .weight(1.2f)
                                                .height(10.dp)
                                                .clip(RoundedCornerShape(5.dp)),
                                            color = scheme.primary,
                                            trackColor = scheme.surfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("All", "Active", "Done").forEachIndexed { idx, label ->
                                    FilterChip(
                                        selected = filter == idx,
                                        onClick = { filter = idx },
                                        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = scheme.primaryContainer,
                                            selectedLabelColor = scheme.onPrimaryContainer,
                                        ),
                                    )
                                }
                            }
                        }

                        if (visible.isEmpty()) {
                            item {
                                Card(
                                    colors = panel(),
                                    shape = MaterialTheme.shapes.large,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = scheme.primary,
                                            modifier = Modifier.size(44.dp),
                                        )
                                        Text(
                                            if (items.isEmpty()) "Nothing here yet" else "No tasks in this view",
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Text(
                                            "Tap “New task” to add one.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        items(visible, key = { it.id }) { todo ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (todo.done) scheme.surfaceContainerLowest else scheme.surfaceContainerLow,
                                ),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth().animateContentSize(),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = todo.done,
                                        onCheckedChange = {
                                            commit(items.map { t -> if (t.id == todo.id) t.copy(done = !t.done) else t })
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = scheme.primary,
                                            uncheckedColor = scheme.onSurfaceVariant,
                                            checkmarkColor = scheme.onPrimary,
                                        ),
                                    )
                                    Text(
                                        todo.text,
                                        modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (todo.done) scheme.onSurfaceVariant else scheme.onSurface,
                                        textDecoration = if (todo.done) TextDecoration.LineThrough else null,
                                    )
                                    IconButton(onClick = { commit(items.filter { t -> t.id != todo.id }) }) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "Delete ${todo.text}",
                                            tint = scheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    1 -> LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(insets),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Make it yours", style = MaterialTheme.typography.headlineMedium)
                                Text(
                                    "Tune the look and the widget.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }

                        item {
                            Text("Theme", style = MaterialTheme.typography.titleSmall, color = scheme.primary)
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                ThemeType.entries.chunked(2).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        row.forEach { t ->
                                            val isSelected = t == theme
                                            Card(
                                                colors = panel(emphasis = isSelected),
                                                shape = MaterialTheme.shapes.large,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(104.dp)
                                                    .clickable {
                                                        theme = t
                                                        TodoStore.setTheme(ctx, t)
                                                        refreshWidget()
                                                    }
                                                    .semantics { selected = isSelected },
                                            ) {
                                                Column(
                                                    Modifier.padding(14.dp).fillMaxSize(),
                                                    verticalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Box(
                                                        Modifier
                                                            .size(32.dp)
                                                            .clip(CircleShape)
                                                            .background(colorSchemeFor(t).primary)
                                                            .border(
                                                                if (isSelected) 2.dp else 0.dp,
                                                                scheme.onSurface,
                                                                CircleShape,
                                                            ),
                                                    )
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            t.label,
                                                            style = MaterialTheme.typography.labelLarge,
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                        if (isSelected) {
                                                            Icon(
                                                                Icons.Filled.Check,
                                                                contentDescription = null,
                                                                tint = scheme.primary,
                                                                modifier = Modifier.size(18.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Text("App icon", style = MaterialTheme.typography.titleSmall, color = scheme.primary)
                            Card(colors = panel(), shape = MaterialTheme.shapes.large) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    IconStyle.entries.forEach { st ->
                                        val isSelected = st == icon
                                        Box(
                                            modifier = Modifier
                                                .size(72.dp)
                                                .clip(RoundedCornerShape(20.dp))
                                                .border(
                                                    2.dp,
                                                    if (isSelected) scheme.primary else scheme.outlineVariant,
                                                    RoundedCornerShape(20.dp),
                                                )
                                                .clickable {
                                                    icon = st
                                                    IconSwitcher.set(ctx, st)
                                                }
                                                .semantics {
                                                    contentDescription = st.label
                                                    selected = isSelected
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Image(
                                                painterResource(st.preview),
                                                contentDescription = null,
                                                modifier = Modifier.size(52.dp),
                                            )
                                            if (isSelected) {
                                                Icon(
                                                    Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = scheme.onPrimary,
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .background(scheme.primary)
                                                        .padding(2.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Text("Widget", style = MaterialTheme.typography.titleSmall, color = scheme.primary)
                            Card(colors = panel(), shape = MaterialTheme.shapes.large) {
                                Column(Modifier.padding(16.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Transparency", style = MaterialTheme.typography.titleMedium)
                                            val effective = opacity ?: paletteOf(theme).widgetOpacityPct()
                                            Text(
                                                "${100 - effective}%",
                                                style = MaterialTheme.typography.headlineSmall,
                                                color = scheme.primary,
                                            )
                                        }
                                        if (opacity != null) {
                                            TextButton(onClick = {
                                                opacity = null
                                                TodoStore.setOpacity(ctx, null)
                                                refreshWidget()
                                            }) { Text("Reset") }
                                        }
                                    }
                                    val effective = opacity ?: paletteOf(theme).widgetOpacityPct()
                                    Slider(
                                        value = (100 - effective) / 100f,
                                        onValueChange = {
                                            val o = ((1f - it) * 100).roundToInt()
                                            opacity = o
                                            TodoStore.setOpacity(ctx, o)
                                        },
                                        onValueChangeFinished = { refreshWidget() },
                                        colors = SliderDefaults.colors(
                                            thumbColor = scheme.primary,
                                            activeTrackColor = scheme.primary,
                                            inactiveTrackColor = scheme.surfaceVariant,
                                        ),
                                        modifier = Modifier.semantics { contentDescription = "Widget transparency" },
                                    )
                                }
                            }
                        }

                        item {
                            OutlinedButton(
                                onClick = {
                                    val pkg = NotesIcon.findPackage(ctx)
                                    val bmp = pkg?.let { NotesIcon.loadBitmap(ctx, it) }
                                    when {
                                        bmp == null -> scope.launch { snackbar.showSnackbar("مش لاقي تطبيق النوتس") }
                                        !NotesIcon.pinShortcut(ctx, bmp) ->
                                            scope.launch { snackbar.showSnackbar("اللانشر مش بيدعم إضافة شورتكات") }
                                        else -> scope.launch { snackbar.showSnackbar("اتضافت أيقونة النوتس") }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                                shape = MaterialTheme.shapes.large,
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Note, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Use Notes app icon")
                            }
                        }
                    }
                }
            }

            if (composer) {
                TodoComposerSheet(
                    onDismiss = { composer = false },
                    onSave = { value ->
                        if (value.isNotEmpty()) {
                            commit(listOf(Todo(System.currentTimeMillis(), value, false)) + items)
                        }
                        composer = false
                    },
                )
            }
        }
    }
}
