package com.myproject.accounting_tracking_api.controller

import com.myproject.accounting_tracking_api.dto.CustomerRequest
import com.myproject.accounting_tracking_api.dto.CustomerResponse
import com.myproject.accounting_tracking_api.dto.CustomerSearchRequest
import com.myproject.accounting_tracking_api.service.CustomerService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/customers")
class CustomerController(
    private val customerService: CustomerService
) {

    @GetMapping
    fun searchCustomers(
        @ModelAttribute request: CustomerSearchRequest
    ): ResponseEntity<List<CustomerResponse>> {

        return ResponseEntity.ok(
            customerService.searchCustomers(request)
        )
    }

    @GetMapping("/{id}")
    fun getCustomer(
        @PathVariable id: Long
    ): ResponseEntity<CustomerResponse> {

        return ResponseEntity.ok(
            customerService.getCustomer(id)
        )
    }

    @PostMapping
    fun createCustomer(
        @Valid @RequestBody request: CustomerRequest
    ): ResponseEntity<CustomerResponse> {

        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(
                customerService.createCustomer(request)
            )
    }

    @PutMapping("/{id}")
    fun updateCustomer(
        @PathVariable id: Long,
        @Valid @RequestBody request: CustomerRequest
    ): ResponseEntity<CustomerResponse> {

        return ResponseEntity.ok(
            customerService.updateCustomer(id, request)
        )
    }

    @DeleteMapping("/{id}")
    fun deleteCustomer(
        @PathVariable id: Long
    ): ResponseEntity<Void> {

        customerService.deleteCustomer(id)

        return ResponseEntity.noContent().build()
    }
}
