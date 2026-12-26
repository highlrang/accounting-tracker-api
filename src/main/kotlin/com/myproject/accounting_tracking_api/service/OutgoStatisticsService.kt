package com.myproject.accounting_tracking_api.service

import com.myproject.accounting_tracking_api.dto.MonthlyOutgoResponse
import com.myproject.accounting_tracking_api.dto.MonthlyOutgoRow
import com.myproject.accounting_tracking_api.entity.Expense
import com.myproject.accounting_tracking_api.entity.LoanRepayment
import com.myproject.accounting_tracking_api.repository.ExpenseRepository
import com.myproject.accounting_tracking_api.repository.LoanRepaymentRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.YearMonth
import java.time.temporal.ChronoUnit

@Service
@Transactional(readOnly = true)
class OutgoStatisticsService(
    private val expenseRepository: ExpenseRepository,
    private val loanRepaymentRepository: LoanRepaymentRepository
) {

    fun getMonthlyOutgo(from: YearMonth, to: YearMonth): MonthlyOutgoResponse {

        require(!from.isAfter(to)) {
            "시작 월은 종료 월보다 늦을 수 없습니다."
        }

        require(ChronoUnit.MONTHS.between(from, to) < 60) {
            "최대 5년까지 조회할 수 있습니다."
        }

        val startDate = from.atDay(1)
        val endDate = to.atEndOfMonth()

        return MonthlyOutgoResponse(
            rows = summarize(
                from,
                to,
                expenseRepository.findAllInRange(startDate, endDate),
                loanRepaymentRepository.findAllInRange(startDate, endDate)
            )
        )
    }

    companion object {

        fun summarize(
            from: YearMonth,
            to: YearMonth,
            expenses: List<Expense>,
            repayments: List<LoanRepayment>
        ): List<MonthlyOutgoRow> {

            val expensesByMonth = expenses.groupBy { YearMonth.from(it.expenseDate) }
            val repaymentsByMonth = repayments.groupBy { YearMonth.from(it.repaymentDate) }

            return generateSequence(from) { it.plusMonths(1) }
                .takeWhile { !it.isAfter(to) }
                .map { month ->

                    // 원금·이자가 둘 다 비어 있으면 "확인 필요"
                    val (review, split) = repaymentsByMonth[month].orEmpty()
                        .partition { it.principalAmount == null && it.interestAmount == null }

                    MonthlyOutgoRow(
                        month = month.toString(),
                        expenseAmount = expensesByMonth[month].orEmpty().sumOf { it.amount },
                        interestAmount = split.sumOf { it.interestAmount ?: BigDecimal.ZERO },
                        principalAmount = split.sumOf { it.principalAmount ?: BigDecimal.ZERO },
                        reviewCount = review.size,
                        reviewAmount = review.sumOf { it.amount }
                    )
                }
                .toList()
        }
    }
}
