package com.myproject.accounting_tracking_api.dto

import com.myproject.accounting_tracking_api.entity.PaymentMatchType
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Digits
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class PaymentRequest(

    @field:Positive(message = "올바른 거래처를 선택해주세요.")
    val customerId: Long,

    val paymentDate: LocalDate,

    @field:DecimalMin(
        value = "0.01",
        message = "입금액은 0보다 커야 합니다."
    )
    @field:Digits(integer = 13, fraction = 2)
    val amount: BigDecimal,

    @field:Size(max = 255)
    val notes: String? = null,

    // 미리보기에서 사용자가 확인한 작업 id 목록
    // null: 자동 매칭 / 빈 목록: 매칭 없이 저장 / 값 있음: 해당 작업으로 매칭
    val accountItemIds: List<Long>? = null
)

data class PaymentMatchPreviewRequest(

    @field:Positive(message = "올바른 거래처를 선택해주세요.")
    val customerId: Long,

    val paymentDate: LocalDate,

    @field:DecimalMin(
        value = "0.01",
        message = "입금액은 0보다 커야 합니다."
    )
    @field:Digits(integer = 13, fraction = 2)
    val amount: BigDecimal,

    // 수정 중인 입금 id (해당 입금에 연결된 작업도 후보에 포함)
    val paymentId: Long? = null
)

enum class PaymentMatchPreviewStatus {
    // 맞는 조합이 하나
    MATCHED,
    // 맞는 조합이 여러 개
    AMBIGUOUS,
    // 입금일 이전의 미수금 작업이 없음
    NO_CANDIDATES,
    // 후보가 너무 많아 자동 탐색 불가
    TOO_MANY_CANDIDATES,
    // 입금액과 맞는 조합이 없음
    NO_COMBINATION
}

data class PaymentMatchPreviewItem(
    val accountItemId: Long,
    val itemDate: LocalDate,
    val itemTime: LocalTime?,
    val origin: String,
    val destination: String,
    val amount: BigDecimal,
    val matchedAmount: BigDecimal
)

data class PaymentMatchPreviewOption(
    val items: List<PaymentMatchPreviewItem>,
    val totalAmount: BigDecimal
)

data class PaymentMatchPreviewResponse(
    val status: PaymentMatchPreviewStatus,
    val candidateCount: Int,
    val maxCandidates: Int,
    val options: List<PaymentMatchPreviewOption>
)

data class PaymentResponse(
    val id: Long,
    val customerId: Long,
    val customerName: String,
    val paymentDate: LocalDate,
    val amount: BigDecimal,
    val notes: String?,
    val matchedAmount: BigDecimal,
    val unmatchedAmount: BigDecimal,
    val matchedCount: Int,
    val matchStatus: PaymentMatchStatus,
    val isDeleted: Boolean,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime?
)

data class PaymentSearchRequest(
    val startDate: String? = null,
    val endDate: String? = null,
    val customerId: Long? = null,
    val keyword: String? = null,
    val matchStatus: PaymentMatchStatus? = null
)

data class PaymentDetailResponse(
    val payment: PaymentResponse,
    val matches: List<PaymentMatchResponse>
)

data class PaymentMatchResponse(
    val id: Long,
    val paymentId: Long,
    val accountItemId: Long,
    val itemDate: LocalDate,
    val itemTime: LocalTime?,
    val origin: String,
    val destination: String?,
    val amount: BigDecimal,
    val matchedAmount: BigDecimal,
    val matchType: PaymentMatchType,
    val paymentStatus: PaymentStatus,
    val createdAt: LocalDateTime
)

data class ManualPaymentMatchRequest(

    @field:NotEmpty(
        message = "매칭할 작업 내역을 선택해주세요."
    )
    val accountItemIds: List<Long>
)

enum class PaymentMatchStatus {
    UNMATCHED,
    PARTIALLY_MATCHED,
    MATCHED
}
