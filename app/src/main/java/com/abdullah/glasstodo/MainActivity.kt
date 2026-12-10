package com.abdullah.glasstodo

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import java.util.UUID
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var resumeTick by mutableIntStateOf(0)

    override fun onResume() {
        super.onResume()
        resumeTick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // لون الخلفية من الثيم المحفوظ علشان مفيش وميض أسود في الثيم الفاتح
        window.setBackgroundDrawable(ColorDrawable(colorSchemeFor(TodoStore.theme(this)).background.toArgb()))
        setContent { TodoScreen() }
    }

    @Composable
    fun TodoScreen() {
        val ctx = LocalContext.current
        var items by remember { mutableStateOf(TodoStore.load(ctx)) }
        var theme by remember { mutableStateOf(TodoStore.theme(ctx)) }
        var opacity by remember { mutableStateOf(TodoStore.opacity(ctx)) }
        var icon by remember { mutableStateOf(IconSwitcher.current(ctx)) }
        var name by remember { mutableStateOf(ctx.getSharedPreferences("profile_prefs", 0).getString("name", "Abdullah")!!) }
        var tab by remember { mutableIntStateOf(0) }
        var composer by remember { mutableStateOf(false) }
        var detail by remember { mutableStateOf<String?>(null) }
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()

        fun refreshWidget() = TodoWidgetProvider.refresh(ctx.applicationContext)
        fun syncNow() = TodoRepository.sync(ctx.applicationContext) { items = TodoStore.load(ctx) }

        fun commit(list: List<Todo>) {
            items = list
            TodoStore.save(ctx, list)
            refreshWidget()
            syncNow()
        }

        fun toggle(t: Todo) = commit(items.map { if (it.id == t.id) it.copy(done = !it.done) else it })
        fun delete(t: Todo) = commit(items.filter { it.id != t.id })

        // مزامنة أول ما التطبيق يفتح أو يرجع للواجهة
        LaunchedEffect(resumeTick) { syncNow() }

        AppTheme(theme) {
            val scheme = MaterialTheme.colorScheme
            Scaffold(
                modifier = Modifier.fillMaxSize().background(backgroundBrushFor(theme, scheme)),
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbar) },
                bottomBar = { TactoBottomBar(tab, { tab = it }, { composer = true }) },
            ) { _ ->
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    when (tab) {
                        0 -> HomeTab(items, name, onOpen = { detail = it.id }, onViewAll = { tab = 1 })
                        1 -> AllListsTab(items, onOpen = { detail = it.id }, onToggle = ::toggle, onDelete = ::delete)
                        2 -> NotificationsTab(items)
                        else -> ProfileTab(
                            name = name,
                            onName = { name = it; ctx.getSharedPreferences("profile_prefs", 0).edit().putString("name", it).apply() },
                            theme = theme,
                            onTheme = { theme = it; TodoStore.setTheme(ctx, it); refreshWidget() },
                            icon = icon,
                            onIcon = { icon = it; IconSwitcher.set(ctx, it) },
                            opacity = opacity,
                            onOpacity = { opacity = it; TodoStore.setOpacity(ctx, it) },
                            onOpacityFinished = { refreshWidget() },
                            onSynced = { items = TodoStore.load(ctx) },
                            onNotesIcon = {
                                val pkg = NotesIcon.findPackage(ctx)
                                val bmp = pkg?.let { NotesIcon.loadBitmap(ctx, it) }
                                when {
                                    bmp == null -> scope.launch { snackbar.showSnackbar("مش لاقي تطبيق النوتس") }
                                    !NotesIcon.pinShortcut(ctx, bmp) ->
                                        scope.launch { snackbar.showSnackbar("اللانشر مش بيدعم إضافة شورتكات") }
                                    else -> scope.launch { snackbar.showSnackbar("اتضافت أيقونة النوتس") }
                                }
                            },
                        )
                    }
                }
            }

            detail?.let { id ->
                items.firstOrNull { it.id == id }?.let { t ->
                    TaskDetailDialog(
                        t,
                        onDismiss = { detail = null },
                        onSaveText = { v -> commit(items.map { if (it.id == t.id) it.copy(text = v) else it }) },
                        onToggle = { toggle(t) },
                        onDelete = { delete(t) },
                    )
                }
            }

            if (composer) {
                TodoComposerSheet(
                    onDismiss = { composer = false },
                    onSave = { value, emoji, tag, due ->
                        commit(listOf(Todo(UUID.randomUUID().toString(), value, false, dueDate = due, tag = tag, emoji = emoji)) + items)
                        composer = false
                    },
                )
            }
        }
    }
}
