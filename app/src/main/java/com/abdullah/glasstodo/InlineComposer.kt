package com.abdullah.glasstodo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import kotlinx.coroutines.delay

/**
 * خانة الإضافة السريعة: بتطلع فوق الشاشة الرئيسية بأنيميشن، والكيبورد بيفتح لوحده،
 * وبتقفل بنفس الأنيميشن. التاريخ والوقت والتكرار تحت منها في 3 أزرار صغيرة.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun InlineAddField(
    visible: Boolean,
    initialDate: LocalDate,
    initialTag: String = "",
    onClose: () -> Unit,
    onCreate: (text: String, emoji: String, tag: String, schedule: Schedule) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var text by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf(Emojis.first()) }
    var tag by remember { mutableStateOf(initialTag) }
    var schedule by remember { mutableStateOf(Schedule(date = initialDate)) }
    var emojiOpen by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible) {
            schedule = Schedule(date = initialDate)
            emojiOpen = false
            delay(160)
            runCatching { focus.requestFocus() }
            keyboard?.show()
        } else {
            keyboard?.hide()
            text = ""
        }
    }

    fun submit() {
        if (text.isBlank()) return
        onCreate(text.trim(), emoji, tag, schedule)
        text = ""
        keyboard?.hide()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)) + expandVertically(
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f),
            expandFrom = Alignment.Top,
        ),
        exit = fadeOut(tween(110)) + shrinkVertically(tween(170), shrinkTowards = Alignment.Top),
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding()
                .clip(RoundedCornerShape(20.dp))
                .background(scheme.surfaceContainerLow)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(scheme.surfaceContainerHigh)
                        .tapScale { emojiOpen = !emojiOpen },
                    contentAlignment = Alignment.Center,
                ) { Text(emoji, fontSize = 22.sp) }

                TextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { TText("What needs doing?", color = scheme.outline) },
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
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )

                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (text.isBlank()) scheme.surfaceContainerHigh else scheme.secondaryContainer)
                        .tapScale { submit() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.Send, "Add task", Modifier.size(20.dp),
                        tint = if (text.isBlank()) scheme.onSurfaceVariant.copy(alpha = 0.4f) else scheme.onSecondaryContainer,
                    )
                }
            }

            if (emojiOpen) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Emojis.forEach { e ->
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(11.dp))
                                .background(if (e == emoji) scheme.surfaceContainerHigh else Color.Transparent)
                                .tapScale { emoji = e; emojiOpen = false },
                            contentAlignment = Alignment.Center,
                        ) { Text(e, fontSize = 20.sp) }
                    }
                }
            }

            ScheduleChips(schedule) { schedule = it }
            TagChips(tag, { tag = it })

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Close",
                    Modifier.heightIn(min = 34.dp).clip(RoundedCornerShape(50))
                        .tapScale(onClose).padding(horizontal = 14.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge.forText("Close"),
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}
