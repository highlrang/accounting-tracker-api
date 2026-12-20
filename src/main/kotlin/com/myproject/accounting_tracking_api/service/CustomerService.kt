package com.myproject.accounting_tracking_api.service

import com.myproject.accounting_tracking_api.dto.CustomerRequest
import com.myproject.accounting_tracking_api.dto.CustomerResponse
import com.myproject.accounting_tracking_api.dto.CustomerSearchRequest
import com.myproject.accounting_tracking_api.entity.Customer
import com.myproject.accounting_tracking_api.repository.AccountItemRepository
import com.myproject.accounting_tracking_api.repository.CustomerRepository
import com.myproject.accounting_tracking_api.repository.PaymentRepository
import jakarta.persistence.EntityNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional(readOnly = true)
class CustomerService(
    private val customerRepository: CustomerRepository,
    private val accountItemRepository: AccountItemRepository,
    private val paymentRepository: PaymentRepository
) {

    fun searchCustomers(
        request: CustomerSearchRequest
    ): List<CustomerResponse> {

        val keyword = request.keyword?.trim()

        val customers = if (keyword.isNullOrEmpty()) {
            customerRepository
                .findAllByIsDeletedFalseOrderByNameAsc()
        } else {
            customerRepository
                .findAllByNameContainingAndIsDeletedFalseOrderByNameAsc(
                    keyword
                )
        }

        return customers.map { it.toResponse() }
    }

    fun getCustomer(id: Long): CustomerResponse {

        return customerRepository
            .findByIdAndIsDeletedFalse(id)
            ?.toResponse()
            ?: throw EntityNotFoundException(
                "거래처를 찾을 수 없습니다. ID: $id"
            )
    }

    @Transactional
    fun createCustomer(
        request: CustomerRequest
    ): CustomerResponse {

        val name = validateName(request.name)
        val notes = normalizeNotes(request.notes)

        val existing = customerRepository.findByName(name)

        if (existing != null) {

            if (!existing.isDeleted) {
                throw IllegalArgumentException(
                    "이미 등록된 거래처입니다."
                )
            }

            // 삭제된 동일 거래처가 있으면 기존 거래처를 복구한다.
            val customer = customerRepository
                .findByIdForUpdate(existing.id!!)
                ?: throw EntityNotFoundException(
                    "거래처를 찾을 수 없습니다."
                )

            if (!customer.isDeleted) {
                throw IllegalArgumentException(
                    "이미 등록된 거래처입니다."
                )
            }

            customer.isDeleted = false
            customer.notes = notes

            return customerRepository
                .saveAndFlush(customer)
                .toResponse()
        }

        val customer = Customer(
            name = name,
            notes = notes
        )

        return customerRepository
            .saveAndFlush(customer)
            .toResponse()
    }

    @Transactional
    fun updateCustomer(
        id: Long,
        request: CustomerRequest
    ): CustomerResponse {

        val customer = getActiveCustomerForUpdate(id)

        val name = validateName(request.name)
        val notes = normalizeNotes(request.notes)

        val existing = customerRepository.findByName(name)

        if (existing != null && existing.id != id) {
            throw IllegalArgumentException(
                "이미 사용 중인 거래처명입니다."
            )
        }

        customer.name = name
        customer.notes = notes

        return customerRepository
            .saveAndFlush(customer)
            .toResponse()
    }

    @Transactional
    fun deleteCustomer(id: Long) {

        val customer = getActiveCustomerForUpdate(id)

        if (
            accountItemRepository
                .existsByCustomerIdAndIsDeletedFalse(id)
        ) {
            throw IllegalStateException(
                "등록된 작업 내역이 있어 거래처를 삭제할 수 없습니다."
            )
        }

        if (
            paymentRepository
                .existsByCustomerIdAndIsDeletedFalse(id)
        ) {
            throw IllegalStateException(
                "등록된 입금 내역이 있어 거래처를 삭제할 수 없습니다."
            )
        }

        customer.isDeleted = true

        customerRepository.saveAndFlush(customer)
    }

    private fun getActiveCustomerForUpdate(
        id: Long
    ): Customer {

        val customer = customerRepository
            .findByIdForUpdate(id)
            ?: throw EntityNotFoundException(
                "거래처를 찾을 수 없습니다. ID: $id"
            )

        if (customer.isDeleted) {
            throw EntityNotFoundException(
                "삭제된 거래처입니다. ID: $id"
            )
        }

        return customer
    }

    private fun validateName(name: String): String {

        val normalizedName = name.trim()

        require(normalizedName.isNotEmpty()) {
            "거래처명을 입력해주세요."
        }

        require(normalizedName.length <= 100) {
            "거래처명은 100자 이하여야 합니다."
        }

        return normalizedName
    }

    private fun normalizeNotes(notes: String?): String? {

        val normalizedNotes = notes
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        require(
            normalizedNotes == null ||
                    normalizedNotes.length <= 255
        ) {
            "메모는 255자 이하여야 합니다."
        }

        return normalizedNotes
    }

    private fun Customer.toResponse(): CustomerResponse {

        return CustomerResponse(
            id = this.id!!,
            name = this.name,
            notes = this.notes,
            isDeleted = this.isDeleted,
            createdAt = this.createdAt,
            updatedAt = this.updatedAt
        )
    }
}
