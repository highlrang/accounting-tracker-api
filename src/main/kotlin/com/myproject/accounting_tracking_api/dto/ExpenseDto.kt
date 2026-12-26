package com.myproject.accounting_tracking_api.dto

import com.myproject.accounting_tracking_api.entity.ExpenseCategory
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Digits
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

data class ExpenseRequest(

    val expenseDate: LocalDate,

    val category: ExpenseCategory,

    @field:DecimalMin(value = "1", message = "금액은 1원 이상이어야 합니다.")
    @field:Digits(integer = 13, fraction = 2)
    val amount: BigDecimal,

    @field:Size(max = 255, message = "메모는 255자 이하여야 합니다.")
    val memo: String? = null
)

data class ExpenseResponse(
    val id: Long,
    val expenseDate: LocalDate,
    val category: ExpenseCategory,
    val amount: BigDecimal,
    val memo: String?,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime?
)

data class ExpenseCategoryTotal(
    val category: ExpenseCategory,
    val amount: BigDecimal,
    val count: Int
)

data class ExpenseSummaryResponse(
    // yyyy-MM
    val yearMonth: String,
    val totalAmount: BigDecimal,
    val count: Int,
    val byCategory: List<ExpenseCategoryTotal>
)
