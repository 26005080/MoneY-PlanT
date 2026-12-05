package com.arafat.moneyplant

import com.arafat.moneyplant.data.backup.BackupCodec
import com.arafat.moneyplant.domain.AccountingEngine
import com.arafat.moneyplant.domain.AppSettings
import com.arafat.moneyplant.domain.CashTransaction
import com.arafat.moneyplant.domain.CashTransactionItem
import com.arafat.moneyplant.domain.Denominations
import com.arafat.moneyplant.domain.FirstSignInChoice
import com.arafat.moneyplant.domain.MoneyFormatter
import com.arafat.moneyplant.domain.MoneyKey
import com.arafat.moneyplant.domain.MoneyKind
import com.arafat.moneyplant.domain.ReminderFrequency
import com.arafat.moneyplant.domain.ReportEngine
import com.arafat.moneyplant.domain.ReportType
import com.arafat.moneyplant.domain.SyncMergeEngine
import com.arafat.moneyplant.domain.SyncState
import com.arafat.moneyplant.domain.ThemeMode
import com.arafat.moneyplant.domain.TransactionType
import com.arafat.moneyplant.domain.ValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AccountingAndSyncTest {

    private fun tx(
        id: String,
        type: TransactionType,
        date: LocalDate,
        items: List<Pair<MoneyKey, Int>>,
        ownerUid: String? = null,
        createdAt: Long = 1_000L,
        updatedAt: Long = createdAt,
        deletedAt: Long? = null,
        syncState: SyncState = SyncState.PENDING
    ): CashTransaction {
        return CashTransaction(
            id = id,
            ownerUid = ownerUid,
            type = type,
            date = date,
            reason = null,
            note = null,
            createdAt = createdAt,
            updatedAt = updatedAt,
            deletedAt = deletedAt,
            syncState = syncState,
            items = items.mapIndexed { idx, (key, count) ->
                CashTransactionItem(
                    id = "$id-item-$idx",
                    transactionId = id,
                    kind = key.kind,
                    denomination = key.denomination,
                    count = count
                )
            }
        )
    }

    private fun note(denom: Int) = MoneyKey(MoneyKind.NOTE, denom)
    private fun coin(denom: Int) = MoneyKey(MoneyKind.COIN, denom)

    @Test
    fun `depositing 1000x2 plus 500x3 plus 100x4 computes 3900 taka and 9 notes`() {
        val deposit = tx(
            id = "d1",
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 4, 1),
            items = listOf(
                note(1000) to 2,
                note(500) to 3,
                note(100) to 4
            )
        )

        assertEquals(3_900L, deposit.totalAmount)
        assertEquals(9, deposit.totalCount)

        val stock = AccountingEngine.computeCurrentStock(listOf(deposit), Denominations.defaultNotes)
        assertEquals(3_900L, stock.totalAmount)
        assertEquals(9, stock.totalCount)
        assertEquals(2, stock.rows.first { it.key == note(1000) }.count)
        assertEquals(3, stock.rows.first { it.key == note(500) }.count)
        assertEquals(4, stock.rows.first { it.key == note(100) }.count)
    }

    @Test
    fun `withdrawing 500x1 plus 100x2 leaves 3200 taka and exact denomination stock`() {
        val d1 = tx(
            id = "d1",
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 4, 1),
            items = listOf(note(1000) to 2, note(500) to 3, note(100) to 4)
        )
        val w1 = tx(
            id = "w1",
            type = TransactionType.WITHDRAWAL,
            date = LocalDate.of(2026, 4, 2),
            items = listOf(note(500) to 1, note(100) to 2)
        )

        assertEquals(700L, w1.totalAmount)
        assertEquals(ValidationResult.Valid, AccountingEngine.validateSave(listOf(d1), w1))

        val stock = AccountingEngine.computeCurrentStock(listOf(d1, w1), Denominations.defaultNotes)
        assertEquals(3_200L, stock.totalAmount)
        assertEquals(2, stock.rows.first { it.key == note(1000) }.count)
        assertEquals(2, stock.rows.first { it.key == note(500) }.count)
        assertEquals(2, stock.rows.first { it.key == note(100) }.count)
    }

    @Test
    fun `withdrawing 500x3 when only 2 exist is blocked with conflict details`() {
        val d1 = tx(
            id = "d1",
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 4, 1),
            items = listOf(note(1000) to 2, note(500) to 2, note(100) to 2)
        )
        val invalidDate = LocalDate.of(2026, 4, 5)
        val wTooMuch = tx(
            id = "w2",
            type = TransactionType.WITHDRAWAL,
            date = invalidDate,
            items = listOf(note(500) to 3)
        )

        val result = AccountingEngine.validateSave(listOf(d1), wTooMuch)
        assertTrue(result is ValidationResult.Invalid)
        val conflict = (result as ValidationResult.Invalid).conflict
        assertEquals(note(500), conflict.key)
        assertEquals(2, conflict.availableCount)
        assertEquals(3, conflict.requestedCount)
        assertEquals(invalidDate, conflict.date)
    }

    @Test
    fun `backdated withdrawal causing mid-history negative stock is blocked even when later deposit makes end positive`() {
        val day1 = tx(
            id = "d1",
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 4, 1),
            items = listOf(note(500) to 1)
        )
        val day10 = tx(
            id = "d10",
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 4, 10),
            items = listOf(note(500) to 5)
        )
        val backdatedDate = LocalDate.of(2026, 4, 5)
        val backdatedWithdraw = tx(
            id = "w5",
            type = TransactionType.WITHDRAWAL,
            date = backdatedDate,
            items = listOf(note(500) to 2)
        )

        val result = AccountingEngine.validateSave(listOf(day1, day10), backdatedWithdraw)
        assertTrue(result is ValidationResult.Invalid)
        val conflict = (result as ValidationResult.Invalid).conflict
        assertEquals(note(500), conflict.key)
        assertEquals(1, conflict.availableCount)
        assertEquals(2, conflict.requestedCount)
        assertEquals(backdatedDate, conflict.date)
    }

    @Test
    fun `daily monthly yearly custom reports satisfy opening plus deposit minus withdrawal equals closing`() {
        val txs = listOf(
            tx("t1", TransactionType.DEPOSIT, LocalDate.of(2025, 12, 20), listOf(note(1000) to 5, note(100) to 3)),
            tx("t2", TransactionType.DEPOSIT, LocalDate.of(2026, 3, 5), listOf(note(500) to 4, note(100) to 2)),
            tx("t3", TransactionType.WITHDRAWAL, LocalDate.of(2026, 3, 5), listOf(note(100) to 1)),
            tx("t4", TransactionType.WITHDRAWAL, LocalDate.of(2026, 3, 18), listOf(note(1000) to 2, note(500) to 1)),
            tx("t5", TransactionType.DEPOSIT, LocalDate.of(2026, 4, 2), listOf(note(200) to 3))
        )

        val daily = ReportEngine.generateReport(txs, ReportType.DAILY, LocalDate.of(2026, 3, 5))
        val monthly = ReportEngine.generateReport(txs, ReportType.MONTHLY, LocalDate.of(2026, 3, 15))
        val yearly = ReportEngine.generateReport(txs, ReportType.YEARLY, LocalDate.of(2026, 6, 1))
        val custom = ReportEngine.generateReport(
            txs,
            ReportType.CUSTOM,
            LocalDate.of(2026, 3, 1),
            customStart = LocalDate.of(2026, 3, 1),
            customEnd = LocalDate.of(2026, 4, 15)
        )

        listOf(daily, monthly, yearly, custom).forEach { report ->
            assertEquals(
                report.totals.openingAmount + report.totals.depositedAmount - report.totals.withdrawnAmount,
                report.totals.closingAmount
            )
            assertEquals(
                report.totals.openingCount + report.totals.depositedCount - report.totals.withdrawnCount,
                report.totals.closingCount
            )
            report.rows.forEach { row ->
                assertEquals(
                    row.openingCount + row.depositedCount - row.withdrawnCount,
                    row.closingCount
                )
                assertEquals(
                    row.openingAmount + row.depositedAmount - row.withdrawnAmount,
                    row.closingAmount
                )
            }
        }

        // Monthly totals equal sum of all daily reports in March 2026
        val marchDays = (1..31).map { day ->
            ReportEngine.generateReport(txs, ReportType.DAILY, LocalDate.of(2026, 3, day))
        }
        assertEquals(marchDays.sumOf { it.totals.depositedAmount }, monthly.totals.depositedAmount)
        assertEquals(marchDays.sumOf { it.totals.withdrawnAmount }, monthly.totals.withdrawnAmount)
        assertEquals(marchDays.sumOf { it.totals.netAmount }, monthly.totals.netAmount)
        assertEquals(marchDays.first().totals.openingAmount, monthly.totals.openingAmount)
        assertEquals(marchDays.last().totals.closingAmount, monthly.totals.closingAmount)
    }

    @Test
    fun `editing or deleting old transaction updates stock and blocks invalid dependent deletion`() {
        val d1 = tx("d1", TransactionType.DEPOSIT, LocalDate.of(2026, 3, 1), listOf(note(100) to 5))
        val w1 = tx("w1", TransactionType.WITHDRAWAL, LocalDate.of(2026, 3, 3), listOf(note(100) to 3))

        // Deleting d1 while w1 exists would drop stock to -3 on 03-03-2026 -> blocked
        val deleteRes = AccountingEngine.validateDelete(listOf(d1, w1), "d1")
        assertTrue(deleteRes is ValidationResult.Invalid)

        // Editing d1 from 5 notes to 4 notes is valid and updates current stock & reports
        val editedD1 = d1.copy(items = listOf(CashTransactionItem("i1", "d1", MoneyKind.NOTE, 100, 4)))
        assertEquals(ValidationResult.Valid, AccountingEngine.validateSave(listOf(d1, w1), editedD1))

        val updatedStock = AccountingEngine.computeCurrentStock(listOf(editedD1, w1), Denominations.defaultNotes)
        assertEquals(100L, updatedStock.totalAmount)
        assertEquals(1, updatedStock.rows.first { it.key == note(100) }.count)

        val updatedMonthly = ReportEngine.generateReport(listOf(editedD1, w1), ReportType.MONTHLY, LocalDate.of(2026, 3, 10))
        assertEquals(100L, updatedMonthly.totals.closingAmount)
    }

    @Test
    fun `two taka note and two taka coin remain strictly separate stock items`() {
        val dNotesAndCoins = tx(
            id = "d-sep",
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 3, 1),
            items = listOf(
                note(2) to 5,
                coin(2) to 3,
                note(1) to 4,
                coin(1) to 6
            )
        )
        val wNoteOnly = tx(
            id = "w-sep",
            type = TransactionType.WITHDRAWAL,
            date = LocalDate.of(2026, 3, 2),
            items = listOf(note(2) to 2)
        )
        // Withdrawing 4 coins of ৳2 when only 3 coins of ৳2 exist must be blocked even though 3 notes of ৳2 remain!
        val wTooManyCoins = tx(
            id = "w-coin-fail",
            type = TransactionType.WITHDRAWAL,
            date = LocalDate.of(2026, 3, 3),
            items = listOf(coin(2) to 4)
        )

        val validation = AccountingEngine.validateSave(listOf(dNotesAndCoins, wNoteOnly), wTooManyCoins)
        assertTrue(validation is ValidationResult.Invalid)
        val conflict = (validation as ValidationResult.Invalid).conflict
        assertEquals(coin(2), conflict.key)
        assertEquals(3, conflict.availableCount)
        assertEquals(4, conflict.requestedCount)

        val enabled = Denominations.enabledSpecs(oneTakaNoteEnabled = true, coinsEnabled = true)
        val stock = AccountingEngine.computeCurrentStock(listOf(dNotesAndCoins, wNoteOnly), enabled)
        assertEquals(3, stock.rows.first { it.key == note(2) }.count)
        assertEquals(3, stock.rows.first { it.key == coin(2) }.count)
        assertEquals(4, stock.rows.first { it.key == note(1) }.count)
        assertEquals(6, stock.rows.first { it.key == coin(1) }.count)
    }

    @Test
    fun `json export and restore reproduces identical transactions stock settings and reports`() {
        val originalSettings = AppSettings(
            language = "en",
            themeMode = ThemeMode.DARK,
            oneTakaNoteEnabled = true,
            coinsEnabled = true,
            savingsGoalAmount = 50_000L,
            reminderEnabled = true,
            reminderFrequency = ReminderFrequency.DAILY,
            reminderHour = 21,
            reminderMinute = 30,
            appLockEnabled = false
        )
        val txs = listOf(
            tx("uuid-1", TransactionType.DEPOSIT, LocalDate.of(2026, 2, 10), listOf(note(1000) to 3, coin(5) to 4), createdAt = 100L),
            tx("uuid-2", TransactionType.WITHDRAWAL, LocalDate.of(2026, 2, 12), listOf(note(1000) to 1), createdAt = 200L)
        )

        val json = BackupCodec.exportToJson(txs, originalSettings, exportedAt = 999L)
        val parsed = BackupCodec.parseAndValidate(json, targetOwnerUid = null)
        assertTrue(parsed.isSuccess)
        val restored = parsed.getOrThrow()

        assertEquals(originalSettings.language, restored.settings.language)
        assertEquals(originalSettings.themeMode, restored.settings.themeMode)
        assertEquals(originalSettings.oneTakaNoteEnabled, restored.settings.oneTakaNoteEnabled)
        assertEquals(originalSettings.coinsEnabled, restored.settings.coinsEnabled)
        assertEquals(originalSettings.savingsGoalAmount, restored.settings.savingsGoalAmount)
        assertEquals(txs.size, restored.transactions.size)

        val enabled = Denominations.enabledSpecs(oneTakaNoteEnabled = true, coinsEnabled = true)
        val origStock = AccountingEngine.computeCurrentStock(txs, enabled)
        val restoredStock = AccountingEngine.computeCurrentStock(restored.transactions, enabled)
        assertEquals(origStock, restoredStock)

        val origReport = ReportEngine.generateReport(txs, ReportType.MONTHLY, LocalDate.of(2026, 2, 15), enabledSpecs = enabled)
        val restoredReport = ReportEngine.generateReport(restored.transactions, ReportType.MONTHLY, LocalDate.of(2026, 2, 15), enabledSpecs = enabled)
        assertEquals(origReport.totals, restoredReport.totals)
        assertEquals(origReport.rows, restoredReport.rows)
    }

    @Test
    fun `report period with no transactions shows zero activity and unchanged opening closing stock`() {
        val priorDeposit = tx(
            id = "prior",
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 1, 10),
            items = listOf(note(500) to 4, note(100) to 5)
        )

        val febReport = ReportEngine.generateReport(
            transactions = listOf(priorDeposit),
            reportType = ReportType.MONTHLY,
            referenceDate = LocalDate.of(2026, 2, 14)
        )

        assertFalse(febReport.hasTransactionsInPeriod)
        assertEquals(2_500L, febReport.totals.openingAmount)
        assertEquals(0L, febReport.totals.depositedAmount)
        assertEquals(0L, febReport.totals.withdrawnAmount)
        assertEquals(0L, febReport.totals.netAmount)
        assertEquals(2_500L, febReport.totals.closingAmount)
        assertEquals(9, febReport.totals.openingCount)
        assertEquals(9, febReport.totals.closingCount)
    }

    @Test
    fun `offline pending transaction uploads on sync and appears on second device`() {
        val offlineTx = tx(
            id = "offline-uuid-1",
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 3, 20),
            items = listOf(note(1000) to 2),
            ownerUid = "uid-alice",
            syncState = SyncState.PENDING
        )

        // Device 1 syncs with empty remote -> local is queued for upload
        val device1Result = SyncMergeEngine.mergeAccountTransactions(
            localTransactions = listOf(offlineTx),
            remoteTransactions = emptyList(),
            targetOwnerUid = "uid-alice"
        )
        assertEquals(1, device1Result.toUpload.size)
        assertEquals("offline-uuid-1", device1Result.toUpload.first().id)

        // Device 2 pulls uploaded transaction from cloud
        val uploadedCloud = device1Result.toUpload.first().copy(syncState = SyncState.SYNCED)
        val device2Result = SyncMergeEngine.mergeAccountTransactions(
            localTransactions = emptyList(),
            remoteTransactions = listOf(uploadedCloud),
            targetOwnerUid = "uid-alice"
        )
        assertTrue(device2Result.toUpload.isEmpty())
        assertEquals(1, device2Result.mergedTransactions.size)
        assertEquals(2_000L, device2Result.mergedTransactions.first().totalAmount)
    }

    @Test
    fun `two device conflict uses last write wins and deletes do not resurrect`() {
        val olderLocal = tx(
            id = "shared-id",
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 3, 1),
            items = listOf(note(500) to 2),
            ownerUid = "uid-alice",
            createdAt = 1_000L,
            updatedAt = 2_000L
        )
        val newerRemoteEdit = olderLocal.copy(
            updatedAt = 5_000L,
            items = listOf(CashTransactionItem("item-new", "shared-id", MoneyKind.NOTE, 500, 4)),
            syncState = SyncState.SYNCED
        )

        val lwwResult = SyncMergeEngine.mergeAccountTransactions(
            localTransactions = listOf(olderLocal),
            remoteTransactions = listOf(newerRemoteEdit),
            targetOwnerUid = "uid-alice"
        )
        assertEquals(2_000L, lwwResult.mergedTransactions.first().totalAmount)
        assertTrue(lwwResult.toUpload.isEmpty())

        // Remote tombstone deleted later prevents resurrection
        val remoteDeleted = newerRemoteEdit.copy(
            updatedAt = 9_000L,
            deletedAt = 9_000L,
            items = emptyList()
        )
        val tombstoneResult = SyncMergeEngine.mergeAccountTransactions(
            localTransactions = listOf(newerRemoteEdit),
            remoteTransactions = listOf(remoteDeleted),
            targetOwnerUid = "uid-alice"
        )
        assertEquals(9_000L, tombstoneResult.mergedTransactions.first().deletedAt)
        assertTrue(AccountingEngine.activeTransactions(tombstoneResult.mergedTransactions).isEmpty())

        // Equal timestamp tie with a tombstone also keeps deletion (never resurrects)
        val equalTsLocalActive = newerRemoteEdit.copy(updatedAt = 9_000L, deletedAt = null)
        val tieResult = SyncMergeEngine.mergeAccountTransactions(
            localTransactions = listOf(equalTsLocalActive),
            remoteTransactions = listOf(remoteDeleted),
            targetOwnerUid = "uid-alice"
        )
        assertEquals(9_000L, tieResult.mergedTransactions.first().deletedAt)
    }

    @Test
    fun `different google account never sees or merges previous account transactions`() {
        val aliceTx = tx(
            id = "alice-tx",
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 3, 1),
            items = listOf(note(1000) to 1),
            ownerUid = "uid-alice",
            syncState = SyncState.SYNCED
        )
        val bobRemoteTx = tx(
            id = "bob-tx",
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 3, 2),
            items = listOf(note(500) to 1),
            ownerUid = "uid-bob",
            syncState = SyncState.SYNCED
        )

        val bobMerge = SyncMergeEngine.mergeAccountTransactions(
            localTransactions = listOf(aliceTx),
            remoteTransactions = listOf(bobRemoteTx),
            targetOwnerUid = "uid-bob"
        )

        assertEquals(1, bobMerge.mergedTransactions.size)
        assertEquals("bob-tx", bobMerge.mergedTransactions.first().id)
        assertTrue(bobMerge.toUpload.isEmpty())
    }

    @Test
    fun `first sign in merges local guest and cloud transactions by uuid without duplicates`() {
        val sharedTxLocal = tx(
            id = "uuid-shared",
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 3, 1),
            items = listOf(note(100) to 2),
            ownerUid = null,
            updatedAt = 3_000L
        )
        val sharedTxRemote = tx(
            id = "uuid-shared",
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 3, 1),
            items = listOf(note(100) to 5),
            ownerUid = "uid-alice",
            updatedAt = 6_000L,
            syncState = SyncState.SYNCED
        )
        val localOnlyGuest = tx(
            id = "uuid-guest-only",
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 3, 2),
            items = listOf(note(500) to 1),
            ownerUid = null,
            updatedAt = 4_000L
        )

        val merge = SyncMergeEngine.mergeAccountTransactions(
            localTransactions = listOf(sharedTxLocal, localOnlyGuest),
            remoteTransactions = listOf(sharedTxRemote),
            targetOwnerUid = "uid-alice",
            choice = FirstSignInChoice.MERGE_BY_UUID
        )

        assertEquals(2, merge.mergedTransactions.size)
        assertEquals(1, merge.toUpload.size)
        assertEquals("uuid-guest-only", merge.toUpload.first().id)
        assertEquals(1_000L, AccountingEngine.computeCurrentStock(merge.mergedTransactions, Denominations.defaultNotes).totalAmount)
    }

    @Test
    fun `money formatter uses bangladeshi grouping and dd-MM-yyyy dates`() {
        assertEquals("৳1,00,000", MoneyFormatter.formatTaka(100_000L))
        assertEquals("৳12,34,567", MoneyFormatter.formatTaka(1_234_567L))
        assertEquals("-৳50,000", MoneyFormatter.formatTaka(-50_000L))
        assertEquals("+৳1,500", MoneyFormatter.formatSignedTaka(1_500L))
        assertEquals("05-04-2026", MoneyFormatter.formatDate(LocalDate.of(2026, 4, 5)))
    }
}
