package com.myproject.accounting_tracking_api.controller

import com.myproject.accounting_tracking_api.dto.*
import com.myproject.accounting_tracking_api.service.LoanService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/loans")
class LoanController(
    private val loanService: LoanService
) {

    @GetMapping
    fun getLoans(): ResponseEntity<List<LoanResponse>> =
        ResponseEntity.ok(loanService.getLoans())

    @GetMapping("/{id}")
    fun getLoan(@PathVariable id: Long): ResponseEntity<LoanDetailResponse> =
        ResponseEntity.ok(loanService.getLoan(id))

    @PostMapping
    fun createLoan(@Valid @RequestBody request: LoanRequest): ResponseEntity<LoanResponse> =
        ResponseEntity.status(HttpStatus.CREATED).body(loanService.createLoan(request))

    @PutMapping("/{id}")
    fun updateLoan(
        @PathVariable id: Long,
        @Valid @RequestBody request: LoanRequest
    ): ResponseEntity<LoanResponse> =
        ResponseEntity.ok(loanService.updateLoan(id, request))

    @DeleteMapping("/{id}")
    fun deleteLoan(@PathVariable id: Long): ResponseEntity<Void> {
        loanService.deleteLoan(id)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/{id}/repayments")
    fun addRepayment(
        @PathVariable id: Long,
        @Valid @RequestBody request: LoanRepaymentRequest
    ): ResponseEntity<LoanRepaymentResponse> =
        ResponseEntity.status(HttpStatus.CREATED).body(loanService.addRepayment(id, request))

    @PutMapping("/{id}/repayments/{repaymentId}")
    fun updateRepayment(
        @PathVariable id: Long,
        @PathVariable repaymentId: Long,
        @Valid @RequestBody request: LoanRepaymentRequest
    ): ResponseEntity<LoanRepaymentResponse> =
        ResponseEntity.ok(loanService.updateRepayment(id, repaymentId, request))

    @DeleteMapping("/{id}/repayments/{repaymentId}")
    fun deleteRepayment(
        @PathVariable id: Long,
        @PathVariable repaymentId: Long
    ): ResponseEntity<Void> {
        loanService.deleteRepayment(id, repaymentId)
        return ResponseEntity.noContent().build()
    }
}
