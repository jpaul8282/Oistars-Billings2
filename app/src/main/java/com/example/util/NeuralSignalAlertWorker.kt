package com.example.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.data.local.AppDatabase
import com.example.data.service.LocalNeuralSignalService
import com.example.data.service.MarketDataFeedService
import com.oistars.billings.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Optional periodic WorkManager alert check for the Neural Trading Bot.
 * Strictly notifies the user when a signal meets their confidence threshold — NEVER auto-executes orders.
 */
class NeuralSignalAlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val db = AppDatabase.getDatabase(applicationContext, scope)
            val cfg = db.botConfigDao().getConfigOnce() ?: return Result.success()
            if (!cfg.signalAlertsEnabled || !cfg.enabled || cfg.killSwitch) {
                return Result.success()
            }
            if (!OverdueReminderNotifier.hasNotificationPermission(applicationContext)) {
                return Result.success()
            }

            val prices = MarketDataFeedService.fetchLatest()
            val price = prices.priceForSymbol(cfg.symbol)
            val signal = LocalNeuralSignalService.predict(cfg.symbol, latestPrice = price)
            if (signal.confidence >= cfg.minConfidence) {
                postSignalNotification(
                    context = applicationContext,
                    symbol = signal.symbol,
                    side = signal.side,
                    confidencePct = (signal.confidence * 100).toInt(),
                    price = signal.suggestedPrice,
                    modeLabel = cfg.activeMode
                )
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun postSignalNotification(
        context: Context,
        symbol: String,
        side: String,
        confidencePct: Int,
        price: Double,
        modeLabel: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.neural_alert_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.neural_alert_channel_desc)
            }
            nm.createNotificationChannel(channel)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            7,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = context.getString(R.string.neural_alert_notif_title, side, symbol)
        val body = context.getString(
            R.string.neural_alert_notif_body,
            confidencePct,
            String.format(Locale.US, "%.2f", price),
            modeLabel
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notif)
        }
    }

    companion object {
        const val CHANNEL_ID = "neural_signal_alerts"
        private const val NOTIFICATION_ID = 4208
    }
}

object NeuralSignalAlertScheduler {
    private const val UNIQUE_WORK_NAME = "oistars_neural_signal_alerts"

    fun sync(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (enabled) {
            val req = PeriodicWorkRequestBuilder<NeuralSignalAlertWorker>(6, TimeUnit.HOURS).build()
            wm.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        } else {
            wm.cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
