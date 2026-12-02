package com.example.ui.components

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object FinanceFormatters {

    fun currency(amount: Double, masked: Boolean = false): String {
        if (masked) return "••••••"
        return NumberFormat.getCurrencyInstance(Locale.US).format(amount)
    }

    fun compactCurrency(amount: Double, masked: Boolean = false): String {
        if (masked) return "••••"
        val absVal = abs(amount)
        val sign = if (amount < 0) "-" else ""
        return when {
            absVal >= 1_000_000 -> String.format(Locale.US, "%s$%.1fM", sign, absVal / 1_000_000.0)
            absVal >= 1_000 -> String.format(Locale.US, "%s$%.1fk", sign, absVal / 1_000.0)
            else -> String.format(Locale.US, "%s$%.0f", sign, absVal)
        }
    }

    fun shortDate(epochMs: Long): String {
        if (epochMs <= 0L) return "Not set"
        return SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(epochMs))
    }

    fun shortDateTime(epochMs: Long): String {
        if (epochMs <= 0L) return "Never"
        return SimpleDateFormat("MMM d, h:mm a", Locale.US).format(Date(epochMs))
    }

    fun monthYearLabel(year: Int, monthZeroBased: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time)
    }

    fun shortMonthLabel(year: Int, monthZeroBased: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return SimpleDateFormat("MMM", Locale.US).format(cal.time)
    }

    fun futureMonthYear(monthsFromNow: Int): String {
        if (monthsFromNow <= 0) return "Now"
        val cal = Calendar.getInstance()
        cal.add(Calendar.MONTH, monthsFromNow)
        return SimpleDateFormat("MMM yyyy", Locale.US).format(cal.time)
    }

    fun daysUntil(targetEpochMs: Long): Int {
        val diff = targetEpochMs - System.currentTimeMillis()
        return (diff / 86_400_000L).toInt()
    }

    fun dueCountdownLabel(dueDateEpochMs: Long, paid: Boolean): String {
        if (paid) return "Paid"
        val days = daysUntil(dueDateEpochMs)
        return when {
            days < 0 -> "Overdue ${abs(days)}d"
            days == 0 -> "Due today"
            days == 1 -> "Due tomorrow"
            else -> "Due in ${days}d"
        }
    }
}
