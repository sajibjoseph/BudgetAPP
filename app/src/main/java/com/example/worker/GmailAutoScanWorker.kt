package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.firestore.FinanceRepository
import com.example.data.gmail.GmailAuthCheckResult
import com.example.data.gmail.GmailSyncManager
import com.example.data.local.LocalSecurityStore
import com.example.notifications.FinanceNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class GmailAutoScanWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val currentUser = Firebase.auth.currentUser
        if (currentUser == null || currentUser.uid.isBlank()) {
            return Result.success()
        }

        val repository = FinanceRepository(applicationContext)
        val localStore = LocalSecurityStore(applicationContext)
        val localPrefs = localStore.prefsFlow.first()

        return try {
            val prefs = repository.observePreferences().first()

            // 1. Silent Gmail background auto-scan when connected & enabled
            if (prefs.gmailConnected && prefs.gmailAutoScanEnabled && !localPrefs.gmailDisconnectedLocally) {
                val syncManager = GmailSyncManager(applicationContext, repository, localStore)
                when (val auth = syncManager.requestGmailAuthorization()) {
                    is GmailAuthCheckResult.Authorized -> {
                        syncManager.scanAndImport(auth.accessToken, prefs.notificationsEnabled)
                    }
                    else -> {
                        Log.d("GmailWorker", "Silent Gmail token not available in background")
                    }
                }
            }

            // 2. Check upcoming credit card dues and post compliant local reminders
            if (prefs.notificationsEnabled) {
                val cards = repository.observeCreditCards().first()
                val now = System.currentTimeMillis()
                cards.filter { !it.paid && it.statementBalance > 0.0 }.forEach { card ->
                    val diffDays = ((card.dueDateEpochMs - now) / 86_400_000L).toInt()
                    val threshold = maxOf(card.reminderDays, prefs.dueReminderDays)
                    if (diffDays <= threshold) {
                        FinanceNotificationHelper.notifyCardDue(
                            context = applicationContext,
                            cardName = card.cardName,
                            balance = card.statementBalance,
                            daysUntilDue = diffDays
                        )
                    }
                }
            }

            Result.success()
        } catch (e: Exception) {
            Log.w("GmailWorker", "Background financial check encountered an issue: ${e.message}")
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "clearledger_periodic_finance_sync"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<GmailAutoScanWorker>(1, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
