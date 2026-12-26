package com.myproject.accounting_tracking_api.service

import com.myproject.accounting_tracking_api.dto.*
import com.myproject.accounting_tracking_api.entity.Loan
import com.myproject.accounting_tracking_api.entity.LoanRepayment
import com.myproject.accounting_tracking_api.repository.LoanRepaymentRepository
import com.myproject.accounting_tracking_api.repository.LoanRepository
import jakarta.persistence.EntityNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode

@Service
@Transactional(readOnly = true)
class LoanService(
    private val loanRepository: LoanRepository,
    private val repaymentRepository: LoanRepaymentRepository
) {

    // ========================================
    // 대출
    // ========================================

    fun getLoans(): List<LoanResponse> {

        val loans = loanRepository.findAllByIsDeletedFalseOrderByIdDesc()

        val repaymentsByLoan = repaymentRepository
            .findAllByLoanIdInAndIsDeletedFalse(loans.map { it.id!! })
            .groupBy { it.loanId }

        return loans.map { it.toResponse(repaymentsByLoan[it.id!!].orEmpty()) }
    }

    fun getLoan(id: Long): LoanDetailResponse {

        val loan = getActiveLoan(id)

        val repayments = repaymentRepository
            .findAllByLoanIdAndIsDeletedFalseOrderByRepaymentDateDescIdDesc(id)

        return LoanDetailResponse(
            loan = loan.toResponse(repayments),
            repayments = repayments.map { it.toResponse() }
        )
    }

    @Transactional
    fun createLoan(request: LoanRequest): LoanResponse {

        validateLoan(request)

        val loan = Loan(
            name = request.name.trim(),
            lender = clean(request.lender),
            principalAmount = money(request.principalAmount),
            interestRate = request.interestRate,
            monthlyPayment = request.monthlyPayment?.let { money(it) },
            startDate = request.startDate,
            maturityDate = request.maturityDate,
            memo = clean(request.memo)
        )

        return loanRepository.saveAndFlush(loan).toResponse(emptyList())
    }

    @Transactional
    fun updateLoan(id: Long, request: LoanRequest): LoanResponse {

        validateLoan(request)

        val loan = getActiveLoan(id)

        loan.name = request.name.trim()
        loan.lender = clean(request.lender)
        loan.principalAmount = money(request.principalAmount)
        loan.interestRate = request.interestRate
        loan.monthlyPayment = request.monthlyPayment?.let { money(it) }
        loan.startDate = request.startDate
        loan.maturityDate = request.maturityDate
        loan.memo = clean(request.memo)

        val saved = loanRepository.saveAndFlush(loan)

        return saved.toResponse(
            repaymentRepository.findAllByLoanIdAndIsDeletedFalseOrderByRepaymentDateDescIdDesc(id)
        )
    }

    // 대출을 지우면 상환 내역도 함께 숨긴다
    @Transactional
    fun deleteLoan(id: Long) {

        val loan = getActiveLoan(id)

        val repayments = repaymentRepository
            .findAllByLoanIdAndIsDeletedFalseOrderByRepaymentDateDescIdDesc(id)

        repayments.forEach { it.isDeleted = true }
        repaymentRepository.saveAllAndFlush(repayments)

        loan.isDeleted = true
        loanRepository.saveAndFlush(loan)
    }

    // ========================================
    // 상환
    // ========================================

    @Transactional
    fun addRepayment(loanId: Long, request: LoanRepaymentRequest): LoanRepaymentResponse {

        getActiveLoan(loanId)

        val split = splitRepayment(request.amount, request.principalAmount, request.interestAmount)

        val repayment = LoanRepayment(
            loanId = loanId,
            repaymentDate = request.repaymentDate,
            amount = split.amount,
            principalAmount = split.principal,
            interestAmount = split.interest,
            memo = clean(request.memo)
        )

        return repaymentRepository.saveAndFlush(repayment).toResponse()
    }

    @Transactional
    fun updateRepayment(
        loanId: Long,
        repaymentId: Long,
        request: LoanRepaymentRequest
    ): LoanRepaymentResponse {

        val repayment = getActiveRepayment(loanId, repaymentId)

        val split = splitRepayment(request.amount, request.principalAmount, request.interestAmount)

        repayment.repaymentDate = request.repaymentDate
        repayment.amount = split.amount
        repayment.principalAmount = split.principal
        repayment.interestAmount = split.interest
        repayment.memo = clean(request.memo)

        return repaymentRepository.saveAndFlush(repayment).toResponse()
    }

    @Transactional
    fun deleteRepayment(loanId: Long, repaymentId: Long) {

        val repayment = getActiveRepayment(loanId, repaymentId)

        repayment.isDeleted = true

        repaymentRepository.saveAndFlush(repayment)
    }

    // ========================================
    // 계산
    // ========================================

    data class RepaymentSplit(
        val amount: BigDecimal,
        val principal: BigDecimal?,
        val interest: BigDecimal?
    )

    companion object {

        // 상환액을 원금·이자로 나눈다.
        // - 둘 다 비어 있으면 그대로 둔다 (확인 필요)
        // - 하나만 있으면 나머지 = 상환액 − 입력값
        // - 둘 다 있으면 합이 상환액과 같아야 한다
        fun splitRepayment(
            amount: BigDecimal,
            principal: BigDecimal?,
            interest: BigDecimal?
        ): RepaymentSplit {

            val total = money(amount)

            require(total.signum() > 0) { "상환액은 0보다 커야 합니다." }

            val p = principal?.let { money(it) }
            val i = interest?.let { money(it) }

            p?.let { require(it.signum() >= 0 && it <= total) { "원금은 0 이상, 상환액 이하여야 합니다." } }
            i?.let { require(it.signum() >= 0 && it <= total) { "이자는 0 이상, 상환액 이하여야 합니다." } }

            return when {
                p == null && i == null -> RepaymentSplit(total, null, null)
                p != null && i == null -> RepaymentSplit(total, p, total.subtract(p))
                p == null && i != null -> RepaymentSplit(total, total.subtract(i), i)
                else -> {
                    require(p!!.add(i!!).compareTo(total) == 0) {
                        "원금과 이자의 합이 상환액과 같아야 합니다."
                    }
                    RepaymentSplit(total, p, i)
                }
            }
        }

        private fun money(value: BigDecimal): BigDecimal =
            value.setScale(2, RoundingMode.HALF_UP)
    }

    private fun validateLoan(request: LoanRequest) {
        require(request.name.isNotBlank()) { "대출 이름을 입력해주세요." }
        if (request.startDate != null && request.maturityDate != null) {
            require(!request.maturityDate.isBefore(request.startDate)) {
                "만기일은 시작일보다 빠를 수 없습니다."
            }
        }
    }

    private fun clean(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() }

    private fun getActiveLoan(id: Long): Loan =
        loanRepository.findByIdAndIsDeletedFalse(id)
            ?: throw EntityNotFoundException("대출을 찾을 수 없습니다. ID: $id")

    private fun getActiveRepayment(loanId: Long, repaymentId: Long): LoanRepayment =
        repaymentRepository.findByIdAndLoanIdAndIsDeletedFalse(repaymentId, loanId)
            ?: throw EntityNotFoundException("상환 내역을 찾을 수 없습니다. ID: $repaymentId")

    private fun Loan.toResponse(repayments: List<LoanRepayment>): LoanResponse {

        val repaidPrincipal = repayments.mapNotNull { it.principalAmount }
            .fold(BigDecimal.ZERO) { a, b -> a.add(b) }

        val totalInterest = repayments.mapNotNull { it.interestAmount }
            .fold(BigDecimal.ZERO) { a, b -> a.add(b) }

        return LoanResponse(
            id = id!!,
            name = name,
            lender = lender,
            principalAmount = principalAmount,
            interestRate = interestRate,
            monthlyPayment = monthlyPayment,
            startDate = startDate,
            maturityDate = maturityDate,
            memo = memo,
            totalRepaid = repayments.fold(BigDecimal.ZERO) { a, r -> a.add(r.amount) },
            repaidPrincipal = repaidPrincipal,
            remainingPrincipal = principalAmount.subtract(repaidPrincipal).max(BigDecimal.ZERO),
            totalInterest = totalInterest,
            repaymentCount = repayments.size,
            needsReviewCount = repayments.count { it.principalAmount == null },
            lastRepaymentDate = repayments.maxOfOrNull { it.repaymentDate },
            createdAt = createdAt
        )
    }

    private fun LoanRepayment.toResponse() = LoanRepaymentResponse(
        id = id!!,
        loanId = loanId,
        repaymentDate = repaymentDate,
        amount = amount,
        principalAmount = principalAmount,
        interestAmount = interestAmount,
        needsReview = principalAmount == null,
        memo = memo
    )
}
