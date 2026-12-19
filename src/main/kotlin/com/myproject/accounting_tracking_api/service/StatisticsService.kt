package com.myproject.accounting_tracking_api.service

import com.myproject.accounting_tracking_api.dto.*
import com.myproject.accounting_tracking_api.entity.AccountItem
import com.myproject.accounting_tracking_api.repository.AccountItemRepository
import com.myproject.accounting_tracking_api.repository.CustomerRepository
import com.myproject.accounting_tracking_api.repository.PaymentMatchRepository
import com.myproject.accounting_tracking_api.repository.PaymentRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

@Service
@Transactional(readOnly = true)
class StatisticsService(
    private val accountItemRepository: AccountItemRepository,
    private val paymentRepository: PaymentRepository,
    private val paymentMatchRepository: PaymentMatchRepository,
    private val customerRepository: CustomerRepository,
    private val paymentMatcher: PaymentMatcher
) {

    companion object {
        // 실제 입금은 앱 수금할운임보다 건당 0~40원 정도 더 들어온다
        private val NORMAL_DIFF_PER_ITEM = BigDecimal("40")
    }

    // ========================================
    // 받을 돈 (아직 입금이 연결되지 않은 운행)
    // ========================================

    fun getReceivables(
        customerId: Long?,
        asOf: LocalDate
    ): ReceivablesResponse {

        val items = accountItemRepository.findReceivables(customerId)

        val names = customerRepository
            .findAllById(items.mapNotNull { it.customerId }.distinct())
            .associate { it.id!! to it.name }

        val byCustomer = items
            .groupBy { it.customerId!! }
            .map { (id, customerItems) ->
                ReceivableByCustomer(
                    customerId = id,
                    customerName = names[id] ?: "거래처 #$id",
                    count = customerItems.size,
                    expectedAmount = customerItems.sumOf { expectedAmount(it) },
                    oldestItemDate = customerItems.minOf { it.itemDate }
                )
            }
            .sortedByDescending { it.expectedAmount }

        return ReceivablesResponse(
            asOf = asOf,
            totalCount = items.size,
            totalExpectedAmount = byCustomer.sumOf { it.expectedAmount },
            oldestItemDate = items.minOfOrNull { it.itemDate },
            customers = byCustomer
        )
    }

    // ========================================
    // 월별 실수령
    // ========================================

    fun getMonthlyIncome(
        from: YearMonth,
        to: YearMonth,
        customerId: Long?
    ): MonthlyIncomeResponse {

        require(!from.isAfter(to)) {
            "시작 월은 종료 월보다 늦을 수 없습니다."
        }

        require(ChronoUnit.MONTHS.between(from, to) < 60) {
            "최대 5년까지 조회할 수 있습니다."
        }

        val startDate = from.atDay(1)
        val endDate = to.atEndOfMonth()

        val items = accountItemRepository
            .findForStatistics(startDate, endDate, customerId)
            .filter { it.amount > 0 }

        val payments = paymentRepository
            .findForStatistics(startDate, endDate, customerId)

        val itemsByMonth = items.groupBy { YearMonth.from(it.itemDate) }
        val paymentsByMonth = payments.groupBy { YearMonth.from(it.paymentDate) }

        val months = generateSequence(from) { it.plusMonths(1) }
            .takeWhile { !it.isAfter(to) }
            .toList()

        val rows = months.map { month ->

            val monthItems = itemsByMonth[month].orEmpty()
            val monthPayments = paymentsByMonth[month].orEmpty()

            val deposits = monthItems.mapNotNull { depositOf(it) }

            MonthlyIncomeRow(
                month = month.toString(),
                workCount = monthItems.size,
                supplyAmount = deposits.sumOf { it.supplyAmount },
                vatAmount = deposits.sumOf { it.vatAmount },
                insuranceAmount = deposits.sumOf { it.insuranceAmount },
                expectedDepositAmount = deposits.sumOf { it.minAmount },
                receivedAmount = monthPayments.sumOf { it.amount },
                paymentCount = monthPayments.size
            )
        }

        val total = MonthlyIncomeRow(
            month = "합계",
            workCount = rows.sumOf { it.workCount },
            supplyAmount = rows.sumOf { it.supplyAmount },
            vatAmount = rows.sumOf { it.vatAmount },
            insuranceAmount = rows.sumOf { it.insuranceAmount },
            expectedDepositAmount = rows.sumOf { it.expectedDepositAmount },
            receivedAmount = rows.sumOf { it.receivedAmount },
            paymentCount = rows.sumOf { it.paymentCount }
        )

        return MonthlyIncomeResponse(rows = rows, total = total)
    }

    // ========================================
    // 입금 차이
    // ========================================

    fun getDepositDiffs(
        startDate: LocalDate,
        endDate: LocalDate,
        customerId: Long?
    ): DepositDiffResponse {

        val payments = paymentRepository
            .findForStatistics(startDate, endDate, customerId)

        val matchesByPayment = paymentMatchRepository
            .findAllByPaymentIdIn(payments.map { it.id!! })
            .groupBy { it.paymentId }

        val itemsById = accountItemRepository
            .findAllById(
                matchesByPayment.values.flatten().map { it.accountItemId }
            )
            .associateBy { it.id!! }

        val customerNames = customerRepository
            .findAllById(payments.map { it.customerId }.distinct())
            .associate { it.id!! to it.name }

        val rows = payments.map { payment ->

            val matches = matchesByPayment[payment.id!!].orEmpty()

            val matchedAmount = matches.sumOf { it.matchedAmount }

            val expected = matches.sumOf { match ->
                itemsById[match.accountItemId]
                    ?.let { expectedAmount(it) }
                    ?: BigDecimal.ZERO
            }

            val unmatched = payment.amount.subtract(matchedAmount)
            val diff = matchedAmount.subtract(expected)

            val perItem = if (matches.isEmpty()) {
                null
            } else {
                diff.divide(BigDecimal(matches.size), 1, RoundingMode.HALF_UP)
            }

            val flag = when {
                matches.isEmpty() || unmatched.signum() > 0 -> DepositDiffFlag.UNMATCHED
                diff.signum() < 0 -> DepositDiffFlag.LESS
                perItem != null && perItem > NORMAL_DIFF_PER_ITEM -> DepositDiffFlag.MORE
                else -> DepositDiffFlag.NORMAL
            }

            DepositDiffRow(
                paymentId = payment.id!!,
                paymentDate = payment.paymentDate,
                customerName = customerNames[payment.customerId] ?: "-",
                amount = payment.amount,
                itemCount = matches.size,
                expectedAmount = expected,
                diffAmount = diff,
                diffPerItem = perItem,
                unmatchedAmount = unmatched,
                flag = flag
            )
        }

        return DepositDiffResponse(
            rows = rows,
            totalAmount = rows.sumOf { it.amount },
            totalExpectedAmount = rows.sumOf { it.expectedAmount },
            totalDiffAmount = rows
                .filter { it.itemCount > 0 }
                .sumOf { it.diffAmount }
        )
    }

    // ========================================
    // 공통
    // ========================================

    private fun depositOf(item: AccountItem): PaymentMatcher.ExpectedDeposit? =
        paymentMatcher
            .normalizeAmount(item.amount)
            ?.takeIf { it.signum() > 0 }
            ?.let { paymentMatcher.expectedDeposit(it) }

    // 앱의 수금할운임 = 공급가 + 부가세 − 산재보험료
    private fun expectedAmount(item: AccountItem): BigDecimal =
        depositOf(item)?.minAmount ?: BigDecimal.ZERO
}
