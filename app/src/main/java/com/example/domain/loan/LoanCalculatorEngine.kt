package com.example.domain.loan

import com.example.data.model.LoanAccount
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

data class AmortizationRow(
    val monthNumber: Int,
    val payment: Double,
    val principalPaid: Double,
    val interestPaid: Double,
    val remainingBalance: Double
)

data class YearlyAmortizationRow(
    val yearNumber: Int,
    val totalPayment: Double,
    val totalPrincipal: Double,
    val totalInterest: Double,
    val endingBalance: Double
)

data class EmiCalculationResult(
    val monthlyEmi: Double,
    val totalInterest: Double,
    val totalCost: Double,
    val monthsToPayoff: Int,
    val baselineMonths: Int,
    val baselineInterest: Double,
    val monthsSavedWithExtra: Int,
    val interestSavedWithExtra: Double,
    val schedule: List<AmortizationRow>,
    val yearlySchedule: List<YearlyAmortizationRow>
)

enum class PayoffStrategy(val label: String, val subtitle: String) {
    BASELINE("Minimums Only", "Standard scheduled payments"),
    SNOWBALL("Debt Snowball", "Smallest balance paid off first"),
    AVALANCHE("Debt Avalanche", "Highest APR paid off first")
}

data class LoanMilestone(
    val loanId: String,
    val loanName: String,
    val loanType: String,
    val startingBalance: Double,
    val apr: Double,
    val payoffMonth: Int
)

data class DebtStrategyForecast(
    val strategy: PayoffStrategy,
    val totalMonths: Int,
    val totalInterestPaid: Double,
    val totalPaid: Double,
    val monthsSavedVsBaseline: Int,
    val interestSavedVsBaseline: Double,
    val monthlyTotalBalances: List<Double>,
    val milestones: List<LoanMilestone>
)

data class DebtComparisonReport(
    val totalStartingDebt: Double,
    val totalMonthlyMinimums: Double,
    val weightedAverageApr: Double,
    val extraMonthlyPayment: Double,
    val baseline: DebtStrategyForecast,
    val snowball: DebtStrategyForecast,
    val avalanche: DebtStrategyForecast
)

object LoanCalculatorEngine {

    fun calculateMonthlyEmi(principal: Double, annualRatePercent: Double, termMonths: Int): Double {
        if (principal <= 0.0 || termMonths <= 0) return 0.0
        val monthlyRate = annualRatePercent / 100.0 / 12.0
        if (monthlyRate <= 0.0) {
            return principal / termMonths.toDouble()
        }
        val factor = (1.0 + monthlyRate).pow(termMonths)
        return principal * (monthlyRate * factor) / (factor - 1.0)
    }

    fun calculateEmiAndSchedule(
        principal: Double,
        annualRatePercent: Double,
        termMonths: Int,
        extraMonthlyPayment: Double = 0.0
    ): EmiCalculationResult {
        val safePrincipal = principal.coerceAtLeast(0.0)
        val safeApr = annualRatePercent.coerceIn(0.0, 100.0)
        val safeTerm = termMonths.coerceIn(1, 600)
        val safeExtra = extraMonthlyPayment.coerceAtLeast(0.0)

        val baseEmi = calculateMonthlyEmi(safePrincipal, safeApr, safeTerm)
        val baseSchedule = simulateSingleLoan(safePrincipal, safeApr, baseEmi, 0.0, 600)
        val baseInterest = baseSchedule.sumOf { it.interestPaid }

        val actualSchedule = if (safeExtra > 0.0) {
            simulateSingleLoan(safePrincipal, safeApr, baseEmi, safeExtra, 600)
        } else {
            baseSchedule
        }
        val actualInterest = actualSchedule.sumOf { it.interestPaid }
        val yearly = actualSchedule.chunked(12).mapIndexed { index, chunk ->
            YearlyAmortizationRow(
                yearNumber = index + 1,
                totalPayment = chunk.sumOf { it.payment },
                totalPrincipal = chunk.sumOf { it.principalPaid },
                totalInterest = chunk.sumOf { it.interestPaid },
                endingBalance = chunk.lastOrNull()?.remainingBalance ?: 0.0
            )
        }

        return EmiCalculationResult(
            monthlyEmi = baseEmi,
            totalInterest = actualInterest,
            totalCost = safePrincipal + actualInterest,
            monthsToPayoff = actualSchedule.size,
            baselineMonths = baseSchedule.size,
            baselineInterest = baseInterest,
            monthsSavedWithExtra = (baseSchedule.size - actualSchedule.size).coerceAtLeast(0),
            interestSavedWithExtra = (baseInterest - actualInterest).coerceAtLeast(0.0),
            schedule = actualSchedule,
            yearlySchedule = yearly
        )
    }

    private fun simulateSingleLoan(
        principal: Double,
        annualRatePercent: Double,
        basePayment: Double,
        extraPayment: Double,
        maxMonths: Int
    ): List<AmortizationRow> {
        if (principal <= 0.01) return emptyList()
        val monthlyRate = annualRatePercent / 100.0 / 12.0
        var balance = principal
        val rows = mutableListOf<AmortizationRow>()
        val targetPayment = max(basePayment + extraPayment, balance * monthlyRate + 1.0)

        var month = 1
        while (balance > 0.01 && month <= maxMonths) {
            val interest = balance * monthlyRate
            val payment = min(balance + interest, targetPayment)
            val principalPaid = (payment - interest).coerceAtLeast(0.0)
            balance = (balance - principalPaid).coerceAtLeast(0.0)
            if (balance < 0.01) balance = 0.0
            rows.add(
                AmortizationRow(
                    monthNumber = month,
                    payment = payment,
                    principalPaid = principalPaid,
                    interestPaid = interest,
                    remainingBalance = balance
                )
            )
            month++
        }
        return rows
    }

    fun compareMultiLoanStrategies(
        loans: List<LoanAccount>,
        extraMonthlyPayment: Double
    ): DebtComparisonReport {
        val activeLoans = loans.filter { it.remainingBalance > 0.01 }
        val totalDebt = activeLoans.sumOf { it.remainingBalance }
        val totalMin = activeLoans.sumOf { it.monthlyPayment }
        val weightedApr = if (totalDebt > 0.0) {
            activeLoans.sumOf { it.remainingBalance * it.annualInterestRate } / totalDebt
        } else {
            0.0
        }

        val baseline = simulatePortfolio(activeLoans, PayoffStrategy.BASELINE, 0.0, null)
        val snowball = simulatePortfolio(activeLoans, PayoffStrategy.SNOWBALL, extraMonthlyPayment.coerceAtLeast(0.0), baseline)
        val avalanche = simulatePortfolio(activeLoans, PayoffStrategy.AVALANCHE, extraMonthlyPayment.coerceAtLeast(0.0), baseline)

        return DebtComparisonReport(
            totalStartingDebt = totalDebt,
            totalMonthlyMinimums = totalMin,
            weightedAverageApr = weightedApr,
            extraMonthlyPayment = extraMonthlyPayment.coerceAtLeast(0.0),
            baseline = baseline,
            snowball = snowball,
            avalanche = avalanche
        )
    }

    private fun simulatePortfolio(
        loans: List<LoanAccount>,
        strategy: PayoffStrategy,
        extraPayment: Double,
        baselineRef: DebtStrategyForecast?
    ): DebtStrategyForecast {
        if (loans.isEmpty()) {
            return DebtStrategyForecast(
                strategy = strategy,
                totalMonths = 0,
                totalInterestPaid = 0.0,
                totalPaid = 0.0,
                monthsSavedVsBaseline = 0,
                interestSavedVsBaseline = 0.0,
                monthlyTotalBalances = listOf(0.0),
                milestones = emptyList()
            )
        }

        data class SimLoan(
            val source: LoanAccount,
            var balance: Double,
            var payoffMonth: Int? = null
        )

        val simLoans = loans.map { SimLoan(it, it.remainingBalance) }
        val monthlyBalances = mutableListOf(simLoans.sumOf { it.balance })
        var totalInterest = 0.0
        var totalPaid = 0.0
        val maxMonths = 480

        var month = 0
        while (simLoans.any { it.balance > 0.01 } && month < maxMonths) {
            month++
            // 1. Accrue monthly interest
            for (item in simLoans) {
                if (item.balance > 0.01) {
                    val interest = item.balance * (item.source.annualInterestRate / 100.0 / 12.0)
                    item.balance += interest
                    totalInterest += interest
                }
            }

            // 2. Pay required minimums on all active loans; roll freed minimums into snowball/avalanche pool
            var rolloverPool = if (strategy == PayoffStrategy.BASELINE) 0.0 else extraPayment
            for (item in simLoans) {
                if (item.balance <= 0.01) {
                    if (strategy != PayoffStrategy.BASELINE) {
                        rolloverPool += item.source.monthlyPayment
                    }
                    continue
                }
                val minDue = min(item.balance, item.source.monthlyPayment)
                item.balance -= minDue
                totalPaid += minDue
                if (strategy != PayoffStrategy.BASELINE && minDue < item.source.monthlyPayment) {
                    rolloverPool += (item.source.monthlyPayment - minDue)
                }
                if (item.balance <= 0.01) {
                    item.balance = 0.0
                    if (item.payoffMonth == null) item.payoffMonth = month
                }
            }

            // 3. Apply rollover + extra payment to priority target
            if (strategy != PayoffStrategy.BASELINE && rolloverPool > 0.01) {
                val orderedTargets = when (strategy) {
                    PayoffStrategy.SNOWBALL -> simLoans
                        .filter { it.balance > 0.01 }
                        .sortedWith(compareBy<SimLoan> { it.balance }.thenByDescending { it.source.annualInterestRate })
                    PayoffStrategy.AVALANCHE -> simLoans
                        .filter { it.balance > 0.01 }
                        .sortedWith(compareByDescending<SimLoan> { it.source.annualInterestRate }.thenBy { it.balance })
                    PayoffStrategy.BASELINE -> emptyList()
                }
                for (target in orderedTargets) {
                    if (rolloverPool <= 0.01) break
                    val applied = min(target.balance, rolloverPool)
                    target.balance -= applied
                    rolloverPool -= applied
                    totalPaid += applied
                    if (target.balance <= 0.01) {
                        target.balance = 0.0
                        if (target.payoffMonth == null) target.payoffMonth = month
                    }
                }
            }

            monthlyBalances.add(simLoans.sumOf { it.balance })
        }

        val milestones = simLoans
            .map {
                LoanMilestone(
                    loanId = it.source.id,
                    loanName = it.source.loanName,
                    loanType = it.source.loanType,
                    startingBalance = it.source.remainingBalance,
                    apr = it.source.annualInterestRate,
                    payoffMonth = it.payoffMonth ?: month
                )
            }
            .sortedBy { it.payoffMonth }

        val monthsSaved = baselineRef?.let { (it.totalMonths - month).coerceAtLeast(0) } ?: 0
        val interestSaved = baselineRef?.let { (it.totalInterestPaid - totalInterest).coerceAtLeast(0.0) } ?: 0.0

        return DebtStrategyForecast(
            strategy = strategy,
            totalMonths = month,
            totalInterestPaid = (totalInterest * 100.0).roundToLong() / 100.0,
            totalPaid = (totalPaid * 100.0).roundToLong() / 100.0,
            monthsSavedVsBaseline = monthsSaved,
            interestSavedVsBaseline = (interestSaved * 100.0).roundToLong() / 100.0,
            monthlyTotalBalances = monthlyBalances,
            milestones = milestones
        )
    }

    fun formatMonthsToYearsAndMonths(totalMonths: Int): String {
        if (totalMonths <= 0) return "Debt-free"
        val years = totalMonths / 12
        val months = totalMonths % 12
        return when {
            years > 0 && months > 0 -> "${years}y ${months}m"
            years > 0 -> "${years}y"
            else -> "${months}m"
        }
    }

    fun estimateTermMonths(balance: Double, apr: Double, monthlyPayment: Double): Int {
        if (balance <= 0.0 || monthlyPayment <= 0.0) return 12
        val r = apr / 100.0 / 12.0
        if (r <= 0.0) return ceil(balance / monthlyPayment).toInt().coerceIn(1, 600)
        if (monthlyPayment <= balance * r) return 600
        val n = -kotlin.math.ln(1.0 - (balance * r) / monthlyPayment) / kotlin.math.ln(1.0 + r)
        return ceil(n).toInt().coerceIn(1, 600)
    }
}
