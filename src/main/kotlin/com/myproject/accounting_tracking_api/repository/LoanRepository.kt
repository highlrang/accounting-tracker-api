package com.myproject.accounting_tracking_api.repository

import com.myproject.accounting_tracking_api.entity.Loan
import com.myproject.accounting_tracking_api.entity.LoanRepayment
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.LocalDate

interface LoanRepository : JpaRepository<Loan, Long> {

    fun findAllByIsDeletedFalseOrderByIdDesc(): List<Loan>

    fun findByIdAndIsDeletedFalse(id: Long): Loan?
}

interface LoanRepaymentRepository : JpaRepository<LoanRepayment, Long> {

    fun findAllByLoanIdAndIsDeletedFalseOrderByRepaymentDateDescIdDesc(
        loanId: Long
    ): List<LoanRepayment>

    fun findAllByLoanIdInAndIsDeletedFalse(
        loanIds: Collection<Long>
    ): List<LoanRepayment>

    fun findByIdAndLoanIdAndIsDeletedFalse(
        id: Long,
        loanId: Long
    ): LoanRepayment?

    // 통계용: 삭제된 대출의 상환은 제외
    @Query(
        """
        SELECT r
        FROM LoanRepayment r
        WHERE r.isDeleted = false
          AND r.repaymentDate BETWEEN :startDate AND :endDate
          AND r.loanId IN (SELECT l.id FROM Loan l WHERE l.isDeleted = false)
        """
    )
    fun findAllInRange(
        @Param("startDate") startDate: LocalDate,
        @Param("endDate") endDate: LocalDate
    ): List<LoanRepayment>
}
