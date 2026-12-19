
package com.myproject.accounting_tracking_api.controller

import com.myproject.accounting_tracking_api.dto.AccountItemRequest
import com.myproject.accounting_tracking_api.dto.AccountItemResponse
import com.myproject.accounting_tracking_api.dto.AccountItemSearchRequest
import com.myproject.accounting_tracking_api.dto.PageResponse
import com.myproject.accounting_tracking_api.service.AccountItemService
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Sort
import org.springframework.data.web.PageableDefault
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/account-items")
class AccountItemController(
    private val accountItemService: AccountItemService
) {

    @GetMapping
    fun searchAccountItems(
        @ModelAttribute searchRequest: AccountItemSearchRequest,
        @PageableDefault(
            size = 20,
            sort = ["itemDate", "itemTime", "id"],
            direction = Sort.Direction.DESC
        )
        pageable: Pageable
    ): ResponseEntity<PageResponse<AccountItemResponse>> {

        return ResponseEntity.ok(
            accountItemService.searchAccountItems(
                searchRequest,
                pageable
            )
        )
    }

    @GetMapping("/{id}")
    fun getAccountItem(
        @PathVariable id: Long
    ): ResponseEntity<AccountItemResponse> {

        return ResponseEntity.ok(
            accountItemService.getAccountItem(id)
        )
    }

    @PostMapping
    fun createAccountItem(
        @RequestBody request: AccountItemRequest
    ): ResponseEntity<AccountItemResponse> {

        return ResponseEntity.ok(
            accountItemService.createAccountItem(request)
        )
    }

    @PutMapping("/{id}")
    fun updateAccountItem(
        @PathVariable id: Long,
        @RequestBody request: AccountItemRequest
    ): ResponseEntity<AccountItemResponse> {

        return ResponseEntity.ok(
            accountItemService.updateAccountItem(
                id,
                request
            )
        )
    }

    @DeleteMapping("/{id}")
    fun deleteAccountItem(
        @PathVariable id: Long
    ): ResponseEntity<Void> {

        accountItemService.deleteAccountItem(id)

        return ResponseEntity.noContent().build()
    }
}
