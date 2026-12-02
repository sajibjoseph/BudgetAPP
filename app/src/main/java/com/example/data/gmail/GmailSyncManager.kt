package com.example.data.gmail

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.firestore.FinanceRepository
import com.example.data.local.LocalSecurityStore
import com.example.data.model.AlertType
import com.example.data.model.TransactionType
import com.example.notifications.FinanceNotificationHelper
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.NumberFormat
import java.util.Locale

sealed interface GmailAuthCheckResult {
    data class Authorized(val accessToken: String) : GmailAuthCheckResult
    data class NeedsConsent(val pendingIntent: PendingIntent) : GmailAuthCheckResult
    data class Failed(val message: String) : GmailAuthCheckResult
}

data class GmailScanSummary(
    val scannedEmails: Int,
    val addedAccounts: Int,
    val addedCards: Int,
    val addedTransactions: Int,
    val gmailEmail: String
)

class GmailSyncManager(
    private val context: Context,
    private val repository: FinanceRepository,
    private val localStore: LocalSecurityStore,
    private val apiService: GmailApiService = GmailApiService.create()
) {
    private var lastAccessToken: String? = null

    suspend fun requestGmailAuthorization(): GmailAuthCheckResult {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(GmailApiService.GMAIL_READONLY_SCOPE)))
                .build()
            val result = Identity.getAuthorizationClient(context)
                .authorize(request)
                .await()

            when {
                result.hasResolution() && result.pendingIntent != null -> {
                    GmailAuthCheckResult.NeedsConsent(result.pendingIntent!!)
                }
                !result.accessToken.isNullOrBlank() -> {
                    lastAccessToken = result.accessToken
                    GmailAuthCheckResult.Authorized(result.accessToken!!)
                }
                else -> GmailAuthCheckResult.Failed("Gmail authorization did not return an access token.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("GmailSync", "Authorization request failed: ${e.message}", e)
            GmailAuthCheckResult.Failed(e.localizedMessage ?: "Unable to connect Gmail right now.")
        }
    }

    fun extractTokenFromIntent(intent: Intent?): Result<String> {
        return try {
            val authResult = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(intent)
            val token = authResult.accessToken
            if (!token.isNullOrBlank()) {
                lastAccessToken = token
                Result.success(token)
            } else {
                Result.failure(IllegalStateException("Gmail consent was not completed."))
            }
        } catch (e: Exception) {
            Log.w("GmailSync", "Failed to extract Gmail token from consent intent", e)
            Result.failure(e)
        }
    }

    suspend fun scanAndImport(
        accessToken: String,
        notificationsEnabled: Boolean
    ): Result<GmailScanSummary> = withContext(Dispatchers.IO) {
        try {
            val bearer = "Bearer $accessToken"
            val profileEmail = try {
                apiService.getProfile(bearer).emailAddress.orEmpty()
            } catch (_: Exception) {
                ""
            }

            val listResponse = apiService.listMessages(
                bearerToken = bearer,
                query = GmailApiService.FINANCIAL_SEARCH_QUERY,
                maxResults = 30
            )
            val messageRefs = listResponse.messages.orEmpty()
            val existingIds = repository.getExistingGmailMessageIds()
            val unseenRefs = messageRefs.filter { it.id !in existingIds }.take(25)

            val details = mutableListOf<GmailMessageDetail>()
            for (ref in unseenRefs) {
                try {
                    details.add(apiService.getMessage(bearer, ref.id, "full"))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("GmailSync", "Skipping message ${ref.id}: ${e.message}")
                }
            }

            val parsed = GmailFinanceParser.parseMessages(details, existingIds)
            var addedAccounts = 0
            var addedCards = 0
            var addedTransactions = 0

            for (account in parsed.accounts) {
                if (repository.saveAccount(account).isSuccess) addedAccounts++
            }
            for (card in parsed.creditCards) {
                if (repository.saveCreditCard(card).isSuccess) addedCards++
            }
            for (tx in parsed.transactions) {
                if (repository.saveTransaction(tx).isSuccess) {
                    addedTransactions++
                    if (notificationsEnabled && addedTransactions <= 3) {
                        FinanceNotificationHelper.notifyTransaction(
                            context = context,
                            merchant = tx.merchant,
                            amount = tx.amount,
                            isIncome = tx.type == TransactionType.INCOME.wireValue,
                            sourceLabel = "Gmail Auto-Scan"
                        )
                    }
                }
            }

            localStore.setGmailDisconnectedLocally(false)
            val nowMs = System.currentTimeMillis()
            repository.updatePreferences { prefs ->
                prefs.copy(
                    gmailConnected = true,
                    gmailAutoScanEnabled = true,
                    gmailEmail = profileEmail.ifBlank { prefs.gmailEmail },
                    lastGmailSyncEpochMs = nowMs
                )
            }

            val totalNew = addedAccounts + addedCards + addedTransactions
            if (totalNew > 0) {
                val summaryMsg = buildString {
                    append("Imported ")
                    val parts = mutableListOf<String>()
                    if (addedTransactions > 0) parts.add("$addedTransactions transaction(s)")
                    if (addedCards > 0) parts.add("$addedCards credit card bill(s)")
                    if (addedAccounts > 0) parts.add("$addedAccounts bank statement(s)")
                    append(parts.joinToString(", "))
                    append(" from Gmail.")
                }
                repository.addAlert(
                    title = "Gmail Auto-Scan Complete",
                    message = summaryMsg,
                    alertType = AlertType.GMAIL_SYNC
                )
            }

            Result.success(
                GmailScanSummary(
                    scannedEmails = messageRefs.size,
                    addedAccounts = addedAccounts,
                    addedCards = addedCards,
                    addedTransactions = addedTransactions,
                    gmailEmail = profileEmail
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("GmailSync", "Gmail scan failed", e)
            Result.failure(e)
        }
    }

    suspend fun disconnectGmail(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val tokenToRevoke = lastAccessToken
            lastAccessToken = null
            if (!tokenToRevoke.isNullOrBlank()) {
                try {
                    val client = OkHttpClient()
                    val body = FormBody.Builder().add("token", tokenToRevoke).build()
                    val req = Request.Builder()
                        .url("https://oauth2.googleapis.com/revoke")
                        .post(body)
                        .build()
                    client.newCall(req).execute().close()
                } catch (e: Exception) {
                    Log.w("GmailSync", "Best-effort OAuth token revoke failed: ${e.message}")
                }
            }
            localStore.setGmailDisconnectedLocally(true)
            repository.updatePreferences { prefs ->
                prefs.copy(
                    gmailConnected = false,
                    gmailAutoScanEnabled = false,
                    gmailEmail = ""
                )
            }
            repository.addAlert(
                title = "Gmail Disconnected",
                message = "Automatic Gmail statement scanning has been disabled. Your previously saved records remain until you choose to delete them.",
                alertType = AlertType.GMAIL_SYNC
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("GmailSync", "Failed to disconnect Gmail", e)
            Result.failure(e)
        }
    }

    companion object {
        fun formatMoney(amount: Double): String =
            NumberFormat.getCurrencyInstance(Locale.US).format(amount)
    }
}
