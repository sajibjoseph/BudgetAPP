package com.example

import com.example.data.model.LoanAccount
import com.example.data.model.LoanType
import com.example.domain.loan.LoanCalculatorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoanCalculatorEngineTest {

    @Test
    fun calculateEmi_standardAutoLoan_matchesExpectedPaymentAndZeroEndingBalance() {
        val result = LoanCalculatorEngine.calculateEmiAndSchedule(
            principal = 25_000.0,
            annualRatePercent = 6.0,
            termMonths = 60,
            extraMonthlyPayment = 0.0
        )
        // Standard 25k @ 6% for 60 months EMI is ~$483.32
        assertEquals(483.32, result.monthlyEmi, 0.05)
        assertEquals(60, result.monthsToPayoff)
        assertEquals(0.0, result.schedule.last().remainingBalance, 0.01)
    }

    @Test
    fun extraMonthlyPayment_reducesMonthsAndSavesInterest() {
        val result = LoanCalculatorEngine.calculateEmiAndSchedule(
            principal = 25_000.0,
            annualRatePercent = 6.5,
            termMonths = 60,
            extraMonthlyPayment = 150.0
        )
        assertTrue(result.monthsToPayoff < result.baselineMonths)
        assertTrue(result.monthsSavedWithExtra > 10)
        assertTrue(result.interestSavedWithExtra > 800.0)
        assertEquals(0.0, result.schedule.last().remainingBalance, 0.01)
    }

    @Test
    fun avalancheStrategy_savesEqualOrMoreInterestThanSnowball() {
        val loans = listOf(
            LoanAccount(
                id = "card",
                loanName = "High APR Card",
                loanType = LoanType.CREDIT_CARD.wireValue,
                originalPrincipal = 8_000.0,
                remainingBalance = 8_000.0,
                annualInterestRate = 21.9,
                monthlyPayment = 220.0,
                remainingMonths = 60
            ),
            LoanAccount(
                id = "student",
                loanName = "Small Student Loan",
                loanType = LoanType.STUDENT.wireValue,
                originalPrincipal = 4_000.0,
                remainingBalance = 4_000.0,
                annualInterestRate = 4.5,
                monthlyPayment = 110.0,
                remainingMonths = 40
            )
        )
        val report = LoanCalculatorEngine.compareMultiLoanStrategies(loans, extraMonthlyPayment = 250.0)
        assertTrue(report.avalanche.totalInterestPaid <= report.snowball.totalInterestPaid)
        assertTrue(report.avalanche.interestSavedVsBaseline > 0.0)
        assertTrue(report.avalanche.totalMonths < report.baseline.totalMonths)
        assertEquals(2, report.avalanche.milestones.size)
    }
}
