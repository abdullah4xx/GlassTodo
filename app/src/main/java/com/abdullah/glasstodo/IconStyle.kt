package com.abdullah.glasstodo

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

enum class IconStyle(val label: String, val alias: String, val preview: Int) {
    GT("GlassTodo", "IconGt", R.drawable.prev_gt),
    GLASS("Glass", "IconGlass", R.drawable.prev_glass),
    ONEPLUS("OnePlus Dark", "IconOnePlus", R.drawable.prev_oneplus),
    AMOLED("AMOLED", "IconAmoled", R.drawable.prev_amoled),
    LIGHT("Light", "IconLight", R.drawable.prev_light)
}

object IconSwitcher {
    private fun cn(c: Context, s: IconStyle) = ComponentName(c.packageName, "${c.packageName}.${s.alias}")

    fun current(c: Context): IconStyle {
        val pm = c.packageManager
        return IconStyle.values().firstOrNull {
            pm.getComponentEnabledSetting(cn(c, it)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: IconStyle.GT
    }

    fun set(c: Context, style: IconStyle) {
        val pm = c.packageManager
        // نفعّل الجديد الأول عشان ما يختفيش الأيقونة
        pm.setComponentEnabledSetting(cn(c, style), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        IconStyle.values().filter { it != style }.forEach {
            pm.setComponentEnabledSetting(cn(c, it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }
}
