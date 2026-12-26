package com.myproject.accounting_tracking_api.service

import com.myproject.accounting_tracking_api.entity.Expense
import com.myproject.accounting_tracking_api.entity.ExpenseCategory
import com.myproject.accounting_tracking_api.entity.LoanRepayment
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

class OutgoStatisticsTest {

    private fun expense(date: String, amount: String) = Expense(
        expenseDate = LocalDate.parse(date),
        category = ExpenseCategory.FUEL,
        amount = BigDecimal(amount)
    )

    private fun repayment(date: String, amount: String, principal: String?, interest: String?) =
        LoanRepayment(
            loanId = 1,
            repaymentDate = LocalDate.parse(date),
            amount = BigDecimal(amount),
            principalAmount = principal?.let { BigDecimal(it) },
            interestAmount = interest?.let { BigDecimal(it) }
        )

    private fun assertAmount(expected: String, actual: BigDecimal) =
        assertEquals(0, BigDecimal(expected).compareTo(actual), "expected $expected but was $actual")

    private val from = YearMonth.of(2026, 10)
    private val to = YearMonth.of(2026, 12)

    @Test
    fun `지출과 상환을 월별로 나누어 더한다`() {
        val rows = OutgoStatisticsService.summarize(
            from, to,
            listOf(expense("2026-10-01", "50000"), expense("2026-10-31", "30000"), expense("2026-12-01", "7000")),
            listOf(repayment("2026-10-15", "620000", "528000", "92000"))
        )
        assertEquals(listOf("2026-10", "2026-11", "2026-12"), rows.map { it.month })
        assertAmount("80000", rows[0].expenseAmount)
        assertAmount("92000", rows[0].interestAmount)
        assertAmount("528000", rows[0].principalAmount)
        assertAmount("0", rows[1].expenseAmount)
        assertAmount("0", rows[1].interestAmount)
        assertAmount("7000", rows[2].expenseAmount)
    }

    @Test
    fun `원금 이자를 나누지 않은 상환은 합계에서 빼고 따로 센다`() {
        val row = OutgoStatisticsService.summarize(
            to, to,
            emptyList(),
            listOf(
                repayment("2026-12-10", "620000", null, null),
                repayment("2026-12-20", "100000", "90000", "10000")
            )
        ).single()
        assertAmount("10000", row.interestAmount)
        assertAmount("90000", row.principalAmount)
        assertEquals(1, row.reviewCount)
        assertAmount("620000", row.reviewAmount)
    }
}
