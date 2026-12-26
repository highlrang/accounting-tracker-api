package com.myproject.accounting_tracking_api.controller

import com.myproject.accounting_tracking_api.dto.DepositDiffResponse
import com.myproject.accounting_tracking_api.dto.MonthlyIncomeResponse
import com.myproject.accounting_tracking_api.dto.MonthlyOutgoResponse
import com.myproject.accounting_tracking_api.dto.ReceivablesResponse
import com.myproject.accounting_tracking_api.service.OutgoStatisticsService
import com.myproject.accounting_tracking_api.service.StatisticsService
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDate
import java.time.YearMonth

@RestController
@RequestMapping("/api/statistics")
class StatisticsController(
    private val statisticsService: StatisticsService,
    private val outgoStatisticsService: OutgoStatisticsService
) {

    // 입금 예정 / 미수금 경과
    @GetMapping("/receivables")
    fun getReceivables(
        @RequestParam(required = false) customerId: Long?,
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        asOf: LocalDate?
    ): ResponseEntity<ReceivablesResponse> {

        return ResponseEntity.ok(
            statisticsService.getReceivables(
                customerId,
                asOf ?: LocalDate.now()
            )
        )
    }

    // 월별 실수령 (from, to: yyyy-MM)
    @GetMapping("/monthly-income")
    fun getMonthlyIncome(
        @RequestParam from: String,
        @RequestParam to: String,
        @RequestParam(required = false) customerId: Long?
    ): ResponseEntity<MonthlyIncomeResponse> {

        return ResponseEntity.ok(
            statisticsService.getMonthlyIncome(
                YearMonth.parse(from),
                YearMonth.parse(to),
                customerId
            )
        )
    }

    // 월별 지출·대출 이자·대출 원금 (from, to: yyyy-MM)
    @GetMapping("/monthly-outgo")
    fun getMonthlyOutgo(
        @RequestParam from: String,
        @RequestParam to: String
    ): ResponseEntity<MonthlyOutgoResponse> {

        return ResponseEntity.ok(
            outgoStatisticsService.getMonthlyOutgo(
                YearMonth.parse(from),
                YearMonth.parse(to)
            )
        )
    }

    // 입금 차이
    @GetMapping("/deposit-diffs")
    fun getDepositDiffs(
        @RequestParam
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        startDate: LocalDate,
        @RequestParam
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        endDate: LocalDate,
        @RequestParam(required = false) customerId: Long?
    ): ResponseEntity<DepositDiffResponse> {

        return ResponseEntity.ok(
            statisticsService.getDepositDiffs(
                startDate,
                endDate,
                customerId
            )
        )
    }
}
