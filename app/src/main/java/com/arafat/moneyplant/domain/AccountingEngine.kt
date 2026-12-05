package com.arafat.moneyplant.domain

import java.time.LocalDate

object AccountingEngine {

    private val chronologicalComparator = compareBy<CashTransaction>(
        { it.date },
        { it.createdAt },
        { it.id }
    )

    fun activeTransactions(transactions: List<CashTransaction>): List<CashTransaction> =
        transactions.filter { it.deletedAt == null }

    /**
     * Simulates the complete chronological stock per denomination (MoneyKey: NOTE vs COIN kept strictly separate).
     * Returns Invalid with the first date/denomination where stock would go negative.
     */
    fun validateHistory(transactions: List<CashTransaction>): ValidationResult {
        val sorted = activeTransactions(transactions).sortedWith(chronologicalComparator)
        val stock = mutableMapOf<MoneyKey, Int>()

        for (tx in sorted) {
            for (item in tx.items) {
                if (item.count <= 0) continue
                val key = item.key
                val current = stock[key] ?: 0
                if (tx.type == TransactionType.DEPOSIT) {
                    stock[key] = current + item.count
                } else {
                    val next = current - item.count
                    if (next < 0) {
                        return ValidationResult.Invalid(
                            StockConflict(
                                key = key,
                                date = tx.date,
                                availableCount = current,
                                requestedCount = item.count,
                                transactionId = tx.id
                            )
                        )
                    }
                    stock[key] = next
                }
            }
        }
        return ValidationResult.Valid
    }

    /**
     * Collects all chronological conflicts (used after multi-device sync merges to flag transactions needing review
     * without discarding synced data).
     */
    fun findAllStockConflicts(transactions: List<CashTransaction>): List<StockConflict> {
        val sorted = activeTransactions(transactions).sortedWith(chronologicalComparator)
        val stock = mutableMapOf<MoneyKey, Int>()
        val conflicts = mutableListOf<StockConflict>()

        for (tx in sorted) {
            for (item in tx.items) {
                if (item.count <= 0) continue
                val key = item.key
                val current = stock[key] ?: 0
                if (tx.type == TransactionType.DEPOSIT) {
                    stock[key] = current + item.count
                } else {
                    val next = current - item.count
                    if (next < 0) {
                        conflicts.add(
                            StockConflict(
                                key = key,
                                date = tx.date,
                                availableCount = current,
                                requestedCount = item.count,
                                transactionId = tx.id
                            )
                        )
                        stock[key] = 0
                    } else {
                        stock[key] = next
                    }
                }
            }
        }
        return conflicts
    }

    fun validateSave(
        existingTransactions: List<CashTransaction>,
        candidate: CashTransaction
    ): ValidationResult {
        val updated = existingTransactions
            .filterNot { it.id == candidate.id } + candidate
        return validateHistory(updated)
    }

    fun validateDelete(
        existingTransactions: List<CashTransaction>,
        transactionIdToDelete: String
    ): ValidationResult {
        val remaining = existingTransactions.filterNot { it.id == transactionIdToDelete }
        return validateHistory(remaining)
    }

    fun computeStockMap(
        transactions: List<CashTransaction>,
        upToDateExclusive: LocalDate? = null,
        upToDateInclusive: LocalDate? = null
    ): Map<MoneyKey, Int> {
        val stock = mutableMapOf<MoneyKey, Int>()
        for (tx in activeTransactions(transactions)) {
            if (upToDateExclusive != null && !tx.date.isBefore(upToDateExclusive)) continue
            if (upToDateInclusive != null && tx.date.isAfter(upToDateInclusive)) continue
            for (item in tx.items) {
                if (item.count <= 0) continue
                val delta = if (tx.type == TransactionType.DEPOSIT) item.count else -item.count
                stock[item.key] = (stock[item.key] ?: 0) + delta
            }
        }
        return stock
    }

    fun computeCurrentStock(
        transactions: List<CashTransaction>,
        enabledSpecs: List<DenominationSpec>
    ): StockSummary {
        val stockMap = computeStockMap(transactions)
        val keys = linkedSetOf<MoneyKey>()
        enabledSpecs.forEach { keys.add(it.key) }
        stockMap.filterValues { it != 0 }.keys
            .sortedBy { Denominations.sortOrder(it) }
            .forEach { keys.add(it) }

        val rows = keys.sortedBy { Denominations.sortOrder(it) }.map { key ->
            val count = stockMap[key] ?: 0
            StockRow(
                key = key,
                count = count,
                amount = count.toLong() * key.denomination.toLong()
            )
        }
        return StockSummary(
            rows = rows,
            totalCount = rows.sumOf { it.count },
            totalAmount = rows.sumOf { it.amount }
        )
    }

    fun computePeriodTotals(
        transactions: List<CashTransaction>,
        startDate: LocalDate,
        endDate: LocalDate
    ): PeriodTotals {
        var depositAmount = 0L
        var depositCount = 0
        var withdrawalAmount = 0L
        var withdrawalCount = 0

        for (tx in activeTransactions(transactions)) {
            if (tx.date.isBefore(startDate) || tx.date.isAfter(endDate)) continue
            if (tx.type == TransactionType.DEPOSIT) {
                depositAmount += tx.totalAmount
                depositCount += tx.totalCount
            } else {
                withdrawalAmount += tx.totalAmount
                withdrawalCount += tx.totalCount
            }
        }
        return PeriodTotals(
            depositAmount = depositAmount,
            depositCount = depositCount,
            withdrawalAmount = withdrawalAmount,
            withdrawalCount = withdrawalCount
        )
    }

    fun computePlantStage(currentAmount: Long, goalAmount: Long): PlantStage {
        if (currentAmount <= 0L) return PlantStage.SEED
        if (goalAmount > 0L) {
            val ratioTimes100 = (currentAmount * 100L) / goalAmount
            return when {
                ratioTimes100 >= 100L -> PlantStage.FRUIT_TREE
                ratioTimes100 >= 60L -> PlantStage.TREE
                ratioTimes100 >= 25L -> PlantStage.SMALL_PLANT
                else -> PlantStage.SPROUT
            }
        }
        return when {
            currentAmount >= 100_000L -> PlantStage.FRUIT_TREE
            currentAmount >= 25_000L -> PlantStage.TREE
            currentAmount >= 5_000L -> PlantStage.SMALL_PLANT
            else -> PlantStage.SPROUT
        }
    }

    fun computeGoalPercentage(currentAmount: Long, goalAmount: Long): Int {
        if (goalAmount <= 0L || currentAmount <= 0L) return 0
        val pct = ((currentAmount * 100L) / goalAmount).toInt()
        return pct.coerceIn(0, 100)
    }
}
