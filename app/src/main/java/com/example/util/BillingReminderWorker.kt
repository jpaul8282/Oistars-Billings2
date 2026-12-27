package com.example.util

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.util.concurrent.TimeUnit

/**
 * Daily background worker checking overdue unpaid invoices and active retainers
 * due within the next 3 days. Sends deduplicated local notifications without needing the app open.
 */
class BillingReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val db = AppDatabase.getDatabase(applicationContext, scope)
            val invoices = db.invoiceDao().getAllInvoicesOnce()
            val subscriptions = db.subscriptionDao().getAllSubscriptionsOnce()

            OverdueReminderNotifier.notifyOverdueIfNeeded(
                context = applicationContext,
                invoices = invoices,
                forceNotify = false
            )
            OverdueReminderNotifier.notifyDueRetainersIfNeeded(
                context = applicationContext,
                subscriptions = subscriptions,
                forceNotify = false
            )
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

object BillingReminderScheduler {
    private const val UNIQUE_WORK_NAME = "oistars_daily_billing_reminders"

    fun scheduleDaily(context: Context) {
        val request = PeriodicWorkRequestBuilder<BillingReminderWorker>(24, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
