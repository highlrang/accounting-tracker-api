package com.myproject.accounting_tracking_api.entity

import jakarta.persistence.*
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

// 지출 분류
enum class ExpenseCategory {
    FUEL,         // 주유
    TOLL,         // 통행료
    MAINTENANCE,  // 정비·수리
    INSURANCE,    // 보험
    MEAL,         // 식비
    ETC           // 기타
}

@Entity
@Table(name = "expense")
@EntityListeners(AuditingEntityListener::class)
class Expense(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @Column(name = "expense_date", nullable = false)
    var expenseDate: LocalDate,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var category: ExpenseCategory,

    @Column(nullable = false, precision = 15, scale = 2)
    var amount: BigDecimal,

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
