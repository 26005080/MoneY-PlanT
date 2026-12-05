package com.arafat.moneyplant.ui

import android.content.res.Resources
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arafat.moneyplant.data.local.SettingsDataStore
import com.arafat.moneyplant.data.local.SyncMetadata
import com.arafat.moneyplant.data.repository.MoneyPlantRepository
import com.arafat.moneyplant.data.repository.PendingMergePrompt
import com.arafat.moneyplant.data.repository.SaveResult
import com.arafat.moneyplant.domain.AccountingEngine
import com.arafat.moneyplant.domain.AppSettings
import com.arafat.moneyplant.domain.CashTransaction
import com.arafat.moneyplant.domain.CashTransactionItem
import com.arafat.moneyplant.domain.DenominationSpec
import com.arafat.moneyplant.domain.Denominations
import com.arafat.moneyplant.domain.FirstSignInChoice
import com.arafat.moneyplant.domain.MoneyFormatter
import com.arafat.moneyplant.domain.MoneyKey
import com.arafat.moneyplant.domain.MoneyKind
import com.arafat.moneyplant.domain.PeriodTotals
import com.arafat.moneyplant.domain.PlantStage
import com.arafat.moneyplant.domain.ReminderFrequency
import com.arafat.moneyplant.domain.StockConflict
import com.arafat.moneyplant.domain.StockSummary
import com.arafat.moneyplant.domain.SyncState
import com.arafat.moneyplant.domain.ThemeMode
import com.arafat.moneyplant.domain.TransactionType
import com.example.R
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

data class DashboardUiState(
    val totalSavings: Long = 0L,
    val totalPieces: Int = 0,
    val stockSummary: StockSummary = StockSummary(emptyList(), 0, 0L),
    val todayTotals: PeriodTotals = PeriodTotals(0L, 0, 0L, 0),
    val monthTotals: PeriodTotals = PeriodTotals(0L, 0, 0L, 0),
    val plantStage: PlantStage = PlantStage.SEED,
    val goalAmount: Long = 0L,
    val goalPercentage: Int = 0,
    val remainingToGoal: Long = 0L,
    val hasAnyTransactions: Boolean = false,
    val enabledSpecs: List<DenominationSpec> = Denominations.defaultNotes
)

class MoneyPlantViewModel(
    private val repository: MoneyPlantRepository,
    val currentAuthUid: String?
) : ViewModel() {

    val transactions: StateFlow<List<CashTransaction>> = repository.observeTransactions(currentAuthUid)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = AppSettings()
        )

    val syncMetadata: StateFlow<SyncMetadata> = repository.syncMetadataFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = SyncMetadata()
        )

    val pendingCount: StateFlow<Int> = repository.observePendingCount(currentAuthUid)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = 0
        )

    val isSyncing: StateFlow<Boolean> = repository.isSyncing
    val pendingMergePrompt: StateFlow<PendingMergePrompt?> = repository.pendingMergePrompt

    val dashboardState: StateFlow<DashboardUiState> = combine(transactions, settings) { txList, appSettings ->
        val specs = Denominations.enabledSpecs(
            oneTakaNoteEnabled = appSettings.oneTakaNoteEnabled,
            coinsEnabled = appSettings.coinsEnabled
        )
        val stock = AccountingEngine.computeCurrentStock(txList, specs)
        val today = LocalDate.now()
        val ym = YearMonth.from(today)
        val todayTotals = AccountingEngine.computePeriodTotals(txList, today, today)
        val monthTotals = AccountingEngine.computePeriodTotals(txList, ym.atDay(1), ym.atEndOfMonth())
        val goal = appSettings.savingsGoalAmount
        val remaining = if (goal > 0L) (goal - stock.totalAmount).coerceAtLeast(0L) else 0L

        DashboardUiState(
            totalSavings = stock.totalAmount,
            totalPieces = stock.totalCount,
            stockSummary = stock,
            todayTotals = todayTotals,
            monthTotals = monthTotals,
            plantStage = AccountingEngine.computePlantStage(stock.totalAmount, goal),
            goalAmount = goal,
            goalPercentage = AccountingEngine.computeGoalPercentage(stock.totalAmount, goal),
            remainingToGoal = remaining,
            hasAnyTransactions = txList.isNotEmpty(),
            enabledSpecs = specs
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DashboardUiState()
    )

    init {
        if (currentAuthUid != null && repository.isFirebaseConfigured()) {
            viewModelScope.launch {
                repository.onUserSignedIn(currentAuthUid)
            }
        }
    }

    suspend fun saveTransaction(
        editingTransaction: CashTransaction?,
        type: TransactionType,
        date: LocalDate,
        counts: Map<MoneyKey, Int>,
        reason: String?,
        note: String?
    ): SaveResult {
        val now = System.currentTimeMillis()
        val txId = editingTransaction?.id ?: UUID.randomUUID().toString()
        val existingItemsByKey = editingTransaction?.items?.associateBy { it.key }.orEmpty()

        val items = counts.entries
            .filter { it.value > 0 }
            .sortedBy { Denominations.sortOrder(it.key) }
            .map { (key, count) ->
                CashTransactionItem(
                    id = existingItemsByKey[key]?.id ?: UUID.randomUUID().toString(),
                    transactionId = txId,
                    kind = key.kind,
                    denomination = key.denomination,
                    count = count
                )
            }

        val candidate = CashTransaction(
            id = txId,
            ownerUid = currentAuthUid,
            type = type,
            date = date,
            reason = reason?.trim()?.takeIf { it.isNotEmpty() },
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            createdAt = editingTransaction?.createdAt ?: now,
            updatedAt = now,
            deletedAt = null,
            syncState = SyncState.PENDING,
            items = items
        )
        return repository.saveTransaction(currentAuthUid, candidate)
    }

    suspend fun deleteTransaction(transactionId: String): SaveResult {
        return repository.deleteTransaction(currentAuthUid, transactionId)
    }

    fun formatConflictMessage(res: Resources, conflict: StockConflict, isDelete: Boolean = false): String {
        val denomRes = if (conflict.key.kind == MoneyKind.NOTE) {
            R.string.denomination_note_format
        } else {
            R.string.denomination_coin_format
        }
        val denomName = res.getString(denomRes, conflict.key.denomination)
        val dateStr = MoneyFormatter.formatDate(conflict.date)
        val msgRes = if (isDelete) R.string.err_delete_negative_stock_format else R.string.err_negative_stock_format
        return res.getString(msgRes, denomName, dateStr, conflict.availableCount, conflict.requestedCount)
    }

    fun setLanguage(language: String) {
        viewModelScope.launch {
            repository.updateSettings(currentAuthUid) { it.copy(language = language) }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.updateSettings(currentAuthUid) { it.copy(themeMode = mode) }
        }
    }

    fun setOneTakaNoteEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings(currentAuthUid) { it.copy(oneTakaNoteEnabled = enabled) }
        }
    }

    fun setCoinsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings(currentAuthUid) { it.copy(coinsEnabled = enabled) }
        }
    }

    fun setSavingsGoal(amount: Long) {
        viewModelScope.launch {
            repository.updateSettings(currentAuthUid) { it.copy(savingsGoalAmount = amount.coerceAtLeast(0L)) }
        }
    }

    fun setReminder(frequency: ReminderFrequency, hour: Int, minute: Int) {
        viewModelScope.launch {
            repository.updateSettings(currentAuthUid) {
                it.copy(
                    reminderEnabled = frequency != ReminderFrequency.OFF,
                    reminderFrequency = frequency,
                    reminderHour = hour.coerceIn(0, 23),
                    reminderMinute = minute.coerceIn(0, 59)
                )
            }
        }
    }

    fun setAppLockPin(pin: String) {
        viewModelScope.launch {
            val hash = SettingsDataStore.hashPin(pin)
            repository.updateSettings(currentAuthUid) {
                it.copy(appLockEnabled = true, pinHash = hash)
            }
        }
    }

    fun disableAppLock() {
        viewModelScope.launch {
            repository.updateSettings(currentAuthUid) {
                it.copy(appLockEnabled = false)
            }
        }
    }

    fun syncNow() {
        val uid = currentAuthUid ?: return
        viewModelScope.launch {
            repository.syncNow(uid)
        }
    }

    fun resolveMerge(choice: FirstSignInChoice) {
        viewModelScope.launch {
            repository.resolveFirstSignInMerge(choice)
        }
    }

    suspend fun deleteCloudData(): Result<Unit> {
        val uid = currentAuthUid ?: return Result.failure(IllegalStateException("Not signed in"))
        return repository.deleteCloudData(uid)
    }

    suspend fun handleSignOut(keepLocalCopy: Boolean) {
        repository.handleSignOut(currentAuthUid, keepLocalCopy)
    }

    suspend fun exportBackupJson(): String = repository.exportBackupJson(currentAuthUid)

    suspend fun previewRestoreCount(json: String): Result<Int> = repository.previewRestoreCount(json, currentAuthUid)

    suspend fun restoreBackupJson(json: String): Result<Unit> = repository.restoreBackupJson(json, currentAuthUid)

    fun isFirebaseConfigured(): Boolean = repository.isFirebaseConfigured()
}
