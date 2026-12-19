package com.myproject.accounting_tracking_api.service

import com.myproject.accounting_tracking_api.dto.*
import com.myproject.accounting_tracking_api.entity.*
import com.myproject.accounting_tracking_api.repository.*
import jakarta.persistence.EntityNotFoundException
import jakarta.persistence.criteria.Predicate
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.domain.Specification
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import org.springframework.transaction.annotation.Isolation

// 미리보기에서 보여줄 최대 조합 수
private const val PREVIEW_MAX_OPTIONS = 3


@Service
@Transactional(readOnly = true)
class PaymentService(
    private val paymentRepository: PaymentRepository,
    private val paymentMatchRepository: PaymentMatchRepository,
    private val customerRepository: CustomerRepository,
    private val accountItemRepository: AccountItemRepository,
    private val paymentMatcher: PaymentMatcher
) {

    fun searchPayments(
        request: PaymentSearchRequest,
        pageable: Pageable
    ): PageResponse<PaymentResponse> {

        val specification = createSpecification(request)

        val page = paymentRepository.findAll(
            specification,
            pageable
        )

        return PageResponse(
            content = page.content.map { toResponse(it) },
            pageNumber = page.number,
            pageSize = page.size,
            totalElements = page.totalElements,
            totalPages = page.totalPages,
            isLast = page.isLast
        )
    }

    fun getPayment(id: Long): PaymentDetailResponse {

        val payment = getActivePayment(id)

        val matches = paymentMatchRepository
            .findAllByPaymentId(id)
            .map { toMatchResponse(it) }

        return PaymentDetailResponse(
            payment = toResponse(payment),
            matches = matches
        )
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun createPayment(
        request: PaymentRequest
    ): PaymentResponse {

        lockCustomer(request.customerId)

        val amount = validateAmount(request.amount)

        val payment = Payment(
            customerId = request.customerId,
            paymentDate = request.paymentDate,
            amount = amount,
            notes = request.notes?.trim()
        )

        val saved = paymentRepository.saveAndFlush(payment)

        // 이 입금일보다 앞선 입금의 매칭에는 영향이 없으므로, 이 날짜부터만 다시 맞춘다
        applyMatching(saved, request.accountItemIds, saved.paymentDate)

        return toResponse(saved)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun updatePayment(
        id: Long,
        request: PaymentRequest
    ): PaymentResponse {

        val payment = getLockedPayment(
            id,
            request.customerId
        )

        val amount = validateAmount(request.amount)

        val oldCustomerId = payment.customerId
        val oldPaymentDate = payment.paymentDate

        val matchingFieldsChanged =
            payment.customerId != request.customerId ||
                    payment.paymentDate != request.paymentDate ||
                    payment.amount.compareTo(amount) != 0

        if (matchingFieldsChanged) {

            paymentMatchRepository.deleteAllByPaymentId(id)
            paymentMatchRepository.flush()
        }

        payment.customerId = request.customerId
        payment.paymentDate = request.paymentDate
        payment.amount = amount
        payment.notes = request.notes?.trim()

        val saved = paymentRepository.saveAndFlush(payment)

        if (matchingFieldsChanged) {

            if (oldCustomerId != saved.customerId) {
                applyMatching(saved, request.accountItemIds, saved.paymentDate)
                // 원래 거래처는 풀려난 운행이 생긴 날짜부터 다시 맞춘다
                rematchCustomer(oldCustomerId, oldPaymentDate)
            } else {
                applyMatching(
                    saved,
                    request.accountItemIds,
                    if (oldPaymentDate.isBefore(saved.paymentDate)) oldPaymentDate else saved.paymentDate
                )
            }
        }

        return toResponse(saved)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun deletePayment(id: Long) {

        val payment = getLockedPayment(id)


        paymentMatchRepository.deleteAllByPaymentId(id)
        paymentMatchRepository.flush()

        payment.isDeleted = true

        paymentRepository.saveAndFlush(payment)

        // 풀려난 운행을 이 날짜 이후 입금에 다시 맞춰 본다
        rematchCustomer(payment.customerId, payment.paymentDate)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun autoMatchPayment(id: Long): PaymentResponse {

        val payment = getLockedPayment(id)

        autoMatchInternal(payment)

        return toResponse(payment)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun manualMatchPayment(
        id: Long,
        request: ManualPaymentMatchRequest
    ): PaymentResponse {

        val payment = getLockedPayment(id)

        matchSelectedItems(
            payment,
            request.accountItemIds,
            PaymentMatchType.MANUAL
        )

        return toResponse(payment)
    }

    // 저장 없이 입금액과 맞는 작업 조합을 미리 조회한다.
    fun previewMatch(
        request: PaymentMatchPreviewRequest
    ): PaymentMatchPreviewResponse {

        val amount = validateAmount(request.amount)

        val candidates = accountItemRepository
            .findMatchableItems(
                customerId = request.customerId,
                paymentDate = request.paymentDate,
                paymentId = request.paymentId
            )

        val result = paymentMatcher.search(
            targetAmount = amount,
            accountItems = candidates,
            maxOptions = PREVIEW_MAX_OPTIONS
        )

        val status = when (result.status) {
            PaymentMatcher.SearchStatus.FOUND ->
                if (result.options.size > 1) {
                    PaymentMatchPreviewStatus.AMBIGUOUS
                } else {
                    PaymentMatchPreviewStatus.MATCHED
                }

            PaymentMatcher.SearchStatus.NO_CANDIDATES ->
                PaymentMatchPreviewStatus.NO_CANDIDATES

            PaymentMatcher.SearchStatus.TOO_MANY_CANDIDATES ->
                PaymentMatchPreviewStatus.TOO_MANY_CANDIDATES

            PaymentMatcher.SearchStatus.NO_COMBINATION ->
                PaymentMatchPreviewStatus.NO_COMBINATION
        }

        return PaymentMatchPreviewResponse(
            status = status,
            candidateCount = result.candidateCount,
            maxCandidates = PaymentMatcher.MAX_CANDIDATES,
            options = result.options.map { option ->

                val items = option.items.mapIndexed { index, item ->
                    PaymentMatchPreviewItem(
                        accountItemId = item.id!!,
                        itemDate = item.itemDate,
                        itemTime = item.itemTime,
                        origin = item.origin,
                        destination = item.destination,
                        amount = BigDecimal.valueOf(item.amount),
                        matchedAmount = option.matchedAmounts[index]
                    )
                }

                PaymentMatchPreviewOption(
                    items = items,
                    totalAmount = option.matchedAmounts.fold(
                        BigDecimal.ZERO
                    ) { sum, value -> sum.add(value) }
                )
            }
        )
    }

    // 입금 저장 후 매칭 처리
    // - 미리보기에서 고른 작업이 있으면 그 조합을 '직접 확인'으로 저장
    // - 그다음 rematchFrom 이후 입금들의 자동 매칭을 날짜순으로 다시 맞춘다
    //   (이 입금이 자동 대상이면 여기서 함께 매칭된다)
    private fun applyMatching(
        payment: Payment,
        accountItemIds: List<Long>?,
        rematchFrom: LocalDate
    ) {

        if (!accountItemIds.isNullOrEmpty()) {
            matchSelectedItems(
                payment,
                accountItemIds,
                PaymentMatchType.MANUAL
            )
        }

        rematchCustomer(payment.customerId, rematchFrom)
    }

    // 선택한 작업을 입금에 연결한다. (수동 매칭, 미리보기 확정 공용)
    private fun matchSelectedItems(
        payment: Payment,
        requestedIds: List<Long>,
        matchType: PaymentMatchType
    ) {

        val id = payment.id!!

        val accountItemIds = requestedIds.distinct()

        require(accountItemIds.isNotEmpty()) {
            "매칭할 작업 내역을 선택해주세요."
        }

        require(
            accountItemIds.size == requestedIds.size
        ) {
            "중복된 작업 내역이 포함되어 있습니다."
        }

        val remainingAmount = getRemainingAmount(payment)

        require(remainingAmount.signum() > 0) {
            "매칭 가능한 입금 잔액이 없습니다."
        }

        val accountItems = accountItemRepository
            .findAllById(accountItemIds)

        require(accountItems.size == accountItemIds.size) {
            "존재하지 않는 작업 내역이 포함되어 있습니다."
        }

        // 부가세, 산재보험료, 건당 허용 오차를 반영한 예상 입금액을 기준으로 한다.
        val deposits = accountItems.map { item ->

            validateMatchableItem(payment, item)

            val amount = paymentMatcher
                .normalizeAmount(item.amount)
                ?: throw IllegalArgumentException(
                    "올바르지 않은 작업 금액입니다."
                )

            require(amount.signum() > 0) {
                "작업 금액은 0보다 커야 합니다."
            }

            paymentMatcher.expectedDeposit(amount)
        }

        val allocated = paymentMatcher.allocate(
            remainingAmount,
            deposits
        )

        val matches = accountItems.mapIndexed { index, item ->
            PaymentMatch(
                paymentId = id,
                accountItemId = item.id!!,
                matchedAmount = allocated[index],
                matchType = matchType
            )
        }

        val totalAmount = matches.fold(
            BigDecimal.ZERO
        ) { total, match ->
            total.add(match.matchedAmount)
        }

        require(totalAmount <= remainingAmount) {
            "선택한 작업 금액이 입금 잔액을 초과합니다."
        }

        paymentMatchRepository.saveAllAndFlush(matches)
    }

    // "검토 필요" 해제: 사용자가 자동으로 고른 조합이 맞다고 확인함
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun resolveAmbiguousMatches(id: Long): PaymentResponse {

        val payment = getLockedPayment(id)

        val ambiguous = paymentMatchRepository
            .findAllByPaymentId(id)
            .filter { it.matchType == PaymentMatchType.AUTO_AMBIGUOUS }

        // 사용자가 확인했으므로 재매칭 때도 유지되도록 '직접 확인'으로 바꾼다
        ambiguous.forEach { it.matchType = PaymentMatchType.MANUAL }

        paymentMatchRepository.saveAllAndFlush(ambiguous)

        return toResponse(payment)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun unmatchPayment(id: Long): PaymentResponse {

        val payment = getLockedPayment(id)


        paymentMatchRepository.deleteAllByPaymentId(id)
        paymentMatchRepository.flush()

        return toResponse(payment)
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun unmatchAccountItem(
        paymentId: Long,
        accountItemId: Long
    ): PaymentResponse {

        val payment = getLockedPayment(paymentId)

        val match = paymentMatchRepository
            .findByAccountItemId(accountItemId)
            ?: throw EntityNotFoundException(
                "매칭 내역을 찾을 수 없습니다."
            )

        require(match.paymentId == paymentId) {
            "해당 입금에 연결된 작업이 아닙니다."
        }

        val item = accountItemRepository
            .findById(accountItemId)
            .orElseThrow {
                EntityNotFoundException(
                    "작업 내역을 찾을 수 없습니다."
                )
            }

        // 직접 수금 완료 표시가 남아 있었다면 함께 해제해 미수금으로 돌린다.
        if (item.isPaid) {
            item.isPaid = false
            accountItemRepository.saveAndFlush(item)
        }

        paymentMatchRepository.delete(match)
        paymentMatchRepository.flush()

        return toResponse(payment)
    }

    // 거래처 단위 재매칭
    // fromDate 가 있으면 그 날짜 이후 입금만 다시 맞춘다 (없으면 전체)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun autoMatchCustomerPayments(
        customerId: Long,
        fromDate: LocalDate? = null
    ) {

        lockCustomer(customerId)

        rematchCustomer(customerId, fromDate)
    }

    // 거래처 "자동 매칭" 버튼
    // - 기본: 가장 이른 미매칭(부분 매칭 포함) 입금부터 다시 맞춘다. 미매칭이 없으면 할 일이 없다.
    //   (앱에서 저장할 때마다 이후 날짜를 다시 맞추므로, 그 앞쪽은 이미 최신 상태다)
    // - all = true: 전체를 다시 맞춘다. SQL로 데이터를 직접 바꿨거나 예전 매칭이 남아 있을 때 사용.
    // 반환값: 다시 맞춘 시작 날짜 (null 이면 할 일이 없었음)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun rematchCustomerPayments(
        customerId: Long,
        all: Boolean
    ): LocalDate? {

        lockCustomer(customerId)

        val fromDate = if (all) {
            paymentRepository
                .findAllByCustomerIdAndIsDeletedFalseOrderByPaymentDateAscIdAsc(customerId)
                .firstOrNull()
                ?.paymentDate
        } else {
            paymentRepository
                .findAllByCustomerIdAndIsDeletedFalseOrderByPaymentDateAscIdAsc(customerId)
                .firstOrNull { getRemainingAmount(it).signum() > 0 }
                ?.paymentDate
        }

        fromDate ?: return null

        rematchCustomer(customerId, fromDate)

        return fromDate
    }

    // 거래처의 자동 매칭을 fromDate 이후 입금부터 풀고 입금일 순서대로 다시 맞춘다.
    // - 입금은 날짜순으로 매칭되므로 fromDate 이전 입금의 결과는 바뀌지 않는다.
    //   그래서 이미 잘 맞은 앞쪽 입금은 건드리지 않고, 영향받는 뒤쪽만 다시 계산한다.
    // - 사용자가 확인한 매칭(MANUAL: 수동 매칭, 미리보기 선택, 검토 완료)은 그대로 둔다.
    // - 입금을 어떤 순서로 넣었든 최종 결과는 날짜순으로 넣은 것과 같아진다.
    // 호출 전에 거래처 락을 잡고 있어야 한다.
    private fun rematchCustomer(
        customerId: Long,
        fromDate: LocalDate? = null
    ) {

        val payments = paymentRepository
            .findAllByCustomerIdAndIsDeletedFalseOrderByPaymentDateAscIdAsc(
                customerId
            )
            .filter { fromDate == null || !it.paymentDate.isBefore(fromDate) }

        if (payments.isEmpty()) {
            return
        }

        val autoMatches = paymentMatchRepository
            .findAllByPaymentIdIn(payments.map { it.id!! })
            .filter { it.matchType != PaymentMatchType.MANUAL }

        if (autoMatches.isNotEmpty()) {
            paymentMatchRepository.deleteAll(autoMatches)
            paymentMatchRepository.flush()
        }

        payments.forEach { payment ->
            autoMatchInternal(payment)
        }
    }

    // 자동 매칭 핵심 처리
    private fun autoMatchInternal(payment: Payment) {

        val remainingAmount = getRemainingAmount(payment)

        if (remainingAmount.signum() <= 0) {
            return
        }

        val candidates = accountItemRepository
            .findUnmatchedItems(
                customerId = payment.customerId,
                paymentDate = payment.paymentDate
            )

        val result = paymentMatcher.search(
            targetAmount = remainingAmount,
            accountItems = candidates,
            maxOptions = 2
        )

        val option = result.options.firstOrNull() ?: return

        val matchType = if (result.options.size > 1) {
            PaymentMatchType.AUTO_AMBIGUOUS
        } else {
            PaymentMatchType.AUTO
        }

        val matches = option.items.mapIndexed { index, item ->

            validateMatchableItem(payment, item)

            PaymentMatch(
                paymentId = payment.id!!,
                accountItemId = item.id!!,
                matchedAmount = option.matchedAmounts[index],
                matchType = matchType
            )
        }

        paymentMatchRepository.saveAllAndFlush(matches)
    }

    private fun validateMatchableItem(
        payment: Payment,
        item: AccountItem
    ) {

        require(!item.isDeleted) {
            "삭제된 작업 내역은 매칭할 수 없습니다."
        }

        require(!item.isPaid) {
            "수금 완료된 작업은 매칭할 수 없습니다."
        }

        require(item.customerId == payment.customerId) {
            "동일한 거래처의 작업만 매칭할 수 있습니다."
        }

        require(item.itemDate <= payment.paymentDate) {
            "입금일 이후의 작업은 매칭할 수 없습니다."
        }

        require(
            !paymentMatchRepository.existsByAccountItemId(
                item.id!!
            )
        ) {
            "이미 다른 입금에 매칭된 작업입니다."
        }
    }

    private fun getRemainingAmount(
        payment: Payment
    ): BigDecimal {

        val matchedAmount = paymentMatchRepository
            .sumMatchedAmountByPaymentId(payment.id!!)
            ?: BigDecimal.ZERO

        return payment.amount.subtract(matchedAmount)
    }

    private fun validateAmount(
        amount: BigDecimal
    ): BigDecimal {

        val normalized = paymentMatcher
            .normalizeAmount(amount)
            ?: throw IllegalArgumentException(
                "입금액은 소수점 둘째 자리까지만 입력 가능합니다."
            )

        require(normalized.signum() > 0) {
            "입금액은 0보다 커야 합니다."
        }

        require(
            normalized <= BigDecimal("9999999999999.99")
        ) {
            "입금액이 허용 범위를 초과했습니다."
        }

        return normalized
    }

    private fun getActivePayment(id: Long): Payment {

        return paymentRepository
            .findByIdAndIsDeletedFalse(id)
            ?: throw EntityNotFoundException(
                "입금 내역을 찾을 수 없습니다. ID: $id"
            )
    }

    private fun lockCustomer(id: Long): Customer {

        val customer = customerRepository
            .findByIdForUpdate(id)
            ?: throw EntityNotFoundException(
                "거래처를 찾을 수 없습니다. ID: $id"
            )

        check(!customer.isDeleted) {
            "삭제된 거래처입니다."
        }

        return customer
    }

    private fun getLockedPayment(
        id: Long,
        newCustomerId: Long? = null
    ): Payment {

        // 최초 조회는 락 대상 거래처를 결정하기 위한 스칼라 조회다.
        val customerId = paymentRepository
            .findActiveCustomerIdByPaymentId(id)
            ?: throw EntityNotFoundException(
                "입금 내역을 찾을 수 없습니다. ID: $id"
            )

        // 거래처 변경 시에도 항상 ID 오름차순으로 락을 획득한다.
        listOfNotNull(customerId, newCustomerId)
            .distinct()
            .sorted()
            .forEach { lockCustomer(it) }

        val payment = paymentRepository
            .findActivePaymentForUpdate(id)
            ?: throw EntityNotFoundException(
                "입금 내역을 찾을 수 없습니다. ID: $id"
            )

        check(payment.customerId == customerId) {
            "입금 정보가 변경되었습니다. 다시 시도해주세요."
        }

        return payment
    }

    private fun toResponse(
        payment: Payment
    ): PaymentResponse {

        val paymentId = payment.id!!

        val customer = customerRepository
            .findById(payment.customerId)
            .orElseThrow {
                EntityNotFoundException(
                    "거래처를 찾을 수 없습니다."
                )
            }

        val matches = paymentMatchRepository
            .findAllByPaymentId(paymentId)

        val matchedAmount = matches.fold(
            BigDecimal.ZERO
        ) { total, match ->
            total.add(match.matchedAmount)
        }

        val unmatchedAmount = payment.amount
            .subtract(matchedAmount)


        val matchStatus = when {

            matches.isEmpty() ->
                PaymentMatchStatus.UNMATCHED

            unmatchedAmount.signum() > 0 ->
                PaymentMatchStatus.PARTIALLY_MATCHED

            else ->
                PaymentMatchStatus.MATCHED
        }

        return PaymentResponse(
            id = paymentId,
            customerId = payment.customerId,
            customerName = customer.name,
            paymentDate = payment.paymentDate,
            amount = payment.amount,
            notes = payment.notes,
            matchedAmount = matchedAmount,
            unmatchedAmount = unmatchedAmount,
            matchedCount = matches.size,
            matchStatus = matchStatus,
            isDeleted = payment.isDeleted,
            createdAt = payment.createdAt,
            updatedAt = payment.updatedAt
        )
    }

    private fun toMatchResponse(
        match: PaymentMatch
    ): PaymentMatchResponse {

        val item = accountItemRepository
            .findById(match.accountItemId)
            .orElseThrow {
                EntityNotFoundException(
                    "작업 내역을 찾을 수 없습니다."
                )
            }

        return PaymentMatchResponse(
            id = match.id!!,
            paymentId = match.paymentId,
            accountItemId = match.accountItemId,
            itemDate = item.itemDate,
            itemTime = item.itemTime,
            origin = item.origin,
            destination = item.destination,
            amount = BigDecimal.valueOf(item.amount),
            matchedAmount = match.matchedAmount,
            matchType = match.matchType,
            paymentStatus = PaymentStatus.PAID,
            createdAt = match.createdAt
        )
    }

    private fun createSpecification(
        request: PaymentSearchRequest
    ): Specification<Payment> {

        return Specification { root, query, cb ->

            val predicates = mutableListOf<Predicate>()

            predicates.add(
                cb.isFalse(root.get<Boolean>("isDeleted"))
            )

            request.startDate
                ?.takeIf { it.isNotBlank() }
                ?.let {
                    predicates.add(
                        cb.greaterThanOrEqualTo(
                            root.get<LocalDate>("paymentDate"),
                            LocalDate.parse(it)
                        )
                    )
                }

            request.endDate
                ?.takeIf { it.isNotBlank() }
                ?.let {
                    predicates.add(
                        cb.lessThanOrEqualTo(
                            root.get<LocalDate>("paymentDate"),
                            LocalDate.parse(it)
                        )
                    )
                }

            request.customerId?.let {
                predicates.add(
                    cb.equal(
                        root.get<Long>("customerId"),
                        it
                    )
                )
            }

            request.keyword
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { keyword ->

                    val keywordPredicates =
                        mutableListOf<Predicate>()

                    keywordPredicates.add(
                        cb.like(
                            root.get<String>("notes"),
                            "%$keyword%"
                        )
                    )

                    keyword.toBigDecimalOrNull()?.let {
                        keywordPredicates.add(
                            cb.equal(
                                root.get<BigDecimal>("amount"),
                                it
                            )
                        )
                    }

                    val customerQuery = query!!
                        .subquery(Long::class.javaObjectType)

                    val customerRoot = customerQuery
                        .from(Customer::class.java)

                    customerQuery.select(
                        customerRoot.get<Long>("id")
                    ).where(
                        cb.equal(
                            customerRoot.get<Long>("id"),
                            root.get<Long>("customerId")
                        ),
                        cb.like(
                            customerRoot.get<String>("name"),
                            "%$keyword%"
                        )
                    )

                    keywordPredicates.add(
                        cb.exists(customerQuery)
                    )

                    predicates.add(
                        cb.or(*keywordPredicates.toTypedArray())
                    )
                }

            request.matchStatus?.let { status ->

                val sumQuery = query!!
                    .subquery(BigDecimal::class.java)

                val matchRoot = sumQuery
                    .from(PaymentMatch::class.java)

                sumQuery.select(
                    cb.coalesce(
                        cb.sum(
                            matchRoot.get<BigDecimal>(
                                "matchedAmount"
                            )
                        ),
                        BigDecimal.ZERO
                    )
                ).where(
                    cb.equal(
                        matchRoot.get<Long>("paymentId"),
                        root.get<Long>("id")
                    )
                )

                val amount = root.get<BigDecimal>("amount")

                val statusPredicate = when (status) {

                    PaymentMatchStatus.UNMATCHED ->
                        cb.equal(
                            sumQuery,
                            BigDecimal.ZERO
                        )

                    PaymentMatchStatus.PARTIALLY_MATCHED ->
                        cb.and(
                            cb.greaterThan(
                                sumQuery,
                                BigDecimal.ZERO
                            ),
                            cb.lessThan(sumQuery, amount)
                        )

                    PaymentMatchStatus.MATCHED ->
                        cb.equal(sumQuery, amount)
                }

                predicates.add(statusPredicate)
            }

            cb.and(*predicates.toTypedArray())
        }
    }
}
