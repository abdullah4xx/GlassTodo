package com.abdullah.glasstodo

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    @Composable
    fun TodoScreen() {
        val ctx = LocalContext.current
        var items by remember { mutableStateOf(TodoStore.load(ctx)) }
        var theme by remember { mutableStateOf(TodoStore.theme(ctx)) }
        var opacity by remember { mutableStateOf(TodoStore.opacity(ctx)) }
        var icon by remember { mutableStateOf(IconSwitcher.current(ctx)) }
        var name by remember { mutableStateOf(ctx.getSharedPreferences("profile_prefs", 0).getString("name", "Abdullah")!!) }
        var tab by remember { mutableIntStateOf(0) }
        // أول ما يتثبت التطبيق: يوزر وباسورد بس. أي تثبيت قديم عنده توكن بالفعل بيدخل على طول.
        var signedIn by remember { mutableStateOf(TodoRepository.isConfigured(ctx)) }
        var composer by remember { mutableStateOf(false) }
        var detail by remember { mutableStateOf<String?>(null) }
        var profileOpen by remember { mutableIntStateOf(-1) }
        var splash by rememberSaveable { mutableStateOf(true) }
        var ready by rememberSaveable { mutableStateOf(false) }
        var today by remember { mutableStateOf(LocalDate.now()) }
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        var quietDue by remember { mutableStateOf(setOf<String>()) }
        val view = LocalView.current
        val sync = TodoRepository.status
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()

        // التخطيط بيتغيّر حسب حجم الشباك (Material 3 window size class)، مش رقم ثابت
        val widthClass = calculateWindowSizeClass(this@MainActivity).widthSizeClass
        val wide = widthClass != WindowWidthSizeClass.Compact
        val expanded = widthClass == WindowWidthSizeClass.Expanded
        // القايمة ليها سقف عرض، والبانل اليمين بياخد الباقي
        val listWidth = if (expanded) 480.dp else 380.dp

        fun refreshWidget() = TodoWidgetProvider.refresh(ctx.applicationContext)
        fun syncNow() = TodoRepository.sync(ctx.applicationContext) { items = TodoStore.load(ctx) }

        fun commit(list: List<Todo>) {
            items = list
            TodoStore.save(ctx, list)
            refreshWidget()
            // أي تعديل ممكن يغيّر أقرب معاد، فالتنبيه بيتظبط من جديد
            Reminders.schedule(ctx.applicationContext)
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
        // فحص تحديث صامت: مرة كل يوم، من غير أي كلام لو مفيش نت أو مفيش إصدار جديد
        LaunchedEffect(Unit) { Updater.maybeCheck(ctx.applicationContext) }
        // لما تحديث يبقى جاهز: شريط واحد بس فيه زرار تثبيت
        val update = Updater.state
        LaunchedEffect(update) {
            if (update is Updater.State.Ready) {
                val r = snackbar.showSnackbar(
                    message = "تحديث v${update.version} جاهز",
                    actionLabel = "تثبيت",
                    duration = SnackbarDuration.Long,
                )
                if (r == SnackbarResult.ActionPerformed) Updater.install(ctx.applicationContext, update.version)
            }
        }
        LaunchedEffect(Unit) {
            TodoRepository.loadStatus(ctx)
            Reminders.schedule(ctx.applicationContext)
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

        // إشعار المهمة محتاج إذن من أندرويد 13، وبنسأله مرة واحدة أول ما التطبيق يفتح
        val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
        LaunchedEffect(Unit) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        // المهمة اللي معادها جه دلوقتي (آخر 6 ساعات) ولسه معمول عليها حاجة
        val dueNow = items.firstOrNull { t ->
            !t.done && t.time != null && t.occursOn(today, today) &&
                (t.dueAt(today) ?: Long.MAX_VALUE) <= now &&
                now - (t.dueAt(today) ?: 0L) < 6 * 3_600_000L &&
                t.id !in quietDue
        }
        val openTask = detail?.let { id -> items.firstOrNull { it.id == id } }

        AppTheme(theme) {
            val scheme = MaterialTheme.colorScheme
            if (!signedIn) {
                SignInScreen(onSignedIn = {
                    signedIn = true
                    items = TodoStore.load(ctx)
                    TodoRepository.sync(ctx.applicationContext) { items = TodoStore.load(ctx) }
                })
                return@AppTheme
            }
            CompositionLocalProvider(LocalNow provides rememberNow(), LocalContentReady provides (ready || !splash)) {
            // الريل بره الـ Scaffold: على الواسع بيمسك الشمال، وعلى الموبايل مفيش ريل خالص
            Row(Modifier.fillMaxSize().background(backgroundBrushFor(theme, scheme))) {
            if (wide) Box(Modifier.statusBarsPadding()) {
                TactoNavRail(
                    tab,
                    { tab = it; if (it != 3) profileOpen = -1 },
                    { tab = 0; composer = true },
                )
            }
            Scaffold(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbar) },
                // مفيش شريط تحت خلاص: التنقل بقى من القائمة الدائرية حوالين زرار الإضافة
                bottomBar = {},
            ) { _ ->
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    Row(Modifier.fillMaxSize()) {
                        // ---- pane 1: the list ----
                        Box(if (wide) Modifier.width(listWidth).fillMaxHeight() else Modifier.fillMaxSize()) {
                            when (tab) {
                                0 -> HomeTab(
                                    items, name, today, sync, now,
                                    composing = composer,
                                    onComposingClose = { composer = false },
                                    onCreate = { text, emoji, tag, sched ->
                                        Haptics.confirm(view)
                                        commit(
                                            listOf(
                                                Todo(
                                                    UUID.randomUUID().toString(), text, false,
                                                    dueDate = sched.date.toString(), tag = tag, emoji = emoji,
                                                    time = sched.time, durationMin = sched.durationMin,
                                                    allDay = sched.allDay,
                                                    endDate = sched.endDate?.toString(),
                                                    repeat = sched.repeat?.ifBlank { null },
                                                )
                                            ) + items
                                        )
                                    },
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

                        // ---- pane 2: the editor, wide screens only ----
                        if (wide) {
                            VerticalDivider(color = scheme.outlineVariant)
                            Box(Modifier.weight(1f).fillMaxHeight()) {
                                val t = openTask
                                if (t == null) EmptyDetailPane()
                                else TaskEditPanel(
                                    t,
                                    onDismiss = { detail = null },
                                    onSave = { edited -> commit(items.map { if (it.id == edited.id) edited else it }) },
                                    onToggle = { toggle(t) },
                                    onDelete = { delete(t); detail = null },
                                )
                            }
                        }
                    }

                    // شريط "معادها جه" — بيظهر فوق الشاشة لما وقت المهمة يوصل والتطبيق مفتوح
                    Box(Modifier.align(Alignment.TopCenter).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        DueBanner(
                            dueNow,
                            onDone = { t -> commit(items.map { if (it.id == t.id) it.copy(done = true) else it }) },
                            onDismiss = { t -> quietDue = quietDue + t.id },
                            onOpen = { t -> detail = t.id },
                        )
                    }
                }
            }
            }
            }

            // على الموبايل: القائمة الدائرية في نص الشاشة تحت
            if (!wide) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
              Box(Modifier.padding(bottom = 24.dp)) {
                RadialFab(
                    tab = tab,
                    openCount = items.count { !it.done && it.dueDate == today.toString() },
                    onTab = { t -> tab = t; if (t != 3) profileOpen = -1 },
                    onAdd = { tab = 0; composer = true },
                )
              }
            }

            if (splash) SplashOverlay(onReveal = { ready = true }, onDone = { splash = false })

            // على الموبايل بس: الشيت من تحت. على الواسع البانل اليمين هو المحرر.
            if (!wide) {
                openTask?.let { t ->
                    TaskEditSheet(
                        t,
                        onDismiss = { detail = null },
                        onSave = { edited -> commit(items.map { if (it.id == edited.id) edited else it }) },
                        onToggle = { toggle(t) },
                        onDelete = { delete(t); detail = null },
                    )
                }
            }
        }
    }
}
