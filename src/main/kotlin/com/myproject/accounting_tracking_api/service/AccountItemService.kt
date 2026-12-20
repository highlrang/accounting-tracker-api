
package com.myproject.accounting_tracking_api.service

import com.myproject.accounting_tracking_api.dto.AccountItemRequest
import com.myproject.accounting_tracking_api.dto.AccountItemResponse
import com.myproject.accounting_tracking_api.dto.AccountItemSearchRequest
import com.myproject.accounting_tracking_api.dto.PageResponse
import com.myproject.accounting_tracking_api.dto.PaymentStatus
import com.myproject.accounting_tracking_api.entity.AccountItem
import com.myproject.accounting_tracking_api.entity.PaymentMatch
import com.myproject.accounting_tracking_api.repository.AccountItemRepository
import com.myproject.accounting_tracking_api.repository.CustomerRepository
import com.myproject.accounting_tracking_api.repository.PaymentMatchRepository
import jakarta.persistence.EntityNotFoundException
import jakarta.persistence.criteria.Predicate
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.domain.Specification
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.time.LocalDateTime

@Service
@Transactional(readOnly = true)
class AccountItemService(
    private val accountItemRepository: AccountItemRepository,
    private val customerRepository: CustomerRepository,
    private val paymentMatchRepository: PaymentMatchRepository,
    private val paymentService: PaymentService,
    private val paymentMatcher: PaymentMatcher
) {

    fun searchAccountItems(
        searchRequest: AccountItemSearchRequest,
        pageable: Pageable
    ): PageResponse<AccountItemResponse> {

        val spec = createSpecification(searchRequest)

        val accountItems = accountItemRepository
            .findAll(spec, pageable)

        val items = accountItems.content

        val customerIds = items
            .mapNotNull { it.customerId }
            .distinct()

        val accountItemIds = items
            .mapNotNull { it.id }

        val customerMap = if (customerIds.isEmpty()) {
            emptyMap()
        } else {
            customerRepository
                .findAllById(customerIds)
                .associateBy { it.id }
        }

        val matchMap = if (accountItemIds.isEmpty()) {
            emptyMap()
        } else {
            paymentMatchRepository
                .findAllByAccountItemIdIn(accountItemIds)
                .associateBy { it.accountItemId }
        }

        return PageResponse(
            content = items.map { item ->
                item.toResponse(
                    customerName = customerMap[
                        item.customerId
                    ]?.name,
                    match = matchMap[item.id]
                )
            },
            pageNumber = accountItems.number,
            pageSize = accountItems.size,
            totalElements = accountItems.totalElements,
            totalPages = accountItems.totalPages,
            isLast = accountItems.isLast
        )
    }

    fun getAccountItem(id: Long): AccountItemResponse {

        val accountItem = accountItemRepository
            .findByIdAndIsDeletedFalse(id)
            ?: throw EntityNotFoundException(
                "작업 내역을 찾을 수 없습니다. ID: $id"
            )

        return toResponse(accountItem)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun createAccountItem(
        request: AccountItemRequest
    ): AccountItemResponse {

        request.customerId?.let {
            lockCustomer(it)
            validateAmount(request.amount)
        }

        val accountItem = AccountItem(
            itemDate = request.itemDate,
            itemTime = request.itemTime,
            origin = request.origin,
            destination = request.destination,
            amount = request.amount,
            isPaid = request.isPaid,
            notes = request.notes,
            createdAt = LocalDateTime.now(),
            updatedAt = LocalDateTime.now(),
            customerId = request.customerId
        )

        val saved = accountItemRepository
            .saveAndFlush(accountItem)

        // 작업 등록 이전에 입금 내역이 등록된 경우도 처리한다.
        if (!saved.isPaid) {
            // 이 운행일 이후 입금만 영향을 받는다
            saved.customerId?.let {
                paymentService.autoMatchCustomerPayments(it, saved.itemDate)
            }
        }

        return toResponse(saved)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun updateAccountItem(
        id: Long,
        request: AccountItemRequest
    ): AccountItemResponse {

        val accountItem = getLockedAccountItem(
            id,
            request.customerId
        )

        val oldCustomerId = accountItem.customerId
        val oldItemDate = accountItem.itemDate

        // 기존 클라이언트와의 호환성을 위해
        // customerId가 null이면 기존 거래처를 유지한다.
        val newCustomerId =
            request.customerId ?: oldCustomerId

        if (newCustomerId != null) {
            validateAmount(request.amount)
        }

        val matchingFieldsChanged =
            accountItem.customerId != newCustomerId ||
                    accountItem.itemDate != request.itemDate ||
                    accountItem.itemTime != request.itemTime ||
                    accountItem.amount != request.amount

        val paidStatusChanged =
            accountItem.isPaid != request.isPaid

        val existingMatch = paymentMatchRepository
            .findByAccountItemId(id)

        if (existingMatch != null && matchingFieldsChanged) {

            throw IllegalStateException(
                "입금에 매칭된 작업입니다. " +
                        "매칭을 해제한 후 거래처, 작업일, " +
                        "금액을 수정해주세요."
            )
        }

        accountItem.itemDate = request.itemDate
        accountItem.itemTime = request.itemTime
        accountItem.origin = request.origin
        accountItem.destination = request.destination
        accountItem.amount = request.amount
        // 입금이 연결된 운행은 입금으로 수금 완료이므로 직접 표시 값은 쓰지 않는다.
        accountItem.isPaid =
            if (existingMatch != null) false else request.isPaid
        accountItem.notes = request.notes
        accountItem.customerId = newCustomerId
        accountItem.updatedAt = LocalDateTime.now()

        val saved = accountItemRepository
            .saveAndFlush(accountItem)

        // 매칭 후보가 변경된 경우 거래처 입금 내역을 재검토한다.
        if (
            existingMatch == null &&
            (matchingFieldsChanged || paidStatusChanged)
        ) {

            listOfNotNull(
                oldCustomerId,
                newCustomerId
            )
                .distinct()
                .sorted()
                .forEach {
                    paymentService.autoMatchCustomerPayments(
                        it,
                        if (oldItemDate.isBefore(request.itemDate)) oldItemDate else request.itemDate
                    )
                }
        }

        return toResponse(saved)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun deleteAccountItem(id: Long) {

        val accountItem = getLockedAccountItem(id)

        val existingMatch = paymentMatchRepository
            .findByAccountItemId(id)

        check(existingMatch == null) {
            "입금에 매칭된 작업입니다. " +
                    "매칭을 해제한 후 삭제해주세요."
        }

        accountItem.isDeleted = true
        accountItem.updatedAt = LocalDateTime.now()

        accountItemRepository.saveAndFlush(accountItem)

        // 작업 삭제로 기존의 모호한 매칭 후보가
        // 유일한 조합으로 변경될 수 있다.
        accountItem.customerId?.let {
            paymentService.autoMatchCustomerPayments(it, accountItem.itemDate)
        }
    }

    private fun createSpecification(
        searchRequest: AccountItemSearchRequest
    ): Specification<AccountItem> {

        return Specification { root, query, cb ->

            val predicates = mutableListOf<Predicate>()

            searchRequest.startDate
                ?.takeIf { it.isNotBlank() }
                ?.let {
                    predicates.add(
                        cb.greaterThanOrEqualTo(
                            root.get<LocalDate>("itemDate"),
                            LocalDate.parse(it)
                        )
                    )
                }

            searchRequest.endDate
                ?.takeIf { it.isNotBlank() }
                ?.let {
                    predicates.add(
                        cb.lessThanOrEqualTo(
                            root.get<LocalDate>("itemDate"),
                            LocalDate.parse(it)
                        )
                    )
                }

            searchRequest.keyword
                ?.takeIf { it.isNotBlank() }
                ?.let { keyword ->

                    val keywordPredicate = cb.or(
                        cb.like(
                            root.get<String>("origin"),
                            "%$keyword%"
                        ),
                        cb.like(
                            root.get<String>("destination"),
                            "%$keyword%"
                        ),
                        cb.like(
                            root.get<String>("notes"),
                            "%$keyword%"
                        )
                    )

                    val amount = keyword.toDoubleOrNull()

                    if (amount != null) {
                        predicates.add(
                            cb.or(
                                keywordPredicate,
                                cb.equal(
                                    root.get<Double>("amount"),
                                    amount
                                )
                            )
                        )
                    } else {
                        predicates.add(keywordPredicate)
                    }
                }

            searchRequest.isPaid?.let {
                predicates.add(
                    cb.equal(
                        root.get<Boolean>("isPaid"),
                        it
                    )
                )
            }

            predicates.add(
                cb.equal(
                    root.get<Boolean>("isDeleted"),
                    searchRequest.isDeleted ?: false
                )
            )

            searchRequest.customerId?.let {
                predicates.add(
                    cb.equal(
                        root.get<Long>("customerId"),
                        it
                    )
                )
            }

            // 수금 상태 검색 (미수금 / 수금 완료)
            searchRequest.paymentStatus?.let { status ->

                val matchQuery = query!!
                    .subquery(Long::class.javaObjectType)

                val matchRoot = matchQuery
                    .from(PaymentMatch::class.java)

                matchQuery.select(
                    matchRoot.get<Long>("id")
                ).where(
                    cb.equal(
                        matchRoot.get<Long>("accountItemId"),
                        root.get<Long>("id")
                    )
                )

                val matchExists = cb.exists(matchQuery)

                val isPaid = root.get<Boolean>("isPaid")

                val statusPredicate = when (status) {

                    PaymentStatus.UNPAID ->
                        cb.and(
                            cb.isFalse(isPaid),
                            cb.not(matchExists)
                        )

                    PaymentStatus.PAID ->
                        cb.or(
                            cb.isTrue(isPaid),
                            matchExists
                        )
                }

                predicates.add(statusPredicate)
            }

            cb.and(*predicates.toTypedArray())
        }
    }

    private fun getLockedAccountItem(
        id: Long,
        newCustomerId: Long? = null
    ): AccountItem {

        // 락 획득 전 거래처 ID만 조회한다.
        val customerId = accountItemRepository
            .findCustomerIdByAccountItemId(id)

        // 거래처 변경 시에도 ID 오름차순으로 락을 획득한다.
        listOfNotNull(
            customerId,
            newCustomerId
        )
            .distinct()
            .sorted()
            .forEach { lockCustomer(it) }

        val accountItem = accountItemRepository
            .findActiveAccountItemForUpdate(id)
            ?: throw EntityNotFoundException(
                "작업 내역을 찾을 수 없습니다. ID: $id"
            )

        check(accountItem.customerId == customerId) {
            "작업 정보가 변경되었습니다. 다시 시도해주세요."
        }

        return accountItem
    }

    private fun lockCustomer(id: Long) {

        val customer = customerRepository
            .findByIdForUpdate(id)
            ?: throw EntityNotFoundException(
                "거래처를 찾을 수 없습니다. ID: $id"
            )

        check(!customer.isDeleted) {
            "삭제된 거래처입니다."
        }
    }

    private fun validateAmount(amount: Double) {

        val normalized = paymentMatcher
            .normalizeAmount(amount)
            ?: throw IllegalArgumentException(
                "올바르지 않은 작업 금액입니다."
            )

        require(normalized.signum() > 0) {
            "작업 금액은 0보다 커야 합니다."
        }

        require(
            normalized <= java.math.BigDecimal(
                "9999999999999.99"
            )
        ) {
            "작업 금액이 허용 범위를 초과했습니다."
        }
    }

    private fun toResponse(
        accountItem: AccountItem
    ): AccountItemResponse {

        val customerName = accountItem.customerId
            ?.let {
                customerRepository.findById(it)
                    .orElse(null)
                    ?.name
            }

        val match = paymentMatchRepository
            .findByAccountItemId(accountItem.id!!)

        return accountItem.toResponse(
            customerName = customerName,
            match = match
        )
    }

    private fun AccountItem.toResponse(
        customerName: String?,
        match: PaymentMatch?
    ): AccountItemResponse {

        // 입금이 연결됐거나 직접 수금 완료로 표시했으면 수금 완료
        val paymentStatus =
            if (this.isPaid || match != null) {
                PaymentStatus.PAID
            } else {
                PaymentStatus.UNPAID
            }

        val deposit = paymentMatcher
            .normalizeAmount(this.amount)
            ?.takeIf { it.signum() > 0 }
            ?.let { paymentMatcher.expectedDeposit(it) }

        return AccountItemResponse(
            id = this.id!!,
            itemDate = this.itemDate,
            itemTime = this.itemTime,
            origin = this.origin,
            destination = this.destination,
            amount = this.amount,
            isPaid = this.isPaid,
            notes = this.notes,
            isDeleted = this.isDeleted,
            customerId = this.customerId,
            customerName = customerName,
            paymentId = match?.paymentId,
            matchType = match?.matchType,
            vatAmount = deposit?.vatAmount,
            insuranceAmount = deposit?.insuranceAmount,
            expectedDepositAmount = deposit?.minAmount,
            expectedDepositMaxAmount = deposit?.maxAmount,
            paymentStatus = paymentStatus
        )
    }
}
