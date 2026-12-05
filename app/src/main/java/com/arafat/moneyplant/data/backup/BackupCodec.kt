package com.arafat.moneyplant.data.backup

import com.arafat.moneyplant.domain.AccountingEngine
import com.arafat.moneyplant.domain.AppSettings
import com.arafat.moneyplant.domain.CashTransaction
import com.arafat.moneyplant.domain.CashTransactionItem
import com.arafat.moneyplant.domain.MoneyKind
import com.arafat.moneyplant.domain.ReminderFrequency
import com.arafat.moneyplant.domain.SyncState
import com.arafat.moneyplant.domain.ThemeMode
import com.arafat.moneyplant.domain.TransactionType
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.time.LocalDate

@JsonClass(generateAdapter = true)
data class BackupPayloadJson(
    val schemaVersion: Int,
    val exportedAt: Long,
    val settings: BackupSettingsJson,
    val transactions: List<BackupTransactionJson>
)

@JsonClass(generateAdapter = true)
data class BackupSettingsJson(
    val language: String,
    val themeMode: String,
    val oneTakaNoteEnabled: Boolean,
    val coinsEnabled: Boolean,
    val savingsGoalAmount: Long,
    val reminderEnabled: Boolean,
    val reminderFrequency: String,
    val reminderHour: Int,
    val reminderMinute: Int,
    val appLockEnabled: Boolean
)

@JsonClass(generateAdapter = true)
data class BackupTransactionJson(
    val id: String,
    val type: String,
    val date: String,
    val reason: String? = null,
    val note: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val items: List<BackupItemJson>
)

@JsonClass(generateAdapter = true)
data class BackupItemJson(
    val id: String,
    val kind: String,
    val denomination: Int,
    val count: Int
)

data class RestoredBackup(
    val settings: AppSettings,
    val transactions: List<CashTransaction>
)

object BackupCodec {
    const val CURRENT_SCHEMA_VERSION = 1

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val adapter = moshi.adapter(BackupPayloadJson::class.java).indent("  ")

    fun exportToJson(
        transactions: List<CashTransaction>,
        settings: AppSettings,
        exportedAt: Long = System.currentTimeMillis()
    ): String {
        val active = AccountingEngine.activeTransactions(transactions)
        val payload = BackupPayloadJson(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            exportedAt = exportedAt,
            settings = BackupSettingsJson(
                language = settings.language,
                themeMode = settings.themeMode.name,
                oneTakaNoteEnabled = settings.oneTakaNoteEnabled,
                coinsEnabled = settings.coinsEnabled,
                savingsGoalAmount = settings.savingsGoalAmount,
                reminderEnabled = settings.reminderEnabled,
                reminderFrequency = settings.reminderFrequency.name,
                reminderHour = settings.reminderHour,
                reminderMinute = settings.reminderMinute,
                appLockEnabled = settings.appLockEnabled
            ),
            transactions = active.map { tx ->
                BackupTransactionJson(
                    id = tx.id,
                    type = tx.type.name,
                    date = tx.date.toString(),
                    reason = tx.reason,
                    note = tx.note,
                    createdAt = tx.createdAt,
                    updatedAt = tx.updatedAt,
                    items = tx.items.filter { it.count > 0 }.map { item ->
                        BackupItemJson(
                            id = item.id,
                            kind = item.kind.name,
                            denomination = item.denomination,
                            count = item.count
                        )
                    }
                )
            }
        )
        return adapter.toJson(payload)
    }

    fun parseAndValidate(
        json: String,
        targetOwnerUid: String?,
        existingPinHash: String? = null
    ): Result<RestoredBackup> {
        return try {
            val payload = adapter.fromJson(json)
                ?: return Result.failure(IllegalArgumentException("Empty backup JSON"))

            if (payload.schemaVersion != CURRENT_SCHEMA_VERSION) {
                return Result.failure(IllegalArgumentException("Unsupported schema version: ${payload.schemaVersion}"))
            }

            val language = when (payload.settings.language) {
                "bn", "en" -> payload.settings.language
                else -> return Result.failure(IllegalArgumentException("Invalid language: ${payload.settings.language}"))
            }
            val themeMode = enumValues<ThemeMode>().firstOrNull { it.name == payload.settings.themeMode }
                ?: return Result.failure(IllegalArgumentException("Invalid themeMode"))
            val reminderFreq = enumValues<ReminderFrequency>().firstOrNull { it.name == payload.settings.reminderFrequency }
                ?: return Result.failure(IllegalArgumentException("Invalid reminderFrequency"))

            if (payload.settings.savingsGoalAmount < 0L) {
                return Result.failure(IllegalArgumentException("Invalid negative savings goal"))
            }
            if (payload.settings.reminderHour !in 0..23 || payload.settings.reminderMinute !in 0..59) {
                return Result.failure(IllegalArgumentException("Invalid reminder time"))
            }

            val seenIds = mutableSetOf<String>()
            val restoredTransactions = payload.transactions.map { txJson ->
                require(txJson.id.isNotBlank()) { "Transaction id is blank" }
                require(seenIds.add(txJson.id)) { "Duplicate transaction id: ${txJson.id}" }
                val type = enumValues<TransactionType>().firstOrNull { it.name == txJson.type }
                    ?: throw IllegalArgumentException("Invalid transaction type: ${txJson.type}")
                val date = LocalDate.parse(txJson.date)
                require(txJson.items.isNotEmpty()) { "Transaction ${txJson.id} has no items" }

                val items = txJson.items.map { itemJson ->
                    require(itemJson.id.isNotBlank()) { "Item id is blank" }
                    val kind = enumValues<MoneyKind>().firstOrNull { it.name == itemJson.kind }
                        ?: throw IllegalArgumentException("Invalid item kind: ${itemJson.kind}")
                    require(itemJson.denomination > 0) { "Invalid denomination: ${itemJson.denomination}" }
                    require(itemJson.count > 0) { "Invalid item count: ${itemJson.count}" }
                    CashTransactionItem(
                        id = itemJson.id,
                        transactionId = txJson.id,
                        kind = kind,
                        denomination = itemJson.denomination,
                        count = itemJson.count
                    )
                }

                CashTransaction(
                    id = txJson.id,
                    ownerUid = targetOwnerUid,
                    type = type,
                    date = date,
                    reason = txJson.reason?.takeIf { it.isNotBlank() },
                    note = txJson.note?.takeIf { it.isNotBlank() },
                    createdAt = txJson.createdAt,
                    updatedAt = txJson.updatedAt,
                    deletedAt = null,
                    syncState = if (targetOwnerUid != null) SyncState.PENDING else SyncState.PENDING,
                    items = items
                )
            }

            // Never lock user out if restored backup has appLockEnabled without a local PIN hash
            val safeAppLock = payload.settings.appLockEnabled && !existingPinHash.isNullOrBlank()
            val settings = AppSettings(
                language = language,
                themeMode = themeMode,
                oneTakaNoteEnabled = payload.settings.oneTakaNoteEnabled,
                coinsEnabled = payload.settings.coinsEnabled,
                savingsGoalAmount = payload.settings.savingsGoalAmount,
                reminderEnabled = payload.settings.reminderEnabled,
                reminderFrequency = reminderFreq,
                reminderHour = payload.settings.reminderHour,
                reminderMinute = payload.settings.reminderMinute,
                appLockEnabled = safeAppLock,
                pinHash = existingPinHash,
                settingsUpdatedAt = System.currentTimeMillis()
            )

            Result.success(RestoredBackup(settings = settings, transactions = restoredTransactions))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
