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
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import java.time.LocalDate
import kotlinx.coroutines.delay
import java.util.UUID
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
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
        var profileOpen by remember { mutableIntStateOf(-1) }
        var splash by rememberSaveable { mutableStateOf(true) }
        var ready by rememberSaveable { mutableStateOf(false) }
        var today by remember { mutableStateOf(LocalDate.now()) }
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        val view = LocalView.current
        val sync = TodoRepository.status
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

        fun toggle(t: Todo) {
            if (t.done) Haptics.tick(view) else Haptics.confirm(view)
            commit(items.map { if (it.id == t.id) it.copy(done = !it.done) else it })
        }
        fun delete(t: Todo) {
            Haptics.reject(view)
            val before = items
            commit(before.filter { it.id != t.id })
            // تراجع: بيرجع القايمة زي ما كانت
            scope.launch {
                val r = snackbar.showSnackbar(
                    message = "Task deleted",
                    actionLabel = "Undo",
                    withDismissAction = false,
                    duration = SnackbarDuration.Short,
                )
                if (r == SnackbarResult.ActionPerformed) commit(before)
            }
        }
        fun refresh(done: () -> Unit) = TodoRepository.sync(ctx.applicationContext) {
            items = TodoStore.load(ctx); done()
        }

        // مزامنة عند كل فتح/رجوع للتطبيق، وبعدها كل 30 ثانية طول ما التطبيق ظاهر قدامه.
        // نفس الحلقة بتجدد "النهارده" ووقت آخر مزامنة.
        LaunchedEffect(Unit) {
            TodoRepository.loadStatus(ctx)
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    today = LocalDate.now()
                    now = System.currentTimeMillis()
                    syncNow()
                    delay(30_000)
                }
            }
        }
        LaunchedEffect(Unit) { while (true) { delay(20_000); now = System.currentTimeMillis() } }

        AppTheme(theme) {
            val scheme = MaterialTheme.colorScheme
            CompositionLocalProvider(LocalNow provides rememberNow(), LocalContentReady provides (ready || !splash)) {
            Scaffold(
                modifier = Modifier.fillMaxSize().background(backgroundBrushFor(theme, scheme)),
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbar) },
                bottomBar = { TactoBottomBar(tab, { tab = it; if (it != 3) profileOpen = -1 }, { composer = true }) },
            ) { _ ->
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    when (tab) {
                        0 -> HomeTab(
                            items, name, today, sync, now,
                            onRetry = { syncNow() },
                            onSetup = { profileOpen = 1; tab = 3 },
                            onRefresh = ::refresh,
                            onToggle = ::toggle,
                            onDelete = ::delete,
                            onOpen = { detail = it.id },
                            onViewAll = { tab = 1 },
                        )
                        1 -> AllListsTab(items, today, ::refresh, onOpen = { detail = it.id }, onToggle = ::toggle, onDelete = ::delete)
                        2 -> NotificationsTab(items, today, ::refresh)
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
                            initialOpen = profileOpen,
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

            }

            if (splash) SplashOverlay(onReveal = { ready = true }, onDone = { splash = false })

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
                    onSave = { value, emoji, tag, due, at ->
                        Haptics.confirm(view)
                        commit(listOf(Todo(UUID.randomUUID().toString(), value, false, dueDate = due, tag = tag, emoji = emoji, time = at)) + items)
                        composer = false
                    },
                )
            }
        }
    }
}
