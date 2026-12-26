package com.myproject.accounting_tracking_api.service

import com.myproject.accounting_tracking_api.dto.*
import com.myproject.accounting_tracking_api.entity.Expense
import com.myproject.accounting_tracking_api.entity.ExpenseCategory
import com.myproject.accounting_tracking_api.repository.ExpenseRepository
import jakarta.persistence.EntityNotFoundException
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.YearMonth

@Service
@Transactional(readOnly = true)
class ExpenseService(
    private val expenseRepository: ExpenseRepository
) {

    fun searchExpenses(
        yearMonth: YearMonth,
        category: ExpenseCategory?,
        pageable: Pageable
    ): PageResponse<ExpenseResponse> {

        val page = expenseRepository.search(
            yearMonth.atDay(1),
            yearMonth.atEndOfMonth(),
            category,
            pageable
        )

        return PageResponse(
            content = page.content.map { it.toResponse() },
            pageNumber = page.number,
            pageSize = page.size,
            totalElements = page.totalElements,
            totalPages = page.totalPages,
            isLast = page.isLast
        )
    }

    // 월 합계와 분류별 합계
    fun getMonthlySummary(yearMonth: YearMonth): ExpenseSummaryResponse {

        val expenses = expenseRepository.findAllInRange(
            yearMonth.atDay(1),
            yearMonth.atEndOfMonth()
        )

        val byCategory = ExpenseCategory.entries.mapNotNull { category ->
            val items = expenses.filter { it.category == category }
            if (items.isEmpty()) {
                null
            } else {
                ExpenseCategoryTotal(
                    category = category,
                    amount = items.sumOf { it.amount },
                    count = items.size
                )
            }
        }.sortedByDescending { it.amount }

        return ExpenseSummaryResponse(
            yearMonth = yearMonth.toString(),
            totalAmount = expenses.sumOf { it.amount },
            count = expenses.size,
            byCategory = byCategory
        )
    }

    fun getExpense(id: Long): ExpenseResponse =
        getActive(id).toResponse()

    @Transactional
    fun createExpense(request: ExpenseRequest): ExpenseResponse {

        val expense = Expense(
            expenseDate = request.expenseDate,
            category = request.category,
            amount = normalize(request.amount),
            memo = normalizeMemo(request.memo)
        )

        return expenseRepository.saveAndFlush(expense).toResponse()
    }

    @Transactional
    fun updateExpense(id: Long, request: ExpenseRequest): ExpenseResponse {

        val expense = getActive(id)

        expense.expenseDate = request.expenseDate
        expense.category = request.category
        expense.amount = normalize(request.amount)
        expense.memo = normalizeMemo(request.memo)

        return expenseRepository.saveAndFlush(expense).toResponse()
    }

    @Transactional
    fun deleteExpense(id: Long) {

        val expense = getActive(id)

        expense.isDeleted = true

        expenseRepository.saveAndFlush(expense)
    }

    private fun getActive(id: Long): Expense =
        expenseRepository.findByIdAndIsDeletedFalse(id)
            ?: throw EntityNotFoundException("지출 내역을 찾을 수 없습니다. ID: $id")

    private fun normalize(amount: BigDecimal): BigDecimal {
        require(amount.signum() > 0) { "금액은 0보다 커야 합니다." }
        return amount.setScale(2, RoundingMode.HALF_UP)
    }

    private fun normalizeMemo(memo: String?): String? =
        memo?.trim()?.takeIf { it.isNotEmpty() }

    private fun Expense.toResponse() = ExpenseResponse(
        id = id!!,
        expenseDate = expenseDate,
        category = category,
        amount = amount,
        memo = memo,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}
