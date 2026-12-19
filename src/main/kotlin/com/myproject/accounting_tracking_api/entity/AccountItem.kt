package com.myproject.accounting_tracking_api.entity

import jakarta.persistence.*
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@Entity
@EntityListeners(AuditingEntityListener::class)
class AccountItem(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,
    var itemDate: LocalDate,
    var origin: String,
    var destination: String,
    var amount: Double,
    var isPaid: Boolean,
    var notes: String?,
    var isDeleted: Boolean = false,
    @CreatedDate
    var createdAt: LocalDateTime,
    @LastModifiedDate
    var updatedAt: LocalDateTime?,

    @Column(name = "customer_id")
    var customerId: Long? = null,

    // 같은 작업일 내 정렬/자동 매칭 우선순위용 (선택 입력)
    @Column(name = "item_time")
    var itemTime: LocalTime? = null
)
