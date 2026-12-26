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
import androidx.compose.material.icons.outlined.Close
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
import androidx.compose.ui.res.stringResource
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
    initialText: String = "",
    onClose: () -> Unit,
    onCreate: (text: String, emoji: String, tag: String, schedule: Schedule) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // نص جاي من المشاركة بيتحط هنا زي ما هو، من غير أي فهم أو تعديل
    var text by remember { mutableStateOf(initialText) }
    // الكومبوزر بيفضل مركّب بعد أول فتح، فالنص الجاي من مشاركة تانية لازم يتحدّث لما يوصل
    LaunchedEffect(initialText) { if (initialText.isNotEmpty()) text = initialText }
    var tag by remember { mutableStateOf(initialTag) }
    var schedule by remember { mutableStateOf(Schedule(date = initialDate)) }
    // الإضافة السريعة: اللي بنفهمه من النص بيتحط في نفس الشيبس القابلة للتعديل،
    // وبنسيب سطر صغير يقول فهمنا إيه مع زرار يرجع كل حاجة زي ما كانت.
    var understood by remember { mutableStateOf<List<String>>(emptyList()) }
    var parsedDate by remember { mutableStateOf<LocalDate?>(null) }
    var parsedTime by remember { mutableStateOf<String?>(null) }
    var parsedRepeat by remember { mutableStateOf<String?>(null) }
    var parsedTitle by remember { mutableStateOf("") }
    var parsing by remember { mutableStateOf(true) }
    var beforeParse by remember { mutableStateOf<Schedule?>(null) }

    // الفهم بيتحسب في مكان واحد، وبيتنادى من مكانين: لما النص يتغيّر، ولما الكومبوزر يتفتح
    // (لأن الفتح بيعيد ضبط الشيبس، وكان بيرجعها لليوم ويمسح اللي فهمناه).
    fun applyParse() {
        val p = QuickAdd.parse(text)
        understood = p.understood
        parsedTitle = p.title
        val t = p.time?.let { "%02d:%02d".format(java.util.Locale.US, it.hour, it.minute) }
        parsedDate = p.date
        parsedTime = t
        parsedRepeat = p.repeat
        if (p.understood.isEmpty()) { beforeParse = null; return }
        if (beforeParse == null) beforeParse = schedule
        schedule = schedule.copy(
            date = p.date ?: schedule.date,
            time = t ?: schedule.time,
            repeat = p.repeat ?: schedule.repeat,
        )
    }

    // كل ما النص يتغيّر بنعيد الفهم من الأول. لو المستخدم رجّع الفهم بإيده، بنبطّل لحد ما يكتب تاني.
    LaunchedEffect(text) {
        if (parsing) applyParse()
    }

    fun undoParse() {
        parsing = false
        beforeParse?.let { schedule = it }
        beforeParse = null
        understood = emptyList()
        parsedTitle = ""
        parsedDate = null
        parsedTime = null
        parsedRepeat = null
    }

    LaunchedEffect(visible) {
        if (visible) {
            parsing = true
            beforeParse = null
            schedule = Schedule(date = initialDate)
            understood = emptyList(); parsedDate = null; parsedTime = null; parsedTitle = ""; parsedRepeat = null
            if (text.isNotBlank()) applyParse()
            delay(160)
            runCatching { focus.requestFocus() }
            keyboard?.show()
        } else {
            keyboard?.hide()
            text = ""
            parsing = true
            beforeParse = null
            understood = emptyList(); parsedDate = null; parsedTime = null; parsedTitle = ""; parsedRepeat = null
        }
    }

    /**
     * العنوان اللي هيتسجّل. لو كل الكلام اتفهم (تاريخ ووقت من غير أي كلمة مهمة)
     * العنوان بيبقى فاضي، والزرار بيتقفل: مش بنخترع عنوان من النص الخام.
     */
    fun titleToAdd(): String = when {
        parsing && parsedTitle.isNotBlank() -> parsedTitle
        parsing && understood.isNotEmpty() -> ""
        else -> text.trim()
    }

    fun submit() {
        val title = titleToAdd()
        if (title.isBlank()) return
        // الوقت النسبي ("بعد نص ساعة") بيتحسب من لحظة الكتابة، فلو قعد على النص عشر
        // دقايق لازم يتحسب تاني من دلوقتي وقت الإضافة. بنعيد الفهم، وبناخد القيمة
        // الجديدة بس للحقول اللي لسه فيها نتيجة الفهم — أي شيبس عدّلها بإيده بتفضل له.
        var finalSchedule = schedule
        if (parsing && understood.isNotEmpty()) {
            val fresh = QuickAdd.parse(text)
            val freshTime = fresh.time?.let { "%02d:%02d".format(java.util.Locale.US, it.hour, it.minute) }
            finalSchedule = schedule.copy(
                date = if (parsedDate != null && schedule.date == parsedDate && fresh.date != null) fresh.date!! else schedule.date,
                time = if (parsedTime != null && schedule.time == parsedTime && freshTime != null) freshTime else schedule.time,
                repeat = if (parsedRepeat != null && schedule.repeat == parsedRepeat && fresh.repeat != null) fresh.repeat!! else schedule.repeat,
            )
        }
        onCreate(title, "", tag, finalSchedule)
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
                TextField(
                    value = text,
                    onValueChange = { text = it; if (!parsing) parsing = true },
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
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )

                val canAdd = titleToAdd().isNotBlank()
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (!canAdd) scheme.surfaceContainerHigh else scheme.secondaryContainer)
                        .tapScale { submit() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.Send, stringResource(R.string.composer_add_task), Modifier.size(20.dp),
                        tint = if (!canAdd) scheme.onSurfaceVariant.copy(alpha = 0.4f) else scheme.onSecondaryContainer,
                    )
                }
            }

            // سطر صغير: اللي فهمناه من النص، وزرار يرجع الشيبس زي ما كانت
            val hintParts = listOfNotNull(parsedDate?.let { dateChipLabel(it, LocalDate.now()) }, prettyTime(parsedTime))
            AnimatedVisibility(visible = hintParts.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                        .background(scheme.secondaryContainer.copy(alpha = 0.45f))
                        .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val label = stringResource(R.string.composer_understood) + " · " + hintParts.joinToString(" · ")
                    Text(
                        label,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge.forText(label),
                        color = scheme.onSecondaryContainer,
                        maxLines = 1,
                    )
                    Box(
                        Modifier.size(30.dp).clip(RoundedCornerShape(50)).tapScale { undoParse() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.Close, stringResource(R.string.composer_understood_undo),
                            Modifier.size(16.dp), tint = scheme.onSecondaryContainer,
                        )
                    }
                }
            }
            ScheduleChips(schedule) { schedule = it }
            TagChips(tag, { tag = it })

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.edit_close),
                    Modifier.heightIn(min = 34.dp).clip(RoundedCornerShape(50))
                        .tapScale(onClose).padding(horizontal = 14.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge.forText(stringResource(R.string.edit_close)),
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}
