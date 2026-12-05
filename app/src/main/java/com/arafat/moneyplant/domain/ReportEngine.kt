package com.arafat.moneyplant.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class ReportDenominationRow(
    val key: MoneyKey,
    val openingCount: Int,
    val openingAmount: Long,
    val depositedCount: Int,
    val depositedAmount: Long,
    val withdrawnCount: Int,
    val withdrawnAmount: Long,
    val netAmount: Long,
    val closingCount: Int,
    val closingAmount: Long
)

data class ReportTotals(
    val openingCount: Int,
    val openingAmount: Long,
    val depositedCount: Int,
    val depositedAmount: Long,
    val withdrawnCount: Int,
    val withdrawnAmount: Long,
    val netAmount: Long,
    val closingCount: Int,
    val closingAmount: Long
)

data class PeriodComparison(
    val prevStartDate: LocalDate,
    val prevEndDate: LocalDate,
    val prevDepositAmount: Long,
    val prevWithdrawalAmount: Long,
    val prevNetAmount: Long,
    val depositDelta: Long,
    val withdrawalDelta: Long,
    val netDelta: Long
)

enum class ChartBucketType {
    DENOMINATION,
    DAY,
    MONTH
}

data class ReportChartBucket(
    val key: String,
    val moneyKey: MoneyKey? = null,
    val dayOfMonth: Int? = null,
    val monthOfYear: Int? = null,
    val date: LocalDate? = null,
    val depositAmount: Long,
    val withdrawalAmount: Long
)

data class FinancialReport(
    val reportType: ReportType,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val hasTransactionsInPeriod: Boolean,
    val rows: List<ReportDenominationRow>,
    val totals: ReportTotals,
    val comparison: PeriodComparison,
    val chartBucketType: ChartBucketType,
    val chartBuckets: List<ReportChartBucket>,
    val mostDeposited: ReportDenominationRow?,
    val mostWithdrawn: ReportDenominationRow?
)

object ReportEngine {

    fun generateReport(
        transactions: List<CashTransaction>,
        reportType: ReportType,
        referenceDate: LocalDate,
        customStart: LocalDate = referenceDate,
        customEnd: LocalDate = referenceDate,
        enabledSpecs: List<DenominationSpec> = Denominations.defaultNotes
    ): FinancialReport {
        val (startDate, endDate) = resolvePeriodBounds(reportType, referenceDate, customStart, customEnd)
        val (prevStart, prevEnd) = resolvePreviousPeriodBounds(reportType, startDate, endDate)

        val active = AccountingEngine.activeTransactions(transactions)
        val openingMap = AccountingEngine.computeStockMap(active, upToDateExclusive = startDate)

        val periodTx = active.filter { !it.date.isBefore(startDate) && !it.date.isAfter(endDate) }
        val depositedMap = mutableMapOf<MoneyKey, Int>()
        val withdrawnMap = mutableMapOf<MoneyKey, Int>()

        for (tx in periodTx) {
            for (item in tx.items) {
                if (item.count <= 0) continue
                if (tx.type == TransactionType.DEPOSIT) {
                    depositedMap[item.key] = (depositedMap[item.key] ?: 0) + item.count
                } else {
                    withdrawnMap[item.key] = (withdrawnMap[item.key] ?: 0) + item.count
                }
            }
        }

        val allKeys = linkedSetOf<MoneyKey>()
        enabledSpecs.forEach { allKeys.add(it.key) }
        openingMap.filterValues { it != 0 }.keys.forEach { allKeys.add(it) }
        depositedMap.keys.forEach { allKeys.add(it) }
        withdrawnMap.keys.forEach { allKeys.add(it) }

        val rows = allKeys.sortedBy { Denominations.sortOrder(it) }.map { key ->
            val denom = key.denomination.toLong()
            val openingCount = openingMap[key] ?: 0
            val depositedCount = depositedMap[key] ?: 0
            val withdrawnCount = withdrawnMap[key] ?: 0
            val closingCount = openingCount + depositedCount - withdrawnCount

            val openingAmount = openingCount.toLong() * denom
            val depositedAmount = depositedCount.toLong() * denom
            val withdrawnAmount = withdrawnCount.toLong() * denom
            val netAmount = depositedAmount - withdrawnAmount
            val closingAmount = closingCount.toLong() * denom

            ReportDenominationRow(
                key = key,
                openingCount = openingCount,
                openingAmount = openingAmount,
                depositedCount = depositedCount,
                depositedAmount = depositedAmount,
                withdrawnCount = withdrawnCount,
                withdrawnAmount = withdrawnAmount,
                netAmount = netAmount,
                closingCount = closingCount,
                closingAmount = closingAmount
            )
        }

        val totals = ReportTotals(
            openingCount = rows.sumOf { it.openingCount },
            openingAmount = rows.sumOf { it.openingAmount },
            depositedCount = rows.sumOf { it.depositedCount },
            depositedAmount = rows.sumOf { it.depositedAmount },
            withdrawnCount = rows.sumOf { it.withdrawnCount },
            withdrawnAmount = rows.sumOf { it.withdrawnAmount },
            netAmount = rows.sumOf { it.netAmount },
            closingCount = rows.sumOf { it.closingCount },
            closingAmount = rows.sumOf { it.closingAmount }
        )

        val prevTotals = AccountingEngine.computePeriodTotals(active, prevStart, prevEnd)
        val comparison = PeriodComparison(
            prevStartDate = prevStart,
            prevEndDate = prevEnd,
            prevDepositAmount = prevTotals.depositAmount,
            prevWithdrawalAmount = prevTotals.withdrawalAmount,
            prevNetAmount = prevTotals.netChange,
            depositDelta = totals.depositedAmount - prevTotals.depositAmount,
            withdrawalDelta = totals.withdrawnAmount - prevTotals.withdrawalAmount,
            netDelta = totals.netAmount - prevTotals.netChange
        )

        val (bucketType, buckets) = buildChartBuckets(
            reportType = reportType,
            startDate = startDate,
            endDate = endDate,
            rows = rows,
            periodTx = periodTx
        )

        val mostDeposited = rows
            .filter { it.depositedAmount > 0L }
            .maxWithOrNull(compareBy<ReportDenominationRow>({ it.depositedAmount }, { it.depositedCount }, { it.key.denomination }))

        val mostWithdrawn = rows
            .filter { it.withdrawnAmount > 0L }
            .maxWithOrNull(compareBy<ReportDenominationRow>({ it.withdrawnAmount }, { it.withdrawnCount }, { it.key.denomination }))

        return FinancialReport(
            reportType = reportType,
            startDate = startDate,
            endDate = endDate,
            hasTransactionsInPeriod = periodTx.isNotEmpty(),
            rows = rows,
            totals = totals,
            comparison = comparison,
            chartBucketType = bucketType,
            chartBuckets = buckets,
            mostDeposited = mostDeposited,
            mostWithdrawn = mostWithdrawn
        )
    }

    fun resolvePeriodBounds(
        reportType: ReportType,
        referenceDate: LocalDate,
        customStart: LocalDate,
        customEnd: LocalDate
    ): Pair<LocalDate, LocalDate> {
        return when (reportType) {
            ReportType.DAILY -> referenceDate to referenceDate
            ReportType.MONTHLY -> {
                val ym = YearMonth.from(referenceDate)
                ym.atDay(1) to ym.atEndOfMonth()
            }
            ReportType.YEARLY -> {
                LocalDate.of(referenceDate.year, 1, 1) to LocalDate.of(referenceDate.year, 12, 31)
            }
            ReportType.CUSTOM -> {
                if (customStart.isAfter(customEnd)) customEnd to customStart else customStart to customEnd
            }
        }
    }

    fun resolvePreviousPeriodBounds(
        reportType: ReportType,
        startDate: LocalDate,
        endDate: LocalDate
    ): Pair<LocalDate, LocalDate> {
        return when (reportType) {
            ReportType.DAILY -> {
                val prev = startDate.minusDays(1)
                prev to prev
            }
            ReportType.MONTHLY -> {
                val prevYm = YearMonth.from(startDate).minusMonths(1)
                prevYm.atDay(1) to prevYm.atEndOfMonth()
            }
            ReportType.YEARLY -> {
                val prevYear = startDate.year - 1
                LocalDate.of(prevYear, 1, 1) to LocalDate.of(prevYear, 12, 31)
            }
            ReportType.CUSTOM -> {
                val days = ChronoUnit.DAYS.between(startDate, endDate) + 1L
                startDate.minusDays(days) to startDate.minusDays(1)
            }
        }
    }

    private fun buildChartBuckets(
        reportType: ReportType,
        startDate: LocalDate,
        endDate: LocalDate,
        rows: List<ReportDenominationRow>,
        periodTx: List<CashTransaction>
    ): Pair<ChartBucketType, List<ReportChartBucket>> {
        return when (reportType) {
            ReportType.DAILY -> {
                val buckets = rows.map { row ->
                    val suffix = if (row.key.kind == MoneyKind.COIN) "c" else ""
                    ReportChartBucket(
                        key = "৳${row.key.denomination}$suffix",
                        moneyKey = row.key,
                        depositAmount = row.depositedAmount,
                        withdrawalAmount = row.withdrawnAmount
                    )
                }
                ChartBucketType.DENOMINATION to buckets
            }
            ReportType.MONTHLY -> {
                val ym = YearMonth.from(startDate)
                val byDay = periodTx.groupBy { it.date }
                val buckets = (1..ym.lengthOfMonth()).map { day ->
                    val d = ym.atDay(day)
                    val dayTx = byDay[d].orEmpty()
                    ReportChartBucket(
                        key = day.toString(),
                        dayOfMonth = day,
                        date = d,
                        depositAmount = dayTx.filter { it.type == TransactionType.DEPOSIT }.sumOf { it.totalAmount },
                        withdrawalAmount = dayTx.filter { it.type == TransactionType.WITHDRAWAL }.sumOf { it.totalAmount }
                    )
                }
                ChartBucketType.DAY to buckets
            }
            ReportType.YEARLY -> {
                val byMonth = periodTx.groupBy { YearMonth.from(it.date) }
                val buckets = (1..12).map { month ->
                    val ym = YearMonth.of(startDate.year, month)
                    val mTx = byMonth[ym].orEmpty()
                    ReportChartBucket(
                        key = month.toString(),
                        monthOfYear = month,
                        depositAmount = mTx.filter { it.type == TransactionType.DEPOSIT }.sumOf { it.totalAmount },
                        withdrawalAmount = mTx.filter { it.type == TransactionType.WITHDRAWAL }.sumOf { it.totalAmount }
                    )
                }
                ChartBucketType.MONTH to buckets
            }
            ReportType.CUSTOM -> {
                val daySpan = ChronoUnit.DAYS.between(startDate, endDate) + 1L
                if (daySpan <= 62L) {
                    val byDay = periodTx.groupBy { it.date }
                    val buckets = generateSequence(startDate) { d ->
                        val next = d.plusDays(1)
                        if (next.isAfter(endDate)) null else next
                    }.map { d ->
                        val dayTx = byDay[d].orEmpty()
                        ReportChartBucket(
                            key = "%02d-%02d".format(d.dayOfMonth, d.monthValue),
                            dayOfMonth = d.dayOfMonth,
                            date = d,
                            depositAmount = dayTx.filter { it.type == TransactionType.DEPOSIT }.sumOf { it.totalAmount },
                            withdrawalAmount = dayTx.filter { it.type == TransactionType.WITHDRAWAL }.sumOf { it.totalAmount }
                        )
                    }.toList()
                    ChartBucketType.DAY to buckets
                } else {
                    val startYm = YearMonth.from(startDate)
                    val endYm = YearMonth.from(endDate)
                    val byMonth = periodTx.groupBy { YearMonth.from(it.date) }
                    val buckets = generateSequence(startYm) { ym ->
                        val next = ym.plusMonths(1)
                        if (next.isAfter(endYm)) null else next
                    }.map { ym ->
                        val mTx = byMonth[ym].orEmpty()
                        ReportChartBucket(
                            key = "%02d/%02d".format(ym.monthValue, ym.year % 100),
                            monthOfYear = ym.monthValue,
                            date = ym.atDay(1),
                            depositAmount = mTx.filter { it.type == TransactionType.DEPOSIT }.sumOf { it.totalAmount },
                            withdrawalAmount = mTx.filter { it.type == TransactionType.WITHDRAWAL }.sumOf { it.totalAmount }
                        )
                    }.toList()
                    ChartBucketType.MONTH to buckets
                }
            }
        }
    }
}
