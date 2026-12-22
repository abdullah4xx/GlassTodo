package com.abdullah.glasstodo

import android.app.Application

class GtApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppVersion.appContext = this
        // أي كراش بيتكتب في ملف، وسطر في البروفايل بيبعته في دوسة
        CrashLog.install(this)
        // بتتظبط مرة واحدة وبتفضل شغالة بعد كده حتى لو التطبيق مقفول
        SyncWorker.schedule(this)
        // فحص الإصدارات في الخلفية: بينزّل ويبلّغ من غير ما التطبيق يتفتح
        UpdateWorker.schedule(this)
        // النسخة القديمة من كلمة السر (مخزن مش مربوط بالبصمة) بتتمسح مرة واحدة
        PasswordVault.purgeLegacy(this)
    }
}
