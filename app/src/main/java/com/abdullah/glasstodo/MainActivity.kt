package com.abdullah.glasstodo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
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
    companion object {
        /** الودجت بيبعت الإجراء ده لما يتدوس +، والتطبيق بيفتح الكومبوزر بنفسه. */
        const val ACTION_COMPOSE = "com.abdullah.glasstodo.COMPOSE"
    }

    /** آخر طلب كومبوزر جاي من الودجت، والتودج بيقراه ويصفّره. */
    private val composeRequest = androidx.compose.runtime.mutableStateOf(false)

    /** طلب فتح شاشة معيّنة جاي من إشعار (شاشة التحديثات حاليًا). */
    private val openRequest = androidx.compose.runtime.mutableStateOf<String?>(null)

    /** نص جاي من تطبيق تاني عن طريق المشاركة، بيتحط في الكومبوزر زي ما هو. */
    private val sharedText = androidx.compose.runtime.mutableStateOf<String?>(null)

    private fun takeShare(i: android.content.Intent?) {
        if (i?.action != android.content.Intent.ACTION_SEND) return
        if (i.type?.startsWith("text/") != true) return
        val t = i.getStringExtra(android.content.Intent.EXTRA_TEXT)?.trim().orEmpty()
        android.util.Log.i("GlassTodoShare", "incoming share len=" + t.length + " action=" + i.action)
        if (t.isNotEmpty()) {
            sharedText.value = t
            composeRequest.value = true
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_COMPOSE) composeRequest.value = true
        intent.getStringExtra(Updater.EXTRA_OPEN)?.let { openRequest.value = it }
        takeShare(intent)
    }

    /**
     * اللغة بتتقرا قبل ما الشاشة تتبني، فالموارد بتتحمّل باللغة المختارة والاتجاه
     * بيتحول RTL لوحدها مع اللغة. الافتراضي إنجليزي زي ما كان.
     */
    override fun attachBaseContext(newBase: android.content.Context) {
        val lang = LocalePrefs.language(newBase)
        val cfg = android.content.res.Configuration(newBase.resources.configuration)
        cfg.setLocale(java.util.Locale(lang))
        // من غير السطر ده الموارد بتبقى عربي والاتجاه بيفضل شمال-يمين،
        // فالأسبوع بيتقلب والنصوص تتحاذى على الشمال
        cfg.setLayoutDirection(java.util.Locale(lang))
        // أي formatter بياخد Locale.getDefault() بيتحرك مع اللغة، فالتواريخ وأسماء الأيام تتبع الواجهة
        java.util.Locale.setDefault(java.util.Locale(lang))
        super.attachBaseContext(newBase.createConfigurationContext(cfg))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        takeShare(intent)
        intent?.getStringExtra(Updater.EXTRA_OPEN)?.let { openRequest.value = it }
        if (intent?.action == ACTION_COMPOSE) {
            composeRequest.value = true
            android.util.Log.i("GlassTodoWidget", "compose requested from the widget")
        }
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
        var name by remember { mutableStateOf(ctx.getSharedPreferences("profile_prefs", 0).getString("name", "Abdullah")!!) }
        var tab by remember { mutableIntStateOf(0) }
        // أول ما يتثبت التطبيق: يوزر وباسورد بس. أي تثبيت قديم عنده توكن بالفعل بيدخل على طول.
        var signedIn by remember { mutableStateOf(TodoRepository.isConfigured(ctx)) }
        var composer by remember { mutableStateOf(false) }
        // النص المشترك بيتنقل هنا وبنسيب الـ intent ورانا، علشان ما يرجعش لوحده تاني
        var prefill by remember { mutableStateOf("") }
        // طلب الكومبوزر من الودجت: بيفتح الشيت على الرئيسية
        LaunchedEffect(composeRequest.value) {
            if (composeRequest.value) {
                prefill = sharedText.value.orEmpty()
                sharedText.value = null
                tab = 0
                composer = true
                composeRequest.value = false
            }
        }
        var detail by remember { mutableStateOf<String?>(null) }
        var focusId by remember { mutableStateOf<String?>(null) }
        var reviewAsk by remember { mutableStateOf(false) }
        var startDayAsk by remember { mutableStateOf(false) }
        var focusAsk by remember { mutableStateOf<String?>(null) }
        // شاشة إثبات التصحيح البصري: بتتفتح بالـ intent بس، مش جزء من التطبيق
        var opticsAsk by remember { mutableStateOf(false) }
        // صفحة الإعدادات المفتوحة: كل عنصر في عمود الترس بيفتح صفحته، -1 يعني مفيش
        var settingsPage by remember { mutableIntStateOf(-1) }
        // الترس بقة في قائمة الزرار: من هنا بتطلع خياراته في عمود لفوق
        var gearOpen by remember { mutableStateOf(false) }
        // العمود بيفضل مركّب لحد ما حركة القفل تخلص، وإلا كان بيختفي في لحظة القفل
        var gearMounted by remember { mutableStateOf(false) }
        // الدوس على إشعار التحديث بيفتح لوحة التحديثات على طول (لوحة 3 في البروفايل)
        LaunchedEffect(openRequest.value) {
            if (openRequest.value == "review") {
                tab = 0
                reviewAsk = true
                openRequest.value = null
            }
            if (openRequest.value == "startday") {
                tab = 0
                startDayAsk = true
                openRequest.value = null
            }
            if (openRequest.value == "task") {
                tab = 0
                detail = intent?.getStringExtra("task")
                openRequest.value = null
            }
            if (openRequest.value == "focus") {
                tab = 0
                focusAsk = intent?.getStringExtra("task")
                openRequest.value = null
            }
            if (openRequest.value == "optics") {
                tab = 0
                opticsAsk = true
                openRequest.value = null
            }
            if (openRequest.value == Updater.OPEN_UPDATES) {
                tab = 3
                settingsPage = PAGE_UPDATES
                openRequest.value = null
            }
        }
        var splash by rememberSaveable { mutableStateOf(true) }
        // 0 = لسه ما بدأش، 1..4 = خطوات أول تشغيل، 5 = خلص
        var onboard by remember { mutableIntStateOf(Onboarding.step(ctx)) }
        var welcomeSeen by remember { mutableStateOf(Onboarding.welcomeSeen(ctx)) }
        var notifAsk by remember { mutableStateOf(false) }
        var fanOpen by remember { mutableStateOf(false) }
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
        val listWidth = if (expanded) 420.dp else 360.dp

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
            commit(items.map { if (it.id == t.id) it.toggled(today = today) else it })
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
        // التاريخ اتحرك لقدام = تأجيل: بنعدّه، لأن مراجعة الأسبوع بتسأل عن اللي اتأجل
        fun bumped(before: Todo, after: Todo): Todo {
            val was = before.dueDate
            val now = after.dueDate
            val later = was != null && now != null && now > was
            return if (later) after.copy(postponed = before.postponed + 1) else after
        }

        fun refresh(done: () -> Unit) = TodoRepository.sync(ctx.applicationContext) {
            items = TodoStore.load(ctx); done()
        }

        // مزامنة عند كل فتح/رجوع للتطبيق، وبعدها كل 30 ثانية طول ما التطبيق ظاهر قدامه.
        // نفس الحلقة بتجدد "النهارده" ووقت آخر مزامنة.
        // فحص تحديث صامت: مرة كل يوم، من غير أي كلام لو مفيش نت أو مفيش إصدار جديد
        LaunchedEffect(Unit) {
            // لو الـ worker نزّل تحديث في الخلفية، بنعرضه جاهز على طول
            Updater.adoptDownloaded(ctx.applicationContext)
            Updater.maybeCheck(ctx.applicationContext)
        }
        // لما تحديث يبقى جاهز: شريط واحد بس فيه زرار تثبيت
        val update = Updater.state
        LaunchedEffect(update) {
            if (update is Updater.State.Ready) {
                val r = snackbar.showSnackbar(
                    message = Str.of(R.string.update_ready, update.version),
                    actionLabel = Str.of(R.string.update_install),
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
                    // الفحص نفسه بيتظبط من جوه (مرة كل 6 ساعات)، فالحلقة بتناديه وخلاص
                    Updater.maybeCheck(ctx.applicationContext)
                    // لو الـ worker نزّل ملف بعد ما الشاشة اتفتحت، بنلمّ الحالة هنا
                    Updater.adoptDownloaded(ctx.applicationContext)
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
        // طلب التركيز من الـ intent: بنستنى المهام تتحمّل بعدين بنفتح المهمة
        LaunchedEffect(focusAsk, items.size) {
            val id = focusAsk ?: return@LaunchedEffect
            if (items.any { it.id == id }) { focusId = id; focusAsk = null }
        }
        val openTask = detail?.let { id -> items.firstOrNull { it.id == id } }
        // البانل التاني بيفتح على التابلت على طول، وعلى الشاشة المتوسطة بس لما تبقى
        // فيه مهمة مفتوحة: قايمة ضيقة + بانل في نص شاشة قصيرة = الاتنين مقروصين
        val paneOpen = expanded || openTask != null

        AppTheme(theme) {
            val scheme = MaterialTheme.colorScheme
            if (!signedIn && !welcomeSeen) {
                fun openWeb() {
                    runCatching {
                        startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(TodoRepository.DEFAULT_BASE))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
                WelcomeScreen(
                    onSignIn = { Onboarding.markWelcome(ctx); welcomeSeen = true },
                    onCreateAccount = { openWeb() },
                    onWeb = { openWeb() },
                )
                return@AppTheme
            }
            if (!signedIn) {
                SignInScreen(onSignedIn = {
                    signedIn = true
                    items = TodoStore.load(ctx)
                    TodoRepository.sync(ctx.applicationContext) { items = TodoStore.load(ctx) }
                    if (Onboarding.step(ctx) == 0) {
                        Onboarding.setStep(ctx, 1)
                        onboard = 1
                        composer = true
                    }
                })
                return@AppTheme
            }
            // حالة البلور: المحتوى بيسجّل نفسه كمصدر، والقائمة بتسحب منه وتبلّيه
            val hazeState = remember { HazeState() }
            // لو الجهاز مش قادر على البلور، بنشيله ونسيب الستارة العادية
            var blurOff by remember { mutableStateOf(BlurBudget.isOff(ctx)) }
            LaunchedEffect(blurOff) { hazeState.blurEnabled = !blurOff }
            LaunchedEffect(fanOpen, gearOpen) {
                if (!(fanOpen || gearOpen) || blurOff) return@LaunchedEffect
                val stop = BlurBudget.watch { blurOff = true; BlurBudget.turnOff(ctx) }
                delay(1_600)   // ٣٠ إطار كفاية للحكم
                stop()
            }
            // ٢٤dp كانت بتخلّي اللي ورا القائمة كتلة رمادية؛ ١٤dp بتسيب الصفحة
            // معروفة وهي مش واضحة، وده اللي البلور المفروض يعمله
            val menuBlurStyle = remember { HazeStyle(tints = emptyList(), blurRadius = 14.dp, noiseFactor = 0f) }
            CompositionLocalProvider(LocalNow provides rememberNow(), LocalContentReady provides (ready || !splash)) {
            // الريل بره الـ Scaffold: على الواسع بيمسك الشمال، وعلى الموبايل مفيش ريل خالص
            Row(Modifier.fillMaxSize().hazeSource(hazeState).background(backgroundBrushFor(theme, scheme))) {
            if (wide) Box(Modifier.statusBarsPadding()) {
                TactoNavRail(
                    tab,
                    { tab = it },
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
                        // على الواسع القائمة بتبقى عمود ليه سطحه الهادي، والكانفاس اللي جنبه أفتح درجة
                        Box(
                            if (wide && paneOpen) Modifier.width(listWidth).fillMaxHeight().background(scheme.surfaceContainerLowest)
                            else if (wide) Modifier.weight(1f).fillMaxHeight().background(scheme.surfaceContainerLowest)
                            else Modifier.fillMaxSize()
                        ) {
                            when (tab) {
                                0 -> HomeTab(
                                    items, name, today, sync, now,
                                    prefill = prefill,
                                    composing = composer,
                                    onComposingClose = { composer = false; prefill = "" },
                                    onCreate = { text, emoji, tag, sched ->
                                        Haptics.confirm(view)
                                        // أول مهمة في خطوة الترحيب: بعدها بنكمّل الخطوات
                                        if (onboard == 1) {
                                            composer = false
                                            Onboarding.setStep(ctx, 2)
                                            onboard = 2
                                            if (!Onboarding.notifAsked(ctx)) notifAsk = true
                                        }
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
                                    onSetup = { settingsPage = PAGE_SYNC },
                                    onSignInAgain = { signedIn = false },
                                    onRefresh = ::refresh,
                                    onToggle = ::toggle,
                                    onDelete = ::delete,
                                    onOpen = { detail = it.id },
                                    onViewAll = { tab = 1 },
                                    openReview = reviewAsk,
                                    onReviewOpened = { reviewAsk = false },
                                    openStartDay = startDayAsk,
                                    onStartDayOpened = { startDayAsk = false },
                                )
                                1 -> AllListsTab(items, today, ::refresh, onOpen = { detail = it.id }, onToggle = ::toggle, onDelete = ::delete)
                                2 -> NotificationsTab(items, today, ::refresh)
                                else -> ProfileTab(
                                    name = name,
                                    onName = { name = it; ctx.getSharedPreferences("profile_prefs", 0).edit().putString("name", it).apply() },
                                    onSynced = { items = TodoStore.load(ctx) },
                                    onOpenPage = { settingsPage = it },
                                )
                            }
                        }

                        // ---- pane 2: the editor, wide screens only ----
                        if (wide && paneOpen) {
                            VerticalDivider(color = scheme.outlineVariant)
                            Box(Modifier.weight(1f).fillMaxHeight().background(scheme.surface)) {
                                val t = openTask
                                if (t == null) TodayCanvas(
                                    items = items,
                                    today = today,
                                    onOpen = { detail = it.id },
                                    onToggle = ::toggle,
                                )
                                else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                Box(Modifier.widthIn(max = 720.dp).fillMaxHeight()) {
                                TaskEditPanel(
                                    t,
                                    onDismiss = { detail = null },
                                    onSave = { edited -> commit(items.map { if (it.id == edited.id) bumped(it, edited) else it }) },
                                    onToggle = { toggle(t) },
                                    onDelete = { delete(t); detail = null },
                                    onFocus = { detail = null; focusId = t.id },
                                )
                                }
                                }
                            }
                        }
                    }

                    // شريط "معادها جه" — بيظهر فوق الشاشة لما وقت المهمة يوصل والتطبيق مفتوح.
                    // على الواسع بيفضل جوه عمود القائمة، مش فوق الكانفاس بتاع المحرر.
                    Box(
                        if (wide && paneOpen) Modifier.align(Alignment.TopStart).width(listWidth).padding(horizontal = 12.dp, vertical = 8.dp)
                        else Modifier.align(Alignment.TopCenter).padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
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

            // البلور خلف القائمة: بيتاخد من المحتوى الحقيقي اللي وراها، وبيطلع ويختفي
            // مع القائمة نفسها. الدوسة عليه بتقفل القائمة زي الستارة القديمة بالظبط.
            val menuBlur by animateFloatAsState(
                if (fanOpen || gearOpen) 1f else 0f,
                tween(if (fanOpen || gearOpen) 180 else 220),
                label = "menuBlur",
            )
            if (menuBlur > 0.01f) {
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer { alpha = menuBlur }
                        .then(
                            if (blurOff) Modifier.background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f))
                            else Modifier.hazeEffect(state = hazeState, style = menuBlurStyle)
                        )
                        .tapScale {
                            android.util.Log.i("GearFan", "scrim tapped fanOpen=$fanOpen gearOpen=$gearOpen")
                            fanOpen = false
                            gearOpen = false
                        },
                )
            }

            // على الموبايل: القائمة الدائرية في نص الشاشة تحت
            // مرجع JellyFab: الزرار في الركن اليمين تحت الفعلي (مش End، اللي بيتقلب في العربي)
            LaunchedEffect(gearOpen, fanOpen) {
                android.util.Log.i("GearFan", "state fanOpen=$fanOpen gearOpen=$gearOpen mounted=$gearMounted")
            }
            LaunchedEffect(gearOpen) {
                if (gearOpen) gearMounted = true
                else {
                    delay(360)   // مدة حركة القفل: ٤ عناصر × ١٢ms + سبرينج
                    gearMounted = false
                }
            }

            if (!wide) Box(Modifier.fillMaxSize(), contentAlignment = BottomRightFixed) {
              // قوس الإعدادات بياخد الشاشة كلها ويحسب نقطته من الترس نفسه جوه قائمة
              // الزرار، فمفيش صندوق صغير بيقص العناصر ولا محاذاة بتزحزحه.
              if (gearMounted) {
                SettingsFan(
                  open = gearOpen,
                  onToggle = { gearOpen = it },
                  onPanel = { p -> settingsPage = p; gearOpen = false },
                  triggerVisible = false,
                )
              }
              // الزرار ما بيتحركش من مكانه وهو بيفتح: العناصر هي اللي بتطلع منه
              // في قوس لفوق وشمال، وده اللي بيخلي القائمة تبان خارجة من زرار مش دايرة حواليه
              // العنقود كله لازم يبقى جوه الشاشة: مكان الزرار بيتحسب من مقاس الشاشة
              // نفسه، مش من محاذاة على الحرف + بادينج. الزرار بيقعد ٦٠dp من اليمين
              // و٦٠dp من تحت (نفس مكانه القديم)، والعنقود بيتمد لفوق وشمال من نقطته،
              // فأقصى حرف يمين فيه = حرف الزرار نفسه، وبيفضل ليه ٢٤dp عن حرف الشاشة.
              BoxWithConstraints(Modifier.fillMaxSize()) {
                // بنحسب من النافذة نفسها مش من الأب: الأب ممكن يطلع أوسع من الشاشة
                // (الصف اللي جواه عمود تاني)، وساعتها الزرار بيتحسب برّه الشاشة.
                val cfg = androidx.compose.ui.platform.LocalConfiguration.current
                // العرض من النافذة: الأب ممكن يطلع أوسع من الشاشة في لحظة تغيير المقاس.
                // الطول من الأب: screenHeightDp بيستثني شرايط النظام والتطبيق بيرسم
                // تحتهم (edge-to-edge)، فلو حسبنا منها الزرار بيطلع فوق مكانه.
                val winW = minOf(maxWidth.value, cfg.screenWidthDp.toFloat())
                val winH = maxHeight.value
                val triggerX = winW.dp - Dims.fabMargin - Dims.fab / 2f
                val triggerY = winH.dp - Dims.fabMargin - Dims.fab / 2f
                android.util.Log.i(
                    "GearFan",
                    "anchor parent=${maxWidth.value}x${maxHeight.value} window=${cfg.screenWidthDp}x${cfg.screenHeightDp} " +
                        "trigger=(${triggerX.value},${triggerY.value}) " +
                        "cluster=(${triggerX.value - FAB_TRIGGER_X},${triggerY.value - FAB_TRIGGER_Y}) " +
                        "size=${FAB_CLUSTER_W}x${FAB_CLUSTER_H} rightEdge=${triggerX.value - FAB_TRIGGER_X + FAB_CLUSTER_W}"
                )
                AbsoluteAt(
                    xDp = (triggerX - FAB_TRIGGER_X.dp).value,
                    yDp = (triggerY - FAB_TRIGGER_Y.dp).value,
                ) {
                RadialFab(
                    tab = tab,
                    openCount = items.count { !it.done && it.dueDate == today.toString() },
                    open = fanOpen,
                    onToggle = { fanOpen = it },
                    onTab = { t -> tab = t },
                    onAdd = { tab = 0; composer = true },
                    onGear = {
                        android.util.Log.i("GearFan", "onGear tapped")
                        fanOpen = false
                        gearOpen = true
                    },
                )
                }
              }
            }

            // صفحة الإعدادات: فوق كل حاجة، بعنوانها وسهم رجوع، وزرار الرجوع في النظام كمان
            if (settingsPage >= 0) {
                BackHandler { settingsPage = -1 }
                SettingsPage(
                    page = settingsPage,
                    theme = theme,
                    onTheme = { theme = it; TodoStore.setTheme(ctx, it); refreshWidget() },
                    opacity = opacity,
                    onOpacity = { opacity = it; TodoStore.setOpacity(ctx, it) },
                    onOpacityFinished = { refreshWidget() },
                    onSynced = { items = TodoStore.load(ctx) },
                    onBack = { settingsPage = -1 },
                )
            }

            // خطوات أول تشغيل: كل خطوة على الشاشة الحقيقية، وفيها تخطي ظاهر
            if (!wide) {
              Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                when (onboard) {
                    2 -> Box(Modifier.padding(24.dp)) {
                        OnboardTip(
                            index = 1,
                            title = "The week strip",
                            body = "Tap a day to see that day's tasks. Today stays selected unless you move it.",
                            nextLabel = "Next",
                            onNext = { Onboarding.setStep(ctx, 3); onboard = 3 },
                            onSkip = { Onboarding.setStep(ctx, Onboarding.DONE); onboard = Onboarding.DONE },
                        )
                    }
                    3 -> Box(Modifier.padding(24.dp)) {
                        OnboardTip(
                            index = 2,
                            title = "Categories",
                            body = "Group tasks by what they belong to. One tap filters the list; the chip stays until you clear it.",
                            nextLabel = "Next",
                            onNext = { Onboarding.setStep(ctx, 4); onboard = 4 },
                            onSkip = { Onboarding.setStep(ctx, Onboarding.DONE); onboard = Onboarding.DONE },
                        )
                    }
                    4 -> Box(Modifier.padding(24.dp)) {
                        WidgetOfferCard(
                            onAdd = {
                                Onboarding.requestWidget(ctx)
                                Onboarding.setStep(ctx, Onboarding.DONE); onboard = Onboarding.DONE
                            },
                            onNotNow = { Onboarding.setStep(ctx, Onboarding.DONE); onboard = Onboarding.DONE },
                            onSkip = { Onboarding.setStep(ctx, Onboarding.DONE); onboard = Onboarding.DONE },
                        )
                    }
                }
                if (notifAsk && onboard == Onboarding.DONE) {
                    Box(Modifier.padding(24.dp)) {
                        NotificationAskCard(
                            onEnable = {
                                Onboarding.markNotifAsked(ctx); notifAsk = false
                                if (Build.VERSION.SDK_INT >= 33) {
                                    runCatching {
                                        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 41)
                                    }
                                }
                            },
                            onNotNow = { Onboarding.markNotifAsked(ctx); notifAsk = false },
                        )
                    }
                }
              }
            }

            if (splash) SplashOverlay(onReveal = { ready = true }, onDone = { splash = false })

            // على الموبايل بس: الشيت من تحت. على الواسع البانل اليمين هو المحرر.
            if (!wide) {
                openTask?.let { t ->
                    TaskEditSheet(
                        t,
                        onDismiss = { detail = null },
                        onSave = { edited -> commit(items.map { if (it.id == edited.id) bumped(it, edited) else it }) },
                        onToggle = { toggle(t) },
                        onDelete = { delete(t); detail = null },
                        onFocus = { detail = null; focusId = t.id },
                    )
                }
            }

            if (opticsAsk) {
                OpticsProof(onClose = { opticsAsk = false })
            }

            items.firstOrNull { it.id == focusId }?.let { ft ->
                FocusScreen(
                    ft,
                    onClose = { focusId = null },
                    onDone = {
                        FocusClock.clear(ctx, ft.id)
                        focusId = null
                        commit(items.map { if (it.id == ft.id) it.copy(done = true) else it })
                    },
                )
            }
        }
    }
}
