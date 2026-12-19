package com.myproject.accounting_tracking_api.controller

import com.myproject.accounting_tracking_api.dto.ManualPaymentMatchRequest
import com.myproject.accounting_tracking_api.dto.PageResponse
import com.myproject.accounting_tracking_api.dto.PaymentDetailResponse
import com.myproject.accounting_tracking_api.dto.PaymentMatchPreviewRequest
import com.myproject.accounting_tracking_api.dto.PaymentMatchPreviewResponse
import com.myproject.accounting_tracking_api.dto.PaymentRequest
import com.myproject.accounting_tracking_api.dto.PaymentResponse
import com.myproject.accounting_tracking_api.dto.PaymentSearchRequest
import com.myproject.accounting_tracking_api.service.PaymentService
import jakarta.validation.Valid
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Sort
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/payments")
class PaymentController(
    private val paymentService: PaymentService
) {

    @GetMapping
    fun searchPayments(
        @ModelAttribute request: PaymentSearchRequest,
        @PageableDefault(
            size = 20,
            sort = ["paymentDate", "id"],
            direction = Sort.Direction.DESC
        )
        pageable: Pageable
    ): ResponseEntity<PageResponse<PaymentResponse>> {

        return ResponseEntity.ok(
            paymentService.searchPayments(
                request,
                pageable
            )
        )
    }

    @GetMapping("/{id}")
    fun getPayment(
        @PathVariable id: Long
    ): ResponseEntity<PaymentDetailResponse> {

        return ResponseEntity.ok(
            paymentService.getPayment(id)
        )
    }

    // 저장 없이 입금액과 맞는 작업 조합을 미리 조회한다.
    @PostMapping("/match-preview")
    fun previewMatch(
        @Valid @RequestBody request: PaymentMatchPreviewRequest
    ): ResponseEntity<PaymentMatchPreviewResponse> {

        return ResponseEntity.ok(
            paymentService.previewMatch(request)
        )
    }

    @PostMapping
    fun createPayment(
        @Valid @RequestBody request: PaymentRequest
    ): ResponseEntity<PaymentResponse> {

        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(
                paymentService.createPayment(request)
            )
    }

    @PutMapping("/{id}")
    fun updatePayment(
        @PathVariable id: Long,
        @Valid @RequestBody request: PaymentRequest
    ): ResponseEntity<PaymentResponse> {

        return ResponseEntity.ok(
            paymentService.updatePayment(id, request)
        )
    }

    @DeleteMapping("/{id}")
    fun deletePayment(
        @PathVariable id: Long
    ): ResponseEntity<Void> {

        paymentService.deletePayment(id)

        return ResponseEntity.noContent().build()
    }

    @PostMapping("/{id}/auto-match")
    fun autoMatchPayment(
        @PathVariable id: Long
    ): ResponseEntity<PaymentResponse> {

        return ResponseEntity.ok(
            paymentService.autoMatchPayment(id)
        )
    }

    @PostMapping("/{id}/manual-match")
    fun manualMatchPayment(
        @PathVariable id: Long,
        @Valid @RequestBody request: ManualPaymentMatchRequest
    ): ResponseEntity<PaymentResponse> {

        return ResponseEntity.ok(
            paymentService.manualMatchPayment(id, request)
        )
    }

    // 자동 매칭 "검토 필요" 해제 (조합이 맞다고 확인)
    @PostMapping("/{id}/matches/resolve")
    fun resolveAmbiguousMatches(
        @PathVariable id: Long
    ): ResponseEntity<PaymentResponse> {

        return ResponseEntity.ok(
            paymentService.resolveAmbiguousMatches(id)
        )
    }

    @DeleteMapping("/{id}/matches")
    fun unmatchPayment(
        @PathVariable id: Long
    ): ResponseEntity<PaymentResponse> {

        return ResponseEntity.ok(
            paymentService.unmatchPayment(id)
        )
    }

    @DeleteMapping("/{id}/matches/{accountItemId}")
    fun unmatchAccountItem(
        @PathVariable id: Long,
        @PathVariable accountItemId: Long
    ): ResponseEntity<PaymentResponse> {

        return ResponseEntity.ok(
            paymentService.unmatchAccountItem(
                paymentId = id,
                accountItemId = accountItemId
            )
        )
    }

    // 거래처 자동 매칭 다시 하기
    // scope=unmatched(기본): 가장 이른 미매칭 입금부터 / scope=all: 전체
    @PostMapping("/customers/{customerId}/auto-match")
    fun autoMatchCustomerPayments(
        @PathVariable customerId: Long,
        @RequestParam(defaultValue = "unmatched") scope: String
    ): ResponseEntity<Map<String, Any?>> {

        val fromDate = paymentService.rematchCustomerPayments(
            customerId,
            all = scope == "all"
        )

        return ResponseEntity.ok(mapOf("fromDate" to fromDate))
    }
}
