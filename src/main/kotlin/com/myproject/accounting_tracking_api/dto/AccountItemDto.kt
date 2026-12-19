package com.myproject.accounting_tracking_api.dto

import com.myproject.accounting_tracking_api.entity.PaymentMatchType
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

data class AccountItemRequest(
    val itemDate: LocalDate,
    val origin: String,
    val destination: String,
    val amount: Double,
    val isPaid: Boolean,
    val notes: String?,
    val customerId: Long? = null,
    val itemTime: LocalTime? = null
)

data class AccountItemResponse(
    val id: Long,
    val itemDate: LocalDate,
    val origin: String,
    val destination: String,
    val amount: Double,
    val isPaid: Boolean,
    val notes: String?,
    val isDeleted: Boolean,
    val customerId: Long? = null,
    val customerName: String? = null,
    val itemTime: LocalTime? = null,
    val paymentId: Long? = null,
    val matchType: PaymentMatchType? = null,
    // 입금 예상 금액 (금액 + 부가세 10% − 산재보험료 0.4008%)
    val vatAmount: BigDecimal? = null,
    val insuranceAmount: BigDecimal? = null,
    val expectedDepositAmount: BigDecimal? = null,
    // 건당 허용 오차(50원)를 더한 최대 입금액
    val expectedDepositMaxAmount: BigDecimal? = null,
    val paymentStatus: PaymentStatus =
        if (isPaid) PaymentStatus.PAID
        else PaymentStatus.UNPAID
)

data class AccountItemSearchRequest(
    val startDate: String?,
    val endDate: String?,
    val keyword: String?,
    val isPaid: Boolean?,
    val isDeleted: Boolean?,
    val customerId: Long? = null,
    val paymentStatus: PaymentStatus? = null
)

// 운행 수금 상태
enum class PaymentStatus {
    // 입금이 연결되지 않음
    UNPAID,
    // 입금이 연결됨, 또는 직접 수금 완료로 표시함(현금 등)
    PAID
}
