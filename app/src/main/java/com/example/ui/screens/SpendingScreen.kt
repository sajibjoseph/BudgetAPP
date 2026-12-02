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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryBudget
import com.example.data.model.TransactionType
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.FinanceFormatters
import com.example.ui.components.MonthlyCashFlowBarChart
import com.example.ui.theme.CurrencyBodyStyle
import com.example.ui.theme.CurrencyTitleStyle
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.DashboardUiState

@Composable
fun SpendingScreen(
    state: DashboardUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectCategoryFilter: (String?) -> Unit,
    onAddBudget: () -> Unit,
    onDeleteBudget: (String) -> Unit,
    onAddTransaction: () -> Unit,
    onDeleteTransaction: (String) -> Unit
) {
    val masked = state.preferences.privacyMaskEnabled
    val financeColors = LocalFinanceColors.current
    val netSavings = state.selectedMonthIncome - state.selectedMonthExpense
    val savingsRate = if (state.selectedMonthIncome > 0.0) {
        ((netSavings / state.selectedMonthIncome) * 100.0).toInt().coerceIn(-999, 100)
    } else 0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Month Switcher
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onPreviousMonth,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("spending_prev_month")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                    }
                    Text(
                        text = FinanceFormatters.monthYearLabel(
                            state.selectedMonth.year,
                            state.selectedMonth.monthZeroBased
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                    IconButton(
                        onClick = onNextMonth,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("spending_next_month")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                    }
                }
            }
        }

        // KPI Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SpendingKpiCard(
                    title = "Spent",
                    value = FinanceFormatters.currency(state.selectedMonthExpense, masked),
                    accent = financeColors.expense,
                    modifier = Modifier.weight(1f)
                )
                SpendingKpiCard(
                    title = "Income",
                    value = FinanceFormatters.currency(state.selectedMonthIncome, masked),
                    accent = financeColors.income,
                    modifier = Modifier.weight(1f)
                )
                SpendingKpiCard(
                    title = "Net Flow",
                    value = if (state.selectedMonthIncome > 0.0) "$savingsRate%" else FinanceFormatters.compactCurrency(netSavings, masked),
                    accent = if (netSavings >= 0) financeColors.income else financeColors.expense,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Interactive Category Breakdown Donut
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Spending by Category", style = MaterialTheme.typography.titleMedium)
                        if (state.selectedCategoryFilter != null) {
                            FilledTonalButton(
                                onClick = { onSelectCategoryFilter(null) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Clear: ${state.selectedCategoryFilter}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (state.categorySlices.isEmpty()) {
                        EmptyHintCard(
                            title = "No expenses for this month",
                            subtitle = "Tap below to log an expense or run Gmail Auto-Scan.",
                            actionLabel = "Add Expense",
                            onAction = onAddTransaction
                        )
                    } else {
                        CategoryDonutChart(
                            slices = state.categorySlices,
                            totalSpent = state.selectedMonthExpense,
                            selectedCategory = state.selectedCategoryFilter,
                            masked = masked,
                            onSelectCategory = { onSelectCategoryFilter(it) }
                        )
                    }
                }
            }
        }

        // 6-Month Cash Flow Trend
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("6-Month Cash Flow Trend", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    MonthlyCashFlowBarChart(
                        points = state.sixMonthTrend,
                        masked = masked
                    )
                }
            }
        }

        // Monthly Category Budgets
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Monthly Budgets",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() }
                )
                FilledTonalButton(
                    onClick = onAddBudget,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("add_budget_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Set Budget")
                }
            }
        }

        if (state.budgets.isEmpty()) {
            item {
                EmptyHintCard(
                    title = "No monthly budgets configured",
                    subtitle = "Set category limits to get instant alerts when spending reaches 80% or goes over budget.",
                    actionLabel = "Create First Budget",
                    onAction = onAddBudget
                )
            }
        } else {
            items(state.budgets, key = { it.id }) { budget ->
                val spent = state.selectedMonthTransactions
                    .filter { it.type == TransactionType.EXPENSE.wireValue && it.category == budget.category }
                    .sumOf { it.amount }
                BudgetProgressCard(
                    budget = budget,
                    spent = spent,
                    masked = masked,
                    onDelete = { onDeleteBudget(budget.id) }
                )
            }
        }

        // Filtered Month Transactions
        val filteredTxs = state.selectedMonthTransactions.filter {
            state.selectedCategoryFilter == null || it.category == state.selectedCategoryFilter
        }
        item {
            Text(
                text = if (state.selectedCategoryFilter != null) {
                    "${state.selectedCategoryFilter} Transactions (${filteredTxs.size})"
                } else {
                    "Month Transactions (${filteredTxs.size})"
                },
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
        }
        items(filteredTxs, key = { it.id }) { tx ->
            TransactionRowCard(tx = tx, masked = masked, onDelete = { onDeleteTransaction(tx.id) })
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun SpendingKpiCard(
    title: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = CurrencyBodyStyle, color = accent, maxLines = 1)
        }
    }
}

@Composable
private fun BudgetProgressCard(
    budget: CategoryBudget,
    spent: Double,
    masked: Boolean,
    onDelete: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val ratio = if (budget.monthlyLimit > 0.0) (spent / budget.monthlyLimit).toFloat() else 0f
    val pct = (ratio * 100f).toInt()
    val statusColor = when {
        pct >= 100 -> financeColors.expense
        pct >= budget.alertThresholdPercent -> financeColors.warning
        else -> financeColors.income
    }
    val statusLabel = when {
        pct >= 100 -> "Over Budget ($pct%)"
        pct >= budget.alertThresholdPercent -> "Near Limit ($pct%)"
        else -> "On Track ($pct%)"
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(budget.category, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusColor.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (pct >= budget.alertThresholdPercent) Icons.Default.Warning else Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(statusLabel, style = MaterialTheme.typography.labelSmall, color = statusColor)
                        }
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete ${budget.category} budget",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { ratio.coerceIn(0f, 1f) },
                color = statusColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(6.dp))
            )
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "${FinanceFormatters.currency(spent, masked)} spent",
                    style = CurrencyBodyStyle
                )
                Text(
                    text = "Limit ${FinanceFormatters.currency(budget.monthlyLimit, masked)}",
                    style = CurrencyTitleStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
