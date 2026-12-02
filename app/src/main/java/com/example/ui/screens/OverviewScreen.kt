package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CreditCardBill
import com.example.data.model.DataSource
import com.example.data.model.FinanceTransaction
import com.example.data.model.TransactionType
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.FinanceFormatters
import com.example.ui.theme.CurrencyBodyStyle
import com.example.ui.theme.CurrencyHeroStyle
import com.example.ui.theme.CurrencyTitleStyle
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.DashboardUiState

@Composable
fun OverviewScreen(
    state: DashboardUiState,
    onTogglePrivacyMask: () -> Unit,
    onConnectOrScanGmail: () -> Unit,
    onOpenSettings: () -> Unit,
    onImportCsv: () -> Unit,
    onPasteEmail: () -> Unit,
    onAddTransaction: () -> Unit,
    onAddAccount: () -> Unit,
    onAddCreditCard: () -> Unit,
    onToggleCardPaid: (CreditCardBill) -> Unit,
    onNavigateToStatements: () -> Unit,
    onNavigateToSpending: () -> Unit,
    onNavigateToLoans: () -> Unit
) {
    val masked = state.preferences.privacyMaskEnabled
    val financeColors = LocalFinanceColors.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Hero Net Cash & Monthly Snapshot Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        )
                    )
                    .padding(20.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Total Bank Balances",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = FinanceFormatters.currency(state.totalBankBalance, masked),
                                style = CurrencyHeroStyle,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        IconButton(
                            onClick = onTogglePrivacyMask,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("privacy_mask_toggle")
                        ) {
                            Icon(
                                imageVector = if (masked) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (masked) "Show balances" else "Hide balances",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SnapshotPill(
                            label = "Month Income",
                            amount = FinanceFormatters.currency(state.selectedMonthIncome, masked),
                            icon = Icons.Default.ArrowUpward,
                            tint = financeColors.income,
                            modifier = Modifier.weight(1f)
                        )
                        SnapshotPill(
                            label = "Month Spent",
                            amount = FinanceFormatters.currency(state.selectedMonthExpense, masked),
                            icon = Icons.Default.ArrowDownward,
                            tint = financeColors.expense,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (state.unpaidCreditCardTotal > 0.0 || state.loans.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Card Dues: ${FinanceFormatters.currency(state.unpaidCreditCardTotal, masked)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Total Debt: ${FinanceFormatters.currency(state.loans.sumOf { it.remainingBalance }, masked)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.clickable { onNavigateToLoans() }
                            )
                        }
                    }
                }
            }
        }

        // 2. Gmail Auto-Scan & Manual Entry Action Strip
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mail,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (state.preferences.gmailConnected) "Gmail Auto-Scan Active" else "Connect Gmail Auto-Scan",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (state.preferences.gmailConnected) {
                                    val emailLabel = state.preferences.gmailEmail.ifBlank { "Connected" }
                                    val synced = FinanceFormatters.shortDateTime(state.preferences.lastGmailSyncEpochMs)
                                    "$emailLabel • Last scan: $synced"
                                } else {
                                    "Automatically import bank statements, card dues & transaction alerts"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (state.preferences.gmailConnected) {
                            TextButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("manage_gmail_button")
                            ) {
                                Text("Manage")
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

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
                                .testTag("overview_gmail_scan_button")
                        ) {
                            if (state.isSyncingGmail) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Scanning...")
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (state.preferences.gmailConnected) "Scan Gmail" else "Connect Gmail")
                            }
                        }
                        FilledTonalButton(
                            onClick = onAddTransaction,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("overview_add_manual_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Manual")
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onAddAccount,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Bank", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = onAddCreditCard,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.CreditCard, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Card", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = onPasteEmail,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Mail, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = onImportCsv,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // 3. Upcoming Credit Card Dues Carousel
        item {
            SectionHeader(
                title = "Credit Card Dues",
                actionLabel = "See all",
                onAction = onNavigateToStatements
            )
            Spacer(Modifier.height(8.dp))
            if (state.creditCards.isEmpty()) {
                EmptyHintCard(
                    title = "No credit card bills tracked yet",
                    subtitle = "Scan Gmail for card statements or add a credit card due date manually.",
                    actionLabel = "Add Credit Card",
                    onAction = onAddCreditCard
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.creditCards, key = { it.id }) { card ->
                        CreditCardDueCompactCard(
                            card = card,
                            masked = masked,
                            onTogglePaid = { onToggleCardPaid(card) }
                        )
                    }
                }
            }
        }

        // 4. Monthly Spending Snapshot
        item {
            SectionHeader(
                title = "Monthly Spending Habits",
                actionLabel = "Full analytics",
                onAction = onNavigateToSpending
            )
            Spacer(Modifier.height(8.dp))
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    if (state.categorySlices.isEmpty()) {
                        EmptyHintCard(
                            title = "No expenses in ${FinanceFormatters.monthYearLabel(state.selectedMonth.year, state.selectedMonth.monthZeroBased)}",
                            subtitle = "Add an expense manually, import a CSV, or run Gmail Auto-Scan to see spending breakdowns.",
                            actionLabel = "Log Expense",
                            onAction = onAddTransaction
                        )
                    } else {
                        CategoryDonutChart(
                            slices = state.categorySlices.take(5),
                            totalSpent = state.selectedMonthExpense,
                            selectedCategory = null,
                            masked = masked,
                            onSelectCategory = { onNavigateToSpending() }
                        )
                    }
                }
            }
        }

        // 5. Recent Transactions
        item {
            SectionHeader(
                title = "Recent Activity",
                actionLabel = "All ledger",
                onAction = onNavigateToStatements
            )
        }

        if (state.transactions.isEmpty()) {
            item {
                EmptyHintCard(
                    title = "Your ledger is ready",
                    subtitle = "Start by connecting Gmail Auto-Scan or adding your first transaction manually.",
                    actionLabel = "Add Transaction",
                    onAction = onAddTransaction
                )
            }
        } else {
            items(state.transactions.take(6), key = { it.id }) { tx ->
                TransactionRowCard(tx = tx, masked = masked, onDelete = null)
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun SnapshotPill(
    label: String,
    amount: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(amount, style = CurrencyBodyStyle, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            }
        }
    }
}

@Composable
fun CreditCardDueCompactCard(
    card: CreditCardBill,
    masked: Boolean,
    onTogglePaid: () -> Unit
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.width(248.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = card.cardName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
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
                            modifier = Modifier.size(13.dp)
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

            Spacer(Modifier.height(10.dp))
            Text(
                text = FinanceFormatters.currency(card.statementBalance, masked),
                style = CurrencyTitleStyle,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Min due ${FinanceFormatters.currency(card.minimumDue, masked)} • Due ${FinanceFormatters.shortDate(card.dueDateEpochMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (card.creditLimit > 0.0) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { utilization },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }

            Spacer(Modifier.height(10.dp))
            FilledTonalButton(
                onClick = onTogglePaid,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                Text(if (card.paid) "Mark Unpaid" else "Mark Paid")
            }
        }
    }
}

@Composable
fun TransactionRowCard(
    tx: FinanceTransaction,
    masked: Boolean,
    onDelete: (() -> Unit)?
) {
    val financeColors = LocalFinanceColors.current
    val isIncome = tx.type == TransactionType.INCOME.wireValue
    val amountColor = if (isIncome) financeColors.income else financeColors.expense
    val sign = if (isIncome) "+" else "-"
    val sourceLabel = DataSource.fromWire(tx.source).displayLabel

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(amountColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isIncome) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                    contentDescription = if (isIncome) "Income" else "Expense",
                    tint = amountColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tx.merchant,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${tx.category} • ${tx.accountLabel} • $sourceLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "$sign${FinanceFormatters.currency(tx.amount, masked)}",
                    style = CurrencyBodyStyle,
                    color = amountColor
                )
                Text(
                    text = FinanceFormatters.shortDate(tx.transactionEpochMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onDelete != null) {
                Spacer(Modifier.width(4.dp))
                TextButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Text("Del", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() }
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel)
                Spacer(Modifier.width(2.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun EmptyHintCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(onClick = onAction, shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(actionLabel)
            }
        }
    }
}
