package com.myproject.accounting_tracking_api.repository

import com.myproject.accounting_tracking_api.entity.Payment
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.LocalDate

interface PaymentRepository :
    JpaRepository<Payment, Long>,
    JpaSpecificationExecutor<Payment> {

    fun findByIdAndIsDeletedFalse(
        id: Long
    ): Payment?

    fun findAllByCustomerIdAndIsDeletedFalseOrderByPaymentDateDescIdDesc(
        customerId: Long
    ): List<Payment>

    fun findAllByCustomerIdAndIsDeletedFalseOrderByPaymentDateAscIdAsc(
        customerId: Long
    ): List<Payment>

    fun existsByCustomerIdAndIsDeletedFalse(
        customerId: Long
    ): Boolean

    // 통계: 기간 내 입금
    @Query(
        """
        SELECT p
        FROM Payment p
        WHERE p.isDeleted = false
          AND p.paymentDate BETWEEN :startDate AND :endDate
          AND (:customerId IS NULL OR p.customerId = :customerId)
        ORDER BY p.paymentDate DESC, p.id DESC
        """
    )
    fun findForStatistics(
        @Param("startDate") startDate: LocalDate,
        @Param("endDate") endDate: LocalDate,
        @Param("customerId") customerId: Long?
    ): List<Payment>

    @Query(
        """
        SELECT p.customerId
        FROM Payment p
        WHERE p.id = :id
          AND p.isDeleted = false
        """
    )
    fun findActiveCustomerIdByPaymentId(
        @Param("id") id: Long
    ): Long?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
        """
        SELECT p
        FROM Payment p
        WHERE p.id = :id
          AND p.isDeleted = false
        """
    )
    fun findActivePaymentForUpdate(
        @Param("id") id: Long
    ): Payment?
}
