package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.local.InvoiceEntity
import com.example.data.local.SubscriptionEntity
import com.example.data.model.InvoiceStatus
import com.example.data.model.SubscriptionStatus
import com.example.ui.components.Formatters
import com.oistars.billings.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Sends grouped overdue invoice and upcoming retainer reminder notifications
 * with daily deduplication. Safe across API 24-36+; checks POST_NOTIFICATIONS on Android 13+.
 */
object OverdueReminderNotifier {

    const val CHANNEL_ID = "overdue_invoice_reminders"
    const val RETAINER_CHANNEL_ID = "retainer_due_reminders"
    private const val NOTIFICATION_ID = 4102
    private const val RETAINER_NOTIFICATION_ID = 4103
    private const val PREFS_NAME = "oistars_reminder_prefs"
    private const val KEY_LAST_NOTIFIED_DAY = "last_notified_day"
    private const val KEY_LAST_RETAINER_DAY = "last_retainer_day"
    private const val THREE_DAYS_MS = 3L * 24L * 60L * 60L * 1000L

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val overdueChannel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_overdue_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_overdue_channel_desc)
            }
            val retainerChannel = NotificationChannel(
                RETAINER_CHANNEL_ID,
                context.getString(R.string.notif_retainer_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_retainer_channel_desc)
            }
            nm.createNotificationChannel(overdueChannel)
            nm.createNotificationChannel(retainerChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyOverdueIfNeeded(
        context: Context,
        invoices: List<InvoiceEntity>,
        forceNotify: Boolean = false
    ): Boolean {
        val overdue = invoices.filter { it.invoiceStatus == InvoiceStatus.OVERDUE && it.balanceDue > 0.0 }
        if (overdue.isEmpty()) return false
        if (!hasNotificationPermission(context)) return false

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (!forceNotify && prefs.getString(KEY_LAST_NOTIFIED_DAY, null) == todayKey) {
            return false
        }

        ensureChannel(context)
        val totalDue = overdue.sumOf { it.balanceDue }
        val currency = overdue.firstOrNull()?.currency ?: "EUR"
        val title = if (overdue.size == 1) {
            context.getString(R.string.notif_overdue_title_single)
        } else {
            context.getString(R.string.notif_overdue_title_multi, overdue.size)
        }
        val body = context.getString(
            R.string.notif_overdue_body,
            Formatters.formatCurrency(totalDue, currency)
        )

        val pendingIntent = buildOpenAppPendingIntent(context, requestCode = 0)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            prefs.edit().putString(KEY_LAST_NOTIFIED_DAY, todayKey).apply()
            true
        }.getOrDefault(false)
    }

    fun notifyDueRetainersIfNeeded(
        context: Context,
        subscriptions: List<SubscriptionEntity>,
        nowMs: Long = System.currentTimeMillis(),
        forceNotify: Boolean = false
    ): Boolean {
        val thresholdMs = nowMs + THREE_DAYS_MS
        val dueSoon = subscriptions.filter { sub ->
            sub.subscriptionStatus == SubscriptionStatus.ACTIVE &&
                sub.nextBillingDate > 0L &&
                sub.nextBillingDate <= thresholdMs
        }
        if (dueSoon.isEmpty()) return false
        if (!hasNotificationPermission(context)) return false

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
        if (!forceNotify && prefs.getString(KEY_LAST_RETAINER_DAY, null) == todayKey) {
            return false
        }

        ensureChannel(context)
        val totalDue = dueSoon.sumOf { it.amount }
        val currency = dueSoon.firstOrNull()?.currency ?: "EUR"
        val title = if (dueSoon.size == 1) {
            context.getString(R.string.notif_retainer_title_single)
        } else {
            context.getString(R.string.notif_retainer_title_multi, dueSoon.size)
        }
        val body = context.getString(
            R.string.notif_retainer_body,
            Formatters.formatCurrency(totalDue, currency)
        )

        val pendingIntent = buildOpenAppPendingIntent(context, requestCode = 1)
        val notification = NotificationCompat.Builder(context, RETAINER_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(RETAINER_NOTIFICATION_ID, notification)
            prefs.edit().putString(KEY_LAST_RETAINER_DAY, todayKey).apply()
            true
        }.getOrDefault(false)
    }

    private fun buildOpenAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
