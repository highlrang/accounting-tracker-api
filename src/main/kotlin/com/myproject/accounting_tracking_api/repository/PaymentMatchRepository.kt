package com.myproject.accounting_tracking_api.repository

import com.myproject.accounting_tracking_api.entity.PaymentMatch
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.math.BigDecimal

interface PaymentMatchRepository :
    JpaRepository<PaymentMatch, Long> {

    fun findAllByPaymentId(
        paymentId: Long
    ): List<PaymentMatch>

    fun findAllByPaymentIdIn(
        paymentIds: Collection<Long>
    ): List<PaymentMatch>

    fun findByAccountItemId(
        accountItemId: Long
    ): PaymentMatch?

    fun findAllByAccountItemIdIn(
        accountItemIds: Collection<Long>
    ): List<PaymentMatch>

    fun existsByAccountItemId(
        accountItemId: Long
    ): Boolean

    fun existsByPaymentId(
        paymentId: Long
    ): Boolean

    fun deleteAllByPaymentId(
        paymentId: Long
    )

    fun deleteByAccountItemId(
        accountItemId: Long
    )

    @Query(
        """
        SELECT SUM(pm.matchedAmount)
        FROM PaymentMatch pm
        WHERE pm.paymentId = :paymentId
        """
    )
    fun sumMatchedAmountByPaymentId(
        @Param("paymentId") paymentId: Long
    ): BigDecimal?
}
