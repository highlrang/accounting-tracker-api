package com.myproject.accounting_tracking_api.dto

import java.math.BigDecimal
import java.time.LocalDate

// ========================================
// 받을 돈 (미수금)
// ========================================

data class ReceivableByCustomer(
    val customerId: Long,
    val customerName: String,
    val count: Int,
    val expectedAmount: BigDecimal,
    // 가장 오래된 미수금 운행일
    val oldestItemDate: LocalDate
)

data class ReceivablesResponse(
    val asOf: LocalDate,
    val totalCount: Int,
    // 입금 예상액 기준 (공급가 + 부가세 − 산재보험료)
    val totalExpectedAmount: BigDecimal,
    val oldestItemDate: LocalDate?,
    val customers: List<ReceivableByCustomer>
)

// ========================================
// 월별 실수령
// ========================================

data class MonthlyIncomeRow(
    // yyyy-MM
    val month: String,
    val workCount: Int,
    // 공급가 (작업 금액 합계)
    val supplyAmount: BigDecimal,
    val vatAmount: BigDecimal,
    val insuranceAmount: BigDecimal,
    // 공급가 + 부가세 − 산재보험료
    val expectedDepositAmount: BigDecimal,
    // 그 달에 실제 들어온 입금 (입금일 기준)
    val receivedAmount: BigDecimal,
    val paymentCount: Int
)

data class MonthlyIncomeResponse(
    val rows: List<MonthlyIncomeRow>,
    val total: MonthlyIncomeRow
)

// ========================================
// 월별 나간 돈 (지출·대출 상환)
// ========================================

data class MonthlyOutgoRow(
    // yyyy-MM
    val month: String,
    val expenseAmount: BigDecimal,
    val interestAmount: BigDecimal,
    val principalAmount: BigDecimal,
    // 원금·이자를 아직 나누지 않은 상환 (이자·원금 합계에 들어가지 않음)
    val reviewCount: Int,
    val reviewAmount: BigDecimal
)

data class MonthlyOutgoResponse(
    val rows: List<MonthlyOutgoRow>
)

// ========================================
// 입금 차이
// ========================================

enum class DepositDiffFlag {
    // 정상 범위 (건당 0~40원)
    NORMAL,
    // 예상보다 적게 들어옴
    LESS,
    // 건당 40원 넘게 더 들어옴
    MORE,
    // 매칭되지 않은 금액이 남아 있음
    UNMATCHED
}

data class DepositDiffRow(
    val paymentId: Long,
    val paymentDate: LocalDate,
    val customerName: String,
    val amount: BigDecimal,
    val itemCount: Int,
    // 연결된 작업의 앱 기준 수금할운임 합계
    val expectedAmount: BigDecimal,
    // 입금액 − 예상액 (연결된 금액 기준)
    val diffAmount: BigDecimal,
    val diffPerItem: BigDecimal?,
    val unmatchedAmount: BigDecimal,
    val flag: DepositDiffFlag
)

data class DepositDiffResponse(
    val rows: List<DepositDiffRow>,
    val totalAmount: BigDecimal,
    val totalExpectedAmount: BigDecimal,
    val totalDiffAmount: BigDecimal
)
