package com.abdullah.glasstodo

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * فحص الإصدارات في الخلفية: بيشوف آخر إصدار، بينزّل الـ APK، وبعدين بيبلّغ
 * إن التحديث جاهز — من غير ما يفتح التطبيق.
 *
 * كل ده صامت: مفيش إشعار لو مفيش جديد، ومفيش إشعار لو التحميل فشل (الفشل مش
 * خبر)، وإشعار واحد لكل إصدار مش لكل فحص.
 */
class UpdateWorker(app: Context, params: WorkerParameters) : Worker(app, params) {
    override fun doWork(): Result {
        val ok = runCatching { Updater.backgroundUpdate(applicationContext) }.getOrDefault(false)
        // لو الشبكة كانت السبب، بنسيب WorkManager يعيد المحاولة بعدين
        return if (ok) Result.success() else Result.retry()
    }

    companion object {
        private const val NAME = "gt_update_check"


        /** نفس الشغل بالظبط، بس من غير ما نستنى الدورة: للاختبار فقط. */
        fun runNow(c: Context) {
            runCatching {
                val req = androidx.work.OneTimeWorkRequestBuilder<UpdateWorker>()
                    .setConstraints(
                        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                    )
                    .build()
                WorkManager.getInstance(c.applicationContext)
                    .enqueueUniqueWork("gt_update_now", androidx.work.ExistingWorkPolicy.REPLACE, req)
            }
        }

        fun schedule(c: Context) {
            runCatching {
                val req = PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS)
                    .setConstraints(
                        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                    )
                    .setBackoffCriteria(androidx.work.BackoffPolicy.LINEAR, 30, TimeUnit.MINUTES)
                    .build()
                WorkManager.getInstance(c.applicationContext)
                    .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
            }
        }
    }
}
