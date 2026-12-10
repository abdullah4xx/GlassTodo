package com.abdullah.glasstodo

import android.app.Application
import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * الـ Application class بتاعة التطبيق.
 * بتظبط مزامنة الخلفية: كل 15 دقيقة WorkManager بيحاول يزامن، والودجت بيتحدث بعدها.
 */
class GtApp : Application() {
    override fun onCreate() {
        super.onCreate()
        scheduleBackgroundSync(this)
    }

    companion object {
        private const val SYNC_WORK = "glasstodo-sync"
        private const val INTERVAL_MINUTES = 15L

        /** آمنة إنها تتنادى أكتر من مرة: نفس الاسم بيخلي المهمة واحدة بس. */
        fun scheduleBackgroundSync(c: Context) {
            val app = c.applicationContext
            val req = PeriodicWorkRequestBuilder<SyncWorker>(INTERVAL_MINUTES, TimeUnit.MINUTES).build()
            WorkManager.getInstance(app)
                .enqueueUniquePeriodicWork(SYNC_WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}

/** مزامنة واحدة في الخلفية على ثريد الـ worker (مش الـ main). */
class SyncWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result =
        if (TodoRepository.syncBlocking(applicationContext)) Result.success() else Result.retry()
}
