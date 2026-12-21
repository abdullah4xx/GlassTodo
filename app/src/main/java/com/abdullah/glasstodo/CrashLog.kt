package com.abdullah.glasstodo

import android.content.Context
import android.content.Intent
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * أي كراش بيتكتب في ملف صغير جوه التطبيق، وفيه سطر واحد في البروفايل بيبعته.
 *
 * الهدف: من غير adb ومن غير كمبيوتر. هو بيدوس + والبرنامج بيقفل، بيفتح البروفايل،
 * بيلاقي "آخر كراش" وبيدوس عليها، والـ stack بيطلع في شير عادي يبعته واتساب أو أي حاجة.
 */
object CrashLog {
    private const val DIR = "crashes"
    private const val MAX_FILES = 5

    private fun dir(c: Context) = File(c.filesDir, DIR).apply { mkdirs() }

    /** أحدث ملف كراش، أو null لو مفيش. */
    fun latest(c: Context): File? = dir(c).listFiles()?.maxByOrNull { it.lastModified() }

    fun clear(c: Context) {
        dir(c).listFiles()?.forEach { it.delete() }
    }

    fun install(app: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(app, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun write(c: Context, thread: Thread, error: Throwable) {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val text = buildString {
            appendLine("GlassTodo crash")
            appendLine("time: $stamp")
            appendLine("version: ${AppVersion.name} (${AppVersion.code})")
            appendLine("android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("thread: ${thread.name}")
            appendLine()
            appendLine(error.stackTraceToString())
        }
        val f = File(dir(c), "crash-${System.currentTimeMillis()}.txt")
        f.writeText(text)
        // بنحتفظ بآخر خمسة بس
        dir(c).listFiles()?.sortedByDescending { it.lastModified() }?.drop(MAX_FILES)?.forEach { it.delete() }
    }

    /** بيفتح شير فيه نص الكراش، عشان يبعته في دوسة واحدة. */
    fun share(c: Context) {
        val f = latest(c) ?: return
        val text = runCatching { f.readText() }.getOrDefault("")
        if (text.isBlank()) return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "GlassTodo crash")
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { c.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
