package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.arafat.moneyplant.data.export.ReportExporter
import com.arafat.moneyplant.data.local.MoneyPlantDatabase
import com.arafat.moneyplant.data.local.toEntity
import com.arafat.moneyplant.data.local.toItemEntities
import com.arafat.moneyplant.domain.CashTransaction
import com.arafat.moneyplant.domain.CashTransactionItem
import com.arafat.moneyplant.domain.MoneyKind
import com.arafat.moneyplant.domain.ReportEngine
import com.arafat.moneyplant.domain.ReportType
import com.arafat.moneyplant.domain.SyncState
import com.arafat.moneyplant.domain.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var database: MoneyPlantDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MoneyPlantDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `read app name from context`() {
        val appName = context.getString(R.string.app_name)
        assertEquals("MoneY PlanT", appName)
    }

    @Test
    fun `bengali strings resource loads properly`() {
        val config = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("bn"))
        }
        val bnResources = context.createConfigurationContext(config).resources
        assertEquals("জমা", bnResources.getString(R.string.action_deposit))
        assertEquals("উত্তোলন", bnResources.getString(R.string.action_withdraw))
        assertEquals("নোট/কয়েন", bnResources.getString(R.string.col_note_coin))
    }

    @Test
    fun `room database crud and cascade delete work`() = runTest {
        val dao = database.transactionDao()
        val tx = CashTransaction(
            id = "tx-room-1",
            ownerUid = null,
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 3, 10),
            reason = "Salary",
            note = "Initial deposit",
            createdAt = 1_000L,
            updatedAt = 1_000L,
            deletedAt = null,
            syncState = SyncState.PENDING,
            items = listOf(
                CashTransactionItem("item-1", "tx-room-1", MoneyKind.NOTE, 1000, 2),
                CashTransactionItem("item-2", "tx-room-1", MoneyKind.NOTE, 500, 1)
            )
        )

        dao.upsertTransactionWithItems(tx.toEntity(), tx.toItemEntities())

        val activeList = dao.observeActiveForOwner(null).first()
        assertEquals(1, activeList.size)
        assertEquals(2_500L, activeList.first().toDomain().totalAmount)
        assertEquals(2, activeList.first().items.size)

        dao.hardDeleteById("tx-room-1")
        assertNull(dao.getById("tx-room-1"))
        assertTrue(dao.observeActiveForOwner(null).first().isEmpty())
    }

    @Test
    fun `csv export includes utf8 bom and bengali headers`() {
        val config = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("bn"))
        }
        val bnResources = context.createConfigurationContext(config).resources
        val tx = CashTransaction(
            id = "tx-csv-1",
            ownerUid = null,
            type = TransactionType.DEPOSIT,
            date = LocalDate.of(2026, 3, 15),
            reason = null,
            note = null,
            createdAt = 1_000L,
            updatedAt = 1_000L,
            items = listOf(
                CashTransactionItem("i-1", "tx-csv-1", MoneyKind.NOTE, 500, 2)
            )
        )
        val report = ReportEngine.generateReport(
            transactions = listOf(tx),
            reportType = ReportType.DAILY,
            referenceDate = LocalDate.of(2026, 3, 15)
        )

        val bytes = ReportExporter.generateCsvBytes(report, bnResources)
        assertTrue(bytes.size > 3)
        assertEquals(0xEF.toByte(), bytes[0])
        assertEquals(0xBB.toByte(), bytes[1])
        assertEquals(0xBF.toByte(), bytes[2])

        val csvText = String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        assertTrue(csvText.contains("নোট/কয়েন"))
        assertTrue(csvText.contains("জমা সংখ্যা"))
        assertTrue(csvText.contains("৳1,000"))
    }
}
