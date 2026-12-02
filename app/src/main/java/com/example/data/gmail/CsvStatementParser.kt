package com.example.data.gmail

import com.example.data.model.DataSource
import com.example.data.model.FinanceCategories
import com.example.data.model.FinanceTransaction
import com.example.data.model.TransactionType
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs

object CsvStatementParser {

    fun parseCsv(inputStream: InputStream, defaultAccountLabel: String = "CSV Statement"): List<FinanceTransaction> {
        val lines = inputStream.bufferedReader().use { it.readLines() }
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()

        val transactions = mutableListOf<FinanceTransaction>()
        val headerCols = splitCsvLine(lines.first()).map { it.lowercase(Locale.US) }
        val hasHeader = headerCols.any {
            it.contains("date") || it.contains("amount") || it.contains("description") || it.contains("merchant")
        }

        val dateIdx = headerCols.indexOfFirst { it.contains("date") }.takeIf { it >= 0 } ?: 0
        val descIdx = headerCols.indexOfFirst {
            it.contains("merchant") || it.contains("description") || it.contains("name") || it.contains("payee")
        }.takeIf { it >= 0 } ?: 1
        val amountIdx = headerCols.indexOfFirst {
            it.contains("amount") || it.contains("debit") || it.contains("value")
        }.takeIf { it >= 0 } ?: 2
        val categoryIdx = headerCols.indexOfFirst { it.contains("category") }.takeIf { it >= 0 }
        val typeIdx = headerCols.indexOfFirst { it.contains("type") }.takeIf { it >= 0 }

        val dataLines = if (hasHeader) lines.drop(1) else lines
        for (line in dataLines.take(250)) {
            val cols = splitCsvLine(line)
            if (cols.size <= maxOf(dateIdx, descIdx, amountIdx)) continue
            val rawAmount = cols[amountIdx].replace("$", "").replace(",", "").trim()
            val signedAmount = rawAmount.toDoubleOrNull() ?: continue
            if (signedAmount == 0.0) continue

            val merchant = cols[descIdx].trim().ifBlank { "Imported Transaction" }.take(100)
            val rawType = typeIdx?.let { cols.getOrNull(it) }.orEmpty().lowercase(Locale.US)
            val isIncome = rawType.contains("credit") || rawType.contains("income") ||
                (rawType.isBlank() && signedAmount > 0.0 && merchant.lowercase(Locale.US).contains("deposit"))
            val txType = if (isIncome) TransactionType.INCOME else TransactionType.EXPENSE
            val rawCat = categoryIdx?.let { cols.getOrNull(it) }.orEmpty()
            val category = if (rawCat.isNotBlank()) {
                FinanceCategories.normalize(rawCat)
            } else if (isIncome) {
                "Income"
            } else {
                GmailFinanceParser.inferCategory(merchant)
            }
            val epochMs = parseDate(cols[dateIdx]) ?: System.currentTimeMillis()

            transactions.add(
                FinanceTransaction(
                    merchant = merchant,
                    amount = abs(signedAmount),
                    type = txType.wireValue,
                    category = category,
                    accountLabel = defaultAccountLabel.take(80),
                    transactionEpochMs = epochMs,
                    source = DataSource.CSV.wireValue,
                    notes = "Imported from CSV statement"
                )
            )
        }
        return transactions
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        result.add(current.toString().trim())
        return result
    }

    private fun parseDate(raw: String): Long? {
        val cleaned = raw.trim()
        val formats = listOf("yyyy-MM-dd", "MM/dd/yyyy", "M/d/yyyy", "MM-dd-yyyy", "dd/MM/yyyy", "MMM d, yyyy")
        for (fmt in formats) {
            try {
                return SimpleDateFormat(fmt, Locale.US).apply { isLenient = false }.parse(cleaned)?.time
            } catch (_: Exception) {
                // try next
            }
        }
        return null
    }
}
