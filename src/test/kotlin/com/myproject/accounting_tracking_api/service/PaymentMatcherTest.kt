package com.myproject.accounting_tracking_api.service

import com.myproject.accounting_tracking_api.entity.AccountItem
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class PaymentMatcherTest {

    private val matcher = PaymentMatcher()

    // 작업 금액 기준 최소 예상 입금액
    private fun deposit(amount: Double): BigDecimal =
        matcher.expectedDeposit(BigDecimal.valueOf(amount)).minAmount

    private fun depositSum(vararg amounts: Double): BigDecimal =
        amounts.fold(BigDecimal.ZERO) { sum, a -> sum.add(deposit(a)) }

    @Test
    fun `예상 입금액은 부가세를 더하고 산재보험료를 뺀다`() {

        val d = matcher.expectedDeposit(BigDecimal("1000000"))

        assertEquals(0, BigDecimal("100000").compareTo(d.vatAmount))
        assertEquals(0, BigDecimal("4400").compareTo(d.insuranceAmount))
        assertEquals(0, BigDecimal("1095600").compareTo(d.minAmount))
        assertEquals(0, BigDecimal("1095650").compareTo(d.maxAmount))
    }

    @Test
    fun `산재보험료는 10원 미만을 버리고 입금액은 건당 50원까지 더 들어올 수 있다`() {

        val d = matcher.expectedDeposit(BigDecimal("1234560"))

        // 부가세 포함 1,358,016 → 보험료 5,442.9 → 5,440
        assertEquals(0, BigDecimal("5440").compareTo(d.insuranceAmount))
        assertEquals(0, BigDecimal("1352576").compareTo(d.minAmount))
        assertEquals(0, BigDecimal("1352626").compareTo(d.maxAmount))
    }

    @Test
    fun `개별 입금 자동 매칭`() {

        val items = listOf(
            item(1, 350000.0),
            item(2, 450000.0)
        )

        val result = matcher.findMatch(deposit(350000.0), items)

        assertEquals(listOf(1L), result?.items?.map { it.id })
        assertFalse(result!!.ambiguous)
    }

    @Test
    fun `일괄 입금 자동 매칭`() {

        val items = listOf(
            item(1, 350000.0),
            item(2, 450000.0),
            item(3, 400000.0)
        )

        val result = matcher.findMatch(
            depositSum(350000.0, 450000.0, 400000.0),
            items
        )

        assertEquals(
            setOf(1L, 2L, 3L),
            result?.items?.map { it.id }?.toSet()
        )
    }

    @Test
    fun `건당 허용 오차만큼 더 입금되어도 매칭하고 입금액 전체를 배정한다`() {

        val items = listOf(item(1, 1234560.0))

        // 최소 1,352,576 / 최대 1,352,626
        val target = BigDecimal("1352626")

        val result = matcher.findMatch(target, items)

        assertEquals(listOf(1L), result?.items?.map { it.id })
        assertEquals(
            0,
            target.compareTo(result!!.matchedAmounts.sumOf { it })
        )
    }

    @Test
    fun `허용 범위를 넘으면 매칭하지 않는다`() {

        val items = listOf(item(1, 1234560.0))

        val result = matcher.findMatch(BigDecimal("1352630"), items)

        assertNull(result)
    }

    @Test
    fun `여러 건 입금에서 허용 오차를 건별 범위 안에서 배정한다`() {

        val items = listOf(
            item(1, 1234560.0),
            item(2, 1234560.0, date = LocalDate.of(2026, 12, 20))
        )

        // 최소 합 2,705,152 / 최대 합 2,705,252
        val target = BigDecimal("2705252")

        val result = matcher.findMatch(target, items)

        assertEquals(listOf(1L, 2L), result?.items?.map { it.id })
        assertEquals(
            0,
            target.compareTo(result!!.matchedAmounts.sumOf { it })
        )
        result.matchedAmounts.forEach {
            assertTrue(it >= BigDecimal("1352576"))
            assertTrue(it <= BigDecimal("1352626"))
        }
    }

    @Test
    fun `부가세 없는 작업 금액 그대로 입금되면 매칭하지 않는다`() {

        val items = listOf(item(1, 350000.0))

        val result = matcher.findMatch(BigDecimal("350000"), items)

        assertNull(result)
    }

    @Test
    fun `중복 조합이 존재하면 먼저 등록된 작업 조합을 선택한다`() {

        val items = listOf(
            item(1, 600000.0),
            item(2, 400000.0),
            item(3, 500000.0),
            item(4, 500000.0)
        )

        val result = matcher.findMatch(
            depositSum(600000.0, 400000.0),
            items
        )

        assertEquals(listOf(1L, 2L), result?.items?.map { it.id })
        assertTrue(result!!.ambiguous)
    }

    @Test
    fun `개별 금액과 합산 금액이 동시에 일치하면 앞선 작업을 우선한다`() {

        val items = listOf(
            item(1, 1000000.0),
            item(2, 600000.0),
            item(3, 400000.0)
        )

        val result = matcher.findMatch(deposit(1000000.0), items)

        assertEquals(listOf(1L), result?.items?.map { it.id })
        assertTrue(result!!.ambiguous)
    }

    @Test
    fun `같은 금액이면 작업일이 이른 작업을 먼저 매칭한다`() {

        val items = listOf(
            item(1, 100000.0, LocalDate.of(2026, 12, 5)),
            item(2, 100000.0, LocalDate.of(2026, 12, 1))
        )

        val result = matcher.findMatch(deposit(100000.0), items)

        assertEquals(listOf(2L), result?.items?.map { it.id })
        assertTrue(result!!.ambiguous)
    }

    @Test
    fun `작업일이 같으면 작업시간이 이른 작업을 먼저 매칭한다`() {

        val items = listOf(
            item(1, 100000.0, time = LocalTime.of(15, 0)),
            item(2, 100000.0, time = LocalTime.of(9, 0))
        )

        val result = matcher.findMatch(deposit(100000.0), items)

        assertEquals(listOf(2L), result?.items?.map { it.id })
    }

    @Test
    fun `작업시간이 없는 작업은 같은 날 시간이 있는 작업보다 뒤에 매칭한다`() {

        val items = listOf(
            item(1, 100000.0),
            item(2, 100000.0, time = LocalTime.of(18, 0))
        )

        val result = matcher.findMatch(deposit(100000.0), items)

        assertEquals(listOf(2L), result?.items?.map { it.id })
    }

    @Test
    fun `작업일과 시간이 모두 같으면 id가 작은 작업을 먼저 매칭한다`() {

        val items = listOf(
            item(2, 100000.0, time = LocalTime.of(9, 0)),
            item(1, 100000.0, time = LocalTime.of(9, 0))
        )

        val result = matcher.findMatch(deposit(100000.0), items)

        assertEquals(listOf(1L), result?.items?.map { it.id })
    }

    @Test
    fun `일치하는 금액이 없으면 매칭하지 않는다`() {

        val items = listOf(
            item(1, 350000.0),
            item(2, 450000.0)
        )

        val result = matcher.findMatch(BigDecimal("900000"), items)

        assertNull(result)
    }

    @Test
    fun `후보가 20건을 초과하면 매칭하지 않는다`() {

        val items = (1L..21L).map {
            item(it, 100000.0)
        }

        val result = matcher.findMatch(
            deposit(100000.0).multiply(BigDecimal(21)),
            items
        )

        assertNull(result)
    }

    @Test
    fun `허용 범위를 초과한 소수점은 제외한다`() {

        assertNull(
            matcher.normalizeAmount(100.123)
        )
    }

    private fun item(
        id: Long,
        amount: Double,
        date: LocalDate = LocalDate.of(2026, 12, 19),
        time: LocalTime? = null
    ): AccountItem {

        return AccountItem(
            id = id,
            itemDate = date,
            itemTime = time,
            origin = "출발지",
            destination = "도착지",
            amount = amount,
            isPaid = false,
            notes = null,
            createdAt = LocalDateTime.now(),
            updatedAt = LocalDateTime.now(),
            customerId = 1L
        )
    }

    @Test
    fun `앱 수금할운임 실제 값과 일치한다`() {

        // 전국24시콜화물 앱 수금할운임 (공급가 → 수금할운임)
        val cases = mapOf(
            "550000" to "602580",
            "270000" to "295810",
            "620000" to "679270",
            "720000" to "788830",
            "490000" to "536840",
            "640000" to "701180",
            "540000" to "591620",
            "670000" to "734050",
            "120000" to "131480"
        )

        cases.forEach { (supply, expected) ->
            val d = matcher.expectedDeposit(BigDecimal(supply))
            assertEquals(0, BigDecimal(expected).compareTo(d.minAmount), supply)
        }
    }

    @Test
    fun `실제 입금처럼 건당 수십 원 더 들어와도 일괄 입금이 매칭된다`() {

        // 2026-06-08 입금: 5/22 68만 + 5/23 50만 = 앱 합계 1,292,810 → 실제 입금 1,292,880
        val items = listOf(
            item(1, 680000.0),
            item(2, 500000.0, date = LocalDate.of(2026, 12, 20))
        )

        val result = matcher.findMatch(BigDecimal("1292880"), items)

        assertEquals(listOf(1L, 2L), result?.items?.map { it.id })
        assertEquals(
            0,
            BigDecimal("1292880").compareTo(result!!.matchedAmounts.sumOf { it })
        )
    }

    @Test
    fun `미리보기 탐색은 가능한 조합을 여러 개 돌려준다`() {

        val items = listOf(
            item(1, 650000.0, LocalDate.of(2026, 10, 9)),
            item(2, 650000.0, LocalDate.of(2026, 10, 18)),
            item(3, 240000.0, LocalDate.of(2026, 10, 14))
        )

        val result = matcher.search(
            depositSum(650000.0, 240000.0),
            items,
            maxOptions = 3
        )

        assertEquals(PaymentMatcher.SearchStatus.FOUND, result.status)
        assertEquals(2, result.options.size)
        // 첫 조합은 작업일이 빠른 10/9 작업을 포함한다
        assertEquals(setOf(1L, 3L), result.options[0].items.map { it.id }.toSet())
        assertEquals(setOf(3L, 2L), result.options[1].items.map { it.id }.toSet())
    }

    @Test
    fun `미리보기 탐색은 실패 이유를 구분한다`() {

        assertEquals(
            PaymentMatcher.SearchStatus.NO_CANDIDATES,
            matcher.search(BigDecimal("100000"), emptyList(), 3).status
        )

        assertEquals(
            PaymentMatcher.SearchStatus.NO_COMBINATION,
            matcher.search(
                BigDecimal("900000"),
                listOf(item(1, 350000.0), item(2, 450000.0)),
                3
            ).status
        )

        val many = (1L..21L).map { item(it, 100000.0) }

        val tooMany = matcher.search(
            deposit(100000.0),
            many,
            3
        )

        assertEquals(
            PaymentMatcher.SearchStatus.TOO_MANY_CANDIDATES,
            tooMany.status
        )
        assertEquals(21, tooMany.candidateCount)
    }
}
