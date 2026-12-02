package com.example.notifications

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
import com.example.R
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

object FinanceNotificationHelper {

    const val CHANNEL_TRANSACTIONS = "clearledger_transactions"
    const val CHANNEL_CARD_DUES = "clearledger_card_dues"
    const val CHANNEL_BUDGET_ALERTS = "clearledger_budget_alerts"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channels = listOf(
            NotificationChannel(
                CHANNEL_TRANSACTIONS,
                "Transaction Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time alerts when transactions are logged or detected via Gmail scan"
            },
            NotificationChannel(
                CHANNEL_CARD_DUES,
                "Credit Card Due Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Timely reminders before credit card payment due dates"
            },
            NotificationChannel(
                CHANNEL_BUDGET_ALERTS,
                "Budget & Spending Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when monthly category spending approaches or exceeds your budget"
            }
        )
        channels.forEach { manager.createNotificationChannel(it) }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyTransaction(context: Context, merchant: String, amount: Double, isIncome: Boolean, sourceLabel: String) {
        val formatted = formatCurrency(amount)
        val sign = if (isIncome) "+" else "-"
        val title = if (isIncome) "Income Received: $sign$formatted" else "Transaction Alert: $sign$formatted"
        val body = "$merchant ($sourceLabel)"
        postNotification(
            context = context,
            channelId = CHANNEL_TRANSACTIONS,
            notificationId = abs(("tx_$merchant$amount").hashCode()) % 90_000 + 1000,
            title = title,
            body = body
        )
    }

    fun notifyCardDue(context: Context, cardName: String, balance: Double, daysUntilDue: Int) {
        val formatted = formatCurrency(balance)
        val dueText = when {
            daysUntilDue < 0 -> "overdue by ${abs(daysUntilDue)} day(s)"
            daysUntilDue == 0 -> "due today"
            daysUntilDue == 1 -> "due tomorrow"
            else -> "due in $daysUntilDue days"
        }
        postNotification(
            context = context,
            channelId = CHANNEL_CARD_DUES,
            notificationId = abs(("card_$cardName").hashCode()) % 90_000 + 2000,
            title = "Credit Card Payment Reminder",
            body = "$cardName ($formatted) is $dueText."
        )
    }

    fun notifyBudgetThreshold(context: Context, category: String, spent: Double, limit: Double, percent: Int) {
        val title = if (percent >= 100) "$category Budget Exceeded" else "$category Budget at $percent%"
        val body = "Spent ${formatCurrency(spent)} of ${formatCurrency(limit)} monthly limit."
        postNotification(
            context = context,
            channelId = CHANNEL_BUDGET_ALERTS,
            notificationId = abs(("budget_$category").hashCode()) % 90_000 + 3000,
            title = title,
            body = body
        )
    }

    private fun postNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    private fun formatCurrency(amount: Double): String {
        return NumberFormat.getCurrencyInstance(Locale.US).format(amount)
    }
}
