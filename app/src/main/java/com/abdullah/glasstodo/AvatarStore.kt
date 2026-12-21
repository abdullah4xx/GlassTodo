package com.abdullah.glasstodo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File

/**
 * صورة البروفايل: بتتنسخ جوه مجلد التطبيق وبتتقرا من هناك، مش من الـ URI اللي جاي من
 * المعرض (ده ممكن يتقفل بعد إعادة التشغيل). ومش بتتبعت للمزامنة: صورة شخصية مش مهمة.
 */
object AvatarStore {
    private const val PREFS = "profile_prefs"
    private const val KEY = "avatar_file"

    private fun file(c: Context) = File(c.filesDir, "avatar.jpg")

    fun path(c: Context): String? {
        val f = file(c)
        return if (f.exists() && f.length() > 0) f.absolutePath else null
    }

    /** بيقصّر الصورة لمربع صغير قبل الحفظ، فمش بنخزّن صورة ١٢ ميجا لبروفايل ٩٦ نقطة. */
    fun save(c: Context, uri: Uri): Boolean = runCatching {
        val input = c.contentResolver.openInputStream(uri) ?: return false
        val bmp = input.use { BitmapFactory.decodeStream(it) } ?: return false
        val side = minOf(bmp.width, bmp.height)
        val square = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
        val small = Bitmap.createScaledBitmap(square, 512, 512, true)
        file(c).outputStream().use { out -> small.compress(Bitmap.CompressFormat.JPEG, 88, out) }
        c.getSharedPreferences(PREFS, 0).edit().putString(KEY, file(c).absolutePath).apply()
        true
    }.getOrDefault(false)

    fun clear(c: Context) {
        runCatching { file(c).delete() }
        c.getSharedPreferences(PREFS, 0).edit().remove(KEY).apply()
    }

    fun image(c: Context): ImageBitmap? = runCatching {
        val f = file(c)
        if (!f.exists()) return null
        BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap()
    }.getOrNull()
}
