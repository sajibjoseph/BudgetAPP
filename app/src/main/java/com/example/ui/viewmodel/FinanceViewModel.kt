package com.example.ui.viewmodel

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.FinanceRepository
import com.example.data.gmail.CsvStatementParser
import com.example.data.gmail.GmailAuthCheckResult
import com.example.data.gmail.GmailSyncManager
import com.example.data.local.LocalSecurityStore
import com.example.data.model.AlertType
import com.example.data.model.BankAccount
import com.example.data.model.CategoryBudget
import com.example.data.model.CreditCardBill
import com.example.data.model.DataSource
import com.example.data.model.FinanceAlert
import com.example.data.model.FinanceTransaction
import com.example.data.model.LoanAccount
import com.example.data.model.LoanType
import com.example.data.model.TransactionType
import com.example.data.model.UiState
import com.example.data.model.UserPreferences
import com.example.domain.loan.DebtComparisonReport
import com.example.domain.loan.EmiCalculationResult
import com.example.domain.loan.LoanCalculatorEngine
import com.example.notifications.FinanceNotificationHelper
import com.example.worker.GmailAutoScanWorker
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

data class YearMonthKey(val year: Int, val monthZeroBased: Int) {
    fun previous(): YearMonthKey =
        if (monthZeroBased == 0) YearMonthKey(year - 1, 11) else YearMonthKey(year, monthZeroBased - 1)

    fun next(): YearMonthKey =
        if (monthZeroBased == 11) YearMonthKey(year + 1, 0) else YearMonthKey(year, monthZeroBased + 1)
}

data class CategorySpendingSlice(
    val category: String,
    val amount: Double,
    val percentage: Float
)

data class MonthlyCashFlowPoint(
    val year: Int,
    val monthZeroBased: Int,
    val income: Double,
    val expense: Double
)

data class LoanCalculatorUiState(
    val loanName: String = "New Loan Plan",
    val loanType: LoanType = LoanType.AUTO,
    val principal: Double = 25000.0,
    val annualRate: Double = 6.5,
    val termMonths: Int = 60,
    val extraMonthlyPayment: Double = 150.0,
    val result: EmiCalculationResult = LoanCalculatorEngine.calculateEmiAndSchedule(25000.0, 6.5, 60, 150.0)
)

data class DashboardUiState(
    val accounts: List<BankAccount> = emptyList(),
    val creditCards: List<CreditCardBill> = emptyList(),
    val transactions: List<FinanceTransaction> = emptyList(),
    val budgets: List<CategoryBudget> = emptyList(),
    val loans: List<LoanAccount> = emptyList(),
    val alerts: List<FinanceAlert> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val selectedMonth: YearMonthKey = currentYearMonth(),
    val selectedCategoryFilter: String? = null,
    val isSyncingGmail: Boolean = false,
    val isDeletingAll: Boolean = false,
    val errorMessage: String? = null
) {
    val totalBankBalance: Double get() = accounts.sumOf { it.balance }
    val unpaidCreditCardTotal: Double get() = creditCards.filter { !it.paid }.sumOf { it.statementBalance }
    val unreadAlertCount: Int get() = alerts.count { !it.read }

    val selectedMonthTransactions: List<FinanceTransaction>
        get() = transactions.filter { tx ->
            val cal = Calendar.getInstance().apply { timeInMillis = tx.transactionEpochMs }
            cal.get(Calendar.YEAR) == selectedMonth.year &&
                cal.get(Calendar.MONTH) == selectedMonth.monthZeroBased
        }

    val selectedMonthExpense: Double
        get() = selectedMonthTransactions
            .filter { it.type == TransactionType.EXPENSE.wireValue }
            .sumOf { it.amount }

    val selectedMonthIncome: Double
        get() = selectedMonthTransactions
            .filter { it.type == TransactionType.INCOME.wireValue }
            .sumOf { it.amount }

    val categorySlices: List<CategorySpendingSlice>
        get() {
            val expenses = selectedMonthTransactions.filter { it.type == TransactionType.EXPENSE.wireValue }
            val total = expenses.sumOf { it.amount }
            if (total <= 0.0) return emptyList()
            return expenses
                .groupBy { it.category }
                .map { (cat, list) ->
                    val sum = list.sumOf { it.amount }
                    CategorySpendingSlice(cat, sum, (sum / total).toFloat())
                }
                .sortedByDescending { it.amount }
        }

    val sixMonthTrend: List<MonthlyCashFlowPoint>
        get() {
            val months = mutableListOf<YearMonthKey>()
            var cursor = selectedMonth
            repeat(6) {
                months.add(0, cursor)
                cursor = cursor.previous()
            }
            return months.map { ym ->
                val monthTxs = transactions.filter { tx ->
                    val cal = Calendar.getInstance().apply { timeInMillis = tx.transactionEpochMs }
                    cal.get(Calendar.YEAR) == ym.year && cal.get(Calendar.MONTH) == ym.monthZeroBased
                }
                MonthlyCashFlowPoint(
                    year = ym.year,
                    monthZeroBased = ym.monthZeroBased,
                    income = monthTxs.filter { it.type == TransactionType.INCOME.wireValue }.sumOf { it.amount },
                    expense = monthTxs.filter { it.type == TransactionType.EXPENSE.wireValue }.sumOf { it.amount }
                )
            }
        }

    companion object {
        fun currentYearMonth(): YearMonthKey {
            val cal = Calendar.getInstance()
            return YearMonthKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
        }
    }
}

class FinanceViewModel(
    private val appContext: Context,
    private val repository: FinanceRepository,
    private val localStore: LocalSecurityStore
) : ViewModel() {

    private val gmailSyncManager = GmailSyncManager(appContext, repository, localStore)

    private val _selectedMonth = MutableStateFlow(DashboardUiState.currentYearMonth())
    private val _selectedCategoryFilter = MutableStateFlow<String?>(null)
    private val _isSyncingGmail = MutableStateFlow(false)
    private val _isDeletingAll = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _pendingGmailConsent = MutableStateFlow<PendingIntent?>(null)
    val pendingGmailConsent: StateFlow<PendingIntent?> = _pendingGmailConsent.asStateFlow()

    private val _calculatorState = MutableStateFlow(LoanCalculatorUiState())
    val calculatorState: StateFlow<LoanCalculatorUiState> = _calculatorState.asStateFlow()

    private val _extraDebtPayment = MutableStateFlow(200.0)
    val extraDebtPayment: StateFlow<Double> = _extraDebtPayment.asStateFlow()

    private fun <T> Flow<T>.toSafeUiState(fallbackError: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                emit(UiState.Error(root.message ?: fallbackError))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private val accountsState = repository.observeAccounts().toSafeUiState("Failed to load bank statements")
    private val cardsState = repository.observeCreditCards().toSafeUiState("Failed to load credit cards")
    private val transactionsState = repository.observeTransactions().toSafeUiState("Failed to load transactions")
    private val budgetsState = repository.observeBudgets().toSafeUiState("Failed to load budgets")
    private val loansState = repository.observeLoans().toSafeUiState("Failed to load loans")
    private val alertsState = repository.observeAlerts().toSafeUiState("Failed to load alerts")
    private val prefsState = repository.observePreferences().toSafeUiState("Failed to load preferences")

    private val coreDataFlow = combine(
        accountsState,
        cardsState,
        transactionsState,
        budgetsState,
        loansState
    ) { acc, cards, txs, budgets, loans ->
        CoreFinanceBundle(acc, cards, txs, budgets, loans)
    }

    private val metaDataFlow = combine(
        alertsState,
        prefsState,
        _selectedMonth,
        _selectedCategoryFilter,
        combine(_isSyncingGmail, _isDeletingAll) { sync, del -> sync to del }
    ) { alerts, prefs, month, catFilter, flags ->
        MetaFinanceBundle(alerts, prefs, month, catFilter, flags.first, flags.second)
    }

    val uiState: StateFlow<DashboardUiState> = combine(coreDataFlow, metaDataFlow) { core, meta ->
        val firstError = listOf(core.acc, core.cards, core.txs, core.budgets, core.loans, meta.alerts, meta.prefs)
            .filterIsInstance<UiState.Error>()
            .firstOrNull()?.message

        val prefs = (meta.prefs as? UiState.Success)?.data ?: UserPreferences()
        DashboardUiState(
            accounts = (core.acc as? UiState.Success)?.data.orEmpty(),
            creditCards = (core.cards as? UiState.Success)?.data.orEmpty(),
            transactions = (core.txs as? UiState.Success)?.data.orEmpty(),
            budgets = (core.budgets as? UiState.Success)?.data.orEmpty(),
            loans = (core.loans as? UiState.Success)?.data.orEmpty(),
            alerts = (meta.alerts as? UiState.Success)?.data.orEmpty(),
            preferences = prefs,
            selectedMonth = meta.month,
            selectedCategoryFilter = meta.catFilter,
            isSyncingGmail = meta.syncingGmail,
            isDeletingAll = meta.deletingAll,
            errorMessage = firstError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DashboardUiState()
    )

    val debtComparisonReport: StateFlow<DebtComparisonReport> = combine(
        uiState.map { it.loans },
        _extraDebtPayment
    ) { loans, extra ->
        LoanCalculatorEngine.compareMultiLoanStrategies(loans, extra)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = LoanCalculatorEngine.compareMultiLoanStrategies(emptyList(), 200.0)
    )

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun consumePendingGmailConsent() {
        _pendingGmailConsent.value = null
    }

    fun previousMonth() {
        _selectedMonth.update { it.previous() }
        _selectedCategoryFilter.value = null
    }

    fun nextMonth() {
        _selectedMonth.update { it.next() }
        _selectedCategoryFilter.value = null
    }

    fun selectCategoryFilter(category: String?) {
        _selectedCategoryFilter.value = if (_selectedCategoryFilter.value == category) null else category
    }

    // --- Manual Data Entry & CRUD ---

    fun saveAccount(account: BankAccount) {
        viewModelScope.launch {
            repository.saveAccount(account).onSuccess {
                _statusMessage.value = "Saved ${account.accountName}"
            }.onFailure {
                _statusMessage.value = it.message ?: "Unable to save account"
            }
        }
    }

    fun deleteAccount(accountId: String) {
        viewModelScope.launch {
            repository.deleteAccount(accountId).onSuccess {
                _statusMessage.value = "Bank statement deleted"
            }.onFailure {
                _statusMessage.value = it.message ?: "Unable to delete statement"
            }
        }
    }

    fun saveCreditCard(card: CreditCardBill) {
        viewModelScope.launch {
            repository.saveCreditCard(card).onSuccess {
                _statusMessage.value = "Saved ${card.cardName}"
                val prefs = uiState.value.preferences
                val days = ((card.dueDateEpochMs - System.currentTimeMillis()) / 86_400_000L).toInt()
                if (!card.paid && prefs.notificationsEnabled && days <= maxOf(card.reminderDays, prefs.dueReminderDays)) {
                    FinanceNotificationHelper.notifyCardDue(appContext, card.cardName, card.statementBalance, days)
                    repository.addAlert(
                        title = "Upcoming Credit Card Due",
                        message = "${card.cardName} (${GmailSyncManager.formatMoney(card.statementBalance)}) due soon.",
                        alertType = AlertType.CARD_DUE
                    )
                }
            }.onFailure {
                _statusMessage.value = it.message ?: "Unable to save credit card"
            }
        }
    }

    fun toggleCreditCardPaid(card: CreditCardBill) {
        viewModelScope.launch {
            val nextPaid = !card.paid
            repository.toggleCreditCardPaid(card.id, nextPaid).onSuccess {
                _statusMessage.value = if (nextPaid) "${card.cardName} marked as paid" else "${card.cardName} marked as unpaid"
            }.onFailure {
                _statusMessage.value = it.message ?: "Unable to update card status"
            }
        }
    }

    fun deleteCreditCard(cardId: String) {
        viewModelScope.launch {
            repository.deleteCreditCard(cardId).onSuccess {
                _statusMessage.value = "Credit card bill deleted"
            }.onFailure {
                _statusMessage.value = it.message ?: "Unable to delete credit card"
            }
        }
    }

    fun saveTransaction(tx: FinanceTransaction) {
        viewModelScope.launch {
            val stateSnapshot = uiState.value
            repository.saveTransaction(tx).onSuccess {
                _statusMessage.value = "Transaction saved"
                val prefs = stateSnapshot.preferences
                val isIncome = tx.type == TransactionType.INCOME.wireValue

                if (prefs.notificationsEnabled) {
                    FinanceNotificationHelper.notifyTransaction(
                        context = appContext,
                        merchant = tx.merchant,
                        amount = tx.amount,
                        isIncome = isIncome,
                        sourceLabel = DataSource.fromWire(tx.source).displayLabel
                    )
                }

                if (!isIncome && prefs.largeExpenseThreshold > 0.0 && tx.amount >= prefs.largeExpenseThreshold) {
                    repository.addAlert(
                        title = "Large Expense Logged",
                        message = "${tx.merchant}: ${GmailSyncManager.formatMoney(tx.amount)} in ${tx.category}",
                        alertType = AlertType.TRANSACTION
                    )
                }

                // Evaluate category budget threshold for current month
                if (!isIncome) {
                    val budget = stateSnapshot.budgets.firstOrNull { it.category == tx.category }
                    if (budget != null && budget.monthlyLimit > 0.0) {
                        val currentSpent = stateSnapshot.selectedMonthTransactions
                            .filter { it.type == TransactionType.EXPENSE.wireValue && it.category == tx.category }
                            .sumOf { it.amount } + tx.amount
                        val pct = ((currentSpent / budget.monthlyLimit) * 100.0).toInt()
                        if (pct >= budget.alertThresholdPercent) {
                            if (prefs.notificationsEnabled) {
                                FinanceNotificationHelper.notifyBudgetThreshold(
                                    appContext,
                                    tx.category,
                                    currentSpent,
                                    budget.monthlyLimit,
                                    pct
                                )
                            }
                            repository.addAlert(
                                title = "${tx.category} Budget at $pct%",
                                message = "Spent ${GmailSyncManager.formatMoney(currentSpent)} of ${GmailSyncManager.formatMoney(budget.monthlyLimit)}.",
                                alertType = AlertType.BUDGET_WARNING
                            )
                        }
                    }
                }
            }.onFailure {
                _statusMessage.value = it.message ?: "Unable to save transaction"
            }
        }
    }

    fun deleteTransaction(txId: String) {
        viewModelScope.launch {
            repository.deleteTransaction(txId).onSuccess {
                _statusMessage.value = "Transaction deleted"
            }.onFailure {
                _statusMessage.value = it.message ?: "Unable to delete transaction"
            }
        }
    }

    fun saveBudget(category: String, monthlyLimit: Double, thresholdPercent: Int = 80) {
        viewModelScope.launch {
            repository.saveBudget(category, monthlyLimit, thresholdPercent).onSuccess {
                _statusMessage.value = "$category monthly budget updated"
            }.onFailure {
                _statusMessage.value = it.message ?: "Unable to save budget"
            }
        }
    }

    fun deleteBudget(budgetId: String) {
        viewModelScope.launch {
            repository.deleteBudget(budgetId).onSuccess {
                _statusMessage.value = "Budget removed"
            }.onFailure {
                _statusMessage.value = it.message ?: "Unable to delete budget"
            }
        }
    }

    fun saveLoan(loan: LoanAccount) {
        viewModelScope.launch {
            repository.saveLoan(loan).onSuccess {
                _statusMessage.value = "Saved ${loan.loanName}"
            }.onFailure {
                _statusMessage.value = it.message ?: "Unable to save loan"
            }
        }
    }

    fun deleteLoan(loanId: String) {
        viewModelScope.launch {
            repository.deleteLoan(loanId).onSuccess {
                _statusMessage.value = "Loan removed"
            }.onFailure {
                _statusMessage.value = it.message ?: "Unable to delete loan"
            }
        }
    }

    // --- Loan Calculator & Payoff Simulator ---

    fun updateCalculator(
        loanName: String? = null,
        loanType: LoanType? = null,
        principal: Double? = null,
        annualRate: Double? = null,
        termMonths: Int? = null,
        extraMonthlyPayment: Double? = null
    ) {
        _calculatorState.update { curr ->
            val nextPrincipal = (principal ?: curr.principal).coerceIn(500.0, 2_000_000.0)
            val nextRate = (annualRate ?: curr.annualRate).coerceIn(0.0, 36.0)
            val nextTerm = (termMonths ?: curr.termMonths).coerceIn(6, 480)
            val nextExtra = (extraMonthlyPayment ?: curr.extraMonthlyPayment).coerceIn(0.0, 25_000.0)
            curr.copy(
                loanName = loanName ?: curr.loanName,
                loanType = loanType ?: curr.loanType,
                principal = nextPrincipal,
                annualRate = nextRate,
                termMonths = nextTerm,
                extraMonthlyPayment = nextExtra,
                result = LoanCalculatorEngine.calculateEmiAndSchedule(
                    principal = nextPrincipal,
                    annualRatePercent = nextRate,
                    termMonths = nextTerm,
                    extraMonthlyPayment = nextExtra
                )
            )
        }
    }

    fun saveCalculatorToPortfolio() {
        val calc = _calculatorState.value
        val loan = LoanAccount(
            loanName = calc.loanName.trim().ifBlank { "${calc.loanType.displayLabel} Plan" },
            loanType = calc.loanType.wireValue,
            originalPrincipal = calc.principal,
            remainingBalance = calc.principal,
            annualInterestRate = calc.annualRate,
            monthlyPayment = calc.result.monthlyEmi.coerceAtLeast(1.0),
            remainingMonths = calc.termMonths,
            dueDayOfMonth = 15
        )
        saveLoan(loan)
    }

    fun setExtraDebtPayment(extra: Double) {
        _extraDebtPayment.value = extra.coerceIn(0.0, 5000.0)
    }

    // --- Gmail Auto-Scan: Connect, Scan, Disconnect ---

    fun connectOrScanGmail() {
        if (_isSyncingGmail.value) return
        viewModelScope.launch {
            _isSyncingGmail.value = true
            when (val result = gmailSyncManager.requestGmailAuthorization()) {
                is GmailAuthCheckResult.NeedsConsent -> {
                    _isSyncingGmail.value = false
                    _pendingGmailConsent.value = result.pendingIntent
                }
                is GmailAuthCheckResult.Authorized -> {
                    runGmailScanWithToken(result.accessToken)
                }
                is GmailAuthCheckResult.Failed -> {
                    _isSyncingGmail.value = false
                    _statusMessage.value = result.message
                }
            }
        }
    }

    fun handleGmailConsentResult(intent: Intent?) {
        val tokenResult = gmailSyncManager.extractTokenFromIntent(intent)
        tokenResult.onSuccess { token ->
            viewModelScope.launch {
                _isSyncingGmail.value = true
                runGmailScanWithToken(token)
            }
        }.onFailure {
            _isSyncingGmail.value = false
            _statusMessage.value = it.message ?: "Gmail connection was cancelled"
        }
    }

    private suspend fun runGmailScanWithToken(accessToken: String) {
        val notify = uiState.value.preferences.notificationsEnabled
        val scanResult = gmailSyncManager.scanAndImport(accessToken, notify)
        _isSyncingGmail.value = false
        scanResult.onSuccess { summary ->
            GmailAutoScanWorker.schedule(appContext)
            val totalNew = summary.addedTransactions + summary.addedCards + summary.addedAccounts
            _statusMessage.value = if (totalNew > 0) {
                "Gmail synced: +${summary.addedTransactions} tx, +${summary.addedCards} cards, +${summary.addedAccounts} statements"
            } else {
                "Gmail connected (${summary.scannedEmails} recent emails checked — all up to date)"
            }
        }.onFailure { err ->
            _statusMessage.value = err.message ?: "Gmail scan failed. Check connection and try again."
        }
    }

    fun disconnectGmail() {
        viewModelScope.launch {
            GmailAutoScanWorker.cancel(appContext)
            gmailSyncManager.disconnectGmail().onSuccess {
                _statusMessage.value = "Gmail disconnected and auto-scan stopped"
            }.onFailure {
                _statusMessage.value = it.message ?: "Unable to disconnect Gmail"
            }
        }
    }

    fun setGmailAutoScanEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) GmailAutoScanWorker.schedule(appContext) else GmailAutoScanWorker.cancel(appContext)
            repository.updatePreferences { it.copy(gmailAutoScanEnabled = enabled) }
        }
    }

    // --- CSV Statement Import (SAF, Zero Storage Permissions) ---

    fun importCsvFile(uri: Uri) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.IO) {
                try {
                    appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        CsvStatementParser.parseCsv(stream)
                    }.orEmpty()
                } catch (_: Exception) {
                    emptyList()
                }
            }
            if (parsed.isEmpty()) {
                _statusMessage.value = "No valid rows found in CSV file. Expected Date, Merchant, Amount columns."
                return@launch
            }
            var saved = 0
            for (tx in parsed) {
                if (repository.saveTransaction(tx).isSuccess) saved++
            }
            repository.addAlert(
                title = "CSV Statement Imported",
                message = "Imported $saved transaction(s) from CSV statement.",
                alertType = AlertType.TRANSACTION
            )
            _statusMessage.value = "Imported $saved transaction(s) from CSV"
        }
    }

    fun importPastedEmailText(subject: String, bodyText: String, sender: String = "Bank Alert") {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.Default) {
                com.example.data.gmail.GmailFinanceParser.parseRawEmailText(subject, bodyText, sender)
            }
            var addedTx = 0
            var addedCards = 0
            var addedAcc = 0
            parsed.accounts.forEach { if (repository.saveAccount(it).isSuccess) addedAcc++ }
            parsed.creditCards.forEach { if (repository.saveCreditCard(it).isSuccess) addedCards++ }
            parsed.transactions.forEach { tx ->
                if (repository.saveTransaction(tx).isSuccess) {
                    addedTx++
                    if (uiState.value.preferences.notificationsEnabled) {
                        FinanceNotificationHelper.notifyTransaction(
                            context = appContext,
                            merchant = tx.merchant,
                            amount = tx.amount,
                            isIncome = tx.type == TransactionType.INCOME.wireValue,
                            sourceLabel = "Email Paste"
                        )
                    }
                }
            }
            val total = addedTx + addedCards + addedAcc
            _statusMessage.value = if (total > 0) {
                "Imported from email: +$addedTx tx, +$addedCards card(s), +$addedAcc statement(s)"
            } else {
                "Could not detect an amount or balance in the pasted email text."
            }
        }
    }

    // --- Security, Preferences, Alerts & Delete All Data ---

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            localStore.setBiometricLock(enabled)
            repository.updatePreferences { it.copy(biometricLockEnabled = enabled) }
            _statusMessage.value = if (enabled) "Biometric app lock enabled" else "Biometric app lock disabled"
        }
    }

    fun togglePrivacyMask() {
        val next = !uiState.value.preferences.privacyMaskEnabled
        viewModelScope.launch {
            localStore.setPrivacyMask(next)
            repository.updatePreferences { it.copy(privacyMaskEnabled = next) }
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            localStore.setThemeMode(mode)
            repository.updatePreferences { it.copy(themeMode = mode) }
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updatePreferences { it.copy(notificationsEnabled = enabled) }
            if (enabled) {
                GmailAutoScanWorker.schedule(appContext)
            }
        }
    }

    fun setLargeExpenseThreshold(threshold: Double) {
        viewModelScope.launch {
            repository.updatePreferences { it.copy(largeExpenseThreshold = threshold) }
        }
    }

    fun setDueReminderDays(days: Int) {
        viewModelScope.launch {
            repository.updatePreferences { it.copy(dueReminderDays = days.coerceIn(1, 14)) }
        }
    }

    fun markAllAlertsRead() {
        val unreadIds = uiState.value.alerts.filter { !it.read }.map { it.id }
        if (unreadIds.isEmpty()) return
        viewModelScope.launch {
            repository.markAllAlertsRead(unreadIds)
        }
    }

    fun deleteAllData() {
        if (_isDeletingAll.value) return
        viewModelScope.launch {
            _isDeletingAll.value = true
            repository.deleteAllUserData().onSuccess { count ->
                _statusMessage.value = if (count > 0) {
                    "Deleted all $count financial record(s) from your account"
                } else {
                    "All financial data is already cleared"
                }
            }.onFailure {
                _statusMessage.value = it.message ?: "Failed to delete all data"
            }
            _isDeletingAll.value = false
        }
    }
}

private data class CoreFinanceBundle(
    val acc: UiState<List<BankAccount>>,
    val cards: UiState<List<CreditCardBill>>,
    val txs: UiState<List<FinanceTransaction>>,
    val budgets: UiState<List<CategoryBudget>>,
    val loans: UiState<List<LoanAccount>>
)

private data class MetaFinanceBundle(
    val alerts: UiState<List<FinanceAlert>>,
    val prefs: UiState<UserPreferences>,
    val month: YearMonthKey,
    val catFilter: String?,
    val syncingGmail: Boolean,
    val deletingAll: Boolean
)
