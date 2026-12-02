package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.BankAccount
import com.example.data.model.CreditCardBill
import com.example.data.model.DataSource
import com.example.ui.components.FinanceFormatters
import com.example.ui.theme.CurrencyBodyStyle
import com.example.ui.theme.CurrencyTitleStyle
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.DashboardUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatementsScreen(
    state: DashboardUiState,
    onConnectOrScanGmail: () -> Unit,
    onImportCsv: () -> Unit,
    onAddAccount: () -> Unit,
    onAddCreditCard: () -> Unit,
    onAddTransaction: () -> Unit,
    onDeleteAccount: (String) -> Unit,
    onToggleCardPaid: (CreditCardBill) -> Unit,
    onDeleteCreditCard: (String) -> Unit,
    onDeleteTransaction: (String) -> Unit
) {
    var selectedSegment by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    val masked = state.preferences.privacyMaskEnabled
    val segments = listOf("Banks", "Cards", "Ledger")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Ingestion Toolbar: Gmail Scan, CSV Import, Manual Add
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onConnectOrScanGmail,
                    enabled = !state.isSyncingGmail,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("statements_gmail_scan_button")
                ) {
                    if (state.isSyncingGmail) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Scanning")
                    } else {
                        Icon(Icons.Default.Mail, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.preferences.gmailConnected) "Scan Gmail" else "Connect Gmail")
                    }
                }
                OutlinedButton(
                    onClick = onImportCsv,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("statements_import_csv_button")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("CSV")
                }
                FilledTonalButton(
                    onClick = {
                        when (selectedSegment) {
                            0 -> onAddAccount()
                            1 -> onAddCreditCard()
                            else -> onAddTransaction()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("statements_add_manual_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add manually", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }

        // Segmented Control
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                segments.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedSegment == idx,
                        onClick = { selectedSegment = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = segments.size)
                    ) {
                        val count = when (idx) {
                            0 -> state.accounts.size
                            1 -> state.creditCards.size
                            else -> state.transactions.size
                        }
                        Text("$label ($count)")
                    }
                }
            }
        }

        when (selectedSegment) {
            0 -> {
                if (state.accounts.isEmpty()) {
                    item {
                        EmptyHintCard(
                            title = "No bank statements yet",
                            subtitle = "Scan your Gmail statements automatically or add your checking & savings accounts manually.",
                            actionLabel = "Add Bank Statement",
                            onAction = onAddAccount
                        )
                    }
                } else {
                    items(state.accounts, key = { it.id }) { account ->
                        BankStatementCard(
                            account = account,
                            masked = masked,
                            onDelete = { onDeleteAccount(account.id) }
                        )
                    }
                }
            }

            1 -> {
                if (state.creditCards.isEmpty()) {
                    item {
                        EmptyHintCard(
                            title = "No credit card bills yet",
                            subtitle = "Track statement balances, minimum dues, utilization, and due date reminders via Gmail scan or manual entry.",
                            actionLabel = "Add Credit Card Bill",
                            onAction = onAddCreditCard
                        )
                    }
                } else {
                    items(state.creditCards, key = { it.id }) { card ->
                        CreditCardFullCard(
                            card = card,
                            masked = masked,
                            onTogglePaid = { onToggleCardPaid(card) },
                            onDelete = { onDeleteCreditCard(card.id) }
                        )
                    }
                }
            }

            else -> {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search merchant, category, or account") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val filtered = state.transactions.filter { tx ->
                    searchQuery.isBlank() ||
                        tx.merchant.contains(searchQuery, ignoreCase = true) ||
                        tx.category.contains(searchQuery, ignoreCase = true) ||
                        tx.accountLabel.contains(searchQuery, ignoreCase = true)
                }

                if (filtered.isEmpty()) {
                    item {
                        EmptyHintCard(
                            title = if (searchQuery.isBlank()) "No transactions recorded" else "No matching transactions",
                            subtitle = "Add transactions manually, import a bank CSV, or scan Gmail alerts.",
                            actionLabel = "Add Transaction",
                            onAction = onAddTransaction
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { tx ->
                        TransactionRowCard(
                            tx = tx,
                            masked = masked,
                            onDelete = { onDeleteTransaction(tx.id) }
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun BankStatementCard(
    account: BankAccount,
    masked: Boolean,
    onDelete: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val sourceLabel = DataSource.fromWire(account.source).displayLabel
    val typeLabel = AccountType.fromWire(account.accountType).displayLabel

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.AccountBalance,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(account.accountName, style = MaterialTheme.typography.titleMedium)
                    val digits = if (account.lastFour.isNotBlank()) " ••••${account.lastFour}" else ""
                    Text(
                        text = "${account.institution}$digits • $typeLabel • $sourceLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete ${account.accountName}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = "Statement Balance (${account.statementPeriod})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = FinanceFormatters.currency(account.balance, masked),
                        style = CurrencyTitleStyle,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (account.monthlyInflow > 0.0 || account.monthlyOutflow > 0.0) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "+${FinanceFormatters.currency(account.monthlyInflow, masked)} in",
                            style = CurrencyBodyStyle,
                            color = financeColors.income
                        )
                        Text(
                            text = "-${FinanceFormatters.currency(account.monthlyOutflow, masked)} out",
                            style = CurrencyBodyStyle,
                            color = financeColors.expense
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreditCardFullCard(
    card: CreditCardBill,
    masked: Boolean,
    onTogglePaid: () -> Unit,
    onDelete: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val days = FinanceFormatters.daysUntil(card.dueDateEpochMs)
    val isUrgent = !card.paid && days <= 3
    val badgeColor = when {
        card.paid -> financeColors.income
        isUrgent -> financeColors.expense
        else -> financeColors.warning
    }
    val utilization = if (card.creditLimit > 0.0) {
        (card.statementBalance / card.creditLimit).toFloat().coerceIn(0f, 1f)
    } else 0f

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CreditCard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(card.cardName, style = MaterialTheme.typography.titleMedium)
                    val digits = if (card.lastFour.isNotBlank()) " ••••${card.lastFour}" else ""
                    Text(
                        text = "${card.issuer}$digits • ${DataSource.fromWire(card.source).displayLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeColor.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when {
                                card.paid -> Icons.Default.CheckCircle
                                isUrgent -> Icons.Default.Warning
                                else -> Icons.Default.Schedule
                            },
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = FinanceFormatters.dueCountdownLabel(card.dueDateEpochMs, card.paid),
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Statement Balance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(FinanceFormatters.currency(card.statementBalance, masked), style = CurrencyTitleStyle)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Minimum Due", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(FinanceFormatters.currency(card.minimumDue, masked), style = CurrencyBodyStyle)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Due Date", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(FinanceFormatters.shortDate(card.dueDateEpochMs), style = MaterialTheme.typography.labelMedium)
                }
            }

            if (card.creditLimit > 0.0) {
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Credit Utilization", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "${(utilization * 100).toInt()}% of ${FinanceFormatters.compactCurrency(card.creditLimit, masked)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { utilization },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onTogglePaid,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (card.paid) "Mark Unpaid" else "Mark Paid")
                }
                OutlinedButton(
                    onClick = onDelete,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete card", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
