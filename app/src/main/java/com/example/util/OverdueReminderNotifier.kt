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
import com.example.data.model.InvoiceStatus
import com.example.ui.components.Formatters
import com.oistars.billings.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Sends grouped overdue invoice reminder notifications with daily deduplication.
 * Safe across API 24-36+; checks POST_NOTIFICATIONS runtime permission on Android 13+.
 */
object OverdueReminderNotifier {

    const val CHANNEL_ID = "overdue_invoice_reminders"
    private const val NOTIFICATION_ID = 4102
    private const val PREFS_NAME = "oistars_reminder_prefs"
    private const val KEY_LAST_NOTIFIED_DAY = "last_notified_day"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Overdue Invoice Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily alerts for unpaid invoices past their due date"
            }
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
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
            "1 Overdue Invoice"
        } else {
            "${overdue.size} Overdue Invoices"
        }
        val body = "Total overdue: ${Formatters.formatCurrency(totalDue, currency)}. Tap to review and send reminders."

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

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
}
