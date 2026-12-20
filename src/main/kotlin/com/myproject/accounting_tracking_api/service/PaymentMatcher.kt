package com.myproject.accounting_tracking_api.service

import com.myproject.accounting_tracking_api.entity.AccountItem
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.math.RoundingMode

@Component
class PaymentMatcher {

    companion object {
        const val MAX_CANDIDATES = 20

        private val VAT_MULTIPLIER = BigDecimal("1.1")
        // 산재보험료율: 부가세 포함 금액 × (1 − 필요경비율 49.9%) × 0.8% = 0.4008%
        // (전국24시콜화물 앱 수금할운임 46건 전부 일치하는 것을 확인)
        private val INSURANCE_RATE = BigDecimal("0.004008")
        // 실제 입금액은 앱의 수금할운임 합계보다 건당 0~40원 정도 더 들어온다.
        private val DEPOSIT_TOLERANCE_PER_ITEM = BigDecimal("50")
        private val TEN = BigDecimal.TEN
    }

    // 작업 금액 기준 예상 입금액 구성
    // 부가세 포함 금액 = 금액 × 1.1
    // 산재보험료 = 부가세 포함 금액 × 0.4008% (10원 미만 버림)
    // 최소 입금액 = 부가세 포함 금액 − 산재보험료
    // 최대 입금액 = 최소 입금액 + 건당 허용 오차(50원)
    data class ExpectedDeposit(
        val supplyAmount: BigDecimal,
        val vatAmount: BigDecimal,
        val insuranceAmount: BigDecimal,
        val minAmount: BigDecimal,
        val maxAmount: BigDecimal
    )

    data class MatchResult(
        val items: List<AccountItem>,
        // items와 같은 순서의 입금 배정 금액 (합계 = 입금 잔액)
        val matchedAmounts: List<BigDecimal>,
        // 같은 입금액을 만족하는 다른 조합이 존재했는지 여부
        val ambiguous: Boolean
    )

    fun expectedDeposit(amount: BigDecimal): ExpectedDeposit {

        val supply = amount
        val gross = supply.multiply(VAT_MULTIPLIER)
        val vat = gross.subtract(supply)

        val insurance = gross
            .multiply(INSURANCE_RATE)
            .divide(TEN, 0, RoundingMode.DOWN)
            .multiply(TEN)

        val min = gross
            .subtract(insurance)
            .setScale(2, RoundingMode.HALF_UP)

        val max = min
            .add(DEPOSIT_TOLERANCE_PER_ITEM)
            .setScale(2, RoundingMode.HALF_UP)

        return ExpectedDeposit(
            supplyAmount = supply.setScale(2, RoundingMode.HALF_UP),
            vatAmount = vat.setScale(2, RoundingMode.HALF_UP),
            insuranceAmount = insurance.setScale(2, RoundingMode.HALF_UP),
            minAmount = min,
            maxAmount = max.max(min)
        )
    }

    // 입금액이 [최소, 최대] 범위 안에 들어오도록 작업별 배정 금액을 계산한다.
    // 범위를 벗어나면 각 작업의 최소 입금액을 배정한다.
    fun allocate(
        target: BigDecimal,
        deposits: List<ExpectedDeposit>
    ): List<BigDecimal> {

        val totalMin = deposits.fold(BigDecimal.ZERO) { sum, d ->
            sum.add(d.minAmount)
        }
        val totalMax = deposits.fold(BigDecimal.ZERO) { sum, d ->
            sum.add(d.maxAmount)
        }

        if (target < totalMin || target > totalMax) {
            return deposits.map { it.minAmount }
        }

        var extra = target.subtract(totalMin)

        return deposits.map { d ->
            val add = extra.min(d.maxAmount.subtract(d.minAmount))
            extra = extra.subtract(add)
            d.minAmount.add(add)
        }
    }

    // 조합 탐색 결과
    enum class SearchStatus {
        FOUND,
        NO_CANDIDATES,
        TOO_MANY_CANDIDATES,
        NO_COMBINATION
    }

    data class MatchOption(
        val items: List<AccountItem>,
        // items와 같은 순서의 입금 배정 금액 (합계 = 입금액)
        val matchedAmounts: List<BigDecimal>
    )

    data class SearchResult(
        val status: SearchStatus,
        // 입금액 이하인 후보 작업 수
        val candidateCount: Int,
        // 작업일이 빠른 작업이 먼저 포함되는 순서(FIFO)
        val options: List<MatchOption>
    )

    // 입금액에 맞는 작업 조합을 찾는다.
    // 맞는 조합이 여러 개면 작업일 → 작업시간(없으면 뒤) → id 순으로
    // 앞선 작업이 먼저 포함되는 조합(FIFO)을 선택하고 ambiguous로 표시한다.
    fun findMatch(
        targetAmount: BigDecimal,
        accountItems: List<AccountItem>
    ): MatchResult? {

        val result = search(targetAmount, accountItems, maxOptions = 2)

        val first = result.options.firstOrNull()
            ?: return null

        return MatchResult(
            items = first.items,
            matchedAmounts = first.matchedAmounts,
            ambiguous = result.options.size > 1
        )
    }

    // 저장 없이 가능한 조합을 최대 maxOptions개까지 찾는다. (미리보기용)
    fun search(
        targetAmount: BigDecimal,
        accountItems: List<AccountItem>,
        maxOptions: Int
    ): SearchResult {

        require(maxOptions >= 1)

        val target = normalizeAmount(targetAmount)
            ?.takeIf { it.signum() > 0 }
            ?: return SearchResult(SearchStatus.NO_CANDIDATES, 0, emptyList())

        val candidates = accountItems.mapNotNull { item ->
            val amount = normalizeAmount(item.amount)
                ?: return@mapNotNull null

            if (amount.signum() <= 0) {
                return@mapNotNull null
            }

            val deposit = expectedDeposit(amount)

            if (deposit.minAmount <= target) {
                MatchCandidate(item, deposit)
            } else {
                null
            }
        }.sortedWith(
            compareBy<MatchCandidate>(
                { it.item.itemDate },
                { it.item.itemTime == null },
                { it.item.itemTime },
                { it.item.id }
            )
        )

        if (candidates.isEmpty()) {
            return SearchResult(SearchStatus.NO_CANDIDATES, 0, emptyList())
        }

        // 탐색 범위 초과 시 잘못된 자동 매칭을 방지한다.
        if (candidates.size > MAX_CANDIDATES) {
            return SearchResult(
                SearchStatus.TOO_MANY_CANDIDATES,
                candidates.size,
                emptyList()
            )
        }

        val suffixMaxSums = MutableList(
            candidates.size + 1
        ) { BigDecimal.ZERO }

        for (i in candidates.indices.reversed()) {
            suffixMaxSums[i] = suffixMaxSums[i + 1]
                .add(candidates[i].deposit.maxAmount)
        }

        val found = mutableListOf<List<MatchCandidate>>()
        val selected = mutableListOf<MatchCandidate>()

        // 날짜순 탐색이므로 처음 발견한 조합이 가장 이른 작업 우선 조합이다.
        fun dfs(
            startIndex: Int,
            minSum: BigDecimal,
            maxSum: BigDecimal
        ) {

            if (found.size >= maxOptions) {
                return
            }

            if (selected.isNotEmpty() &&
                minSum <= target && target <= maxSum
            ) {
                found.add(selected.toList())
                return
            }

            if (startIndex >= candidates.size) {
                return
            }

            // 남은 작업을 모두 더해도 입금액에 못 미치면 중단한다.
            if (maxSum.add(suffixMaxSums[startIndex]) < target) {
                return
            }

            for (i in startIndex until candidates.size) {

                val candidate = candidates[i]
                val nextMin = minSum.add(candidate.deposit.minAmount)

                if (nextMin > target) {
                    continue
                }

                selected.add(candidate)

                dfs(
                    startIndex = i + 1,
                    minSum = nextMin,
                    maxSum = maxSum.add(candidate.deposit.maxAmount)
                )

                selected.removeAt(selected.lastIndex)

                if (found.size >= maxOptions) {
                    return
                }
            }
        }

        dfs(
            startIndex = 0,
            minSum = BigDecimal.ZERO,
            maxSum = BigDecimal.ZERO
        )

        if (found.isEmpty()) {
            return SearchResult(
                SearchStatus.NO_COMBINATION,
                candidates.size,
                emptyList()
            )
        }

        return SearchResult(
            status = SearchStatus.FOUND,
            candidateCount = candidates.size,
            options = found.map { combo ->
                MatchOption(
                    items = combo.map { it.item },
                    matchedAmounts = allocate(
                        target,
                        combo.map { it.deposit }
                    )
                )
            }
        )
    }

    fun normalizeAmount(amount: Double): BigDecimal? {

        if (!amount.isFinite()) {
            return null
        }

        return normalizeAmount(
            BigDecimal.valueOf(amount)
        )
    }

    fun normalizeAmount(amount: BigDecimal): BigDecimal? {
        return try {
            amount.setScale(
                2,
                RoundingMode.UNNECESSARY
            )
        } catch (e: ArithmeticException) {
            null
        }
    }

    private data class MatchCandidate(
        val item: AccountItem,
        val deposit: ExpectedDeposit
    )
}
