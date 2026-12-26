package com.abdullah.glasstodo

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * إضافة سريعة بالعربي: "بكرة الساعة ٥ اتصل بأحمد" بتبقى مهمة بتاريخها ووقتها،
 * من غير أي اتصال بالشبكة.
 *
 * القاعدة اللي بنتبعها: اللي بنفهمه بنشيله من النص، والباقي هو عنوان المهمة.
 * لو حاجة مش مفهومة بتفضل في العنوان زي ما هي، وما بنخمّنش.
 */
object QuickAdd {

    data class Parsed(
        val title: String,
        val date: LocalDate?,
        val time: LocalTime?,
        val repeat: String?,
        val understood: List<String>,
    )

    private val AR_DIGITS = mapOf(
        '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9',
        '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
        '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9',
    )

    private val WEEKDAYS = mapOf(
        "السبت" to DayOfWeek.SATURDAY, "سبت" to DayOfWeek.SATURDAY,
        "الاحد" to DayOfWeek.SUNDAY, "الأحد" to DayOfWeek.SUNDAY, "حد" to DayOfWeek.SUNDAY,
        "الاتنين" to DayOfWeek.MONDAY, "الاثنين" to DayOfWeek.MONDAY, "اتنين" to DayOfWeek.MONDAY,
        "التلات" to DayOfWeek.TUESDAY, "الثلاثاء" to DayOfWeek.TUESDAY, "تلات" to DayOfWeek.TUESDAY,
        "الاربع" to DayOfWeek.WEDNESDAY, "الأربع" to DayOfWeek.WEDNESDAY, "الاربعاء" to DayOfWeek.WEDNESDAY,
        "الأربعاء" to DayOfWeek.WEDNESDAY, "اربع" to DayOfWeek.WEDNESDAY,
        "الخميس" to DayOfWeek.THURSDAY, "خميس" to DayOfWeek.THURSDAY,
        "الجمعة" to DayOfWeek.FRIDAY, "جمعة" to DayOfWeek.FRIDAY,
    )

    private val MONTHS = mapOf(
        "يناير" to 1, "فبراير" to 2, "مارس" to 3, "ابريل" to 4, "أبريل" to 4,
        "مايو" to 5, "يونيو" to 6, "يوليو" to 7, "اغسطس" to 8, "أغسطس" to 8,
        "سبتمبر" to 9, "اكتوبر" to 10, "أكتوبر" to 10, "نوفمبر" to 11, "ديسمبر" to 12,
    )

    private const val AR = "[\u0621-\u064A]"

    fun parse(input: String, now: LocalDateTime = LocalDateTime.now()): Parsed {
        var s = input.trim()
        for ((k, v) in AR_DIGITS) s = s.replace(k, v)
        val understood = mutableListOf<String>()
        var date: LocalDate? = null
        var time: LocalTime? = null
        var tonight = false
        var repeat: String? = null
        val used = StringBuilder(s)

        fun cut(match: MatchResult) {
            for (i in match.range) used.setCharAt(i, ' ')
        }

        // ١) التكرار: "كل يوم" يومي، و"كل <يوم في الأسبوع>" أسبوعي.
        // بنقرا الاسم اللي بعد "كل" الأول: لو اسم يوم يبقى أسبوعي، ولو "يوم" بنسيبها
        // للقاعدة اللي تحت (يومي). قبل كده كانت "كل اتنين" بتضيع: التكرار مش بيتحط
        // و"كل" بتفضل في العنوان.
        Regex("كل\\s+($AR+)").find(s)?.let { m ->
            val day = WEEKDAYS[m.groupValues[1]]
            if (day != null) {
                // صيغة التطبيق نفسه (Repeat.days): "dow:1" والاتنين = 1 … الحد = 7.
                // قبل كده كان "weekly:MONDAY" وده مش صيغة التطبيق، فالشيبس كانت بتقول
                // "من غير تكرار" والمهمة مكانت بتتكرر خالص.
                repeat = Repeat.days(listOf(day.value)); date = nextWeekday(now.toLocalDate(), day, strictlyAfter = false)
                understood += m.value.trim()
                cut(m)
            }
        }
        if (repeat == null) Regex("كل يوم").find(s)?.let { repeat = Repeat.ALL; understood += "كل يوم"; cut(it) }
        // "كل أسبوع" من غير يوم محدد: نفس اليوم اللي هو بيكتب فيه
        if (repeat == null) Regex("كل اسبوع|كل أسبوع").find(s)?.let {
            repeat = Repeat.days(listOf(now.dayOfWeek.value)); understood += "كل أسبوع"; cut(it)
        }

        // ٢أ) وقت نسبي من دلوقتي: "بعد ساعة" و"بعد نص ساعة" و"بعد ربع ساعة"
        // و"بعد ٣ ساعات" و"بعد ساعتين". الناتج تاريخ + وقت، والكلمات بتتشال من العنوان.
        if (date == null && time == null) {
            Regex("بعد\\s*(?:ساعتين|(نص|ربع|\\d+)?\\s*(?:ساعة|ساعه|ساعات))").find(s)?.let { m ->
                val mins = when {
                    m.value.contains("ساعتين") -> 120
                    m.groupValues[1] == "نص" -> 30
                    m.groupValues[1] == "ربع" -> 15
                    m.groupValues[1].isEmpty() -> 60
                    else -> (m.groupValues[1].toIntOrNull() ?: 0) * 60
                }
                if (mins > 0) {
                    val at = now.plusMinutes(mins.toLong())
                    date = at.toLocalDate()
                    time = at.toLocalTime().withSecond(0).withNano(0)
                    understood += m.value.trim()
                    cut(m)
                }
            }
        }

        // ٢أ-٢) "بعد شوية" و"بعد لحظة": أقرب صيغة غامضة في الكلام المصري.
        // مش دقيقة بالظبط، فبناخد نص ساعة من دلوقتي: قريب كفاية إنه يعني "حالًا"،
        // ومش صفر عشان يبقى ليه وقت فعلي في الشيبس.
        if (date == null && time == null) {
            Regex("بعد\\s*(?:شوية|شويّة|شويه|شوي|لحظة|لحظه)").find(s)?.let { m ->
                val at = now.plusMinutes(30)
                date = at.toLocalDate()
                time = at.toLocalTime().withSecond(0).withNano(0)
                understood += m.value.trim()
                cut(m)
            }
        }

        // ٢ب) تاريخ مطلق: "٢٥ يناير" و"٢٥/١" و"يوم ٢٥". لو اليوم عدّى في السنة دي،
        // بناخد السنة الجاية؛ و"يوم ٢٥" لو عدّى الشهر ده بناخد الشهر الجاي.
        if (date == null && repeat == null) {
            fun pick(day: Int, month: Int): LocalDate? {
                if (day !in 1..31 || month !in 1..12) return null
                val thisYear = runCatching { LocalDate.of(now.year, month, day) }.getOrNull() ?: return null
                return if (thisYear.isBefore(now.toLocalDate())) {
                    runCatching { LocalDate.of(now.year + 1, month, day) }.getOrNull()
                } else {
                    thisYear
                }
            }
            Regex("(?:يوم\\s*)?(\\d{1,2})\\s*($AR+)")
                .findAll(s)
                .firstOrNull { MONTHS[it.groupValues[2]] != null }
                ?.let { m ->
                    pick(m.groupValues[1].toIntOrNull() ?: 0, MONTHS[m.groupValues[2]]!!)?.let { d ->
                        date = d; understood += m.value.trim(); cut(m)
                    }
                }
            if (date == null) {
                Regex("(?:يوم\\s*)?(\\d{1,2})\\s*/\\s*(\\d{1,2})").find(s)?.let { m ->
                    pick(m.groupValues[1].toIntOrNull() ?: 0, m.groupValues[2].toIntOrNull() ?: 0)?.let { d ->
                        date = d; understood += m.value.trim(); cut(m)
                    }
                }
            }
            if (date == null) {
                Regex("يوم\\s*(\\d{1,2})").find(s)?.let { m ->
                    val day = m.groupValues[1].toIntOrNull() ?: 0
                    if (day in 1..31) {
                        var d = runCatching { LocalDate.of(now.year, now.monthValue, day) }.getOrNull()
                        if (d == null || d.isBefore(now.toLocalDate())) {
                            val nextMonth = now.toLocalDate().plusMonths(1)
                            d = runCatching { LocalDate.of(nextMonth.year, nextMonth.monthValue, day) }.getOrNull()
                        }
                        if (d != null) { date = d; understood += m.value.trim(); cut(m) }
                    }
                }
            }
        }

        // ٢) التاريخ
        if (date == null) {
            Regex("بعد\\s*(\\d+)\\s*(يوم|أيام|ايام)").find(s)?.let {
                date = now.toLocalDate().plusDays(it.groupValues[1].toLong())
                understood += it.value; cut(it)
            }
        }
        if (date == null) {
            Regex("بعد\\s*بكرة|بعد\\s*بكره").find(s)?.let { date = now.toLocalDate().plusDays(2); understood += it.value; cut(it) }
        }
        // "الليلة" = النهاردة بالليل: تاريخ النهاردة، ووقت مسائي افتراضي لو مفيش ساعة
        if (date == null) {
            Regex("الليلة|الليله").find(s)?.let {
                date = now.toLocalDate(); tonight = true; understood += it.value; cut(it)
            }
        }
        if (date == null) {
            Regex("النهاردة|النهارده|اليوم").find(s)?.let { date = now.toLocalDate(); understood += it.value; cut(it) }
        }
        if (date == null) {
            Regex("بكرة|بكره|غدا|غداً").find(s)?.let { date = now.toLocalDate().plusDays(1); understood += it.value; cut(it) }
        }
        if (date == null) {
            Regex("بعد\\s*اسبوع|بعد\\s*أسبوع").find(s)?.let { date = now.toLocalDate().plusDays(7); understood += it.value; cut(it) }
        }
        if (date == null) {
            val m = Regex("($AR+)\\s*(الجاية|الجاي|الجى)?").findAll(s).firstOrNull { WEEKDAYS[it.groupValues[1]] != null }
            if (m != null) {
                val day = WEEKDAYS[m.groupValues[1]]!!
                val next = m.groupValues[2].isNotEmpty()
                date = nextWeekday(now.toLocalDate(), day, strictlyAfter = next)
                understood += m.value.trim(); cut(m)
            }
        }

        // ٣) الوقت
        val hourRe = Regex("(الساعة|الساعه)?\\s*(\\d{1,2})(?:\\s*(?:و\\s*(نص|ربع)|إلا\\s*(ربع|\\d{1,2})))?\\s*(الصبح|صباحا|صباحاً|العصر|بعد\\s*الضهر|بعد\\s*الظهر|مساء|مساءً|بالليل|بالعشى|بالعشي|الضهر|الظهر|نص\\s*الليل)?")
        hourRe.findAll(s).firstOrNull { m ->
            m.groupValues[2].isNotEmpty() && (m.groupValues[1].isNotEmpty() || m.groupValues[5].isNotEmpty() ||
                m.groupValues[3].isNotEmpty() || m.groupValues[4].isNotEmpty())
        }?.let { m ->
            var h = m.groupValues[2].toIntOrNull() ?: -1
            val marker = m.groupValues[5]
            if (h in 0..23) {
                var min = 0
                when (m.groupValues[3]) {
                    "نص" -> min = 30
                    "ربع" -> min = 15
                }
                if (m.groupValues[4].isNotEmpty()) {
                    val sub = m.groupValues[4].toIntOrNull() ?: 0
                    min = 60 - sub
                    h -= 1
                }
                val pm = marker.contains("عصر") || marker.contains("مساء") || marker.contains("الليل") ||
                    marker.contains("العش") || marker.contains("الضهر") || marker.contains("الظهر")
                val am = marker.contains("صبح") || marker.contains("صباح")
                if (marker.contains("نص الليل")) { h = 0; min = 0 }
                else if (pm && h in 1..11) h += 12
                else if (am && h == 12) h = 0
                // من غير كلمة صبح/ليل: "الساعة ٥" يعني ٥ بعد الضهر. القرار ده من صاحب التطبيق.
                else if (marker.isEmpty() && h in 1..11) h += 12
                if (h < 0) h = 0
                if (h > 23) h -= 24
                if (min !in 0..59) min = 0
                time = LocalTime.of(h, min)
                understood += m.value.trim()
                cut(m)
            }
        }

        // جزء اليوم من غير ساعة: "الصبح" و"بالليل" و"الضهر" لوحدهم. الشيبس لازم يكون
        // فيها وقت، فبنحط ساعة افتراضية للجزء ده، والكلمة بتتشال من العنوان.
        if (time == null && tonight) time = LocalTime.of(20, 0)
        if (time == null) {
            Regex("بعد\\s+الضهر|بعد\\s+الظهر|الصبح|صباحا|صباحاً|مساء|مساءً|بالليل|بالعشى|بالعشي|الضهر|الظهر")
                .find(s)?.let { m ->
                    val v = m.value
                    time = when {
                        v.contains("صبح") || v.contains("صباح") -> LocalTime.of(9, 0)
                        v.contains("الضهر") || v.contains("الظهر") -> LocalTime.of(14, 0)
                        else -> LocalTime.of(20, 0)
                    }
                    understood += v.trim()
                    cut(m)
                }
        }

        // "كل يوم" من غير تاريخ بيبدأ من النهاردة. برضه قرار صاحب التطبيق.
        if (date == null && repeat == Repeat.ALL) date = now.toLocalDate()

        val title = used.toString().replace(Regex("\\s+"), " ").trim().trim(',', '،', '.', '-')

        // لو كل اللي فهمناه كان توقيت ومفيش عنوان فاضل ("الساعة ٧" أو "بكرة" لوحدهم)،
        // مبنعملش مهمة فاضية مش قابلة للحفظ: بنرجّع العبارة زي ما كتبها مهمة عادية،
        // ومن غير تاريخ ولا وقت. يعني اللي كتبه بيفضل عنوان، ومفيش حاجة بتختفي.
        if (title.isBlank() && (date != null || time != null || repeat != null)) {
            return Parsed(title = input.trim(), date = null, time = null, repeat = null, understood = emptyList())
        }
        return Parsed(title = title, date = date, time = time, repeat = repeat, understood = understood)
    }

    private fun nextWeekday(from: LocalDate, day: DayOfWeek, strictlyAfter: Boolean): LocalDate {
        var d = from
        var guard = 0
        do {
            d = d.plusDays(1)
            guard++
        } while (d.dayOfWeek != day && guard < 8)
        if (!strictlyAfter && from.dayOfWeek == day) return from
        return d
    }
}
