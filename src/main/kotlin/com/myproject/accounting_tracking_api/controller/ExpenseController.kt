package com.myproject.accounting_tracking_api.controller

import com.myproject.accounting_tracking_api.dto.ExpenseRequest
import com.myproject.accounting_tracking_api.dto.ExpenseResponse
import com.myproject.accounting_tracking_api.dto.ExpenseSummaryResponse
import com.myproject.accounting_tracking_api.dto.PageResponse
import com.myproject.accounting_tracking_api.entity.ExpenseCategory
import com.myproject.accounting_tracking_api.service.ExpenseService
import jakarta.validation.Valid
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.time.YearMonth

@RestController
@RequestMapping("/api/expenses")
class ExpenseController(
    private val expenseService: ExpenseService
) {

    // yearMonth: yyyy-MM (없으면 이번 달)
    @GetMapping
    fun searchExpenses(
        @RequestParam(required = false) yearMonth: String?,
        @RequestParam(required = false) category: ExpenseCategory?,
        @PageableDefault(size = 20) pageable: Pageable
    ): ResponseEntity<PageResponse<ExpenseResponse>> =
        ResponseEntity.ok(
            expenseService.searchExpenses(toYearMonth(yearMonth), category, pageable)
        )

    @GetMapping("/summary")
    fun getMonthlySummary(
        @RequestParam(required = false) yearMonth: String?
    ): ResponseEntity<ExpenseSummaryResponse> =
        ResponseEntity.ok(expenseService.getMonthlySummary(toYearMonth(yearMonth)))

    @GetMapping("/{id}")
    fun getExpense(@PathVariable id: Long): ResponseEntity<ExpenseResponse> =
        ResponseEntity.ok(expenseService.getExpense(id))

    @PostMapping
    fun createExpense(
        @Valid @RequestBody request: ExpenseRequest
    ): ResponseEntity<ExpenseResponse> =
        ResponseEntity.status(HttpStatus.CREATED)
            .body(expenseService.createExpense(request))

    @PutMapping("/{id}")
    fun updateExpense(
        @PathVariable id: Long,
        @Valid @RequestBody request: ExpenseRequest
    ): ResponseEntity<ExpenseResponse> =
        ResponseEntity.ok(expenseService.updateExpense(id, request))

    @DeleteMapping("/{id}")
    fun deleteExpense(@PathVariable id: Long): ResponseEntity<Void> {
        expenseService.deleteExpense(id)
        return ResponseEntity.noContent().build()
    }

    private fun toYearMonth(value: String?): YearMonth =
        value?.takeIf { it.isNotBlank() }?.let { YearMonth.parse(it) } ?: YearMonth.now()
}
