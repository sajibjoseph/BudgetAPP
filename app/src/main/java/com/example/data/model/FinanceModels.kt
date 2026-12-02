package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

object FinanceCategories {
    val EXPENSE_CATEGORIES = listOf(
        "Dining",
        "Groceries",
        "Housing",
        "Utilities",
        "Transport",
        "Shopping",
        "Health",
        "Entertainment",
        "Travel",
        "Subscriptions",
        "Other"
    )
    val ALL_CATEGORIES = EXPENSE_CATEGORIES + "Income"

    fun normalize(raw: String): String {
        return ALL_CATEGORIES.firstOrNull { it.equals(raw.trim(), ignoreCase = true) } ?: "Other"
    }
}

enum class DataSource(val wireValue: String, val displayLabel: String) {
    GMAIL("GMAIL", "Gmail Scan"),
    CSV("CSV", "CSV Import"),
    MANUAL("MANUAL", "Manual");

    companion object {
        fun fromWire(raw: String): DataSource =
            entries.firstOrNull { it.wireValue == raw } ?: MANUAL
    }
}

enum class AccountType(val wireValue: String, val displayLabel: String) {
    CHECKING("CHECKING", "Checking"),
    SAVINGS("SAVINGS", "Savings"),
    INVESTMENT("INVESTMENT", "Investment");

    companion object {
        fun fromWire(raw: String): AccountType =
            entries.firstOrNull { it.wireValue == raw } ?: CHECKING
    }
}

enum class TransactionType(val wireValue: String, val displayLabel: String) {
    EXPENSE("EXPENSE", "Expense"),
    INCOME("INCOME", "Income");

    companion object {
        fun fromWire(raw: String): TransactionType =
            entries.firstOrNull { it.wireValue == raw } ?: EXPENSE
    }
}

enum class LoanType(val wireValue: String, val displayLabel: String) {
    MORTGAGE("MORTGAGE", "Mortgage"),
    AUTO("AUTO", "Auto Loan"),
    STUDENT("STUDENT", "Student Loan"),
    PERSONAL("PERSONAL", "Personal Loan"),
    CREDIT_CARD("CREDIT_CARD", "Card Balance");

    companion object {
        fun fromWire(raw: String): LoanType =
            entries.firstOrNull { it.wireValue == raw } ?: PERSONAL
    }
}

enum class AlertType(val wireValue: String) {
    TRANSACTION("TRANSACTION"),
    CARD_DUE("CARD_DUE"),
    BUDGET_WARNING("BUDGET_WARNING"),
    GMAIL_SYNC("GMAIL_SYNC");

    companion object {
        fun fromWire(raw: String): AlertType =
            entries.firstOrNull { it.wireValue == raw } ?: TRANSACTION
    }
}

@Keep
@IgnoreExtraProperties
data class BankAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accountName: String = "",
    val institution: String = "",
    val lastFour: String = "",
    val accountType: String = AccountType.CHECKING.wireValue,
    val balance: Double = 0.0,
    val statementPeriod: String = "",
    val monthlyInflow: Double = 0.0,
    val monthlyOutflow: Double = 0.0,
    val source: String = DataSource.MANUAL.wireValue,
    val gmailMessageId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CreditCardBill(
    @DocumentId val id: String = "",
    val userId: String = "",
    val cardName: String = "",
    val issuer: String = "",
    val lastFour: String = "",
    val statementBalance: Double = 0.0,
    val minimumDue: Double = 0.0,
    val creditLimit: Double = 0.0,
    val dueDateEpochMs: Long = 0L,
    val paid: Boolean = false,
    val reminderDays: Int = 3,
    val source: String = DataSource.MANUAL.wireValue,
    val gmailMessageId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinanceTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val merchant: String = "",
    val amount: Double = 0.0,
    val type: String = TransactionType.EXPENSE.wireValue,
    val category: String = "Other",
    val accountLabel: String = "",
    val transactionEpochMs: Long = 0L,
    val source: String = DataSource.MANUAL.wireValue,
    val notes: String = "",
    val gmailMessageId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CategoryBudget(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "Dining",
    val monthlyLimit: Double = 500.0,
    val alertThresholdPercent: Int = 80,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LoanAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val loanName: String = "",
    val loanType: String = LoanType.PERSONAL.wireValue,
    val originalPrincipal: Double = 0.0,
    val remainingBalance: Double = 0.0,
    val annualInterestRate: Double = 0.0,
    val monthlyPayment: Double = 0.0,
    val remainingMonths: Int = 12,
    val dueDayOfMonth: Int = 1,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinanceAlert(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val message: String = "",
    val alertType: String = AlertType.TRANSACTION.wireValue,
    val alertEpochMs: Long = 0L,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "default",
    val userId: String = "",
    val biometricLockEnabled: Boolean = false,
    val privacyMaskEnabled: Boolean = false,
    val gmailConnected: Boolean = false,
    val gmailAutoScanEnabled: Boolean = false,
    val gmailEmail: String = "",
    val lastGmailSyncEpochMs: Long = 0L,
    val notificationsEnabled: Boolean = true,
    val largeExpenseThreshold: Double = 250.0,
    val dueReminderDays: Int = 3,
    val themeMode: String = "SYSTEM",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
