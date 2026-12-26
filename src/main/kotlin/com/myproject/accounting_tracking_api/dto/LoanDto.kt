package com.myproject.accounting_tracking_api.dto

import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Digits
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

data class LoanRequest(

    @field:NotBlank(message = "대출 이름을 입력해주세요.")
    @field:Size(max = 100)
    val name: String,

    @field:Size(max = 100)
    val lender: String? = null,

    @field:DecimalMin(value = "1", message = "원금은 1원 이상이어야 합니다.")
    @field:Digits(integer = 13, fraction = 2)
    val principalAmount: BigDecimal,

    @field:DecimalMin(value = "0", message = "이자율은 0 이상이어야 합니다.")
    @field:DecimalMax(value = "100", message = "이자율은 100 이하여야 합니다.")
    @field:Digits(integer = 3, fraction = 3)
    val interestRate: BigDecimal? = null,

    @field:DecimalMin(value = "0")
    @field:Digits(integer = 13, fraction = 2)
    val monthlyPayment: BigDecimal? = null,

    val startDate: LocalDate? = null,

    val maturityDate: LocalDate? = null,

    @field:Size(max = 255)
    val memo: String? = null
)

data class LoanResponse(
    val id: Long,
    val name: String,
    val lender: String?,
    val principalAmount: BigDecimal,
    val interestRate: BigDecimal?,
    val monthlyPayment: BigDecimal?,
    val startDate: LocalDate?,
    val maturityDate: LocalDate?,
    val memo: String?,

    // 상환 집계
    val totalRepaid: BigDecimal,
    // 원금으로 확인된 상환액
    val repaidPrincipal: BigDecimal,
    // 원금 − 확인된 원금 상환액 (확인 필요 건이 있으면 실제로는 이보다 적을 수 있음)
    val remainingPrincipal: BigDecimal,
    // 이자로 확인된 금액 (비용으로 집계할 금액)
    val totalInterest: BigDecimal,
    val repaymentCount: Int,
    // 원금·이자 구분을 모르는 상환 건수
    val needsReviewCount: Int,
    val lastRepaymentDate: LocalDate?,

    val createdAt: LocalDateTime
)

data class LoanRepaymentRequest(

    val repaymentDate: LocalDate,

    @field:DecimalMin(value = "1", message = "상환액은 1원 이상이어야 합니다.")
    @field:Digits(integer = 13, fraction = 2)
    val amount: BigDecimal,

    // 둘 중 하나만 넣으면 나머지는 상환액에서 뺀 값으로 계산한다.
    // 둘 다 비우면 "확인 필요"로 저장한다.
    @field:DecimalMin(value = "0")
    @field:Digits(integer = 13, fraction = 2)
    val principalAmount: BigDecimal? = null,

    @field:DecimalMin(value = "0")
    @field:Digits(integer = 13, fraction = 2)
    val interestAmount: BigDecimal? = null,

    @field:Size(max = 255)
    val memo: String? = null
)

data class LoanRepaymentResponse(
    val id: Long,
    val loanId: Long,
    val repaymentDate: LocalDate,
    val amount: BigDecimal,
    val principalAmount: BigDecimal?,
    val interestAmount: BigDecimal?,
    // 원금·이자 구분이 없음
    val needsReview: Boolean,
    val memo: String?
)

data class LoanDetailResponse(
    val loan: LoanResponse,
    val repayments: List<LoanRepaymentResponse>
)
