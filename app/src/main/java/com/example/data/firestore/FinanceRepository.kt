package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.model.AccountType
import com.example.data.model.AlertType
import com.example.data.model.BankAccount
import com.example.data.model.CategoryBudget
import com.example.data.model.CreditCardBill
import com.example.data.model.DataSource
import com.example.data.model.FinanceAlert
import com.example.data.model.FinanceCategories
import com.example.data.model.FinanceTransaction
import com.example.data.model.LoanAccount
import com.example.data.model.LoanType
import com.example.data.model.TransactionType
import com.example.data.model.UserPreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FinanceRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> observeUserCollection(
        subcollection: String,
        clazz: Class<T>,
        orderByField: String? = null,
        descending: Boolean = false
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/$subcollection"
        val baseQuery: Query = userDoc(uid).collection(subcollection).let { ref ->
            if (orderByField != null) {
                ref.orderBy(
                    orderByField,
                    if (descending) Query.Direction.DESCENDING else Query.Direction.ASCENDING
                )
            } else {
                ref
            }
        }
        emitAll(
            baseQuery.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAccounts(): Flow<List<BankAccount>> =
        observeUserCollection("accounts", BankAccount::class.java)

    fun observeCreditCards(): Flow<List<CreditCardBill>> =
        observeUserCollection("creditCards", CreditCardBill::class.java, "dueDateEpochMs", descending = false)

    fun observeTransactions(): Flow<List<FinanceTransaction>> =
        observeUserCollection("transactions", FinanceTransaction::class.java, "transactionEpochMs", descending = true)

    fun observeBudgets(): Flow<List<CategoryBudget>> =
        observeUserCollection("budgets", CategoryBudget::class.java)

    fun observeLoans(): Flow<List<LoanAccount>> =
        observeUserCollection("loans", LoanAccount::class.java)

    fun observeAlerts(): Flow<List<FinanceAlert>> =
        observeUserCollection("alerts", FinanceAlert::class.java, "alertEpochMs", descending = true)

    fun observePreferences(): Flow<UserPreferences> = flow {
        val uid = requireUserId()
        val path = "users/$uid/preferences/default"
        emitAll(
            userDoc(uid).collection("preferences").document("default")
                .snapshots()
                .map { doc ->
                    if (doc.exists()) {
                        doc.toObject(
                            UserPreferences::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: UserPreferences(userId = uid)
                    } else {
                        UserPreferences(userId = uid)
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveAccount(account: BankAccount): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/accounts"
        return try {
            val uid = requireUserId()
            val cleanName = account.accountName.trim().take(80)
            val cleanInst = account.institution.trim().take(80)
            val cleanPeriod = account.statementPeriod.trim().ifBlank { "Current Statement" }.take(40)
            val cleanLastFour = account.lastFour.filter { it.isDigit() }.takeLast(4)
            require(cleanName.isNotBlank()) { "Account name is required" }
            require(cleanInst.isNotBlank()) { "Institution name is required" }

            val col = userDoc(uid).collection("accounts")
            val isUpdate = account.id.isNotBlank()
            val docRef = if (isUpdate) col.document(account.id) else col.document()
            docPath = docRef.path

            val base = mutableMapOf<String, Any?>(
                "accountName" to cleanName,
                "institution" to cleanInst,
                "lastFour" to cleanLastFour,
                "accountType" to AccountType.fromWire(account.accountType).wireValue,
                "balance" to account.balance.coerceIn(-100_000_000.0, 1_000_000_000.0),
                "statementPeriod" to cleanPeriod,
                "monthlyInflow" to account.monthlyInflow.coerceIn(0.0, 100_000_000.0),
                "monthlyOutflow" to account.monthlyOutflow.coerceIn(0.0, 100_000_000.0),
                "source" to DataSource.fromWire(account.source).wireValue,
                "gmailMessageId" to account.gmailMessageId?.take(128),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isUpdate) {
                docRef.update(base.filterValues { it != null }).await()
            } else {
                base["userId"] = uid
                base["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(base.filterValues { it != null }).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAccount(accountId: String): Result<Unit> = deleteDoc("accounts", accountId)

    suspend fun saveCreditCard(card: CreditCardBill): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/creditCards"
        return try {
            val uid = requireUserId()
            val cleanName = card.cardName.trim().take(80)
            val cleanIssuer = card.issuer.trim().take(80)
            val cleanLastFour = card.lastFour.filter { it.isDigit() }.takeLast(4)
            require(cleanName.isNotBlank()) { "Card name is required" }
            require(cleanIssuer.isNotBlank()) { "Card issuer is required" }

            val col = userDoc(uid).collection("creditCards")
            val isUpdate = card.id.isNotBlank()
            val docRef = if (isUpdate) col.document(card.id) else col.document()
            docPath = docRef.path

            val base = mutableMapOf<String, Any?>(
                "cardName" to cleanName,
                "issuer" to cleanIssuer,
                "lastFour" to cleanLastFour,
                "statementBalance" to card.statementBalance.coerceIn(0.0, 100_000_000.0),
                "minimumDue" to card.minimumDue.coerceIn(0.0, 100_000_000.0),
                "creditLimit" to card.creditLimit.coerceIn(0.0, 100_000_000.0),
                "dueDateEpochMs" to card.dueDateEpochMs.coerceAtLeast(0L),
                "paid" to card.paid,
                "reminderDays" to card.reminderDays.coerceIn(0, 30),
                "source" to DataSource.fromWire(card.source).wireValue,
                "gmailMessageId" to card.gmailMessageId?.take(128),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isUpdate) {
                docRef.update(base.filterValues { it != null }).await()
            } else {
                base["userId"] = uid
                base["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(base.filterValues { it != null }).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleCreditCardPaid(cardId: String, paid: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/creditCards/$cardId"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("creditCards").document(cardId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "paid" to paid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCreditCard(cardId: String): Result<Unit> = deleteDoc("creditCards", cardId)

    suspend fun saveTransaction(tx: FinanceTransaction): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/transactions"
        return try {
            val uid = requireUserId()
            val cleanMerchant = tx.merchant.trim().take(100)
            val cleanAccount = tx.accountLabel.trim().ifBlank { "Primary Account" }.take(80)
            val cleanNotes = tx.notes.trim().take(300)
            require(cleanMerchant.isNotBlank()) { "Merchant or title is required" }
            require(tx.amount > 0.0 && tx.amount <= 100_000_000.0) { "Amount must be greater than 0" }

            val col = userDoc(uid).collection("transactions")
            val isUpdate = tx.id.isNotBlank()
            val docRef = if (isUpdate) col.document(tx.id) else col.document()
            docPath = docRef.path

            val base = mutableMapOf<String, Any?>(
                "merchant" to cleanMerchant,
                "amount" to tx.amount,
                "type" to TransactionType.fromWire(tx.type).wireValue,
                "category" to FinanceCategories.normalize(tx.category),
                "accountLabel" to cleanAccount,
                "transactionEpochMs" to tx.transactionEpochMs.coerceAtLeast(0L),
                "source" to DataSource.fromWire(tx.source).wireValue,
                "notes" to cleanNotes,
                "gmailMessageId" to tx.gmailMessageId?.take(128),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isUpdate) {
                docRef.update(base.filterValues { it != null }).await()
            } else {
                base["userId"] = uid
                base["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(base.filterValues { it != null }).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(txId: String): Result<Unit> = deleteDoc("transactions", txId)

    suspend fun saveBudget(category: String, monthlyLimit: Double, thresholdPercent: Int = 80): Result<Unit> {
        val cleanCat = FinanceCategories.normalize(category)
        val docId = "budget_${cleanCat.replace(" ", "_")}"
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/budgets/$docId"
        return try {
            val uid = requireUserId()
            require(monthlyLimit > 0.0 && monthlyLimit <= 10_000_000.0) { "Budget limit must be positive" }
            val docRef = userDoc(uid).collection("budgets").document(docId)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "monthlyLimit" to monthlyLimit,
                        "alertThresholdPercent" to thresholdPercent.coerceIn(10, 100),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "category" to cleanCat,
                        "monthlyLimit" to monthlyLimit,
                        "alertThresholdPercent" to thresholdPercent.coerceIn(10, 100),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBudget(budgetId: String): Result<Unit> = deleteDoc("budgets", budgetId)

    suspend fun saveLoan(loan: LoanAccount): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/loans"
        return try {
            val uid = requireUserId()
            val cleanName = loan.loanName.trim().take(80)
            require(cleanName.isNotBlank()) { "Loan name is required" }
            require(loan.originalPrincipal > 0.0) { "Principal must be greater than 0" }
            require(loan.monthlyPayment > 0.0) { "Monthly payment must be greater than 0" }

            val col = userDoc(uid).collection("loans")
            val isUpdate = loan.id.isNotBlank()
            val docRef = if (isUpdate) col.document(loan.id) else col.document()
            docPath = docRef.path

            val base = mutableMapOf<String, Any>(
                "loanName" to cleanName,
                "loanType" to LoanType.fromWire(loan.loanType).wireValue,
                "originalPrincipal" to loan.originalPrincipal.coerceIn(1.0, 100_000_000.0),
                "remainingBalance" to loan.remainingBalance.coerceIn(0.0, 100_000_000.0),
                "annualInterestRate" to loan.annualInterestRate.coerceIn(0.0, 100.0),
                "monthlyPayment" to loan.monthlyPayment.coerceIn(1.0, 10_000_000.0),
                "remainingMonths" to loan.remainingMonths.coerceIn(1, 600),
                "dueDayOfMonth" to loan.dueDayOfMonth.coerceIn(1, 31),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isUpdate) {
                docRef.update(base).await()
            } else {
                base["userId"] = uid
                base["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(base).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteLoan(loanId: String): Result<Unit> = deleteDoc("loans", loanId)

    suspend fun addAlert(title: String, message: String, alertType: AlertType): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/alerts"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("alerts").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to title.trim().take(100).ifBlank { "Finance Alert" },
                    "message" to message.trim().take(300).ifBlank { "New account activity" },
                    "alertType" to alertType.wireValue,
                    "alertEpochMs" to System.currentTimeMillis(),
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markAllAlertsRead(alertIds: List<String>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/alerts"
        return try {
            val uid = requireUserId()
            val col = userDoc(uid).collection("alerts")
            alertIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id ->
                    batch.update(
                        col.document(id),
                        mapOf("read" to true, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePreferences(transform: (UserPreferences) -> UserPreferences): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/preferences/default"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("preferences").document("default")
            docPath = docRef.path
            val snap = docRef.get().await()
            val current = if (snap.exists()) {
                snap.toObject(UserPreferences::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: UserPreferences(userId = uid)
            } else {
                UserPreferences(userId = uid)
            }
            val next = transform(current)
            val theme = next.themeMode.takeIf { it in listOf("SYSTEM", "LIGHT", "DARK") } ?: "SYSTEM"
            val fields = mutableMapOf<String, Any>(
                "biometricLockEnabled" to next.biometricLockEnabled,
                "privacyMaskEnabled" to next.privacyMaskEnabled,
                "gmailConnected" to next.gmailConnected,
                "gmailAutoScanEnabled" to next.gmailAutoScanEnabled,
                "gmailEmail" to next.gmailEmail.trim().take(120),
                "lastGmailSyncEpochMs" to next.lastGmailSyncEpochMs.coerceAtLeast(0L),
                "notificationsEnabled" to next.notificationsEnabled,
                "largeExpenseThreshold" to next.largeExpenseThreshold.coerceIn(0.0, 10_000_000.0),
                "dueReminderDays" to next.dueReminderDays.coerceIn(1, 30),
                "themeMode" to theme,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (snap.exists()) {
                docRef.update(fields).await()
            } else {
                fields["userId"] = uid
                fields["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(fields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun getExistingGmailMessageIds(): Set<String> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return emptySet()
        val ids = mutableSetOf<String>()
        for (colName in listOf("transactions", "creditCards", "accounts")) {
            try {
                val snap = userDoc(uid).collection(colName).get().await()
                snap.documents.forEach { doc ->
                    val gmId = doc.getString("gmailMessageId")
                    if (!gmId.isNullOrBlank()) ids.add(gmId)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.LIST, "users/$uid/$colName")
            }
        }
        return ids
    }

    suspend fun deleteAllUserData(): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}"
        return try {
            val uid = requireUserId()
            var deletedCount = 0
            val collections = listOf("accounts", "creditCards", "transactions", "budgets", "loans", "alerts")
            for (colName in collections) {
                docPath = "users/$uid/$colName"
                val snap = userDoc(uid).collection(colName).get().await()
                val docs = snap.documents
                docs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                    deletedCount += chunk.size
                }
            }
            updatePreferences { it.copy(lastGmailSyncEpochMs = 0L) }
            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun deleteDoc(subcollection: String, docId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/$subcollection/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank()) { "Document ID cannot be blank" }
            val ref = userDoc(uid).collection(subcollection).document(docId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
