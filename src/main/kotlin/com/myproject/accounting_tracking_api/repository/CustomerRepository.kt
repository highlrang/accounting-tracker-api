package com.myproject.accounting_tracking_api.repository

import com.myproject.accounting_tracking_api.entity.Customer
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface CustomerRepository : JpaRepository<Customer, Long> {

    fun findAllByIsDeletedFalseOrderByNameAsc(): List<Customer>

    fun findByIdAndIsDeletedFalse(id: Long): Customer?

    fun findByName(name: String): Customer?

    fun findAllByNameContainingAndIsDeletedFalseOrderByNameAsc(
        name: String
    ): List<Customer>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Customer c WHERE c.id = :id")
    fun findByIdForUpdate(@Param("id") id: Long): Customer?
}
