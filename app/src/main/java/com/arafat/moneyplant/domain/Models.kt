package com.arafat.moneyplant.domain

import java.time.LocalDate

enum class TransactionType {
    DEPOSIT,
    WITHDRAWAL
}

enum class MoneyKind {
    NOTE,
    COIN
}

enum class SyncState {
    PENDING,
    SYNCED,
    ERROR
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class ReminderFrequency {
    OFF,
    DAILY,
    WEEKLY
}

enum class ReportType {
    DAILY,
    MONTHLY,
    YEARLY,
    CUSTOM
}

data class MoneyKey(
    val kind: MoneyKind,
    val denomination: Int
)

data class DenominationSpec(
    val kind: MoneyKind,
    val denomination: Int,
    val isDefault: Boolean
) {
    val key: MoneyKey get() = MoneyKey(kind, denomination)
}

object Denominations {
    val defaultNotes: List<DenominationSpec> = listOf(
        1000, 500, 200, 100, 50, 20, 10, 5, 2
    ).map { DenominationSpec(MoneyKind.NOTE, it, isDefault = true) }

    val oneTakaNote = DenominationSpec(MoneyKind.NOTE, 1, isDefault = false)

    val optionalCoins: List<DenominationSpec> = listOf(5, 2, 1).map {
        DenominationSpec(MoneyKind.COIN, it, isDefault = false)
    }

    val allSpecs: List<DenominationSpec> = defaultNotes + oneTakaNote + optionalCoins

    fun enabledSpecs(oneTakaNoteEnabled: Boolean, coinsEnabled: Boolean): List<DenominationSpec> {
        val list = mutableListOf<DenominationSpec>()
        list.addAll(defaultNotes)
        if (oneTakaNoteEnabled) {
            list.add(oneTakaNote)
        }
        if (coinsEnabled) {
            list.addAll(optionalCoins)
        }
        return list
    }

    fun sortOrder(key: MoneyKey): Int {
        val kindWeight = if (key.kind == MoneyKind.NOTE) 0 else 100_000
        return kindWeight - key.denomination
    }
}

data class CashTransactionItem(
    val id: String,
    val transactionId: String,
    val kind: MoneyKind,
    val denomination: Int,
    val count: Int
) {
    val key: MoneyKey get() = MoneyKey(kind, denomination)
    val amount: Long get() = denomination.toLong() * count.toLong()
}

data class CashTransaction(
    val id: String,
    val ownerUid: String?,
    val type: TransactionType,
    val date: LocalDate,
    val reason: String?,
    val note: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val syncState: SyncState = SyncState.PENDING,
    val items: List<CashTransactionItem>
) {
    val totalAmount: Long
        get() = items.sumOf { it.amount }

    val totalCount: Int
        get() = items.sumOf { it.count }
}

data class AppSettings(
    val language: String = "bn",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val oneTakaNoteEnabled: Boolean = false,
    val coinsEnabled: Boolean = false,
    val savingsGoalAmount: Long = 0L,
    val reminderEnabled: Boolean = false,
    val reminderFrequency: ReminderFrequency = ReminderFrequency.OFF,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
    val appLockEnabled: Boolean = false,
    val pinHash: String? = null,
    val settingsUpdatedAt: Long = 1L
)

data class StockRow(
    val key: MoneyKey,
    val count: Int,
    val amount: Long
)

data class StockSummary(
    val rows: List<StockRow>,
    val totalCount: Int,
    val totalAmount: Long
)

data class PeriodTotals(
    val depositAmount: Long,
    val depositCount: Int,
    val withdrawalAmount: Long,
    val withdrawalCount: Int
) {
    val netChange: Long get() = depositAmount - withdrawalAmount
}

data class StockConflict(
    val key: MoneyKey,
    val date: LocalDate,
    val availableCount: Int,
    val requestedCount: Int,
    val transactionId: String
)

sealed interface ValidationResult {
    data object Valid : ValidationResult
    data class Invalid(val conflict: StockConflict) : ValidationResult
}

enum class PlantStage {
    SEED,
    SPROUT,
    SMALL_PLANT,
    TREE,
    FRUIT_TREE
}
