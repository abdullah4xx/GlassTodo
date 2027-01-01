package com.abdullah.glasstodo

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * id: UUID string (old numeric ids are kept as strings).
 * updatedAt / createdAt: epoch millis. deleted: tombstone so deletes can sync.
 *
 * repeat: how the task repeats, as a short string so it survives prefs and sync:
 *   null / ""      يوم واحد بس (dueDate)
 *   "all"          كل يوم من dueDate ورايح
 *   "count:N"      عدد أيام محدد من dueDate (N من 2 لـ 60)
 *   "dow:1,3,5"    أيام محددة من الأسبوع، كل أسبوع (1 = الاتنين … 7 = الحد)
 */
data class Todo(
    val id: String,
    val text: String,
    val done: Boolean,
    val updatedAt: Long = 0L,
    val deleted: Boolean = false,
    val createdAt: Long = 0L,
    val dueDate: String? = null, // yyyy-MM-dd
    val tag: String = "",        // work | shopping | personal | groceries | ""
    val emoji: String = "",
    val time: String? = null,    // HH:mm, اختياري
    val durationMin: Int? = null, // مدة المهمة بالدقايق، اختياري
    val allDay: Boolean = false, // المهمة واخدة يومها كله بدل عدد دقايق
    val endDate: String? = null, // آخر يوم في المهمة (yyyy-MM-dd) لو ممتدة من يوم ليوم
    val repeat: String? = null,  // شكل التكرار
    val priority: Int = 0,       // 0 في أي وقت، 1 النهاردة، 2 بكرة
    val doneOn: String = "",    // أيام اتعملت فيها المهمة المتكررة
    val doneAt: Long = 0L,       // آخر مرة اتعلّمت خلصت (epoch millis)
    val postponed: Int = 0,      // كام مرة تاريخها اتحرك لقدام
)

/**
 * تعليم مهمة خلصت أو رجوعها مفتوحة، بنفس القواعد من كل باب: الشاشة، الودجت، والإشعار.
 * doneAt هو وقت الخلاص (والرجوع بيمسحه)، وdoneOn أيام المهمة المتكررة اللي خلصت.
 * قبل كده الودجت والإشعار كانوا بيقلبوا done لوحدهم، فالمهمة كانت بتخلص من غير ما
 * يتسجل وقتها، ومراجعة الأسبوع والإحصائيات ما كانوش بيشوفوها.
 */
fun Todo.toggled(
    done: Boolean = !this.done,
    at: Long = System.currentTimeMillis(),
    today: LocalDate = LocalDate.now(),
): Todo = if (done == this.done) this else copy(
    done = done,
    doneAt = if (done) at else 0L,
    doneOn = Streak.afterToggle(this, today),
)

/* ---------- التكرار ---------- */

object Repeat {
    const val ALL = "all"
    const val ONCE = ""

    fun count(n: Int) = "count:${n.coerceIn(2, 60)}"
    fun days(dows: Collection<Int>): String {
        val clean = dows.filter { it in 1..7 }.distinct().sorted()
        return if (clean.isEmpty()) ONCE else "dow:" + clean.joinToString(",")
    }

    fun countOf(rule: String?): Int? {
        if (rule == null || !rule.startsWith("count:")) return null
        return rule.removePrefix("count:").toIntOrNull()?.takeIf { it in 2..60 }
    }

    fun daysOf(rule: String?): Set<Int> {
        if (rule == null || !rule.startsWith("dow:")) return emptySet()
        return rule.removePrefix("dow:").split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.toSet()
    }

    /** وصف قصير للعرض في الكارت والشيت. */
    fun label(c: android.content.Context, rule: String?): String = when {
        rule.isNullOrBlank() -> c.getString(R.string.repeat_none)
        rule == ALL -> c.getString(R.string.repeat_every_day)
        countOf(rule) != null -> c.getString(R.string.repeat_days, countOf(rule))
        daysOf(rule).isNotEmpty() -> daysOf(rule).sorted().joinToString(c.getString(R.string.repeat_day_sep)) { shortDay(it) }
        else -> c.getString(R.string.repeat_none)
    }

    fun shortDay(dow: Int): String = DayOfWeek.of(dow.coerceIn(1, 7))
        .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
    fun day(dow: Int): DayOfWeek = DayOfWeek.of(dow.coerceIn(1, 7))

    /** اسم اليوم كامل: العربي مالوش اختصار، فأول حرفين كانوا بيطلعوا "ال" لكل يوم. */
    fun fullDay(dow: Int): String = day(dow)
        .getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
}

/* ---------- التكرار على يوم معيّن ---------- */

/**
 * المهمة بتحصل في اليوم ده ولا لأ.
 * المهمة من غير تاريخ بتظهر في يوم النهاردة (زي الأول بالظبط).
 */
fun Todo.occursOn(date: LocalDate, today: LocalDate = LocalDate.now()): Boolean {
    val start = parseDate(dueDate) ?: return date == today
    // مهمة ممتدة: بتحضر في كل يوم بين أول يوم وآخر يوم
    val last = spanEnd()
    if (last != null) return !date.isBefore(start) && !date.isAfter(last)
    val rule = repeat.orEmpty()
    return when {
        rule.isBlank() -> date == start
        rule == Repeat.ALL -> !date.isBefore(start)
        Repeat.countOf(rule) != null -> !date.isBefore(start) && date.isBefore(start.plusDays(Repeat.countOf(rule)!!.toLong()))
        Repeat.daysOf(rule).isNotEmpty() -> !date.isBefore(start) && date.dayOfWeek.value in Repeat.daysOf(rule)
        else -> date == start
    }
}

/** آخر يوم في المهمة لو هي ممتدة من يوم ليوم، وإلا null. */
fun Todo.spanEnd(): LocalDate? {
    val start = parseDate(dueDate) ?: return null
    val end = parseDate(endDate) ?: return null
    return if (end.isAfter(start)) end else null
}

/** المهمة ممتدة على أكتر من يوم؟ */
fun Todo.isSpan(): Boolean = spanEnd() != null

/** أول يوم من التكرار (أو النهاردة لو مفيش تاريخ). */
fun Todo.startDate(today: LocalDate = LocalDate.now()): LocalDate = parseDate(dueDate) ?: today

/** معاد المهمة في يوم معيّن، أو null لو ملهاش وقت. */
fun Todo.dueAt(date: LocalDate): Long? {
    val t = time ?: return null
    return runCatching {
        date.atTime(LocalTime.parse(asciiDigits(t))).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }.getOrNull()
}

/**
 * الوقت بيتخزن "HH:mm" بأرقام لاتينية، لأن LocalTime.parse ما بيفهمش الأرقام
 * العربية-الهندية. لو التطبيق بالعربي، String.format بيرجّع "١٠:٤٠" — فالمهمة
 * بتفضل من غير معاد: مفيش تنبيه ولا عدّاد ولا "متأخر". الدالة دي بتصلّح القديم
 * المخزّن كمان، مش بس الجديد.
 */
fun asciiDigits(s: String): String {
    val sb = StringBuilder(s.length)
    for (ch in s) {
        sb.append(
            when (ch) {
                in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
                else -> ch
            }
        )
    }
    return sb.toString()
}

/** الوقت المطلوب كـ epoch millis، أو null لو المهمة من غير وقت. */
fun Todo.dueMillis(): Long? {
    val d = parseDate(dueDate) ?: LocalDate.now()
    return dueAt(d)
}

/**
 * أول معاد للمهمة من لحظة معيّنة، بندوّر 14 يوم قدام. null = مفيش معاد جاي.
 * بتتستخدم للتنبيه: الألارم بيتظبط على الرقم ده.
 */
fun Todo.nextDueAfter(fromMillis: Long, horizonDays: Int = 14): Long? {
    if (done || deleted || time == null) return null
    val zone = ZoneId.systemDefault()
    val from = Instant.ofEpochMilli(fromMillis).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    for (i in 0..horizonDays) {
        val d = from.plusDays(i.toLong())
        if (!occursOn(d, today)) continue
        val at = dueAt(d) ?: return null
        if (at >= fromMillis) return at
    }
    return null
}

/** المدة اللي بتتعرض في الكارت: اليوم كله، أو عدد الدقايق، أو مفيش. */
fun Todo.durationText(): String? = when {
    allDay -> "All day"
    durationMin != null && durationMin > 0 -> durationLabel(durationMin)
    else -> null
}

/** نص المدة: 45 min / 2 h / 1 h 30 min. */
/** مدة مقروءة بلغة الواجهة: ٤٥ د، ١ س، ١ س ٣٠ د. */
fun durationLabel(min: Int?): String {
    val ar = java.util.Locale.getDefault().language == "ar"
    return durationLabel(
        min,
        Str.of(if (ar) R.string.unit_hour_ar else R.string.unit_hour_en),
        Str.of(if (ar) R.string.unit_minute_ar else R.string.unit_minute_en),
    )
}

/**
 * نفس الحساب من غير موارد، عشان يتختبر. الوحدات بتتمرر: "h" و" min" في الإنجليزي،
 * "س" و"د" في العربي.
 */
/** نفس [durationLabel] بس بوحدات اللغة اللي اختارها هو، مش لغة النظام. */
fun durationLabel(c: android.content.Context, min: Int?): String {
    val ar = LocalePrefs.language(c) == LocalePrefs.AR
    return durationLabel(
        min,
        c.getString(if (ar) R.string.unit_hour_ar else R.string.unit_hour_en),
        c.getString(if (ar) R.string.unit_minute_ar else R.string.unit_minute_en),
    )
}

fun durationLabel(min: Int?, hour: String, minute: String): String {
    if (min == null || min <= 0) return ""
    return when {
        min < 60 -> "$min$minute"
        min % 60 == 0 -> "${min / 60}$hour"
        else -> "${min / 60}$hour ${min % 60}$minute"
    }
}

/** بيعزل نص صغير جوه سطر عربي: الترتيب الداخلي بيفضل زي ما هو. */
fun isolate(s: String): String = "\u2066$s\u2069"
