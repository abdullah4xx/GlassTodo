package com.abdullah.glasstodo

import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * الجدول اللي بيتسلّم مع التغيير: نفس العبارات العشرة قبل وبعد، من الكود نفسه.
 * بيكتب الملف في build/quickadd-table.txt عشان يتقرا من الـ CI أو من الشيل.
 */
class QuickAddProbeTest {
    private val now: LocalDateTime = LocalDateTime.of(2026, 12, 26, 14, 30)

    private val phrases = listOf(
        "اشتري ٣ كيلو طماطم" ,
        "بعد نص ساعة اتصل بأحمد",
        "النهاردة بالليل ذاكر",
        "الجمعة الجاية الساعة ١٠ الصبح اجتماع",
        "اكتب التقرير",
        "بعد شوية رن على ماما",
        "الساعة ٧",
        "بكرة",
        "الساعة ٥",
        "بعد ٣ ايام جدد البطاقة",
    )

    @Test
    fun print_the_table() {
        val out = StringBuilder()
        out.append("now = ").append(now).append("\n")
        for (p in phrases) {
            val r = QuickAdd.parse(p, now)
            out.append("in=[").append(p).append("]")
                .append(" title=[").append(r.title).append("]")
                .append(" date=").append(r.date ?: "-")
                .append(" time=").append(r.time ?: "-")
                .append(" repeat=").append(r.repeat ?: "-")
                .append(" understood=").append(r.understood)
                .append("\n")
        }
        out.append("--- sanity: الساعة ٥ لسه ١٧:٠٠ لما يبقى فيه عنوان ---\n")
        for (p in listOf("الساعة ٥ اتصل بأحمد", "بكرة الساعة ٧ رن على ماما", "بعد شوية")) {
            val r = QuickAdd.parse(p, now)
            out.append("in=[").append(p).append("]")
                .append(" title=[").append(r.title).append("]")
                .append(" date=").append(r.date ?: "-")
                .append(" time=").append(r.time ?: "-")
                .append(" understood=").append(r.understood)
                .append("\n")
        }
        val f = File("build/quickadd-table.txt")
        f.parentFile?.mkdirs()
        f.writeText(out.toString())
        println(out)
    }
}
