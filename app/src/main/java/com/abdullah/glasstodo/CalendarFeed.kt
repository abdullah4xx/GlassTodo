package com.abdullah.glasstodo

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * تقويم جوجل، للقراءة بس.
 *
 * مفيش OAuth ومفيش سيرفر جديد: بنقرا عنوان الـ iCal السرّي بتاع تقويمه، وهو عنوان
 * بيقرا وبس — جوجل مش بتسمح بالكتابة من خلاله، فالكتابة في التقويم مستحيلة من هنا
 * بالتصميم مش بالوعد. العنوان نفسه سرّ، فبيتحفظ مشفّر في نفس مكان توكن المزامنة.
 *
 * الأحداث بتتقرا مرة وبتتكاش ١٥ دقيقة، وربط مهمة بحدث بيتحفظ مع المهمة.
 */
data class CalEvent(
    val uid: String,
    val summary: String,
    val start: LocalDateTime?,
    val end: LocalDateTime?,
    val allDay: Boolean,
)

object CalendarFeed {
    private const val PREFS = "calendar_prefs"
    private const val KEY_URL = "ics_url"
    private const val KEY_CACHE = "ics_cache"
    private const val KEY_CACHE_AT = "ics_cache_at"
    private const val KEY_LINKS = "links"
    private const val TTL_MS = 15 * 60_000L

    fun url(c: Context): String = SecurePrefs.read(c, KEY_URL).orEmpty().trim()

    fun setUrl(c: Context, u: String) {
        SecurePrefs.write(c, KEY_URL, u.trim())
        c.getSharedPreferences(PREFS, 0).edit().remove(KEY_CACHE).remove(KEY_CACHE_AT).apply()
    }

    fun hasUrl(c: Context): Boolean = url(c).startsWith("http")

    /** رابط مهمة بحدث: taskId -> UID. */
    fun links(c: Context): Map<String, String> {
        val raw = c.getSharedPreferences(PREFS, 0).getString(KEY_LINKS, "") ?: ""
        return raw.split('\n').mapNotNull { line ->
            val i = line.indexOf('|')
            if (i <= 0) null else line.substring(0, i) to line.substring(i + 1)
        }.toMap()
    }

    fun setLink(c: Context, taskId: String, uid: String?) {
        val m = links(c).toMutableMap()
        if (uid == null) m.remove(taskId) else m[taskId] = uid
        val raw = m.entries.joinToString("\n") { it.key + "|" + it.value }
        c.getSharedPreferences(PREFS, 0).edit().putString(KEY_LINKS, raw).apply()
    }

    fun cached(c: Context): String? {
        val p = c.getSharedPreferences(PREFS, 0)
        val at = p.getLong(KEY_CACHE_AT, 0L)
        val body = p.getString(KEY_CACHE, null)
        return if (body != null && System.currentTimeMillis() - at < TTL_MS) body else null
    }

    fun store(c: Context, body: String) {
        c.getSharedPreferences(PREFS, 0).edit()
            .putString(KEY_CACHE, body)
            .putLong(KEY_CACHE_AT, System.currentTimeMillis())
            .apply()
    }

    /** بينزّل الملف ويرجّع الأحداث. أي فشل بيرجّع ليستة فاضية، مش استثناء. */
    fun load(c: Context, force: Boolean = false): List<CalEvent> {
        val u = url(c)
        if (!u.startsWith("http")) return emptyList()
        val body = if (!force) cached(c) else null
        if (body != null) return parse(body)
        val fresh = runCatching {
            val conn = (URL(u).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 12000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Tend/calendar")
            }
            try {
                if (conn.responseCode !in 200..299) return emptyList()
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }.getOrNull() ?: return emptyList()
        store(c, fresh)
        return parse(fresh)
    }

    /** أحداث يوم معيّن، مرتّبة بمعادها، والأيام الكاملة الأول. */
    fun on(events: List<CalEvent>, date: LocalDate): List<CalEvent> = events
        .filter { e ->
            val s = e.start ?: return@filter false
            if (e.allDay) s.toLocalDate() == date
            else s.toLocalDate() == date
        }
        .sortedWith(compareBy({ !it.allDay }, { it.start?.toLocalTime() ?: LocalTime.MAX }))

    /* ---------- تحليل ملف iCal ---------- */

    private fun unfold(raw: String): List<String> {
        val out = ArrayList<String>()
        raw.split("\r\n", "\n").forEach { line ->
            if ((line.startsWith(" ") || line.startsWith("\t")) && out.isNotEmpty()) {
                out[out.size - 1] = out[out.size - 1] + line.substring(1)
            } else out.add(line)
        }
        return out
    }

    fun parse(raw: String): List<CalEvent> {
        val events = ArrayList<CalEvent>()
        var inEvent = false
        var uid = ""
        var summary = ""
        var start: LocalDateTime? = null
        var end: LocalDateTime? = null
        var allDay = false
        fun flush() {
            if (uid.isNotBlank() || summary.isNotBlank()) {
                events.add(CalEvent(uid.ifBlank { summary }, summary, start, end, allDay))
            }
            uid = ""; summary = ""; start = null; end = null; allDay = false
        }
        unfold(raw).forEach { line ->
            when {
                line.equals("BEGIN:VEVENT", true) -> { inEvent = true; uid = ""; summary = ""; start = null; end = null; allDay = false }
                line.equals("END:VEVENT", true) -> if (inEvent) { flush(); inEvent = false }
                !inEvent -> Unit
                line.startsWith("UID") -> uid = value(line)
                line.startsWith("SUMMARY") -> summary = unescape(value(line))
                line.startsWith("DTSTART") -> {
                    allDay = line.contains("VALUE=DATE") && !line.contains("DATE-TIME")
                    start = parseDate(value(line), allDay)
                }
                line.startsWith("DTEND") -> end = parseDate(value(line), line.contains("VALUE=DATE") && !line.contains("DATE-TIME"))
            }
        }
        return events
    }

    private fun value(line: String): String = line.substringAfter(':', "").trim()

    private fun unescape(s: String): String = s
        .replace("\\n", " ").replace("\\N", " ")
        .replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")

    private fun parseDate(v: String, allDay: Boolean): LocalDateTime? = runCatching {
        val clean = v.trim()
        if (allDay || clean.length == 8) {
            LocalDate.parse(clean.substring(0, 8), java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd")).atStartOfDay()
        } else {
            // 20261226T180000Z أو 20261226T180000 (بتوقيت الجهاز)
            val body = clean.removeSuffix("Z")
            val d = LocalDate.parse(body.substring(0, 8), java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd"))
            val t = LocalTime.parse(body.substring(9, 15), java.time.format.DateTimeFormatter.ofPattern("HHmmss"))
            val local = LocalDateTime.of(d, t)
            if (clean.endsWith("Z")) {
                local.atZone(ZoneId.of("UTC")).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
            } else local
        }
    }.getOrNull()
}

/** نافذة عنوان التقويم: بيتلصق مرة واحدة، وبيتحفظ مشفّر. */
@Composable
fun CalendarUrlDialog(onDismiss: () -> Unit, onSaved: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(CalendarFeed.url(ctx)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.calendar_url_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.calendar_url_body), style = MaterialTheme.typography.labelSmall)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    placeholder = { Text("https://calendar.google.com/…/basic.ics") },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { CalendarFeed.setUrl(ctx, text); onSaved(); onDismiss() }) {
                Text(stringResource(R.string.calendar_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.calendar_cancel)) } },
    )
}

/**
 * الأحداث جنب المهام: سطر واحد لكل حدث في اليوم المختار.
 * لو مفيش عنوان محفوظ، بيظهر سطر واحد هادي بيفتح نافذة العنوان.
 */
@Composable
fun CalendarStrip(date: LocalDate, taskId: String? = null, onLink: ((String?) -> Unit)? = null) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var ask by remember { mutableStateOf(false) }
    var version by remember { mutableStateOf(0) }
    var events by remember { mutableStateOf<List<CalEvent>>(emptyList()) }
    var ready by remember { mutableStateOf(false) }

    LaunchedEffect(date, version) {
        ready = false
        events = if (CalendarFeed.hasUrl(ctx)) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                CalendarFeed.load(ctx, force = version > 0)
            }
        } else emptyList()
        ready = true
    }

    if (ask) CalendarUrlDialog(onDismiss = { ask = false }, onSaved = { version++ })

    val day = CalendarFeed.on(events, date)
    val linkedUid = remember(taskId, version) { taskId?.let { CalendarFeed.links(ctx)[it] } }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!CalendarFeed.hasUrl(ctx)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(scheme.surfaceContainerLow)
                    .tapScale { ask = true }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TText(
                    stringResource(R.string.calendar_connect),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            return@Column
        }
        if (ready && day.isEmpty()) {
            TText(stringResource(R.string.calendar_none), style = MaterialTheme.typography.labelSmall, color = scheme.outline)
        }
        day.take(4).forEach { e ->
            val isLinked = linkedUid != null && linkedUid == e.uid
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(if (isLinked) scheme.surfaceContainerHigh else scheme.surfaceContainerLow)
                    .then(if (onLink != null) Modifier.tapScale { onLink(if (isLinked) null else e.uid) } else Modifier)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TText(
                    if (e.allDay) stringResource(R.string.calendar_all_day) else (e.start?.toLocalTime()?.let { prettyTime(it.toString().substring(0, 5)) } ?: ""),
                    Modifier.width(64.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
                TText(e.summary, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = scheme.onSurface, maxLines = 1)
                if (isLinked) TText(stringResource(R.string.calendar_linked), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}
