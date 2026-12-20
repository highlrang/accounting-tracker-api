package com.myproject.accounting_tracking_api.dto

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.LocalDateTime

data class CustomerRequest(

    @field:NotBlank(message = "거래처명을 입력해주세요.")
    @field:Size(
        max = 100,
        message = "거래처명은 100자 이하여야 합니다."
    )
    val name: String,

    @field:Size(
        max = 255,
        message = "메모는 255자 이하여야 합니다."
    )
    val notes: String? = null
)

data class CustomerResponse(
    val id: Long,
    val name: String,
    val notes: String?,
    val isDeleted: Boolean,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime?
)

data class CustomerSearchRequest(
    val keyword: String? = null
)
