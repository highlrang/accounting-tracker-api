package com.myproject.accounting_tracking_api.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.math.BigDecimal

class LoanRepaymentSplitTest {

    private fun bd(v: String) = BigDecimal(v)

    @Test
    fun `원금 이자 모두 비우면 확인 필요로 둔다`() {
        val s = LoanService.splitRepayment(bd("620000"), null, null)
        assertNull(s.principal)
        assertNull(s.interest)
    }

    @Test
    fun `원금만 넣으면 이자는 상환액에서 뺀다`() {
        val s = LoanService.splitRepayment(bd("620000"), bd("580000"), null)
        assertEquals(0, bd("40000").compareTo(s.interest))
    }

    @Test
    fun `이자만 넣으면 원금은 상환액에서 뺀다`() {
        val s = LoanService.splitRepayment(bd("620000"), null, bd("40000"))
        assertEquals(0, bd("580000").compareTo(s.principal))
    }

    @Test
    fun `원금과 이자의 합이 상환액과 다르면 거부한다`() {
        assertThrows<IllegalArgumentException> {
            LoanService.splitRepayment(bd("620000"), bd("580000"), bd("50000"))
        }
    }

    @Test
    fun `원금이 상환액보다 크면 거부한다`() {
        assertThrows<IllegalArgumentException> {
            LoanService.splitRepayment(bd("620000"), bd("700000"), null)
        }
    }
}
