package com.myproject.accounting_tracking_api.entity

import jakarta.persistence.*
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.math.BigDecimal
import java.time.LocalDateTime

@Entity
@Table(name = "payment_match")
@EntityListeners(AuditingEntityListener::class)
class PaymentMatch(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    @Column(name = "payment_id", nullable = false)
    val paymentId: Long,

    @Column(
        name = "account_item_id",
        nullable = false,
        unique = true
    )
    val accountItemId: Long,

    @Column(
        name = "matched_amount",
        nullable = false,
        precision = 15,
        scale = 2
    )
    val matchedAmount: BigDecimal,

    @Enumerated(EnumType.STRING)
    @Column(name = "match_type", nullable = false, length = 20)
    var matchType: PaymentMatchType = PaymentMatchType.AUTO,

    @CreatedDate
    @Column(nullable = false, updatable = false)
    var createdAt: LocalDateTime = LocalDateTime.now()
)

enum class PaymentMatchType {
    AUTO,
    // 같은 금액의 다른 조합이 있었으나 작업일 순서로 자동 선택된 매칭 (검토 필요)
    AUTO_AMBIGUOUS,
    MANUAL
}
