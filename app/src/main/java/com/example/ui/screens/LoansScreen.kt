package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.LoanAccount
import com.example.data.model.LoanType
import com.example.domain.loan.DebtComparisonReport
import com.example.domain.loan.DebtStrategyForecast
import com.example.domain.loan.LoanCalculatorEngine
import com.example.ui.components.DebtForecastLineChart
import com.example.ui.components.FinanceFormatters
import com.example.ui.components.PrincipalInterestSplitBar
import com.example.ui.theme.CurrencyBodyStyle
import com.example.ui.theme.CurrencyHeroStyle
import com.example.ui.theme.CurrencyTitleStyle
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.DashboardUiState
import com.example.ui.viewmodel.LoanCalculatorUiState
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoansScreen(
    state: DashboardUiState,
    calculatorState: LoanCalculatorUiState,
    debtReport: DebtComparisonReport,
    extraDebtPayment: Double,
    onAddLoan: () -> Unit,
    onDeleteLoan: (String) -> Unit,
    onUpdateCalculator: (
        loanName: String?,
        loanType: LoanType?,
        principal: Double?,
        annualRate: Double?,
        termMonths: Int?,
        extraMonthlyPayment: Double?
    ) -> Unit,
    onSaveCalculatorLoan: () -> Unit,
    onSetExtraDebtPayment: (Double) -> Unit
) {
    var selectedMode by rememberSaveable { mutableIntStateOf(0) }
    val masked = state.preferences.privacyMaskEnabled
    val modes = listOf("Portfolio", "EMI Calc", "Payoff Plan")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 3-Mode Switcher covering ALL requested loan views
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                modes.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedMode == idx,
                        onClick = { selectedMode = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                        modifier = Modifier.testTag("loans_mode_$idx")
                    ) {
                        Text(label)
                    }
                }
            }
        }

        when (selectedMode) {
            // MODE 0: Multi-Loan Portfolio & Payoff Milestone Timeline
            0 -> {
                item {
                    PortfolioHeroSummary(report = debtReport, masked = masked, onAddLoan = onAddLoan)
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Active Loans (${state.loans.size})",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() }
                        )
                        FilledTonalButton(
                            onClick = onAddLoan,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("add_loan_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Loan")
                        }
                    }
                }

                if (state.loans.isEmpty()) {
                    item {
                        EmptyHintCard(
                            title = "No loans tracked yet",
                            subtitle = "Add your mortgage, auto, student, or personal loans—or use the EMI Calculator and save directly to your portfolio.",
                            actionLabel = "Add First Loan",
                            onAction = onAddLoan
                        )
                    }
                } else {
                    items(state.loans, key = { it.id }) { loan ->
                        LoanPortfolioCard(loan = loan, masked = masked, onDelete = { onDeleteLoan(loan.id) })
                    }

                    // Payoff Milestone Timeline
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Payoff Milestone Timeline (Avalanche)",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.semantics { heading() }
                                )
                                Text(
                                    text = "Includes ${FinanceFormatters.currency(extraDebtPayment, masked)}/mo extra payment",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(14.dp))
                                debtReport.avalanche.milestones.forEachIndexed { idx, milestone ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Flag,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(milestone.loanName, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = "${FinanceFormatters.currency(milestone.startingBalance, masked)} @ ${String.format(Locale.US, "%.2f", milestone.apr)}% APR",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = FinanceFormatters.futureMonthYear(milestone.payoffMonth),
                                                style = CurrencyBodyStyle,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "Month ${milestone.payoffMonth}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (idx < debtReport.avalanche.milestones.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // MODE 1: Interactive Monthly EMI Calculator, Visual Forecast & Amortization Table
            1 -> {
                item {
                    SingleLoanCalculatorSection(
                        calc = calculatorState,
                        masked = masked,
                        onUpdate = onUpdateCalculator,
                        onSaveToPortfolio = onSaveCalculatorLoan
                    )
                }
            }

            // MODE 2: Snowball vs. Avalanche Long-Term Debt Payoff Simulator
            else -> {
                item {
                    StrategySimulatorSection(
                        report = debtReport,
                        extraDebtPayment = extraDebtPayment,
                        masked = masked,
                        onSetExtraPayment = onSetExtraDebtPayment,
                        onAddLoan = onAddLoan
                    )
                }
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun PortfolioHeroSummary(
    report: DebtComparisonReport,
    masked: Boolean,
    onAddLoan: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "Total Active Debt",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = FinanceFormatters.currency(report.totalStartingDebt, masked),
                style = CurrencyHeroStyle,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Monthly Minimums", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                    Text(FinanceFormatters.currency(report.totalMonthlyMinimums, masked), style = CurrencyBodyStyle, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Weighted APR", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                    Text(String.format(Locale.US, "%.2f%%", report.weightedAverageApr), style = CurrencyBodyStyle, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Debt-Free Date", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                    Text(
                        text = if (report.totalStartingDebt > 0.0) FinanceFormatters.futureMonthYear(report.avalanche.totalMonths) else "Debt-free",
                        style = CurrencyBodyStyle,
                        color = financeColors.income
                    )
                }
            }
            if (report.avalanche.interestSavedVsBaseline > 1.0) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Savings, contentDescription = null, tint = financeColors.income, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Avalanche saves ${FinanceFormatters.currency(report.avalanche.interestSavedVsBaseline, masked)} & ${report.avalanche.monthsSavedVsBaseline} months",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LoanPortfolioCard(
    loan: LoanAccount,
    masked: Boolean,
    onDelete: () -> Unit
) {
    val typeLabel = LoanType.fromWire(loan.loanType).displayLabel
    val payoffMonths = LoanCalculatorEngine.estimateTermMonths(
        loan.remainingBalance,
        loan.annualInterestRate,
        loan.monthlyPayment
    )

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(loan.loanName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "$typeLabel • ${String.format(Locale.US, "%.2f", loan.annualInterestRate)}% APR • Due day ${loan.dueDayOfMonth}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete ${loan.loanName}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Remaining", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(FinanceFormatters.currency(loan.remainingBalance, masked), style = CurrencyTitleStyle)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Monthly EMI", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(FinanceFormatters.currency(loan.monthlyPayment, masked), style = CurrencyBodyStyle)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Est. Payoff", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(FinanceFormatters.futureMonthYear(payoffMonths), style = CurrencyBodyStyle, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun SingleLoanCalculatorSection(
    calc: LoanCalculatorUiState,
    masked: Boolean,
    onUpdate: (String?, LoanType?, Double?, Double?, Int?, Double?) -> Unit,
    onSaveToPortfolio: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    var showMonthlyTable by rememberSaveable { mutableStateOf(false) }
    var principalText by remember(calc.principal) { mutableStateOf(calc.principal.roundToInt().toString()) }
    var aprText by remember(calc.annualRate) { mutableStateOf(String.format(Locale.US, "%.2f", calc.annualRate)) }
    var paymentText by remember(calc.result.monthlyEmi, calc.extraMonthlyPayment) {
        mutableStateOf((calc.result.monthlyEmi + calc.extraMonthlyPayment).roundToInt().toString())
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Result Hero Card with Projected Debt-Free Date & Interest Savings
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Monthly Payment (EMI)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(
                            text = FinanceFormatters.currency(calc.result.monthlyEmi + calc.extraMonthlyPayment, masked),
                            style = CurrencyHeroStyle,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (calc.extraMonthlyPayment > 0.0) {
                            Text(
                                text = "Base ${FinanceFormatters.currency(calc.result.monthlyEmi, masked)} + ${FinanceFormatters.currency(calc.extraMonthlyPayment, masked)} extra",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Debt-Free Date", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(
                            text = FinanceFormatters.futureMonthYear(calc.result.monthsToPayoff),
                            style = CurrencyTitleStyle,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = LoanCalculatorEngine.formatMonthsToYearsAndMonths(calc.result.monthsToPayoff),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                PrincipalInterestSplitBar(
                    principal = calc.principal,
                    totalInterest = calc.result.totalInterest,
                    masked = masked
                )

                if (calc.result.interestSavedWithExtra > 1.0) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Savings, contentDescription = null, tint = financeColors.income, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Extra payments save ${FinanceFormatters.currency(calc.result.interestSavedWithExtra, masked)} in interest and ${calc.result.monthsSavedWithExtra} month(s)!",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Visual Single-Loan Balance Payoff Forecast Curve
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Payoff Forecast Curve", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                SingleLoanPayoffCurve(calc = calc, masked = masked)
            }
        }

        // Direct Inputs + Sliders (Principal, APR, Term, Target Monthly Payment / Extra)
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Loan Parameters", style = MaterialTheme.typography.titleMedium)

                OutlinedTextField(
                    value = calc.loanName,
                    onValueChange = { onUpdate(it, null, null, null, null, null) },
                    label = { Text("Loan Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = principalText,
                        onValueChange = { raw ->
                            principalText = raw
                            raw.toDoubleOrNull()?.let { onUpdate(null, null, it, null, null, null) }
                        },
                        label = { Text("Principal ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("calc_principal_input")
                    )
                    OutlinedTextField(
                        value = aprText,
                        onValueChange = { raw ->
                            aprText = raw
                            raw.toDoubleOrNull()?.let { onUpdate(null, null, null, it, null, null) }
                        },
                        label = { Text("APR (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("calc_apr_input")
                    )
                }

                // Principal Slider
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Loan Principal", style = MaterialTheme.typography.labelMedium)
                        Text(FinanceFormatters.currency(calc.principal, masked), style = CurrencyBodyStyle)
                    }
                    Slider(
                        value = calc.principal.toFloat().coerceIn(1000f, 500000f),
                        onValueChange = { onUpdate(null, null, (it / 500f).roundToInt() * 500.0, null, null, null) },
                        valueRange = 1000f..500000f
                    )
                }

                // Interest Rate Slider
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Interest Rate (APR)", style = MaterialTheme.typography.labelMedium)
                        Text(String.format(Locale.US, "%.2f%%", calc.annualRate), style = CurrencyBodyStyle)
                    }
                    Slider(
                        value = calc.annualRate.toFloat().coerceIn(0f, 25f),
                        onValueChange = { onUpdate(null, null, null, (it * 4f).roundToInt() / 4.0, null, null) },
                        valueRange = 0f..25f
                    )
                }

                // Term Slider
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Loan Term", style = MaterialTheme.typography.labelMedium)
                        Text("${calc.termMonths} mos (${LoanCalculatorEngine.formatMonthsToYearsAndMonths(calc.termMonths)})", style = CurrencyBodyStyle)
                    }
                    Slider(
                        value = calc.termMonths.toFloat().coerceIn(12f, 360f),
                        onValueChange = { onUpdate(null, null, null, null, (it / 6f).roundToInt() * 6, null) },
                        valueRange = 12f..360f
                    )
                }

                // Direct Target Monthly Payment Input + Extra Payment Slider
                OutlinedTextField(
                    value = paymentText,
                    onValueChange = { raw ->
                        paymentText = raw
                        val desired = raw.toDoubleOrNull()
                        if (desired != null && desired >= calc.result.monthlyEmi) {
                            onUpdate(null, null, null, null, null, (desired - calc.result.monthlyEmi).coerceAtLeast(0.0))
                        }
                    },
                    label = { Text("Target Monthly Payment ($)") },
                    supportingText = { Text("Enter above base EMI (${FinanceFormatters.currency(calc.result.monthlyEmi, masked)}) to preview savings") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calc_monthly_payment_input")
                )

                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Extra Monthly Payment", style = MaterialTheme.typography.labelMedium)
                        Text("+${FinanceFormatters.currency(calc.extraMonthlyPayment, masked)}/mo", style = CurrencyBodyStyle, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = calc.extraMonthlyPayment.toFloat().coerceIn(0f, 2000f),
                        onValueChange = { onUpdate(null, null, null, null, null, (it / 25f).roundToInt() * 25.0) },
                        valueRange = 0f..2000f
                    )
                }

                Button(
                    onClick = onSaveToPortfolio,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_calculator_loan_button")
                ) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save to My Loans Portfolio")
                }
            }
        }

        // Amortization Schedule Table (Yearly / Monthly Toggle)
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
                    Text("Amortization Schedule", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = !showMonthlyTable,
                            onClick = { showMonthlyTable = false },
                            label = { Text("Yearly") }
                        )
                        FilterChip(
                            selected = showMonthlyTable,
                            onClick = { showMonthlyTable = true },
                            label = { Text("Monthly") }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(if (showMonthlyTable) "Mo" else "Yr", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.6f))
                    Text("Principal", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    Text("Interest", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    Text("Balance", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.1f))
                }
                Spacer(Modifier.height(6.dp))
                HorizontalDivider()

                if (!showMonthlyTable) {
                    calc.result.yearlySchedule.take(30).forEach { yr ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        ) {
                            Text("Y${yr.yearNumber}", style = CurrencyBodyStyle, modifier = Modifier.weight(0.6f))
                            Text(FinanceFormatters.compactCurrency(yr.totalPrincipal, masked), style = CurrencyBodyStyle, modifier = Modifier.weight(1f))
                            Text(FinanceFormatters.compactCurrency(yr.totalInterest, masked), style = CurrencyBodyStyle, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.weight(1f))
                            Text(FinanceFormatters.compactCurrency(yr.endingBalance, masked), style = CurrencyBodyStyle, modifier = Modifier.weight(1.1f))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }
                } else {
                    calc.result.schedule.take(60).forEach { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp)
                        ) {
                            Text("#${row.monthNumber}", style = CurrencyBodyStyle, modifier = Modifier.weight(0.6f))
                            Text(FinanceFormatters.compactCurrency(row.principalPaid, masked), style = CurrencyBodyStyle, modifier = Modifier.weight(1f))
                            Text(FinanceFormatters.compactCurrency(row.interestPaid, masked), style = CurrencyBodyStyle, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.weight(1f))
                            Text(FinanceFormatters.compactCurrency(row.remainingBalance, masked), style = CurrencyBodyStyle, modifier = Modifier.weight(1.1f))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }
                    if (calc.result.schedule.size > 60) {
                        Text(
                            text = "Showing first 60 of ${calc.result.schedule.size} monthly rows (switch to Yearly for full term).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleLoanPayoffCurve(calc: LoanCalculatorUiState, masked: Boolean) {
    val baseResult = remember(calc.principal, calc.annualRate, calc.termMonths) {
        LoanCalculatorEngine.calculateEmiAndSchedule(calc.principal, calc.annualRate, calc.termMonths, 0.0)
    }
    val baseSeries = listOf(calc.principal) + baseResult.schedule.map { it.remainingBalance }
    val accelSeries = listOf(calc.principal) + calc.result.schedule.map { it.remainingBalance }
    val maxMonths = max(1, baseSeries.size - 1)
    val maxBal = max(1.0, calc.principal)
    val baseColor = MaterialTheme.colorScheme.outline
    val accelColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Loan balance forecast chart showing payoff in ${calc.result.monthsToPayoff} months compared to ${calc.result.baselineMonths} baseline months."
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
        ) {
            val w = size.width
            val h = size.height
            for (i in 0..3) {
                val y = h * (i / 3f)
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            }
            fun drawSeries(values: List<Double>, color: androidx.compose.ui.graphics.Color, widthDp: Float) {
                if (values.size < 2) return
                val path = Path()
                values.forEachIndexed { idx, bal ->
                    val x = (idx.toFloat() / maxMonths.toFloat()) * w
                    val y = h - ((bal / maxBal).toFloat().coerceIn(0f, 1f) * (h - 6.dp.toPx()))
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = color, style = Stroke(width = widthDp.dp.toPx(), cap = StrokeCap.Round))
            }
            drawSeries(baseSeries, baseColor, 2.5f)
            drawSeries(accelSeries, accelColor, 3.5f)
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Start ${FinanceFormatters.compactCurrency(calc.principal, masked)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("With Extra: ${FinanceFormatters.futureMonthYear(calc.result.monthsToPayoff)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text("Base: ${FinanceFormatters.futureMonthYear(calc.result.baselineMonths)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StrategySimulatorSection(
    report: DebtComparisonReport,
    extraDebtPayment: Double,
    masked: Boolean,
    onSetExtraPayment: (Double) -> Unit,
    onAddLoan: () -> Unit
) {
    if (report.totalStartingDebt <= 0.0) {
        EmptyHintCard(
            title = "Add loans to compare Snowball vs. Avalanche",
            subtitle = "Once you have one or more active loans, simulate extra monthly payments and compare exact payoff dates and interest savings.",
            actionLabel = "Add Loan",
            onAction = onAddLoan
        )
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Extra Monthly Payment Slider
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Extra Monthly Debt Budget", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "+${FinanceFormatters.currency(extraDebtPayment, masked)}/mo",
                        style = CurrencyTitleStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(4.dp))
                Slider(
                    value = extraDebtPayment.toFloat().coerceIn(0f, 2000f),
                    onValueChange = { onSetExtraPayment((it / 25f).roundToInt() * 25.0) },
                    valueRange = 0f..2000f,
                    modifier = Modifier.testTag("strategy_extra_payment_slider")
                )
                Text(
                    text = "Total monthly debt payment: ${FinanceFormatters.currency(report.totalMonthlyMinimums + extraDebtPayment, masked)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Dual-Curve Long-Term Debt Payoff Chart
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Long-Term Debt Balance Forecast", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                DebtForecastLineChart(report = report, masked = masked)
            }
        }

        // Side-by-Side Comparison Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StrategyComparisonCard(
                forecast = report.avalanche,
                highlight = true,
                masked = masked,
                modifier = Modifier.weight(1f)
            )
            StrategyComparisonCard(
                forecast = report.snowball,
                highlight = false,
                masked = masked,
                modifier = Modifier.weight(1f)
            )
        }

        // Baseline Reference
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Baseline (Minimums Only)", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "Payoff: ${FinanceFormatters.futureMonthYear(report.baseline.totalMonths)} (${LoanCalculatorEngine.formatMonthsToYearsAndMonths(report.baseline.totalMonths)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Total Interest", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(FinanceFormatters.currency(report.baseline.totalInterestPaid, masked), style = CurrencyBodyStyle)
                }
            }
        }
    }
}

@Composable
private fun StrategyComparisonCard(
    forecast: DebtStrategyForecast,
    highlight: Boolean,
    masked: Boolean,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = forecast.strategy.label,
                style = MaterialTheme.typography.titleSmall,
                color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = forecast.strategy.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = FinanceFormatters.futureMonthYear(forecast.totalMonths),
                style = CurrencyTitleStyle,
                color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = LoanCalculatorEngine.formatMonthsToYearsAndMonths(forecast.totalMonths),
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Text(
                text = "Save ${FinanceFormatters.currency(forecast.interestSavedVsBaseline, masked)}",
                style = CurrencyBodyStyle,
                color = financeColors.income
            )
            Text(
                text = "${forecast.monthsSavedVsBaseline} mos faster",
                style = MaterialTheme.typography.labelSmall,
                color = financeColors.income
            )
            Text(
                text = "Interest: ${FinanceFormatters.compactCurrency(forecast.totalInterestPaid, masked)}",
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
