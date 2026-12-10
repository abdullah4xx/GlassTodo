package com.abdullah.glasstodo

import android.app.Application

class GtApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // بتتظبط مرة واحدة وبتفضل شغالة بعد كده حتى لو التطبيق مقفول
        SyncWorker.schedule(this)
    }
}
