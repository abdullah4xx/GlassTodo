package com.abdullah.glasstodo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * صفحة إعدادات واحدة. كل عنصر في عمود الترس بيفتح صفحته لوحده، بعنوانها وبسهم رجوع،
 * بدل ما كل حاجة تبقى لوحات جوه شاشة واحدة. الشكل والمسافات نفس اللي كانوا في اللوحات:
 * ٢٤dp من الجنب، ١٢dp بين العناصر، نفس شكل الشرايح.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsPage(
    page: Int,
    theme: ThemeType,
    onTheme: (ThemeType) -> Unit,
    opacity: Int?,
    onOpacity: (Int?) -> Unit,
    onOpacityFinished: () -> Unit,
    onSynced: () -> Unit,
    onBack: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val title = when (page) {
        PAGE_APPEARANCE -> stringResource(R.string.profile_appearance)
        PAGE_SYNC -> stringResource(R.string.profile_sync)
        PAGE_WIDGET -> stringResource(R.string.profile_widget)
        PAGE_UPDATES -> stringResource(R.string.profile_updates)
        else -> stringResource(R.string.profile_reminders)
    }
    Column(Modifier.fillMaxSize().background(scheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 24.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    stringResource(R.string.settings_back),
                    tint = scheme.onSurface,
                )
            }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (page) {
                PAGE_APPEARANCE -> {
                    SectionTitle(stringResource(R.string.settings_theme))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ThemeType.entries.forEach { t ->
                            val on = t == theme
                            Chip(t.label, on) { onTheme(t) }
                        }
                    }
                    SectionTitle(stringResource(R.string.settings_language))
                    // اللغة: إنجليزي افتراضي، وعربي بيحوّل الواجهة كلها RTL
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            LocalePrefs.EN to stringResource(R.string.profile_language_english),
                            LocalePrefs.AR to stringResource(R.string.profile_language_arabic),
                        ).forEach { (code, label) ->
                            val on = LocalePrefs.language(ctx) == code
                            Chip(label, on) {
                                if (LocalePrefs.language(ctx) != code) {
                                    LocalePrefs.set(ctx, code)
                                    (ctx as? android.app.Activity)?.recreate()
                                }
                            }
                        }
                    }
                }

                PAGE_SYNC -> SyncSettings(onSynced = onSynced)

                PAGE_UPDATES -> UpdateSettings()

                PAGE_REMINDERS -> ReminderHealthPanel()

                else -> {
                    val eff = opacity ?: paletteOf(theme).widgetOpacityPct()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.widget_transparency_fmt, 100 - eff),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSurfaceVariant,
                        )
                        if (opacity != null) {
                            TextButton(onClick = { onOpacity(null); onOpacityFinished() }) {
                                Text(stringResource(R.string.widget_reset))
                            }
                        }
                    }
                    Slider(
                        value = (100 - eff) / 100f,
                        onValueChange = { onOpacity(((1f - it) * 100).roundToInt()) },
                        onValueChangeFinished = onOpacityFinished,
                        colors = SliderDefaults.colors(
                            thumbColor = scheme.onSurface,
                            activeTrackColor = scheme.onSurface,
                            inactiveTrackColor = scheme.surfaceContainerHigh,
                        ),
                        modifier = Modifier.semantics { contentDescription = "Widget transparency" },
                    )
                }
            }
        }
    }
}

const val PAGE_APPEARANCE = 0
const val PAGE_SYNC = 1
const val PAGE_WIDGET = 2
const val PAGE_UPDATES = 3
const val PAGE_REMINDERS = 4

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        Modifier.padding(top = 6.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Text(
        label,
        Modifier.clip(RoundedCornerShape(50))
            .background(if (on) scheme.surfaceContainerHigh else Color.Transparent)
            .border(1.dp, if (on) Color.Transparent else scheme.outlineVariant, RoundedCornerShape(50))
            .tapScale(onClick)
            .semantics { selected = on }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelLarge,
        color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
    )
}
