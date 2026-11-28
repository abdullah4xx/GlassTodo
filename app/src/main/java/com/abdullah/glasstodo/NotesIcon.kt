package com.abdullah.glasstodo

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import androidx.core.graphics.drawable.toBitmap

/** يقرا أيقونة تطبيق النوتس المثبّت (زي ما الثيم مطبّقها) ويعمل بيها شورتكات للتطبيق */
object NotesIcon {

    private val oppoPrefixes = listOf("com.coloros.", "com.oplus.", "com.oppo.", "com.heytap.")

    /** بيدوّر على تطبيق نوتس من عيلة أوبو/ColorOS */
    fun findPackage(c: Context): String? {
        val pm = c.packageManager
        val apps = pm.getInstalledApplications(0)
        return apps.firstOrNull {
            it.packageName != c.packageName &&
                it.packageName.contains("note", ignoreCase = true) &&
                oppoPrefixes.any { p -> it.packageName.startsWith(p) }
        }?.packageName
    }

    fun loadBitmap(c: Context, pkg: String, sizePx: Int = 192): Bitmap? = runCatching {
        c.packageManager.getApplicationIcon(pkg).toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    }.getOrNull()

    /** بيطلب تثبيت شورتكات على الشاشة الرئيسية بالأيقونة دي */
    fun pinShortcut(c: Context, bmp: Bitmap): Boolean {
        val sm = c.getSystemService(ShortcutManager::class.java) ?: return false
        if (!sm.isRequestPinShortcutSupported) return false
        val info = ShortcutInfo.Builder(c, "todo_notes_icon")
            .setShortLabel("Glass Todo")
            .setIcon(Icon.createWithBitmap(bmp))
            .setIntent(Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN))
            .build()
        return sm.requestPinShortcut(info, null)
    }
}
