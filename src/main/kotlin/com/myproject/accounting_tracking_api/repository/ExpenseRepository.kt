package com.myproject.accounting_tracking_api.repository

import com.myproject.accounting_tracking_api.entity.Expense
import com.myproject.accounting_tracking_api.entity.ExpenseCategory
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.LocalDate

interface ExpenseRepository : JpaRepository<Expense, Long> {

    fun findByIdAndIsDeletedFalse(id: Long): Expense?

    @Query(
        """
        SELECT e
        FROM Expense e
        WHERE e.isDeleted = false
          AND e.expenseDate BETWEEN :startDate AND :endDate
          AND (:category IS NULL OR e.category = :category)
        ORDER BY e.expenseDate DESC, e.id DESC
        """
    )
    fun search(
        @Param("startDate") startDate: LocalDate,
        @Param("endDate") endDate: LocalDate,
        @Param("category") category: ExpenseCategory?,
        pageable: Pageable
    ): Page<Expense>

    @Query(
        """
        SELECT e
        FROM Expense e
        WHERE e.isDeleted = false
          AND e.expenseDate BETWEEN :startDate AND :endDate
        """
    )
    fun findAllInRange(
        @Param("startDate") startDate: LocalDate,
        @Param("endDate") endDate: LocalDate
    ): List<Expense>
}
