package com.myproject.accounting_tracking_api.entity

import jakarta.persistence.*
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

// 대출 (차량 할부 등)
@Entity
@Table(name = "loan")
@EntityListeners(AuditingEntityListener::class)
class Loan(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    // 예: 차 할부, 운영자금 대출
    @Column(nullable = false, length = 100)
    var name: String,

    // 대출 기관 (선택)
    @Column(length = 100)
    var lender: String? = null,

    // 빌린 원금 총액
    @Column(name = "principal_amount", nullable = false, precision = 15, scale = 2)
    var principalAmount: BigDecimal,

    // 연 이자율(%) (선택)
    @Column(name = "interest_rate", precision = 6, scale = 3)
    var interestRate: BigDecimal? = null,

    // 월 상환액 (선택)
    @Column(name = "monthly_payment", precision = 15, scale = 2)
    var monthlyPayment: BigDecimal? = null,

    @Column(name = "start_date")
    var startDate: LocalDate? = null,

    @Column(name = "maturity_date")
    var maturityDate: LocalDate? = null,

    @Column(length = 255)
    var memo: String? = null,

    @Column(name = "is_deleted", nullable = false)
    var isDeleted: Boolean = false,

    @CreatedDate
    @Column(nullable = false, updatable = false)
    var createdAt: LocalDateTime = LocalDateTime.now(),

    @LastModifiedDate
    var updatedAt: LocalDateTime? = null
)

// 대출 상환 내역
// 원금·이자 구분을 모르면 둘 다 null 로 두고 "확인 필요"로 표시한다.
@Entity
@Table(name = "loan_repayment")
@EntityListeners(AuditingEntityListener::class)
class LoanRepayment(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @Column(name = "loan_id", nullable = false)
    var loanId: Long,

    @Column(name = "repayment_date", nullable = false)
    var repaymentDate: LocalDate,

    // 실제로 나간 총액
    @Column(nullable = false, precision = 15, scale = 2)
    var amount: BigDecimal,

    @Column(name = "principal_amount", precision = 15, scale = 2)
    var principalAmount: BigDecimal? = null,

    @Column(name = "interest_amount", precision = 15, scale = 2)
    var interestAmount: BigDecimal? = null,

    @Column(length = 255)
    var memo: String? = null,

    @Column(name = "is_deleted", nullable = false)
    var isDeleted: Boolean = false,

    @CreatedDate
    @Column(nullable = false, updatable = false)
    var createdAt: LocalDateTime = LocalDateTime.now(),

    @LastModifiedDate
    var updatedAt: LocalDateTime? = null
)
