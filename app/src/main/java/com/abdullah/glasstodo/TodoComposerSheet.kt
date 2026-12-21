package com.abdullah.glasstodo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Create-task sheet (name + emoji, category, due date). Used in the app and from the widget "+". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoComposerSheet(
    onDismiss: () -> Unit,
    initialTag: String = "",
    initialDate: LocalDate = LocalDate.now(),
    onSave: (text: String, emoji: String, tag: String, dueDate: String, time: String?) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf(Emojis.first()) }
    var pickEmoji by remember { mutableStateOf(false) }
    var tag by remember { mutableStateOf(initialTag) }
    var date by remember { mutableStateOf(initialDate) }
    var time by remember { mutableStateOf<String?>(null) }
    var showTime by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scheme = MaterialTheme.colorScheme
    val today = LocalDate.now()

    fun save() { if (text.isNotBlank()) onSave(text.trim(), emoji, tag, date.toString(), time) }

    LaunchedEffect(Unit) { focus.requestFocus() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface,
        contentColor = scheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        val rise = remember { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(Unit) {
            rise.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 380f))
        }
        Column(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)
                .graphicsLayer {
                    translationY = (1f - rise.value) * 56.dp.toPx()
                    alpha = rise.value.coerceIn(0f, 1f)
                },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TText(stringResource(R.string.composer_name), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(13.dp)).background(scheme.surfaceContainerHigh)
                        .tapScale { pickEmoji = !pickEmoji },
                    contentAlignment = Alignment.Center,
                ) { Text(emoji, fontSize = 26.sp) }
                TextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { TText(stringResource(R.string.composer_placeholder), color = scheme.outline) },
                    textStyle = MaterialTheme.typography.bodyLarge.forText(text),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = scheme.surfaceContainerHigh,
                        unfocusedContainerColor = scheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                )
            }
            if (pickEmoji) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Emojis.forEach { e ->
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (e == emoji) scheme.surfaceContainerHigh else scheme.surfaceContainerLow)
                                .tapScale { emoji = e; pickEmoji = false },
                            contentAlignment = Alignment.Center,
                        ) { Text(e, fontSize = 22.sp) }
                    }
                }
            }

            TText(stringResource(R.string.composer_category), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            TagChips(tag, { tag = it })

            TText(stringResource(R.string.composer_due), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                @Composable
                fun opt(label: String, on: Boolean, click: () -> Unit) = Text(
                    label,
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (on) scheme.surfaceContainerHigh else Color.Transparent)
                        .tapScale(click).padding(horizontal = 14.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge.forText(label),
                    color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
                )
                opt(stringResource(R.string.composer_today), date == today) { date = today }
                opt(stringResource(R.string.composer_tomorrow), date == today.plusDays(1)) { date = today.plusDays(1) }
                opt(if (date != today && date != today.plusDays(1)) date.pretty() else stringResource(R.string.composer_pick_date),
                    date != today && date != today.plusDays(1)) { showPicker = true }
            }

            TText(stringResource(R.string.composer_time), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                @Composable
                fun tOpt(label: String, on: Boolean, click: () -> Unit) = Text(
                    label,
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (on) scheme.surfaceContainerHigh else Color.Transparent)
                        .tapScale(click).padding(horizontal = 14.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge.forText(label),
                    color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
                )
                tOpt(stringResource(R.string.composer_no_time), time == null) { time = null }
                tOpt(time ?: stringResource(R.string.composer_set_time), time != null) { showTime = true }
            }

            if (showTime) {
                val st = rememberTimePickerState(initialHour = 9, initialMinute = 0, is24Hour = true)
                AlertDialog(
                    onDismissRequest = { showTime = false },
                    containerColor = scheme.surfaceContainerLow,
                    title = { Text(stringResource(R.string.composer_time)) },
                    text = { TimePicker(st) },
                    confirmButton = {
                        TextButton(onClick = {
                            time = "%02d:%02d".format(st.hour, st.minute)
                            showTime = false
                        }) { Text(stringResource(R.string.common_ok)) }
                    },
                    dismissButton = { TextButton(onClick = { showTime = false }) { Text(stringResource(R.string.common_cancel)) } },
                )
            }

            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onDismiss, Modifier.weight(1f).heightIn(min = 52.dp), shape = RoundedCornerShape(16.dp)) { Text(stringResource(R.string.common_cancel)) }
                Button(
                    onClick = { save() }, enabled = text.isNotBlank(),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp), shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.onSurface),
                ) { Text(stringResource(R.string.common_save)) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showPicker) {
        val st = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    showPicker = false
                }) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.common_cancel)) } },
        ) { DatePicker(state = st) }
    }
}
