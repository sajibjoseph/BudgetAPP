package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.BankAccount
import com.example.data.model.CreditCardBill
import com.example.data.model.DataSource
import com.example.data.model.FinanceCategories
import com.example.data.model.FinanceTransaction
import com.example.data.model.LoanAccount
import com.example.data.model.LoanType
import com.example.data.model.TransactionType
import com.example.domain.loan.LoanCalculatorEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddTransactionDialog(
    onDismiss: () -> Unit,
    onSave: (FinanceTransaction) -> Unit
) {
    var merchant by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var txType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var category by remember { mutableStateOf("Dining") }
    var accountLabel by remember { mutableStateOf("Primary Checking") }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Transaction Manually") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TransactionType.entries.forEach { t ->
                        FilterChip(
                            selected = txType == t,
                            onClick = {
                                txType = t
                                if (t == TransactionType.INCOME) category = "Income"
                                else if (category == "Income") category = "Dining"
                            },
                            label = { Text(t.displayLabel) }
                        )
                    }
                }
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("Merchant / Title") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("tx_merchant_input")
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount ($)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("tx_amount_input")
                )
                OutlinedTextField(
                    value = accountLabel,
                    onValueChange = { accountLabel = it },
                    label = { Text("Bank Account or Card") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelMedium)
                val catList = if (txType == TransactionType.INCOME) listOf("Income", "Other") else FinanceCategories.EXPENSE_CATEGORIES
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    catList.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.replace(",", "").toDoubleOrNull()
                    if (merchant.isBlank()) {
                        error = "Please enter a merchant or title."
                    } else if (amt == null || amt <= 0.0) {
                        error = "Please enter a valid positive amount."
                    } else {
                        onSave(
                            FinanceTransaction(
                                merchant = merchant.trim(),
                                amount = amt,
                                type = txType.wireValue,
                                category = category,
                                accountLabel = accountLabel.trim().ifBlank { "Primary Account" },
                                transactionEpochMs = System.currentTimeMillis(),
                                source = DataSource.MANUAL.wireValue,
                                notes = notes.trim()
                            )
                        )
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("save_tx_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun AddAccountDialog(
    onDismiss: () -> Unit,
    onSave: (BankAccount) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var institution by remember { mutableStateOf("") }
    var lastFour by remember { mutableStateOf("") }
    var accountType by remember { mutableStateOf(AccountType.CHECKING) }
    var balanceText by remember { mutableStateOf("") }
    var inflowText by remember { mutableStateOf("") }
    var outflowText by remember { mutableStateOf("") }
    var period by remember {
        mutableStateOf(SimpleDateFormat("MMM yyyy", Locale.US).format(Date()))
    }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Bank Statement") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account Name (e.g. Everyday Checking)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("account_name_input")
                )
                OutlinedTextField(
                    value = institution,
                    onValueChange = { institution = it },
                    label = { Text("Bank Institution (e.g. Chase)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccountType.entries.forEach { t ->
                        FilterChip(
                            selected = accountType == t,
                            onClick = { accountType = t },
                            label = { Text(t.displayLabel, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = balanceText,
                        onValueChange = { balanceText = it },
                        label = { Text("Balance ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lastFour,
                        onValueChange = { lastFour = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("Last 4") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(0.7f)
                    )
                }
                OutlinedTextField(
                    value = period,
                    onValueChange = { period = it },
                    label = { Text("Statement Period") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = inflowText,
                        onValueChange = { inflowText = it },
                        label = { Text("Monthly In ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = outflowText,
                        onValueChange = { outflowText = it },
                        label = { Text("Monthly Out ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bal = balanceText.replace(",", "").toDoubleOrNull()
                    if (name.isBlank() || institution.isBlank()) {
                        error = "Account name and bank institution are required."
                    } else if (bal == null) {
                        error = "Please enter a valid statement balance."
                    } else {
                        onSave(
                            BankAccount(
                                accountName = name.trim(),
                                institution = institution.trim(),
                                lastFour = lastFour,
                                accountType = accountType.wireValue,
                                balance = bal,
                                statementPeriod = period.trim().ifBlank { "Current" },
                                monthlyInflow = inflowText.replace(",", "").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                monthlyOutflow = outflowText.replace(",", "").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                source = DataSource.MANUAL.wireValue
                            )
                        )
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("save_account_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddCreditCardDialog(
    onDismiss: () -> Unit,
    onSave: (CreditCardBill) -> Unit
) {
    var cardName by remember { mutableStateOf("") }
    var issuer by remember { mutableStateOf("") }
    var lastFour by remember { mutableStateOf("") }
    var balanceText by remember { mutableStateOf("") }
    var minDueText by remember { mutableStateOf("") }
    var limitText by remember { mutableStateOf("") }
    var dueInDaysText by remember { mutableStateOf("7") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Credit Card Due") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = cardName,
                    onValueChange = { cardName = it },
                    label = { Text("Card Name (e.g. Sapphire Visa)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("card_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = issuer,
                        onValueChange = { issuer = it },
                        label = { Text("Issuer") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lastFour,
                        onValueChange = { lastFour = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("Last 4") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(0.65f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = balanceText,
                        onValueChange = { balanceText = it },
                        label = { Text("Statement ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minDueText,
                        onValueChange = { minDueText = it },
                        label = { Text("Min Due ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = { limitText = it },
                        label = { Text("Credit Limit ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueInDaysText,
                        onValueChange = { dueInDaysText = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("Due in Days") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(0.8f)
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1 to "Tomorrow", 3 to "3d", 7 to "7d", 14 to "14d", 25 to "25d").forEach { (d, lbl) ->
                        FilterChip(
                            selected = dueInDaysText == d.toString(),
                            onClick = { dueInDaysText = d.toString() },
                            label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bal = balanceText.replace(",", "").toDoubleOrNull()
                    if (cardName.isBlank() || issuer.isBlank()) {
                        error = "Card name and issuer are required."
                    } else if (bal == null || bal < 0.0) {
                        error = "Please enter a valid statement balance."
                    } else {
                        val days = dueInDaysText.toIntOrNull()?.coerceIn(0, 90) ?: 7
                        val minDue = minDueText.replace(",", "").toDoubleOrNull()
                            ?: (bal * 0.03).coerceAtMost(bal)
                        val limit = limitText.replace(",", "").toDoubleOrNull() ?: (bal * 3.0).coerceAtLeast(3000.0)
                        onSave(
                            CreditCardBill(
                                cardName = cardName.trim(),
                                issuer = issuer.trim(),
                                lastFour = lastFour,
                                statementBalance = bal,
                                minimumDue = minDue.coerceAtLeast(0.0),
                                creditLimit = limit.coerceAtLeast(0.0),
                                dueDateEpochMs = System.currentTimeMillis() + days.toLong() * 86_400_000L,
                                paid = false,
                                reminderDays = 3,
                                source = DataSource.MANUAL.wireValue
                            )
                        )
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("save_card_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddBudgetDialog(
    onDismiss: () -> Unit,
    onSave: (category: String, limit: Double, thresholdPercent: Int) -> Unit
) {
    var category by remember { mutableStateOf("Dining") }
    var limitText by remember { mutableStateOf("400") }
    var thresholdText by remember { mutableStateOf("80") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Monthly Budget") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Category", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FinanceCategories.EXPENSE_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it },
                    label = { Text("Monthly Limit ($)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = thresholdText,
                    onValueChange = { thresholdText = it.filter { ch -> ch.isDigit() }.take(3) },
                    label = { Text("Alert Threshold (%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val limit = limitText.replace(",", "").toDoubleOrNull()
                    if (limit == null || limit <= 0.0) {
                        error = "Enter a monthly limit greater than 0."
                    } else {
                        val threshold = thresholdText.toIntOrNull()?.coerceIn(10, 100) ?: 80
                        onSave(category, limit, threshold)
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("save_budget_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddLoanDialog(
    onDismiss: () -> Unit,
    onSave: (LoanAccount) -> Unit
) {
    var loanName by remember { mutableStateOf("") }
    var loanType by remember { mutableStateOf(LoanType.AUTO) }
    var balanceText by remember { mutableStateOf("18500") }
    var aprText by remember { mutableStateOf("6.25") }
    var termMonthsText by remember { mutableStateOf("48") }
    var paymentText by remember { mutableStateOf("") }
    var dueDayText by remember { mutableStateOf("15") }
    var error by remember { mutableStateOf<String?>(null) }

    val estPayment = remember(balanceText, aprText, termMonthsText) {
        val bal = balanceText.replace(",", "").toDoubleOrNull() ?: 0.0
        val apr = aprText.toDoubleOrNull() ?: 0.0
        val term = termMonthsText.toIntOrNull()?.coerceIn(1, 600) ?: 48
        LoanCalculatorEngine.calculateMonthlyEmi(bal, apr, term)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Active Loan") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = loanName,
                    onValueChange = { loanName = it },
                    label = { Text("Loan Name (e.g. Honda Auto Loan)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("loan_name_input")
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LoanType.entries.forEach { t ->
                        FilterChip(
                            selected = loanType == t,
                            onClick = { loanType = t },
                            label = { Text(t.displayLabel, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = balanceText,
                        onValueChange = { balanceText = it },
                        label = { Text("Remaining ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = aprText,
                        onValueChange = { aprText = it },
                        label = { Text("APR (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(0.75f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = termMonthsText,
                        onValueChange = { termMonthsText = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("Months Left") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueDayText,
                        onValueChange = { dueDayText = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("Due Day") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(0.75f)
                    )
                }
                OutlinedTextField(
                    value = paymentText,
                    onValueChange = { paymentText = it },
                    label = { Text("Monthly Payment ($)") },
                    placeholder = { Text("Auto: $${estPayment.roundToInt()}/mo") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bal = balanceText.replace(",", "").toDoubleOrNull()
                    val apr = aprText.toDoubleOrNull()
                    val term = termMonthsText.toIntOrNull()?.coerceIn(1, 600) ?: 48
                    val pmt = paymentText.replace(",", "").toDoubleOrNull() ?: estPayment
                    if (loanName.isBlank()) {
                        error = "Loan name is required."
                    } else if (bal == null || bal <= 0.0) {
                        error = "Enter a valid remaining balance."
                    } else if (apr == null || apr < 0.0 || apr > 100.0) {
                        error = "Enter a valid APR between 0 and 100."
                    } else if (pmt <= 0.0) {
                        error = "Enter a valid positive monthly payment."
                    } else {
                        onSave(
                            LoanAccount(
                                loanName = loanName.trim(),
                                loanType = loanType.wireValue,
                                originalPrincipal = bal,
                                remainingBalance = bal,
                                annualInterestRate = apr,
                                monthlyPayment = pmt,
                                remainingMonths = term,
                                dueDayOfMonth = dueDayText.toIntOrNull()?.coerceIn(1, 31) ?: 15
                            )
                        )
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("save_loan_button")
            ) {
                Text("Save Loan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun PasteEmailDialog(
    initialSubject: String = "",
    initialBody: String = "",
    onDismiss: () -> Unit,
    onImport: (subject: String, body: String) -> Unit
) {
    var subject by remember(initialSubject) { mutableStateOf(initialSubject) }
    var body by remember(initialBody) { mutableStateOf(initialBody) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paste or Share Bank Email") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Paste any bank transaction alert, credit card bill, or e-statement text below—or share directly from your email app into Cash Craft. Works for everyone without Gmail OAuth verification.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Email Subject (optional)") },
                    placeholder = { Text("e.g. Your Chase Sapphire statement is ready") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_email_subject_input")
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = {
                        body = it
                        error = null
                    },
                    label = { Text("Email Text / Alert Content") },
                    placeholder = { Text("Paste transaction alert, statement balance, minimum due, or due date...") },
                    minLines = 5,
                    maxLines = 9,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_email_body_input")
                )
                if (error != null) {
                    Text(
                        text = error!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (body.isBlank() && subject.isBlank()) {
                        error = "Paste an email subject or alert message to parse."
                    } else {
                        onImport(subject.trim(), body.trim())
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("import_pasted_email_button")
            ) {
                Text("Parse & Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

