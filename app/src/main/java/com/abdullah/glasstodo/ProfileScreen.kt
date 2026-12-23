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
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import android.content.Context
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileTab(
    name: String,
    onName: (String) -> Unit,
    theme: ThemeType,
    onTheme: (ThemeType) -> Unit,
    opacity: Int?,
    onOpacity: (Int?) -> Unit,
    onOpacityFinished: () -> Unit,
    onSynced: () -> Unit,
    initialOpen: Int = -1,
) {
    val scheme = MaterialTheme.colorScheme
    var open by remember(initialOpen) { mutableIntStateOf(initialOpen) }
    var editName by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // صورة البروفايل بتتختار من معرض الجهاز وبتتخزن جوه التطبيق، ومش بتتبعت للمزامنة
    var avatarVersion by remember { mutableIntStateOf(0) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) { AvatarSync.set(ctx, uri); avatarVersion++ }
    }

    // بيفتح موقع المزامنة نفسه في المتصفح، من نفس الرابط المحفوظ في الإعدادات
    fun openSite() {
        val url = TodoRepository.baseUrl(ctx)
        runCatching {
            ctx.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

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
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = Space.bottomClear),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text(stringResource(R.string.profile_title), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface) }
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // الصورة وحواليها موجة وهي بترفع على السيرفر — نسبة حقيقية من البايتات
                val up = AvatarSync.upload
                val uploading = up != null && !up.done && up.error == null
                Box(contentAlignment = Alignment.Center) {
                    Avatar(name, 96.dp, avatarVersion)
                    if (uploading) {
                        WavyRing(
                            progress = up?.percent?.let { it / 100f },
                            modifier = Modifier.size(108.dp),
                            stroke = 3.dp,
                        )
                    }
                }
                if (up?.error != null) {
                    Text(up.error ?: "", style = MaterialTheme.typography.labelSmall, color = GtColors.overdue)
                }
                Spacer(Modifier.height(12.dp))
                TText(name, style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp), color = scheme.onSurface)
                // اسم المستخدم من الحساب اللي داخل بيه، مش هاندل مكتوب في الكود
                val handle = remember { TodoRepository.savedUser(ctx) }
                if (handle.isNotBlank()) {
                    Text("@$handle", style = MaterialTheme.typography.labelSmall, color = scheme.outline)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.profile_edit_name),
                        Modifier.clip(RoundedCornerShape(50)).border(1.dp, scheme.outline, RoundedCornerShape(50)).tapScale { editName = true }.padding(horizontal = 18.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                    )
                    Text(
                        if (AvatarSync.path(ctx) != null) stringResource(R.string.profile_change_photo) else stringResource(R.string.profile_add_photo),
                        Modifier.clip(RoundedCornerShape(50)).border(1.dp, scheme.outline, RoundedCornerShape(50)).tapScale {
                            picker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }.padding(horizontal = 18.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                    )
                    if (AvatarStore.path(ctx) != null) {
                        Text(
                            stringResource(R.string.profile_remove_photo),
                            Modifier.clip(RoundedCornerShape(50)).tapScale { AvatarSync.clear(ctx); avatarVersion++ }.padding(horizontal = 10.dp, vertical = 7.dp),
                            style = MaterialTheme.typography.labelMedium, color = scheme.outline,
                        )
                    }
                }
            }
        }
        // بيظهر بس لما يكون فيه كراش متسجل
        item { CrashRow() }
        item { Text(stringResource(R.string.profile_customize), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface) }
        item {
            Panel(0, Icons.Outlined.Brush, stringResource(R.string.profile_appearance)) {
                // اللغة: إنجليزي افتراضي، وعربي بيحوّل الواجهة كلها RTL
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(LocalePrefs.EN to stringResource(R.string.profile_language_english),
                           LocalePrefs.AR to stringResource(R.string.profile_language_arabic)).forEach { (code, label) ->
                        val on = LocalePrefs.language(ctx) == code
                        Text(
                            label,
                            Modifier.clip(RoundedCornerShape(50)).background(if (on) scheme.surfaceContainerHigh else Color.Transparent)
                                .border(1.dp, if (on) Color.Transparent else scheme.outlineVariant, RoundedCornerShape(50))
                                .tapScale {
                                    if (LocalePrefs.language(ctx) != code) {
                                        LocalePrefs.set(ctx, code)
                                        (ctx as? android.app.Activity)?.recreate()
                                    }
                                }.padding(horizontal = 14.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelLarge, color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
                        )
                    }
                }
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
        item { Panel(1, Icons.Outlined.Sync, stringResource(R.string.profile_sync)) { SyncSettings(onSynced = onSynced) } }
        // نفس شكل اللوحات التانية، بس بيفتح الموقع في المتصفح بدل ما يتفتح
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainerLow)
                    .tapScale { openSite() }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(Icons.Outlined.Public, null, tint = scheme.onSurfaceVariant)
                Text(stringResource(R.string.profile_open_site), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
                Icon(Icons.Outlined.OpenInNew, null, tint = scheme.outline)
            }
        }
        // الدعوات لصاحب الحساب بس، وده حكم السيرفر كمان مش إخفاء هنا وبس
        item {
            if (Invites.isOwner(ctx)) {
                Panel(5, Icons.Outlined.ConfirmationNumber, stringResource(R.string.profile_invites)) { InvitesPanel() }
            }
        }
        item { Panel(3, Icons.Outlined.SystemUpdate, stringResource(R.string.profile_updates)) { UpdateSettings() } }
        item { Panel(4, Icons.Outlined.Notifications, stringResource(R.string.profile_reminders)) { ReminderHealthPanel() } }
        item {
            Panel(2, Icons.Outlined.Notifications, stringResource(R.string.profile_widget)) {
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

/** سطر بيظهر بس لو فيه كراش متسجل، وبيفتح شير فيه الـ stack. */
@Composable
fun CrashRow() {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var has by remember { mutableStateOf(CrashLog.latest(ctx) != null) }
    if (!has) return
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainerHigh)
            .tapScale { CrashLog.share(ctx) }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(R.string.crash_title), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
            Text(stringResource(R.string.crash_hint), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
        TextButton(onClick = { CrashLog.clear(ctx); has = false }) {
            Text(stringResource(R.string.crash_dismiss), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** قسم الدعوات: كود جديد، وقائمة بالأكواد وشكلها وحالتها. */
@Composable
private fun InvitesPanel() {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var rows by remember { mutableStateOf<List<Invites.Row>>(emptyList()) }
    var fresh by remember { mutableStateOf<List<Invites.Fresh>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    fun reload() {
        Invites.list(ctx) { list, err ->
            if (err != null) failed = true else { failed = false; rows = list ?: emptyList() }
        }
    }
    LaunchedEffect(Unit) { reload() }

    fun share(text: String) {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
        runCatching {
            ctx.startActivity(android.content.Intent.createChooser(send, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    fun copy(text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("Tend invite", text))
    }

    Text(stringResource(R.string.invites_hint), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)

    // الكود الجديد بيتعرض مرة واحدة بس، فالكارت ده عايش في الذاكرة ومش بيتحفظ
    fresh.forEach { f ->
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(scheme.surfaceContainerHigh).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.invites_once), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            Text(f.code, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.invites_copy),
                    Modifier.clip(RoundedCornerShape(50)).background(scheme.secondaryContainer).tapScale { copy(f.code) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge, color = scheme.onSecondaryContainer,
                )
                Text(
                    stringResource(R.string.invites_share),
                    Modifier.clip(RoundedCornerShape(50)).border(1.dp, scheme.outline, RoundedCornerShape(50))
                        .tapScale { share(Invites.joinUrl(ctx, f.code)) }.padding(horizontal = 14.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant,
                )
            }
        }
    }

    Text(
        if (busy) stringResource(R.string.invites_working) else stringResource(R.string.invites_new),
        Modifier.clip(RoundedCornerShape(50)).background(scheme.surfaceContainerHigh)
            .tapScale {
                if (!busy) {
                    busy = true
                    Invites.create(ctx) { list, err ->
                        busy = false
                        if (err == null && list != null) { fresh = list; reload() } else failed = true
                    }
                }
            }.padding(horizontal = 16.dp, vertical = 9.dp),
        style = MaterialTheme.typography.labelLarge, color = scheme.onSurface,
    )

    if (failed) {
        Text(stringResource(R.string.invites_failed), style = MaterialTheme.typography.labelSmall, color = GtColors.overdue)
    } else if (rows.isEmpty()) {
        Text(stringResource(R.string.invites_empty), style = MaterialTheme.typography.labelSmall, color = scheme.outline)
    } else {
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(r.hint, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                    Text(inviteState(r), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
                if (r.open) {
                    Text(
                        stringResource(R.string.invites_revoke),
                        Modifier.clip(RoundedCornerShape(50)).tapScale {
                            Invites.revoke(ctx, r.id) { ok -> if (ok) reload() else failed = true }
                        }.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium, color = scheme.outline,
                    )
                }
            }
        }
    }
}

@Composable
private fun inviteState(r: Invites.Row): String = when {
    r.revokedAt != null -> stringResource(R.string.invites_revoked)
    r.uses >= r.maxUses -> stringResource(R.string.invites_used)
    r.expiresAt != null && r.expiresAt <= System.currentTimeMillis() -> stringResource(R.string.invites_expired)
    else -> stringResource(R.string.invites_unused)
}

/** لوحة التحديث: الإصدار الحالي، آخر فحص، وزرار تثبيت لما يبقى فيه إصدار جديد جاهز. */
@Composable
fun UpdateSettings() {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val state = Updater.state
    val version = remember { Updater.installedVersion(ctx) }
    val busy = state is Updater.State.Checking || state is Updater.State.Downloading
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.updater_installed, version), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        Text(
            when (state) {
                is Updater.State.Idle -> stringResource(R.string.updater_idle)
                is Updater.State.Checking -> stringResource(R.string.updater_checking)
                is Updater.State.UpToDate -> stringResource(R.string.updater_uptodate)
                is Updater.State.Downloading -> {
                    val pct = state.percent
                    if (pct != null) stringResource(R.string.updater_downloading_pct, state.version, pct)
                    else stringResource(R.string.updater_downloading, state.version)
                }
                is Updater.State.Ready -> stringResource(R.string.updater_ready, state.version)
                is Updater.State.Failed -> when (state.kind) {
                    Updater.State.Failed.Kind.NO_NETWORK -> stringResource(R.string.updater_fail_no_network)
                    Updater.State.Failed.Kind.UNREACHABLE -> stringResource(R.string.updater_fail_unreachable)
                    Updater.State.Failed.Kind.DOWNLOAD -> stringResource(R.string.updater_fail_download)
                    Updater.State.Failed.Kind.SIGNATURE -> stringResource(R.string.updater_fail_signature)
                    Updater.State.Failed.Kind.OTHER -> stringResource(R.string.updater_fail_other)
                }
            },
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurface,
        )
        if (state is Updater.State.Failed && state.detail.isNotBlank()) {
            Text(
                stringResource(R.string.updater_fail_details, state.detail),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.outline,
            )
        }
        // التحميل هو موضوع الشاشة هنا، فالحلقة هي الشكل: النسبة جوه نصها،
        // والموجة بتتحرك بعدد البايتات اللي نزلت فعلًا
        if (state is Updater.State.Downloading) {
            val d = state as Updater.State.Downloading
            val frac = d.percent
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WavyRing(
                    progress = frac?.let { it / 100f },
                    modifier = Modifier.size(54.dp),
                    color = scheme.onSurface,
                    track = scheme.surfaceContainerHigh,
                    stroke = 3.dp,
                ) {
                    Text(
                        if (frac != null) "$frac%" else "…",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurface,
                    )
                }
                Column {
                    Text(
                        if (frac != null) stringResource(R.string.updater_bytes, mb(d.doneBytes), mb(d.totalBytes)) else mb(d.doneBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                    if (frac == null) {
                        Text(
                            stringResource(R.string.updater_size_unknown),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.outline,
                        )
                    }
                }
            }

        }
        // لو الإشعارات مقفولة، مفيش إشعار تحديث هيوصل — بنقولها هنا بدل ما يفضل يستنى
        if (Updater.notificationsBlocked(ctx.applicationContext)) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(scheme.errorContainer.copy(alpha = 0.35f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.updater_notif_blocked),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurface,
                )
                Text(
                    stringResource(R.string.updater_notif_fix),
                    Modifier.clip(RoundedCornerShape(50)).tapScale { Updater.openNotificationSettings(ctx.applicationContext) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.error,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { Updater.checkNow(ctx.applicationContext) },
                enabled = !busy,
                shape = RoundedCornerShape(14.dp),
            ) { Text(if (state is Updater.State.Checking) stringResource(R.string.updater_checking_short) else stringResource(R.string.updater_check_now)) }
            if (state is Updater.State.Ready) {
                Button(onClick = { Updater.install(ctx.applicationContext, state.version) }, shape = RoundedCornerShape(14.dp)) {
                    Text(stringResource(R.string.updater_install, state.version))
                }
            }
        }
        Text(
            stringResource(R.string.updater_note),
            style = MaterialTheme.typography.labelSmall,
            color = scheme.outline,
        )
    }
}

/* ================= TASK DETAIL ================= */

/** حجم مقروء: 4.2 MB. */
private fun mb(b: Long): String {
    if (b <= 0L) return "0 MB"
    val m = b / (1024.0 * 1024.0)
    return if (m >= 10) "%.0f MB".format(m) else "%.1f MB".format(m)
}
