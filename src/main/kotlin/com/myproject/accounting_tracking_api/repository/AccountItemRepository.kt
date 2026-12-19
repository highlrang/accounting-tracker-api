
package com.myproject.accounting_tracking_api.repository

import com.myproject.accounting_tracking_api.entity.AccountItem
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.LocalDate

interface AccountItemRepository :
    JpaRepository<AccountItem, Long>,
    JpaSpecificationExecutor<AccountItem> {

    fun findByIdAndIsDeletedFalse(
        id: Long
    ): AccountItem?

    fun findAllByCustomerIdAndIsDeletedFalseOrderByItemDateAscIdAsc(
        customerId: Long
    ): List<AccountItem>

    fun existsByCustomerIdAndIsDeletedFalse(
        customerId: Long
    ): Boolean

    @Query(
        """
        SELECT a
        FROM AccountItem a
        WHERE a.customerId = :customerId
          AND a.isDeleted = false
          AND a.isPaid = false
          AND a.itemDate <= :paymentDate
          AND a.amount > 0
          AND NOT EXISTS (
              SELECT pm.id
              FROM PaymentMatch pm
              WHERE pm.accountItemId = a.id
          )
        ORDER BY a.itemDate ASC,
                 CASE WHEN a.itemTime IS NULL THEN 1 ELSE 0 END ASC,
                 a.itemTime ASC,
                 a.id ASC
        """
    )
    fun findUnmatchedItems(
        @Param("customerId") customerId: Long,
        @Param("paymentDate") paymentDate: LocalDate
    ): List<AccountItem>

    // 미리보기용: 수정 중인 입금(paymentId)에 연결된 작업은 후보에 포함한다.
    @Query(
        """
        SELECT a
        FROM AccountItem a
        WHERE a.customerId = :customerId
          AND a.isDeleted = false
          AND a.isPaid = false
          AND a.itemDate <= :paymentDate
          AND a.amount > 0
          AND NOT EXISTS (
              SELECT pm.id
              FROM PaymentMatch pm
              WHERE pm.accountItemId = a.id
                AND (:paymentId IS NULL OR pm.paymentId <> :paymentId)
          )
        ORDER BY a.itemDate ASC,
                 CASE WHEN a.itemTime IS NULL THEN 1 ELSE 0 END ASC,
                 a.itemTime ASC,
                 a.id ASC
        """
    )
    fun findMatchableItems(
        @Param("customerId") customerId: Long,
        @Param("paymentDate") paymentDate: LocalDate,
        @Param("paymentId") paymentId: Long?
    ): List<AccountItem>

    // 통계: 아직 입금이 연결되지 않은 미수금 작업
    @Query(
        """
        SELECT a
        FROM AccountItem a
        WHERE a.isDeleted = false
          AND a.isPaid = false
          AND a.customerId IS NOT NULL
          AND a.amount > 0
          AND (:customerId IS NULL OR a.customerId = :customerId)
          AND NOT EXISTS (
              SELECT pm.id
              FROM PaymentMatch pm
              WHERE pm.accountItemId = a.id
          )
        ORDER BY a.itemDate ASC, a.id ASC
        """
    )
    fun findReceivables(
        @Param("customerId") customerId: Long?
    ): List<AccountItem>

    // 통계: 기간 내 작업
    @Query(
        """
        SELECT a
        FROM AccountItem a
        WHERE a.isDeleted = false
          AND a.itemDate BETWEEN :startDate AND :endDate
          AND (:customerId IS NULL OR a.customerId = :customerId)
        """
    )
    fun findForStatistics(
        @Param("startDate") startDate: LocalDate,
        @Param("endDate") endDate: LocalDate,
        @Param("customerId") customerId: Long?
    ): List<AccountItem>

    @Query(
        """
        SELECT a.customerId
        FROM AccountItem a
        WHERE a.id = :id
          AND a.isDeleted = false
        """
    )
    fun findCustomerIdByAccountItemId(
        @Param("id") id: Long
    ): Long?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
        """
        SELECT a
        FROM AccountItem a
        WHERE a.id = :id
          AND a.isDeleted = false
        """
    )
    fun findActiveAccountItemForUpdate(
        @Param("id") id: Long
    ): AccountItem?
}
