package com.abdullah.glasstodo

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * تعديل شامل للمهمة: الاسم، الإيموجي، التصنيف، الجدولة (يوم / كل يوم / عدد أيام / أيام محددة)،
 * الوقت، المدة، وكمان تعليمها خلصت أو مسحها.
 *
 * على الموبايل بيطلع كشيت من تحت، وعلى التابلت/العرضي بيبقى بانل جنب القايمة
 * (نفس المحتوى بالظبط، [TaskEditPanel]).
 */
private val DATE_FMT = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditSheet(
    t: Todo,
    onDismiss: () -> Unit,
    onSave: (Todo) -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onFocus: () -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        TaskEditPanel(t, onDismiss, onSave, onToggle, onDelete, inSheet = true, onFocus = onFocus)
    }
}

/** البانل نفسه: بيستخدم جوه الشيت على الموبايل، وكمحتوى البانل اليمين على الشاشات الواسعة. */
@Composable
fun TaskEditPanel(
    t: Todo,
    onDismiss: () -> Unit,
    onSave: (Todo) -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    inSheet: Boolean = false,
    onFocus: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    var text by remember(t.id) { mutableStateOf(t.text) }
    var tag by remember(t.id) { mutableStateOf(t.tag) }
    var schedule by remember(t.id) { mutableStateOf(t.toSchedule()) }
    var priority by remember(t.id) { mutableStateOf(Priority.clean(t.priority)) }

    fun save() {
        if (text.isBlank()) return
        onSave(t.withSchedule(schedule).copy(text = text.trim(), tag = tag, priority = priority))
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .then(if (inSheet) Modifier.imePadding().navigationBarsPadding() else Modifier.imePadding())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TText(
                stringResource(R.string.edit_title),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                color = scheme.onSurface,
            )
            if (!inSheet) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.edit_close), Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextField(
                value = text,
                onValueChange = { text = it },
                textStyle = MaterialTheme.typography.bodyLarge.forText(text),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = scheme.surfaceContainerHigh,
                    unfocusedContainerColor = scheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.weight(1f),
            )
        }

        SectionLabel(stringResource(R.string.edit_category))
        TagChips(tag, { tag = it })

        SectionLabel(stringResource(R.string.edit_priority))
        PriorityPicker(priority, onChange = { priority = it })

        ScheduleEditor(schedule) { schedule = it }

        SectionLabel(stringResource(R.string.calendar_title))
        CalendarStrip(
            date = runCatching { java.time.LocalDate.parse(t.dueDate ?: java.time.LocalDate.now().toString()) }
                .getOrDefault(java.time.LocalDate.now()),
            taskId = t.id,
            onLink = { uid -> CalendarFeed.setLink(ctx, t.id, uid) },
        )

        if (!t.repeat.isNullOrBlank()) {
            SectionLabel(stringResource(R.string.streak_title))
            StreakGrid(t, java.time.LocalDate.now())
            TText(
                stringResource(R.string.streak_days, Streak.current(t, java.time.LocalDate.now())),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TText(
                stringResource(
                    R.string.edit_created,
                    Instant.ofEpochMilli(if (t.createdAt == 0L) t.updatedAt else t.createdAt)
                        .atZone(ZoneId.systemDefault()).format(DATE_FMT)
                ),
                style = MaterialTheme.typography.labelSmall, color = scheme.outline,
            )
            TText(
                if (t.done) stringResource(R.string.edit_done) else stringResource(R.string.edit_not_done),
                style = MaterialTheme.typography.labelSmall,
                color = if (t.done) scheme.onSurfaceVariant else scheme.outline,
                textDecoration = if (t.done) TextDecoration.LineThrough else null,
            )
        }

        OutlinedButton(
            onClick = { onFocus() },
            Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(16.dp),
        ) { Text(stringResource(R.string.focus_title)) }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { onToggle(); onDismiss() },
                Modifier.weight(1f).heightIn(min = 52.dp), shape = RoundedCornerShape(16.dp),
            ) { Text(if (t.done) stringResource(R.string.edit_mark_undone) else stringResource(R.string.edit_mark_done)) }
            OutlinedButton(
                onClick = { onDelete(); onDismiss() },
                Modifier.weight(1f).heightIn(min = 52.dp), shape = RoundedCornerShape(16.dp),
            ) { Text(stringResource(R.string.edit_delete), color = GtColors.overdue) }
        }

        Button(
            onClick = { save() },
            enabled = text.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.onSurface),
        ) { Text(stringResource(R.string.edit_save)) }

        Spacer(Modifier.height(10.dp))
    }
}

/** اللي بيبان في البانل اليمين على الشاشات الواسعة لما مفيش مهمة مفتوحة. */
@Composable
fun EmptyDetailPane() {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.widthIn(max = 360.dp),
        ) {
            Box(
                Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(scheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Check, null, Modifier.size(28.dp), tint = scheme.onSurfaceVariant) }
            TText(
                stringResource(R.string.edit_nothing_selected),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
            )
            TText(
                stringResource(R.string.edit_tap_hint),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.outline,
            )
        }
    }
}
