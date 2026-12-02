package com.example.data.gmail

import android.util.Base64
import com.example.data.model.AccountType
import com.example.data.model.BankAccount
import com.example.data.model.CreditCardBill
import com.example.data.model.DataSource
import com.example.data.model.FinanceCategories
import com.example.data.model.FinanceTransaction
import com.example.data.model.TransactionType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class ParsedGmailBatch(
    val accounts: List<BankAccount>,
    val creditCards: List<CreditCardBill>,
    val transactions: List<FinanceTransaction>,
    val scannedMessageCount: Int
)

object GmailFinanceParser {

    private val currencyRegex = Regex("""(?:\$|USD\s?)([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{2})?|[0-9]+(?:\.[0-9]{2}))""")
    private val lastFourRegex = Regex("""(?:ending\s+in|ending|acct|account|card|\*{2,4}|x{2,4})[\s:#-]*([0-9]{4})\b""", RegexOption.IGNORE_CASE)
    private val dueDateRegex = Regex(
        """(?:due\s+(?:date|by|on)|payment\s+due)[:\s-]*([A-Za-z]{3,9}\s+\d{1,2},?\s*\d{2,4}|\d{1,2}/\d{1,2}/\d{2,4})""",
        RegexOption.IGNORE_CASE
    )
    private val minDueRegex = Regex(
        """(?:minimum\s+(?:payment|due)|min\.?\s+due)[:\s]*\$?\s*([0-9,]+(?:\.[0-9]{2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val balanceRegex = Regex(
        """(?:statement\s+balance|new\s+balance|ending\s+balance|current\s+balance|total\s+balance)[:\s]*\$?\s*([0-9,]+(?:\.[0-9]{2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val merchantRegex = Regex(
        """(?:at|to|from|merchant[:\s]+)\s+([A-Za-z0-9&'._\- ]{2,40})""",
        RegexOption.IGNORE_CASE
    )

    fun parseRawEmailText(subject: String, bodyText: String, sender: String = "Email Import"): ParsedGmailBatch {
        val syntheticMsg = GmailMessageDetail(
            id = "pasted_${System.currentTimeMillis()}",
            snippet = bodyText,
            internalDate = System.currentTimeMillis().toString(),
            payload = GmailPayload(
                mimeType = "text/plain",
                headers = listOf(
                    GmailHeader("Subject", subject.ifBlank { "Financial Alert" }),
                    GmailHeader("From", sender.ifBlank { "Bank Alert" })
                ),
                body = GmailBody(
                    data = Base64.encodeToString(
                        bodyText.toByteArray(Charsets.UTF_8),
                        Base64.URL_SAFE or Base64.NO_WRAP
                    )
                )
            )
        )
        val parsed = parseMessages(listOf(syntheticMsg), emptySet())
        return parsed.copy(
            accounts = parsed.accounts.map { it.copy(source = DataSource.MANUAL.wireValue, gmailMessageId = null) },
            creditCards = parsed.creditCards.map { it.copy(source = DataSource.MANUAL.wireValue, gmailMessageId = null) },
            transactions = parsed.transactions.map { it.copy(source = DataSource.MANUAL.wireValue, gmailMessageId = null) }
        )
    }

    fun parseMessages(messages: List<GmailMessageDetail>, existingGmailIds: Set<String>): ParsedGmailBatch {
        val accounts = mutableListOf<BankAccount>()
        val cards = mutableListOf<CreditCardBill>()
        val transactions = mutableListOf<FinanceTransaction>()

        for (msg in messages) {
            if (msg.id in existingGmailIds) continue

            val subject = headerValue(msg.payload, "Subject").orEmpty()
            val from = headerValue(msg.payload, "From").orEmpty()
            val bodyText = extractPlainText(msg.payload).ifBlank { msg.snippet.orEmpty() }
            val combined = "$subject\n$bodyText"
            val lower = combined.lowercase(Locale.US)
            val epochMs = msg.internalDate?.toLongOrNull() ?: System.currentTimeMillis()
            val institution = extractInstitution(from, subject)
            val lastFour = lastFourRegex.find(combined)?.groupValues?.getOrNull(1).orEmpty()

            val isCreditCardNotice = (lower.contains("credit card") || lower.contains("card statement") ||
                lower.contains("payment due") || lower.contains("minimum due")) &&
                (balanceRegex.containsMatchIn(combined) || dueDateRegex.containsMatchIn(combined) || currencyRegex.containsMatchIn(combined))

            val isBankStatement = !isCreditCardNotice &&
                (lower.contains("bank statement") || lower.contains("monthly statement") ||
                    lower.contains("checking statement") || lower.contains("savings statement") ||
                    lower.contains("ending balance")) &&
                (balanceRegex.containsMatchIn(combined) || currencyRegex.containsMatchIn(combined))

            when {
                isCreditCardNotice -> {
                    val balance = balanceRegex.find(combined)?.groupValues?.getOrNull(1)?.toCleanDouble()
                        ?: currencyRegex.find(combined)?.groupValues?.getOrNull(1)?.toCleanDouble()
                        ?: continue
                    if (balance <= 0.0) continue
                    val minDue = minDueRegex.find(combined)?.groupValues?.getOrNull(1)?.toCleanDouble()
                        ?: (balance * 0.03).coerceAtLeast(25.0).coerceAtMost(balance)
                    val dueEpoch = parseDueDate(dueDateRegex.find(combined)?.groupValues?.getOrNull(1))
                        ?: (epochMs + 14L * 86_400_000L)

                    cards.add(
                        CreditCardBill(
                            cardName = buildCardName(institution, lastFour),
                            issuer = institution,
                            lastFour = lastFour,
                            statementBalance = balance,
                            minimumDue = minDue,
                            creditLimit = (balance * 4.0).coerceAtLeast(5000.0),
                            dueDateEpochMs = dueEpoch,
                            paid = lower.contains("payment received") || lower.contains("thank you for your payment"),
                            reminderDays = 3,
                            source = DataSource.GMAIL.wireValue,
                            gmailMessageId = msg.id
                        )
                    )
                }

                isBankStatement -> {
                    val balance = balanceRegex.find(combined)?.groupValues?.getOrNull(1)?.toCleanDouble()
                        ?: currencyRegex.find(combined)?.groupValues?.getOrNull(1)?.toCleanDouble()
                        ?: continue
                    val accountType = when {
                        lower.contains("savings") -> AccountType.SAVINGS
                        lower.contains("invest") || lower.contains("brokerage") -> AccountType.INVESTMENT
                        else -> AccountType.CHECKING
                    }
                    val periodLabel = SimpleDateFormat("MMM yyyy", Locale.US).format(epochMs)
                    accounts.add(
                        BankAccount(
                            accountName = "$institution ${accountType.displayLabel}",
                            institution = institution,
                            lastFour = lastFour,
                            accountType = accountType.wireValue,
                            balance = balance,
                            statementPeriod = periodLabel,
                            monthlyInflow = 0.0,
                            monthlyOutflow = 0.0,
                            source = DataSource.GMAIL.wireValue,
                            gmailMessageId = msg.id
                        )
                    )
                }

                else -> {
                    val amount = currencyRegex.find(combined)?.groupValues?.getOrNull(1)?.toCleanDouble()
                        ?: continue
                    if (amount <= 0.0 || amount > 10_000_000.0) continue

                    val isIncome = lower.contains("direct deposit") ||
                        lower.contains("credited") ||
                        lower.contains("payroll") ||
                        lower.contains("refund received") ||
                        lower.contains("deposit received")

                    val merchant = extractMerchant(subject, bodyText, institution)
                    val category = if (isIncome) "Income" else inferCategory("$merchant $subject $bodyText")
                    val accountLabel = if (lastFour.isNotBlank()) "$institution ••••$lastFour" else institution

                    transactions.add(
                        FinanceTransaction(
                            merchant = merchant.take(100),
                            amount = amount,
                            type = if (isIncome) TransactionType.INCOME.wireValue else TransactionType.EXPENSE.wireValue,
                            category = FinanceCategories.normalize(category),
                            accountLabel = accountLabel.take(80),
                            transactionEpochMs = epochMs,
                            source = DataSource.GMAIL.wireValue,
                            notes = subject.take(240),
                            gmailMessageId = msg.id
                        )
                    )
                }
            }
        }

        return ParsedGmailBatch(
            accounts = accounts,
            creditCards = cards,
            transactions = transactions,
            scannedMessageCount = messages.size
        )
    }

    private fun headerValue(payload: GmailPayload?, name: String): String? {
        return payload?.headers?.firstOrNull { it.name.equals(name, ignoreCase = true) }?.value
    }

    private fun extractPlainText(payload: GmailPayload?): String {
        if (payload == null) return ""
        if (payload.mimeType.equals("text/plain", ignoreCase = true) && !payload.body?.data.isNullOrBlank()) {
            return decodeBase64Url(payload.body!!.data!!)
        }
        payload.parts?.forEach { part ->
            val text = extractPlainText(part)
            if (text.isNotBlank()) return text
        }
        if (!payload.body?.data.isNullOrBlank()) {
            return decodeBase64Url(payload.body!!.data!!).replace(Regex("<[^>]+>"), " ")
        }
        return ""
    }

    private fun decodeBase64Url(encoded: String): String {
        return try {
            val decoded = Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP)
            String(decoded, Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    private fun extractInstitution(from: String, subject: String): String {
        val displayName = from.substringBefore("<").trim().replace("\"", "")
        if (displayName.length in 2..40 && !displayName.contains("@")) {
            return displayName.replace(Regex("(?i)\\b(alerts?|notifications?|no-?reply|support|team)\\b"), "")
                .trim()
                .ifBlank { "Bank Account" }
        }
        val domain = from.substringAfter("@", "").substringBefore(">").substringBefore(".")
        if (domain.length >= 2) {
            return domain.replaceFirstChar { it.uppercaseChar() }
        }
        return subject.split(" ").firstOrNull()?.take(30)?.ifBlank { "Bank Account" } ?: "Bank Account"
    }

    private fun buildCardName(institution: String, lastFour: String): String {
        return if (lastFour.isNotBlank()) "$institution Card ••••$lastFour" else "$institution Credit Card"
    }

    private fun extractMerchant(subject: String, body: String, fallback: String): String {
        val candidate = merchantRegex.find(subject)?.groupValues?.getOrNull(1)
            ?: merchantRegex.find(body)?.groupValues?.getOrNull(1)
        val cleaned = candidate?.trim()?.trimEnd('.', ',', ';', ':')
        return if (!cleaned.isNullOrBlank() && cleaned.length >= 2) cleaned else fallback
    }

    private fun parseDueDate(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace(",", "")
        val formats = listOf("MMM d yyyy", "MMMM d yyyy", "MM/dd/yyyy", "M/d/yy", "MMM d")
        for (pattern in formats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val parsed = sdf.parse(cleaned) ?: continue
                if (pattern == "MMM d") {
                    val cal = Calendar.getInstance()
                    val year = cal.get(Calendar.YEAR)
                    cal.time = parsed
                    cal.set(Calendar.YEAR, year)
                    return cal.timeInMillis
                }
                return parsed.time
            } catch (_: Exception) {
                // try next pattern
            }
        }
        return null
    }

    fun inferCategory(text: String): String {
        val lower = text.lowercase(Locale.US)
        return when {
            lower.containsAny("uber eats", "doordash", "starbucks", "coffee", "restaurant", "cafe", "dining", "pizza", "burger", "chipotle") -> "Dining"
            lower.containsAny("whole foods", "trader joe", "kroger", "safeway", "walmart", "costco", "grocery", "market", "aldi") -> "Groceries"
            lower.containsAny("rent", "mortgage", "hoa", "apartment", "property") -> "Housing"
            lower.containsAny("electric", "water", "gas bill", "comcast", "xfinity", "verizon", "at&t", "t-mobile", "internet", "utility") -> "Utilities"
            lower.containsAny("uber", "lyft", "shell", "chevron", "exxon", "transit", "parking", "metro", "fuel") -> "Transport"
            lower.containsAny("amazon", "target", "best buy", "apple store", "nike", "shop", "store") -> "Shopping"
            lower.containsAny("pharmacy", "cvs", "walgreens", "clinic", "hospital", "dental", "medical", "gym", "fitness") -> "Health"
            lower.containsAny("netflix", "spotify", "hulu", "disney", "icloud", "youtube", "subscription", "membership") -> "Subscriptions"
            lower.containsAny("airline", "delta", "united", "hotel", "airbnb", "flight", "expedia") -> "Travel"
            lower.containsAny("cinema", "movie", "ticket", "concert", "steam", "playstation") -> "Entertainment"
            else -> "Other"
        }
    }

    private fun String.containsAny(vararg keywords: String): Boolean = keywords.any { this.contains(it) }

    private fun String.toCleanDouble(): Double? = this.replace(",", "").trim().toDoubleOrNull()
}
